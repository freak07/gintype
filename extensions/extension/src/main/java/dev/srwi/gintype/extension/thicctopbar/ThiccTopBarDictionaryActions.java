package dev.srwi.gintype.extension.thicctopbar;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.srwi.gintype.extension.personaldictionary.GinTypePersonalDictionary;

/** Actions behind the top bar's long-press word menu; storage lives in the personal dictionary. */
final class ThiccTopBarDictionaryActions {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GinTypeDictActions");
        t.setDaemon(true);
        return t;
    });

    private ThiccTopBarDictionaryActions() {
    }

    static boolean isInPersonalDictionary(Context context, String word) {
        return GinTypePersonalDictionary.isInAndroidDictionary(context, word);
    }

    static void add(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) {
            return;
        }
        Context app = appContext(context);
        IO.execute(() -> {
            boolean ok = GinTypePersonalDictionary.addWord(app, word, System.currentTimeMillis());
            toast(app, ok
                    ? "\u201E" + word + "\u201C added to dictionary"
                    : "Couldn't add \u201E" + word + "\u201C");
        });
    }

    static void remove(Context context, String word) {
        if (context == null || word == null || word.isEmpty()) {
            return;
        }
        Context app = appContext(context);
        ThiccTopBarWordBlocklist.block(app, word);
        IO.execute(() -> {
            GinTypePersonalDictionary.removeWord(app, word);
            toast(app, "\u201E" + word + "\u201C removed, won't be suggested");
        });
    }

    static void setImportance(Context context, String word, int level) {
        if (context == null || word == null || word.isEmpty()) {
            return;
        }
        GinTypePersonalDictionary.setImportance(appContext(context), word, level);
    }

    private static Context appContext(Context context) {
        Context app = context.getApplicationContext();
        return app != null ? app : context;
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
