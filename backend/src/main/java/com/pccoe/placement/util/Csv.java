package com.pccoe.placement.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Minimal RFC-4180 CSV reader (quoted fields, embedded commas / quotes / newlines). */
public final class Csv {
    private Csv() {}

    /** Reads a CSV with a header row into a list of maps keyed by normalised header (lowercase, no spaces/underscores). */
    public static List<Map<String, String>> readWithHeader(InputStream in) throws IOException {
        List<List<String>> rows = read(in);
        List<Map<String, String>> out = new ArrayList<>();
        if (rows.isEmpty()) return out;
        List<String> header = rows.get(0).stream().map(Csv::norm).toList();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (r.stream().allMatch(String::isBlank)) continue;
            Map<String, String> m = new LinkedHashMap<>();
            for (int c = 0; c < header.size(); c++) {
                m.put(header.get(c), c < r.size() ? r.get(c).trim() : "");
            }
            out.add(m);
        }
        return out;
    }

    public static String norm(String h) {
        String s = h == null ? "" : h.replace("﻿", "");
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static List<List<String>> read(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        int ch;
        while ((ch = r.read()) != -1) {
            char c = (char) ch;
            if (inQuotes) {
                if (c == '"') {
                    r.mark(1);
                    int next = r.read();
                    if (next == '"') field.append('"');
                    else { inQuotes = false; if (next != -1) r.reset(); }
                } else field.append(c);
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                row.add(field.toString()); field.setLength(0);
            } else if (c == '\n') {
                row.add(field.toString()); field.setLength(0);
                rows.add(row); row = new ArrayList<>();
            } else if (c != '\r') {
                field.append(c);
            }
        }
        if (field.length() > 0 || !row.isEmpty()) { row.add(field.toString()); rows.add(row); }
        return rows;
    }
}
