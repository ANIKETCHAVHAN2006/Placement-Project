package com.pccoe.placement.i18n;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One translatable piece of text: a key in {@link Messages} and its values.
 * A value that starts with "@" is itself a key (e.g. "@status.SHORTLISTED"); values that look like ISO dates or
 * times are written the local way ("2 डिसेंबर, 5:00 PM").
 */
public record Msg(String key, Map<String, String> args) {
    public static Msg of(String key, Object... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) if (kv[i + 1] != null) m.put(String.valueOf(kv[i]), String.valueOf(kv[i + 1]));
        return new Msg(key, m);
    }
}
