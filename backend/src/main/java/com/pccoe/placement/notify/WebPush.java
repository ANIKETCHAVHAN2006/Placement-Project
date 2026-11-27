package com.pccoe.placement.notify;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.util.Arrays;
import java.util.Base64;

/**
 * Web Push with only JDK crypto: message encryption (RFC 8291, aes128gcm / RFC 8188) and
 * VAPID authentication (RFC 8292, ES256 JWT). Works with Chrome/Android (FCM), Firefox, Edge and Safari.
 */
public final class WebPush {
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebPush() {}

    public record Encrypted(byte[] body) {}

    // ------------------------------------------------------------------ keys

    public static ECParameterSpec p256() {
        try {
            AlgorithmParameters p = AlgorithmParameters.getInstance("EC");
            p.init(new ECGenParameterSpec("secp256r1"));
            return p.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    public static KeyPair newKeyPair() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
            return g.generateKeyPair();
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** 65-byte uncompressed point (0x04 || X || Y). */
    public static byte[] raw(ECPublicKey k) {
        byte[] out = new byte[65];
        out[0] = 4;
        System.arraycopy(fixed(k.getW().getAffineX(), 32), 0, out, 1, 32);
        System.arraycopy(fixed(k.getW().getAffineY(), 32), 0, out, 33, 32);
        return out;
    }

    public static ECPublicKey publicFromRaw(byte[] raw) {
        if (raw.length != 65 || raw[0] != 4) throw new IllegalArgumentException("Not an uncompressed P-256 point");
        try {
            ECPoint w = new ECPoint(new BigInteger(1, Arrays.copyOfRange(raw, 1, 33)), new BigInteger(1, Arrays.copyOfRange(raw, 33, 65)));
            return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(w, p256()));
        } catch (GeneralSecurityException e) { throw new IllegalArgumentException("Invalid public key", e); }
    }

    public static PrivateKey privateFromPkcs8(byte[] der) {
        try { return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der)); }
        catch (GeneralSecurityException e) { throw new IllegalArgumentException(e); }
    }

    public static String b64(byte[] b) { return B64.encodeToString(b); }
    public static byte[] unb64(String s) { return B64D.decode(s.trim().replace('+', '-').replace('/', '_').replace("=", "")); }

    // ------------------------------------------------------------------ RFC 8291 encryption

    public static byte[] encrypt(byte[] payload, byte[] uaPublicRaw, byte[] authSecret) {
        return encrypt(payload, uaPublicRaw, authSecret, newKeyPair(), randomBytes(16));
    }

    static byte[] encrypt(byte[] payload, byte[] uaPublicRaw, byte[] authSecret, KeyPair as, byte[] salt) {
        try {
            byte[] asPublic = raw((ECPublicKey) as.getPublic());
            byte[] ecdh = ecdh(as.getPrivate(), publicFromRaw(uaPublicRaw));
            byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublicRaw, asPublic);
            byte[] ikm = hkdf(authSecret, ecdh, keyInfo, 32);
            byte[] cek = hkdf(salt, ikm, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
            byte[] nonce = hkdf(salt, ikm, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
            byte[] cipher = c.doFinal(concat(payload, new byte[]{2}));   // 0x02 = last record, no padding
            ByteBuffer header = ByteBuffer.allocate(16 + 4 + 1 + 65);
            header.put(salt).putInt(4096).put((byte) 65).put(asPublic);
            return concat(header.array(), cipher);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** Receiver side (what the browser does). Used by tests to prove the encryption is correct. */
    public static byte[] decrypt(byte[] body, PrivateKey uaPrivate, byte[] uaPublicRaw, byte[] authSecret) {
        try {
            byte[] salt = Arrays.copyOfRange(body, 0, 16);
            int idlen = body[20] & 0xff;
            byte[] asPublic = Arrays.copyOfRange(body, 21, 21 + idlen);
            byte[] cipher = Arrays.copyOfRange(body, 21 + idlen, body.length);
            byte[] ecdh = ecdh(uaPrivate, publicFromRaw(asPublic));
            byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublicRaw, asPublic);
            byte[] ikm = hkdf(authSecret, ecdh, keyInfo, 32);
            byte[] cek = hkdf(salt, ikm, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
            byte[] nonce = hkdf(salt, ikm, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
            byte[] plain = c.doFinal(cipher);
            int end = plain.length - 1;
            while (end >= 0 && plain[end] == 0) end--;
            return Arrays.copyOf(plain, end);   // drop the 0x02 delimiter
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    // ------------------------------------------------------------------ VAPID (RFC 8292)

    /** The Authorization header value: "vapid t=<ES256 JWT>, k=<public key>". */
    public static String vapidHeader(String endpoint, String subject, PrivateKey vapidPrivate, byte[] vapidPublicRaw, long nowSeconds) {
        URI u = URI.create(endpoint);
        String aud = u.getScheme() + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
        String header = b64("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String claims = b64(("{\"aud\":\"" + aud + "\",\"exp\":" + (nowSeconds + 12 * 3600) + ",\"sub\":\"" + subject + "\"}").getBytes(StandardCharsets.UTF_8));
        String input = header + "." + claims;
        try {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initSign(vapidPrivate);
            s.update(input.getBytes(StandardCharsets.US_ASCII));
            return "vapid t=" + input + "." + b64(derToRaw(s.sign())) + ", k=" + b64(vapidPublicRaw);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** JOSE ES256 signatures are R || S (64 bytes); Java produces ASN.1 DER. */
    static byte[] derToRaw(byte[] der) {
        int i = 2;
        if ((der[1] & 0x80) != 0) i += der[1] & 0x7f;
        int rLen = der[i + 1];
        byte[] r = Arrays.copyOfRange(der, i + 2, i + 2 + rLen);
        i = i + 2 + rLen;
        int sLen = der[i + 1];
        byte[] s = Arrays.copyOfRange(der, i + 2, i + 2 + sLen);
        return concat(fixed(new BigInteger(1, r), 32), fixed(new BigInteger(1, s), 32));
    }

    static byte[] rawToDer(byte[] raw) {
        byte[] r = new BigInteger(1, Arrays.copyOfRange(raw, 0, 32)).toByteArray();
        byte[] s = new BigInteger(1, Arrays.copyOfRange(raw, 32, 64)).toByteArray();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x30); o.write(4 + r.length + s.length);
        o.write(2); o.write(r.length); o.writeBytes(r);
        o.write(2); o.write(s.length); o.writeBytes(s);
        return o.toByteArray();
    }

    // ------------------------------------------------------------------ helpers

    static byte[] ecdh(PrivateKey priv, PublicKey pub) throws GeneralSecurityException {
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(priv);
        ka.doPhase(pub, true);
        return ka.generateSecret();
    }

    /** HKDF-SHA256 (RFC 5869), output up to 32 bytes. */
    static byte[] hkdf(byte[] salt, byte[] ikm, byte[] info, int length) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        mac.update(info);
        mac.update((byte) 1);
        return Arrays.copyOf(mac.doFinal(), length);
    }

    static byte[] fixed(BigInteger v, int len) {
        byte[] b = v.toByteArray();
        if (b.length == len) return b;
        byte[] out = new byte[len];
        if (b.length > len) System.arraycopy(b, b.length - len, out, 0, len);
        else System.arraycopy(b, 0, out, len - b.length, b.length);
        return out;
    }

    static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.writeBytes(p);
        return o.toByteArray();
    }

    static byte[] randomBytes(int n) { byte[] b = new byte[n]; RANDOM.nextBytes(b); return b; }
}
