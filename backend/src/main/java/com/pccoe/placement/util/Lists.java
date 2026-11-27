package com.pccoe.placement.util;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Helpers for the comma-separated eligibility lists stored on Opportunity. */
public final class Lists {
    private Lists() {}

    public static List<String> split(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static String join(Collection<String> values) {
        if (values == null) return null;
        return String.join(",", values.stream().map(String::trim).filter(s -> !s.isEmpty()).toList());
    }

    /** True when the list is empty ("any") or contains the value (case/space-insensitive). */
    public static boolean allows(String csv, String value) {
        List<String> list = split(csv);
        if (list.isEmpty()) return true;
        if (value == null) return false;
        String v = normalize(value);
        return list.stream().anyMatch(x -> normalize(x).equals(v) || x.equalsIgnoreCase("all") || x.equalsIgnoreCase("any"));
    }

    public static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9&]", "")
                .replace("engineering", "").replace("engg", "");
    }
}
