package dev.srwi.gintype.extension.personaldictionary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Plain-text, tab-separated backup of everything GinType keeps about the user's vocabulary.
 *
 * <pre>
 * # GinType personal dictionary
 * version  1
 * added    &lt;word&gt;  &lt;addedAtMillis&gt;
 * blocked  &lt;word&gt;
 * importance  &lt;word&gt;  &lt;level -3..3&gt;
 * learned  &lt;lang&gt;  &lt;lowercase word&gt;  &lt;commits&gt;  &lt;learned spelling&gt;
 * bigram   &lt;lang&gt;  &lt;prev&gt;  &lt;next&gt;  &lt;commits&gt;
 * setting  &lt;preference key&gt;  &lt;base64 of "b:true" / "f:1.5" / "i:3" / "s:text"&gt;
 * </pre>
 *
 * Unknown lines are ignored, so newer files still import the parts an older build knows.
 * The same format stores MultiGlide's learned data on the device.
 */
public final class PersonalDictionaryBackup {

    public static final String HEADER = "# GinType personal dictionary";
    public static final int VERSION = 1;
    public static final int MIN_IMPORTANCE = -3;
    public static final int MAX_IMPORTANCE = 3;

    /** Word -> time added (millis), in insertion order. */
    public final Map<String, Long> added = new LinkedHashMap<>();
    public final List<String> blocked = new ArrayList<>();
    /** Lowercase word -> importance level. */
    public final Map<String, Integer> importance = new LinkedHashMap<>();
    /** "lang|lowercase word" -> learned entry. */
    public final Map<String, Learned> learned = new LinkedHashMap<>();
    /** "lang|prev|next" (lowercase) -> commits. */
    public final Map<String, Integer> bigrams = new LinkedHashMap<>();
    /** Learned preferences (MultiGlide adaptive tuning), key -> typed value ("b:", "f:", "i:", "s:"). */
    public final Map<String, String> settings = new LinkedHashMap<>();

    public static final class Learned {
        public final int count;
        public final String form;

        public Learned(int count, String form) {
            this.count = count;
            this.form = form;
        }
    }

    public static String learnedKey(String lang, String word) {
        return lang + "|" + word.toLowerCase(Locale.ROOT);
    }

    public static String bigramKey(String lang, String prev, String next) {
        return lang + "|" + prev.toLowerCase(Locale.ROOT) + "|" + next.toLowerCase(Locale.ROOT);
    }

    public static int clampImportance(int level) {
        return Math.max(MIN_IMPORTANCE, Math.min(MAX_IMPORTANCE, level));
    }

    public boolean isEmpty() {
        return added.isEmpty() && blocked.isEmpty() && importance.isEmpty()
                && learned.isEmpty() && bigrams.isEmpty() && settings.isEmpty();
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder(256);
        sb.append(HEADER).append('\n');
        sb.append("version\t").append(VERSION).append('\n');
        for (Map.Entry<String, Long> e : added.entrySet()) {
            if (!valid(e.getKey())) continue;
            line(sb, "added", e.getKey(), String.valueOf(e.getValue() == null ? 0L : e.getValue()));
        }
        for (String word : blocked) {
            if (!valid(word)) continue;
            line(sb, "blocked", word);
        }
        for (Map.Entry<String, Integer> e : importance.entrySet()) {
            if (!valid(e.getKey()) || e.getValue() == null || e.getValue() == 0) continue;
            line(sb, "importance", e.getKey(), String.valueOf(clampImportance(e.getValue())));
        }
        for (Map.Entry<String, Learned> e : learned.entrySet()) {
            String[] parts = e.getKey().split("\\|", 2);
            Learned l = e.getValue();
            if (parts.length != 2 || l == null || !valid(parts[1])) continue;
            String form = valid(l.form) ? l.form : parts[1];
            line(sb, "learned", parts[0], parts[1], String.valueOf(l.count), form);
        }
        for (Map.Entry<String, Integer> e : bigrams.entrySet()) {
            String[] parts = e.getKey().split("\\|", 3);
            if (parts.length != 3 || !valid(parts[1]) || !valid(parts[2])) continue;
            line(sb, "bigram", parts[0], parts[1], parts[2], String.valueOf(e.getValue()));
        }
        for (Map.Entry<String, String> e : settings.entrySet()) {
            if (!validKey(e.getKey()) || e.getValue() == null) continue;
            line(sb, "setting", e.getKey(), java.util.Base64.getEncoder().encodeToString(
                    e.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        return sb.toString();
    }

    private static boolean validKey(String key) {
        return key != null && key.matches("[A-Za-z0-9_.]{1,96}");
    }

    /** Parses a backup; throws {@link IllegalArgumentException} if it isn't one. */
    public static PersonalDictionaryBackup parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("empty file");
        }
        String body = text.startsWith("\uFEFF") ? text.substring(1) : text;
        String[] lines = body.split("\r?\n");
        if (lines.length == 0 || !lines[0].trim().equals(HEADER)) {
            throw new IllegalArgumentException("not a GinType personal dictionary file");
        }
        PersonalDictionaryBackup out = new PersonalDictionaryBackup();
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            try {
                switch (f[0]) {
                    case "added":
                        if (f.length >= 2 && valid(f[1])) {
                            out.added.put(f[1], f.length >= 3 ? parseLong(f[2]) : 0L);
                        }
                        break;
                    case "blocked":
                        if (f.length >= 2 && valid(f[1]) && !out.blocked.contains(f[1])) {
                            out.blocked.add(f[1]);
                        }
                        break;
                    case "importance":
                        if (f.length >= 3 && valid(f[1])) {
                            int level = clampImportance(Integer.parseInt(f[2].trim()));
                            if (level != 0) {
                                out.importance.put(f[1].toLowerCase(Locale.ROOT), level);
                            }
                        }
                        break;
                    case "learned":
                        if (f.length >= 4 && !f[1].isEmpty() && valid(f[2])) {
                            int count = Integer.parseInt(f[3].trim());
                            String form = f.length >= 5 && valid(f[4]) ? f[4] : f[2];
                            if (count > 0) {
                                out.learned.put(learnedKey(f[1], f[2]), new Learned(count, form));
                            }
                        }
                        break;
                    case "bigram":
                        if (f.length >= 5 && !f[1].isEmpty() && valid(f[2]) && valid(f[3])) {
                            int count = Integer.parseInt(f[4].trim());
                            if (count > 0) {
                                out.bigrams.put(bigramKey(f[1], f[2], f[3]), count);
                            }
                        }
                        break;
                    case "setting":
                        if (f.length >= 3 && validKey(f[1])) {
                            String value = new String(java.util.Base64.getDecoder().decode(f[2].trim()),
                                    java.nio.charset.StandardCharsets.UTF_8);
                            if (value.length() >= 2 && value.charAt(1) == ':'
                                    && "bfis".indexOf(value.charAt(0)) >= 0) {
                                out.settings.put(f[1], value);
                            }
                        }
                        break;
                    default:
                        break;
                }
            } catch (IllegalArgumentException ignored) {
                // Skip a damaged line (bad number or base64), keep the rest.
            }
        }
        return out;
    }

    private static long parseLong(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    public static boolean valid(String word) {
        if (word == null || word.isEmpty() || word.length() > 64) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c == '\t' || c == '\n' || c == '\r' || c == '|') {
                return false;
            }
        }
        return true;
    }

    private static void line(StringBuilder sb, String... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) sb.append('\t');
            sb.append(fields[i]);
        }
        sb.append('\n');
    }
}
