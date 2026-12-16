package dev.srwi.gintype.extension.thicctopbar;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.provider.UserDictionary;
import android.util.Log;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.srwi.gintype.extension.multiglide.GboardMultiGlideDictionaryManager;

/**
 * Add / remove actions behind the top bar's long-press word menu.
 *
 * <p>Add writes the word to Android's personal dictionary ({@link UserDictionary}), which the
 * keyboard (as the active IME) may write, and un-blocks it. Remove deletes matching personal
 * dictionary entries and blocks the exact spelling, because words from Gboard's built-in language
 * model cannot be deleted.
 */
final class ThiccTopBarDictionaryActions {

    private static final String TAG = "GboardThiccTopBar";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GinTypeDictActions");
        t.setDaemon(true);
        return t;
    });

    private ThiccTopBarDictionaryActions() {
    }

    /** Whether the exact spelling is in the personal dictionary. Safe to call on the UI thread. */
    static boolean isInPersonalDictionary(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) {
            return false;
        }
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

    static void add(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) {
            return;
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        ThiccTopBarWordBlocklist.unblock(app, word);
        IO.execute(() -> {
            boolean ok = true;
            try {
                if (!isInPersonalDictionary(app, word)) {
                    // null locale = all languages, matching how MultiGlide merges entries.
                    UserDictionary.Words.addWord(
                            app, word, GboardMultiGlideDictionaryManager.USER_WORD_FREQ, null, null);
                }
            } catch (Throwable t) {
                ok = false;
                Log.w(TAG, "addWord failed: " + t.getMessage());
            }
            try {
                GboardMultiGlideDictionaryManager.addUserWordToLoadedPacks(word);
            } catch (Throwable ignored) {
            }
            toast(app, ok
                    ? "„" + word + "“ added to dictionary"
                    : "Couldn't add „" + word + "“");
        });
    }

    static void remove(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) {
            return;
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        ThiccTopBarWordBlocklist.block(app, word);
        try {
            GboardMultiGlideDictionaryManager.forgetLearnedWord(word);
        } catch (Throwable ignored) {
        }
        IO.execute(() -> {
            try {
                app.getContentResolver().delete(
                        UserDictionary.Words.CONTENT_URI,
                        UserDictionary.Words.WORD + "=?",
                        new String[] {word});
            } catch (Throwable t) {
                Log.w(TAG, "personal dictionary delete failed: " + t.getMessage());
            }
            toast(app, "„" + word + "“ removed, won't be suggested");
        });
    }

    private static void toast(Context context, String message) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        });
    }
}
