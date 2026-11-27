package com.pccoe.placement.importing;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits a pasted batch (copied WhatsApp messages, a WhatsApp "Export chat" .txt, or several emails) into
 * individual messages. Recognises:
 * <ul>
 *   <li>WhatsApp export lines: "12/09/26, 10:15 am - Sender: text" and "[12/09/2026, 10:15:03] Sender: text"</li>
 *   <li>numbered copies: "12)*Headline*"</li>
 *   <li>bold headlines "*Headline ...*" that start a new placement-cell notice</li>
 *   <li>a second "Greetings from ..." after a signature (notices sent without a headline)</li>
 * </ul>
 */
public final class MessageSplitter {
    private MessageSplitter() {}

    public record Message(String text, LocalDateTime timestamp, String sender) {}

    private static final Pattern WA_EXPORT = Pattern.compile(
            "^\\[?(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4}),?\\s+(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([ap]\\.?\\s?m\\.?)?\\]?\\s*(?:-\\s*)?([^:\\n]{1,60}):\\s?(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBERED = Pattern.compile("^\\s*\\d{1,3}\\)\\s*\\*");
    private static final Pattern HEADLINE = Pattern.compile("^\\s*\\*[^*\\n]{25,}");
    private static final Pattern GREETING = Pattern.compile("^[\\s*]*greetings from\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SIGNATURE = Pattern.compile("^[\\s*]*(?:best regards|thanks and regards|thanks & regards|warm regards|kind regards|regards)\\b", Pattern.CASE_INSENSITIVE);

    public static List<Message> split(String text) {
        List<Message> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        String[] lines = text.replace("\r", "").split("\n", -1);

        StringBuilder cur = new StringBuilder();
        LocalDateTime ts = null;
        String sender = null;
        boolean sigSeen = false, greetingSeen = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher wa = WA_EXPORT.matcher(line);
            boolean start = false;
            LocalDateTime newTs = null;
            String newSender = null;
            if (wa.matches()) {
                start = true;
                newTs = parseTs(wa);
                newSender = wa.group(7).trim();
                line = wa.group(8);
            } else if (NUMBERED.matcher(line).find()) {
                start = true;
            } else if (HEADLINE.matcher(line).find() && !line.trim().matches("\\*[^*]{0,40}:?\\*\\s*")) {
                boolean greetingSoon = false;
                for (int k = i + 1; k < Math.min(lines.length, i + 12); k++) {
                    if (GREETING.matcher(lines[k]).find()) { greetingSoon = true; break; }
                    if (HEADLINE.matcher(lines[k]).find()) break;
                }
                start = cur.toString().isBlank() || sigSeen || greetingSoon;
            } else if (GREETING.matcher(line).find() && sigSeen) {
                start = true;
            }
            if (start && !cur.toString().isBlank()) {
                out.add(new Message(cur.toString().trim(), ts, sender));
                cur.setLength(0);
                sigSeen = false;
                greetingSeen = false;
            }
            if (start) {
                if (newTs != null) { ts = newTs; sender = newSender; }
            }
            if (GREETING.matcher(line).find()) greetingSeen = true;
            if (SIGNATURE.matcher(line).find()) sigSeen = true;
            cur.append(line).append('\n');
        }
        if (!cur.toString().isBlank()) out.add(new Message(cur.toString().trim(), ts, sender));
        // drop fragments that are only a signature / system lines
        out.removeIf(m -> m.text().length() < 15 || m.text().toLowerCase(Locale.ROOT).matches("(?s)\\s*(<media omitted>|this message was deleted).*"));
        return out;
    }

    private static LocalDateTime parseTs(Matcher m) {
        try {
            int d = Integer.parseInt(m.group(1)), mo = Integer.parseInt(m.group(2)), y = Integer.parseInt(m.group(3));
            if (y < 100) y += 2000;
            if (mo > 12 && d <= 12) { int t = d; d = mo; mo = t; } // US-style export
            int h = Integer.parseInt(m.group(4)), min = Integer.parseInt(m.group(5));
            String ap = m.group(6) == null ? "" : m.group(6).toLowerCase(Locale.ROOT).replaceAll("[.\\s]", "");
            if (ap.equals("pm") && h < 12) h += 12;
            if (ap.equals("am") && h == 12) h = 0;
            return LocalDateTime.of(LocalDate.of(y, mo, d), LocalTime.of(h, min));
        } catch (Exception e) {
            return null;
        }
    }
}
