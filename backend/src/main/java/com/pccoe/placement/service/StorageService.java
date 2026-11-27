package com.pccoe.placement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.*;

/**
 * Private file storage. Student documents are AES-256-GCM encrypted at rest under a random key name,
 * outside any web-served directory. Swap this for S3/Azure Blob with server-side encryption in production.
 */
@Service
public class StorageService {
    private static final int IV_LEN = 12;
    private static final Map<String, String> EXTENSIONS = Map.of(
            "application/pdf", ".pdf",
            "image/png", ".png",
            "image/jpeg", ".jpg",
            "image/svg+xml", ".svg",
            "image/webp", ".webp",
            "application/msword", ".doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx");

    private final Path docsDir;
    private final Path logosDir;
    private final SecretKeySpec key;
    private final long maxBytes;
    private final Set<String> allowedTypes;
    private final SecureRandom random = new SecureRandom();

    public StorageService(@Value("${app.storage.documents-dir}") String docsDir,
                          @Value("${app.storage.logos-dir}") String logosDir,
                          @Value("${app.storage.encryption-key}") String base64Key,
                          @Value("${app.storage.max-file-size-mb}") long maxMb,
                          @Value("${app.storage.allowed-types}") String allowed) throws IOException {
        this.docsDir = Path.of(docsDir).toAbsolutePath().normalize();
        this.logosDir = Path.of(logosDir).toAbsolutePath().normalize();
        Files.createDirectories(this.docsDir);
        Files.createDirectories(this.logosDir);
        byte[] k = Base64.getDecoder().decode(base64Key);
        if (k.length != 32) throw new IllegalStateException("app.storage.encryption-key must be a base64 32-byte key");
        this.key = new SecretKeySpec(k, "AES");
        this.maxBytes = maxMb * 1024 * 1024;
        this.allowedTypes = new HashSet<>(Arrays.stream(allowed.split(",")).map(String::trim).toList());
    }

    /** Validates type (declared + magic bytes) and size, then stores encrypted. Returns the storage key. */
    public String storePrivate(MultipartFile file) {
        byte[] data = validate(file, allowedTypes);
        String storageKey = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.write(docsDir.resolve(storageKey), encrypt(data));
        } catch (IOException | GeneralSecurityException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not store file");
        }
        return storageKey;
    }

    /** Stores already-validated bytes (used by the demo data seeder). */
    public String storePrivateBytes(byte[] data) {
        String storageKey = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.write(docsDir.resolve(storageKey), encrypt(data));
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Could not store file", e);
        }
        return storageKey;
    }

    /** Encrypts a short secret (e.g. the mailbox app password) for storage in the database. */
    public String encryptText(String plain) {
        if (plain == null || plain.isEmpty()) return null;
        try {
            return Base64.getEncoder().encodeToString(encrypt(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt", e);
        }
    }

    public String decryptText(String stored) {
        if (stored == null || stored.isEmpty()) return null;
        try {
            return new String(decrypt(Base64.getDecoder().decode(stored)), java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Stored secret could not be decrypted (was the encryption key changed?)");
        }
    }

    public byte[] readPrivate(String storageKey) {
        Path p = resolveSafe(docsDir, storageKey);
        try {
            return decrypt(Files.readAllBytes(p));
        } catch (GeneralSecurityException e) {
            // The file is there but cannot be decrypted: almost always a changed or wrong APP_STORAGE_KEY.
            org.slf4j.LoggerFactory.getLogger(StorageService.class).error(
                    "Document {} exists but could not be decrypted. Was APP_STORAGE_KEY changed? Restore the original key.", storageKey);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
    }

    public void deletePrivate(String storageKey) {
        try {
            Files.deleteIfExists(resolveSafe(docsDir, storageKey));
        } catch (IOException ignored) {
        }
    }

    /** Logos are not sensitive; stored unencrypted and served via /api/public/logos/{name}. */
    public String storeLogo(MultipartFile file) {
        byte[] data = validate(file, Set.of("image/png", "image/jpeg", "image/svg+xml", "image/webp"));
        String name = UUID.randomUUID().toString().replace("-", "") + EXTENSIONS.getOrDefault(file.getContentType(), "");
        try {
            Files.write(logosDir.resolve(name), data);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not store logo");
        }
        return "/api/public/logos/" + name;
    }

    /** Writes a bundled logo (e.g. the default college logo) under a fixed name and returns its public URL. */
    public String storeLogoBytes(String name, byte[] data) {
        try {
            Files.write(resolveSafe(logosDir, name), data);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store logo", e);
        }
        return "/api/public/logos/" + name;
    }

    public Path logoPath(String name) {
        return resolveSafe(logosDir, name);
    }

    private byte[] validate(MultipartFile file, Set<String> types) {
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is empty");
        if (file.getSize() > maxBytes)
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "File exceeds " + (maxBytes / 1024 / 1024) + " MB");
        String type = file.getContentType();
        if (type == null || !types.contains(type))
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File type not allowed: " + type);
        try {
            byte[] data = file.getBytes();
            if (!magicMatches(type, data))
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File content does not match its type");
            return data;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read file");
        }
    }

    private static boolean magicMatches(String type, byte[] d) {
        if (d.length < 4) return false;
        return switch (type) {
            case "application/pdf" -> d[0] == '%' && d[1] == 'P' && d[2] == 'D' && d[3] == 'F';
            case "image/png" -> (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
            case "image/jpeg" -> (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8;
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> d[0] == 'P' && d[1] == 'K';
            case "application/msword" -> (d[0] & 0xFF) == 0xD0 && (d[1] & 0xFF) == 0xCF;
            default -> true; // svg / webp: accepted on declared type (logos only)
        };
    }

    private Path resolveSafe(Path base, String name) {
        Path p = base.resolve(name).normalize();
        if (!p.startsWith(base)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid path");
        return p;
    }

    private byte[] encrypt(byte[] plain) throws GeneralSecurityException {
        byte[] iv = new byte[IV_LEN];
        random.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] enc = c.doFinal(plain);
        return ByteBuffer.allocate(IV_LEN + enc.length).put(iv).put(enc).array();
    }

    private byte[] decrypt(byte[] stored) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, stored, 0, IV_LEN));
        return c.doFinal(stored, IV_LEN, stored.length - IV_LEN);
    }
}
