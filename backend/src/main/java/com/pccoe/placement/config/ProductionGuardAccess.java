package com.pccoe.placement.config;

import java.util.List;

/** Test access to the production configuration checks. */
public final class ProductionGuardAccess {
    private ProductionGuardAccess() {}
    public static List<String> check(String jwt, String key, String url, String mail, String db, String pw) {
        return ProductionGuard.check(jwt, key, url, mail, db, pw);
    }
    public static List<String> checkErp(String mode, String baseUrl) { return ProductionGuard.checkErp(mode, baseUrl); }
}
