package dev.srwi.gintype.extension.personaldictionary;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.provider.UserDictionary;
import android.util.Log;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.srwi.gintype.extension.multiglide.GboardMultiGlideDictionaryManager;
import dev.srwi.gintype.extension.multiglide.GboardMultiGlideSettings;
import dev.srwi.gintype.extension.multiglide.MultiGlideAdaptiveTuner;
import dev.srwi.gintype.extension.settings.GboardPatchesSettings;
import dev.srwi.gintype.extension.thicctopbar.ThiccTopBarWordBlocklist;

/**
 * GinType's personal dictionary: words added through the top bar menu, word importance, and the
 * backup that also carries removed words and MultiGlide's learned data.
 *
 * <p>Added words and importance are kept in GinType's preferences. Added words are also written
 * to Android's personal dictionary, which Gboard and MultiGlide read.
 */
public final class GinTypePersonalDictionary {

    private static final String TAG = "GinTypePersonalDict";
    static final String PREF_KEY_ADDED = "pref_personal_dictionary_added_words";
    static final String PREF_KEY_IMPORTANCE = "pref_personal_dictionary_importance";
    /** Frequency written to Android's personal dictionary (1..255). */
    public static final int USER_WORD_FREQ = 250;

    private static volatile LinkedHashMap<String, Long> addedCache;
    private static volatile Map<String, Integer> importanceCache;
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private GinTypePersonalDictionary() {
    }

    // ---- Change listeners -------------------------------------------------------------------

    /** Called on the thread that made the change; listeners post to their own thread. */
    public static void addChangeListener(Runnable listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    private static void notifyChanged() {
        for (Runnable listener : LISTENERS) {
            try {
                listener.run();
            } catch (Throwable ignored) {
            }
        }
    }

    // ---- Importance -------------------------------------------------------------------------

    /** Importance of a word (case-insensitive), -3..+3; 0 when unset or not loaded yet. */
    public static int importanceOf(String word) {
        Map<String, Integer> map = importanceCache;
        if (map == null || word == null) {
            return 0;
        }
        Integer level = map.get(word.toLowerCase(Locale.ROOT));
        return level == null ? 0 : level;
    }

    public static int importanceOf(Context context, String word) {
        importance(context);
        return importanceOf(word);
    }

    /** All importance levels, lowercase word -> level. Loads them on first use. */
    public static Map<String, Integer> importance(Context context) {
        Map<String, Integer> map = importanceCache;
        if (map != null || context == null) {
            return map != null ? map : Collections.emptyMap();
        }
        synchronized (GinTypePersonalDictionary.class) {
            if (importanceCache == null) {
                LinkedHashMap<String, Integer> loaded = new LinkedHashMap<>();
                for (String line : readLines(context, PREF_KEY_IMPORTANCE)) {
                    String[] f = line.split("\t", 2);
                    if (f.length != 2) continue;
                    try {
                        int level = PersonalDictionaryBackup.clampImportance(Integer.parseInt(f[1]));
                        if (level != 0) loaded.put(f[0], level);
                    } catch (NumberFormatException ignored) {
                    }
                }
                importanceCache = Collections.unmodifiableMap(loaded);
            }
            return importanceCache;
        }
    }

    public static void setImportance(Context context, String word, int level) {
        if (context == null || word == null || word.trim().isEmpty()) return;
        String key = word.trim().toLowerCase(Locale.ROOT);
        int clamped = PersonalDictionaryBackup.clampImportance(level);
        synchronized (GinTypePersonalDictionary.class) {
            LinkedHashMap<String, Integer> next = new LinkedHashMap<>(importance(context));
            if (clamped == 0) {
                next.remove(key);
            } else {
                next.put(key, clamped);
            }
            importanceCache = Collections.unmodifiableMap(next);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : next.entrySet()) {
                sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            }
            writeString(context, PREF_KEY_IMPORTANCE, sb.toString());
        }
        notifyChanged();
    }

    // ---- Added words ------------------------------------------------------------------------

    /** Words added through GinType, word -> time added, oldest first. */
    public static Map<String, Long> addedWords(Context context) {
        LinkedHashMap<String, Long> map = addedCache;
        if (map != null || context == null) {
            return map != null ? Collections.unmodifiableMap(map) : Collections.emptyMap();
        }
        synchronized (GinTypePersonalDictionary.class) {
            if (addedCache == null) {
                LinkedHashMap<String, Long> loaded = new LinkedHashMap<>();
                for (String line : readLines(context, PREF_KEY_ADDED)) {
                    String[] f = line.split("\t", 2);
                    if (f.length != 2 || !PersonalDictionaryBackup.valid(f[1])) continue;
                    long time = 0L;
                    try {
                        time = Long.parseLong(f[0]);
                    } catch (NumberFormatException ignored) {
                    }
                    loaded.put(f[1], time);
                }
                addedCache = loaded;
            }
            return Collections.unmodifiableMap(addedCache);
        }
    }

    /**
     * Adds a word: Android personal dictionary, GinType's list, un-blocks it and makes it
     * available to MultiGlide now. Does I/O; call off the UI thread. Returns false on failure.
     */
    public static boolean addWord(Context context, String word, long addedAt) {
        if (context == null || !PersonalDictionaryBackup.valid(word)) return false;
        Context app = appContext(context);
        ThiccTopBarWordBlocklist.unblock(app, word);
        boolean ok = true;
        try {
            if (!isInAndroidDictionary(app, word)) {
                // null locale = all languages, matching how MultiGlide merges entries.
                UserDictionary.Words.addWord(app, word, USER_WORD_FREQ, null, null);
            }
        } catch (Throwable t) {
            ok = false;
            Log.w(TAG, "addWord failed: " + t.getMessage());
        }
        synchronized (GinTypePersonalDictionary.class) {
            addedWords(app);
            if (!addedCache.containsKey(word)) {
                addedCache.put(word, addedAt > 0 ? addedAt : System.currentTimeMillis());
                saveAdded(app);
            }
        }
        try {
            GboardMultiGlideDictionaryManager.addUserWordToLoadedPacks(word);
        } catch (Throwable ignored) {
        }
        notifyChanged();
        return ok;
    }

    /** Deletes an added word again (Android personal dictionary + list). Does I/O. */
    public static void deleteAddedWord(Context context, String word) {
        if (context == null || word == null) return;
        Context app = appContext(context);
        deleteFromAndroidDictionary(app, word);
        synchronized (GinTypePersonalDictionary.class) {
            addedWords(app);
            if (addedCache.remove(word) != null) {
                saveAdded(app);
            }
        }
        try {
            GboardMultiGlideDictionaryManager.invalidateLoadedPacks();
        } catch (Throwable ignored) {
        }
        notifyChanged();
    }

    /**
     * Removes a word: deletes it from Android's personal dictionary and GinType's list, drops
     * what MultiGlide learned about it, and blocks the exact spelling. Does I/O.
     */
    public static void removeWord(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) return;
        Context app = appContext(context);
        ThiccTopBarWordBlocklist.block(app, word);
        try {
            GboardMultiGlideDictionaryManager.forgetLearnedWord(word);
        } catch (Throwable ignored) {
        }
        deleteFromAndroidDictionary(app, word);
        synchronized (GinTypePersonalDictionary.class) {
            addedWords(app);
            if (addedCache.remove(word) != null) {
                saveAdded(app);
            }
        }
        notifyChanged();
    }

    /** Allows a removed word to be suggested again. */
    public static void restoreRemovedWord(Context context, String word) {
        ThiccTopBarWordBlocklist.unblock(appContext(context), word);
        notifyChanged();
    }

    public static boolean isInAndroidDictionary(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) return false;
        try {
            ContentResolver cr = context.getContentResolver();
            try (Cursor c = cr.query(
                    UserDictionary.Words.CONTENT_URI,
                    new String[] {UserDictionary.Words._ID},
                    UserDictionary.Words.WORD + "=?",
                    new String[] {word},
                    null)) {
                return c != null && c.getCount() > 0;
            }
        } catch (Throwable t) {
            Log.w(TAG, "personal dictionary lookup failed: " + t.getMessage());
            return false;
        }
    }

    private static void deleteFromAndroidDictionary(Context context, String word) {
        try {
            context.getContentResolver().delete(
                    UserDictionary.Words.CONTENT_URI,
                    UserDictionary.Words.WORD + "=?",
                    new String[] {word});
        } catch (Throwable t) {
            Log.w(TAG, "personal dictionary delete failed: " + t.getMessage());
        }
    }

    // ---- Backup -----------------------------------------------------------------------------

    /** Everything GinType knows about the user's words, as a backup file's text. */
    public static String exportText(Context context) {
        Context app = appContext(context);
        PersonalDictionaryBackup backup;
        try {
            backup = GboardMultiGlideDictionaryManager.exportLearning(app);
        } catch (Throwable t) {
            backup = new PersonalDictionaryBackup();
        }
        backup.added.putAll(addedWords(app));
        backup.blocked.addAll(ThiccTopBarWordBlocklist.snapshot(app));
        Collections.sort(backup.blocked, String.CASE_INSENSITIVE_ORDER);
        backup.importance.putAll(importance(app));
        exportLearnedSettings(app, backup);
        return backup.serialize();
    }

    /** Result of an import, for the confirmation message. */
    public static final class ImportResult {
        public final int added;
        public final int blocked;
        public final int importance;
        public final int learned;

        ImportResult(int added, int blocked, int importance, int learned) {
            this.added = added;
            this.blocked = blocked;
            this.importance = importance;
            this.learned = learned;
        }
    }

    /**
     * Merges a backup into the current data (nothing is deleted). Does I/O; call off the UI
     * thread. Throws {@link IllegalArgumentException} if the text isn't a backup.
     */
    public static ImportResult importText(Context context, String text) {
        PersonalDictionaryBackup backup = PersonalDictionaryBackup.parse(text);
        Context app = appContext(context);
        for (Map.Entry<String, Long> e : backup.added.entrySet()) {
            addWord(app, e.getKey(), e.getValue() == null ? 0L : e.getValue());
        }
        for (String word : backup.blocked) {
            if (!backup.added.containsKey(word)) {
                ThiccTopBarWordBlocklist.block(app, word);
            }
        }
        for (Map.Entry<String, Integer> e : backup.importance.entrySet()) {
            setImportance(app, e.getKey(), e.getValue());
        }
        importLearnedSettings(app, backup);
        try {
            GboardMultiGlideDictionaryManager.importLearning(app, backup);
        } catch (Throwable t) {
            Log.w(TAG, "learning import failed: " + t.getMessage());
        }
        notifyChanged();
        return new ImportResult(backup.added.size(), backup.blocked.size(),
                backup.importance.size(), backup.learned.size() + backup.bigrams.size());
    }

    /** MultiGlide's adaptive tuning: learned decoder values and the samples they came from. */
    static final String[] LEARNED_SETTING_KEYS = {
            GboardMultiGlideSettings.PREF_KEY_ADAPTIVE_TUNING_ENABLED,
            GboardMultiGlideSettings.PREF_KEY_ADAPTIVE_GEO_EXPONENT,
            GboardMultiGlideSettings.PREF_KEY_ADAPTIVE_FREQ_WEIGHT_FLOOR,
            GboardMultiGlideSettings.PREF_KEY_ADAPTIVE_TUNING_BUFFER,
    };

    private static void exportLearnedSettings(Context context, PersonalDictionaryBackup backup) {
        try {
            SharedPreferences prefs = GboardMultiGlideSettings.preferencesForRuntime(context);
            if (prefs == null) return;
            Map<String, ?> all = prefs.getAll();
            for (String key : LEARNED_SETTING_KEYS) {
                Object value = all.get(key);
                if (value instanceof Boolean) backup.settings.put(key, "b:" + value);
                else if (value instanceof Float) backup.settings.put(key, "f:" + value);
                else if (value instanceof Integer) backup.settings.put(key, "i:" + value);
                else if (value instanceof String) backup.settings.put(key, "s:" + value);
            }
        } catch (Throwable t) {
            Log.w(TAG, "exporting adaptive tuning failed: " + t.getMessage());
        }
    }

    private static void importLearnedSettings(Context context, PersonalDictionaryBackup backup) {
        if (backup.settings.isEmpty()) return;
        try {
            SharedPreferences prefs = GboardMultiGlideSettings.preferencesForRuntime(context);
            if (prefs == null) return;
            SharedPreferences.Editor editor = prefs.edit();
            boolean changed = false;
            for (String key : LEARNED_SETTING_KEYS) {
                String typed = backup.settings.get(key);
                if (typed == null) continue;
                String raw = typed.substring(2);
                try {
                    switch (typed.charAt(0)) {
                        case 'b': editor.putBoolean(key, Boolean.parseBoolean(raw)); break;
                        case 'f': editor.putFloat(key, Float.parseFloat(raw)); break;
                        case 'i': editor.putInt(key, Integer.parseInt(raw)); break;
                        default: editor.putString(key, raw); break;
                    }
                    changed = true;
                } catch (NumberFormatException ignored) {
                }
            }
            if (changed) {
                editor.commit();
                MultiGlideAdaptiveTuner.getInstance().reload(prefs);
            }
        } catch (Throwable t) {
            Log.w(TAG, "importing adaptive tuning failed: " + t.getMessage());
        }
    }

    // ---- Storage helpers --------------------------------------------------------------------

    private static void saveAdded(Context context) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : addedCache.entrySet()) {
            sb.append(e.getValue()).append('\t').append(e.getKey()).append('\n');
        }
        writeString(context, PREF_KEY_ADDED, sb.toString());
    }

    private static String[] readLines(Context context, String key) {
        try {
            SharedPreferences prefs = GboardPatchesSettings.preferencesOrNull(context);
            String raw = prefs == null ? null : prefs.getString(key, null);
            return raw == null || raw.isEmpty() ? new String[0] : raw.split("\n");
        } catch (Throwable t) {
            return new String[0];
        }
    }

    private static void writeString(Context context, String key, String value) {
        try {
            GboardPatchesSettings.preferences(context).edit().putString(key, value).apply();
        } catch (Throwable t) {
            Log.w(TAG, "saving " + key + " failed: " + t.getMessage());
        }
    }

    private static Context appContext(Context context) {
        Context app = context.getApplicationContext();
        return app != null ? app : context;
    }
}
