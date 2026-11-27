package com.pccoe.placement.i18n;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/** A notification's title and body as translatable pieces; the body is its pieces joined with spaces. */
public record LocalizedText(Msg title, List<Msg> body) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static LocalizedText of(Msg title, Msg... body) {
        List<Msg> b = new ArrayList<>();
        for (Msg m : body) if (m != null) b.add(m);
        return new LocalizedText(title, b);
    }

    public String title(String lang) { return Messages.render(title, lang); }

    public String body(String lang) {
        StringBuilder s = new StringBuilder();
        for (Msg m : body) { String t = Messages.render(m, lang); if (!t.isBlank()) { if (s.length() > 0) s.append(' '); s.append(t); } }
        return s.toString();
    }

    public String toJson() {
        try { return JSON.writeValueAsString(this); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public static LocalizedText fromJson(String json) {
        if (json == null || json.isBlank()) return null;
        try { return JSON.readValue(json, new TypeReference<LocalizedText>() {}); } catch (Exception e) { return null; }
    }
}
