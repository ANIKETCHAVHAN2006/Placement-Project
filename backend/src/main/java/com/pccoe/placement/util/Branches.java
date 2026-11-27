package com.pccoe.placement.util;

import java.util.*;

/** Turns the many ways a branch is written in college spreadsheets into the portal's department names. */
public final class Branches {
    private Branches() {}

    public static final List<String> CANONICAL = List.of("Computer Engineering", "Information Technology",
            "Electronics & Telecommunication", "Mechanical Engineering", "Civil Engineering", "Electrical Engineering",
            "Artificial Intelligence & Data Science", "Automobile Engineering", "Production Engineering");

    private static final Map<String, String> ALIASES = new HashMap<>();
    private static void put(String canonical, String... keys) { for (String k : keys) ALIASES.put(key(k), canonical); }
    static {
        for (String c : CANONICAL) put(c, c);
        put("Computer Engineering", "comp", "computer", "ce", "cse", "cs", "co", "computer engg", "computer science", "computer science and engineering", "comp engg");
        put("Information Technology", "it", "info tech", "information tech");
        put("Electronics & Telecommunication", "entc", "e&tc", "extc", "e and tc", "etc", "et", "electronics", "electronics and telecommunication",
                "electronics & telecommunication engineering", "electronics and telecommunication engineering", "e&tc engg");
        put("Mechanical Engineering", "mech", "mechanical", "me", "mechanical engg", "mech engg");
        put("Civil Engineering", "civil", "cv", "civil engg");
        put("Electrical Engineering", "electrical", "ee", "elec", "electrical engg");
        put("Artificial Intelligence & Data Science", "aids", "ai&ds", "ai ds", "ad", "artificial intelligence and data science", "ai and ds");
        put("Automobile Engineering", "auto", "automobile", "au", "automobile engg");
        put("Production Engineering", "prod", "production", "pr", "production engg");
    }

    private static String key(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9&]", ""); }

    /** The portal's name for this branch, or empty if it isn't recognised. */
    public static Optional<String> canonical(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        return Optional.ofNullable(ALIASES.get(key(raw)));
    }
}
