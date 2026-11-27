package com.pccoe.placement.security;

/** Exposes package-private Totp helpers to tests. */
public final class TotpTestAccess {
    private TotpTestAccess() {}
    public static String base32(byte[] b) { return Totp.base32(b); }
}
