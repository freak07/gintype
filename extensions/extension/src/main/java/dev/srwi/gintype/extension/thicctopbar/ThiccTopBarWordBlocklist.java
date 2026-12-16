package dev.srwi.gintype.extension.thicctopbar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import dev.srwi.gintype.extension.settings.GboardPatchesSettings;

/**
 * Words the user removed through the top bar's long-press menu.
 *
 * <p>A word that only exists in Gboard's built-in language model cannot be deleted from it, so
 * "remove" also records the exact spelling here. Blocked spellings are hidden from the Thicc Top
 * Bar alternatives and from MultiGlide swipe results. Matching is case-sensitive: blocking
 * "Oder" keeps "oder".
 */
public final class ThiccTopBarWordBlocklist {

    static final String PREF_KEY_BLOCKED_WORDS = "pref_thicc_top_bar_blocked_words";

    private static volatile Set<String> cache;

    private ThiccTopBarWordBlocklist() {
    }

    /** Current blocked spellings; empty until first loaded with a context. */
    public static Set<String> snapshot() {
        Set<String> current = cache;
        return current != null ? current : Collections.emptySet();
    }

    /** Loads the blocklist from preferences once; later calls return the cached set. */
    public static Set<String> snapshot(Context context) {
        Set<String> current = cache;
        if (current != null || context == null) {
            return snapshot();
        }
        synchronized (ThiccTopBarWordBlocklist.class) {
            if (cache == null) {
                Set<String> loaded = new HashSet<>();
                try {
                    SharedPreferences prefs = GboardPatchesSettings.preferencesOrNull(context);
                    if (prefs != null) {
                        Set<String> stored = prefs.getStringSet(PREF_KEY_BLOCKED_WORDS, null);
                        if (stored != null) {
                            loaded.addAll(stored);
                        }
                    }
                } catch (Throwable ignored) {
                }
                cache = Collections.unmodifiableSet(loaded);
            }
            return cache;
        }
    }

    public static boolean isBlocked(Context context, String word) {
        return word != null && snapshot(context).contains(word);
    }

    public static void block(Context context, String word) {
        update(context, word, true);
    }

    public static void unblock(Context context, String word) {
        update(context, word, false);
    }

    private static void update(Context context, String word, boolean blocked) {
        if (word == null || word.isEmpty()) {
            return;
        }
        synchronized (ThiccTopBarWordBlocklist.class) {
            Set<String> next = new HashSet<>(snapshot(context));
            boolean changed = blocked ? next.add(word) : next.remove(word);
            if (!changed) {
                return;
            }
            cache = Collections.unmodifiableSet(next);
            try {
                SharedPreferences prefs = GboardPatchesSettings.preferences(context);
                if (prefs != null) {
                    prefs.edit().putStringSet(PREF_KEY_BLOCKED_WORDS, new HashSet<>(next)).apply();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Returns {@code items} without blocked spellings. {@code keep} (for example the word the
     * user actually typed) is never dropped. If everything would be dropped the original list is
     * returned, so a swipe still produces a word.
     */
    static <T> List<T> filter(List<T> items, Function<T, String> wordOf, Set<String> blocked, String keep) {
        if (items == null || items.isEmpty() || blocked == null || blocked.isEmpty()) {
            return items;
        }
        List<T> out = new ArrayList<>(items.size());
        for (T item : items) {
            String word = item != null ? wordOf.apply(item) : null;
            if (word != null && blocked.contains(word) && !word.equals(keep)) {
                continue;
            }
            out.add(item);
        }
        if (out.size() == items.size()) {
            return items;
        }
        return out.isEmpty() ? items : out;
    }

    /** Public entry point for other packages (MultiGlide). */
    public static <T> List<T> filterBlocked(Context context, List<T> items, Function<T, String> wordOf) {
        return filter(items, wordOf, snapshot(context), null);
    }

    /** Test hook. */
    static void resetForTest(Set<String> words) {
        cache = words == null ? null : Collections.unmodifiableSet(new HashSet<>(words));
    }
}
