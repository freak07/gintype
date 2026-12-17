package dev.srwi.gintype.extension.personaldictionary;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import dev.srwi.gintype.extension.R;
import dev.srwi.gintype.extension.multiglide.GboardMultiGlideDictionaryManager;
import dev.srwi.gintype.extension.settings.GboardPatchesFeatureAvailability;
import dev.srwi.gintype.extension.settings.GboardPatchesIcons;
import dev.srwi.gintype.extension.settings.GboardPatchesSettingsContract;
import dev.srwi.gintype.extension.settings.GboardSettingsText;
import dev.srwi.gintype.extension.thicctopbar.ThiccTopBarWordBlocklist;

/** GinType settings category "Personal dictionary": word lists, likeliness, backup. */
public final class GinTypePersonalDictionarySettingsFeature
        implements GboardPatchesSettingsContract.Feature {

    private static final String TAG = "GinTypePersonalDict";
    private static final String MIME = "text/plain";

    private final String title;
    private final String summary;
    private final String sectionBackup;
    private final String exportTitle;
    private final String exportSummary;
    private final String exportDone;
    private final String importTitle;
    private final String importSummary;
    private final String importDoneTemplate;
    private final String importFailed;
    private final String sectionAdded;
    private final String emptyAddedTitle;
    private final String emptyAddedSummary;
    private final String sectionLikeliness;
    private final String sectionRemoved;
    private final String sectionLearned;
    private final String learnedTemplate;
    private final String clearLearnedTitle;
    private final String clearLearnedSummary;
    private final String clearLearnedConfirm;
    private final String clearLearnedDone;
    private final String actionSetLikeliness;
    private final String actionDelete;
    private final String actionReset;
    private final String actionAllow;
    private final String likelinessDialogTitle;

    public GinTypePersonalDictionarySettingsFeature(Context context) {
        title = text(context, R.string.gboard_patches_personal_dictionary_title);
        summary = text(context, R.string.gboard_patches_personal_dictionary_summary);
        sectionBackup = text(context, R.string.gboard_patches_personal_dictionary_section_backup);
        exportTitle = text(context, R.string.gboard_patches_personal_dictionary_export_title);
        exportSummary = text(context, R.string.gboard_patches_personal_dictionary_export_summary);
        exportDone = text(context, R.string.gboard_patches_personal_dictionary_export_done);
        importTitle = text(context, R.string.gboard_patches_personal_dictionary_import_title);
        importSummary = text(context, R.string.gboard_patches_personal_dictionary_import_summary);
        importDoneTemplate = text(context, R.string.gboard_patches_personal_dictionary_import_done);
        importFailed = text(context, R.string.gboard_patches_personal_dictionary_import_failed);
        sectionAdded = text(context, R.string.gboard_patches_personal_dictionary_section_added);
        emptyAddedTitle = text(context, R.string.gboard_patches_personal_dictionary_empty_title);
        emptyAddedSummary = text(context, R.string.gboard_patches_personal_dictionary_empty_summary);
        sectionLikeliness = text(context, R.string.gboard_patches_personal_dictionary_section_likeliness);
        sectionRemoved = text(context, R.string.gboard_patches_personal_dictionary_section_removed);
        sectionLearned = text(context, R.string.gboard_patches_personal_dictionary_section_learned);
        learnedTemplate = text(context, R.string.gboard_patches_personal_dictionary_learned_summary);
        clearLearnedTitle = text(context, R.string.gboard_patches_personal_dictionary_clear_learned_title);
        clearLearnedSummary = text(context, R.string.gboard_patches_personal_dictionary_clear_learned_summary);
        clearLearnedConfirm = text(context, R.string.gboard_patches_personal_dictionary_clear_learned_confirm);
        clearLearnedDone = text(context, R.string.gboard_patches_personal_dictionary_clear_learned_done);
        actionSetLikeliness = text(context, R.string.gboard_patches_personal_dictionary_action_likeliness);
        actionDelete = text(context, R.string.gboard_patches_personal_dictionary_action_delete);
        actionReset = text(context, R.string.gboard_patches_personal_dictionary_action_reset);
        actionAllow = text(context, R.string.gboard_patches_personal_dictionary_action_allow);
        likelinessDialogTitle = text(context, R.string.gboard_patches_personal_dictionary_likeliness_dialog_title);
    }

    @Override
    public String getEntryTitle() {
        return title;
    }

    @Override
    public String getEntrySummary() {
        return summary;
    }

    @Override
    public int getEntryIcon() {
        return GboardPatchesIcons.TAG;
    }

    @Override
    public String getEntryTone() {
        return "violet";
    }

    @Override
    public boolean isAvailable(Context context) {
        return GboardPatchesFeatureAvailability.hasAnyFeature(
                context,
                GboardPatchesFeatureAvailability.FEATURE_THICC_TOP_BAR,
                GboardPatchesFeatureAvailability.FEATURE_MULTIGLIDE);
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        List<GboardPatchesSettingsContract.Section> sections = new ArrayList<>();

        // Backup
        List<GboardPatchesSettingsContract.Row> backupRows = new ArrayList<>(2);
        backupRows.add(new GboardPatchesSettingsContract.CommandRow(
                exportTitle, exportSummary, true, () -> exportBackup(host)));
        backupRows.add(new GboardPatchesSettingsContract.CommandRow(
                importTitle, importSummary, true, () -> importBackup(host)));
        sections.add(new GboardPatchesSettingsContract.Section(sectionBackup, backupRows));

        // Added words
        Map<String, Long> added = GinTypePersonalDictionary.addedWords(context);
        Map<String, Integer> importance = GinTypePersonalDictionary.importance(context);
        List<GboardPatchesSettingsContract.Row> addedRows = new ArrayList<>();
        if (added.isEmpty()) {
            addedRows.add(new GboardPatchesSettingsContract.InfoRow(
                    emptyAddedTitle, emptyAddedSummary, true));
        } else {
            DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
            List<String> words = new ArrayList<>(added.keySet());
            Collections.sort(words, String.CASE_INSENSITIVE_ORDER);
            for (String word : words) {
                Long time = added.get(word);
                String when = time != null && time > 0 ? dateFormat.format(new Date(time)) : null;
                int level = levelOf(importance, word);
                addedRows.add(new GboardPatchesSettingsContract.CommandRow(
                        word, when, true,
                        () -> showWordActions(host, word, true, false),
                        null, null, level != 0 ? likelinessText(level) : null));
            }
        }
        sections.add(new GboardPatchesSettingsContract.Section(
                sectionAdded + " (" + added.size() + ")", addedRows));

        // Likeliness for words that aren't in the added list
        TreeMap<String, Integer> otherLevels = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, Integer> e : importance.entrySet()) {
            if (!containsIgnoreCase(added, e.getKey())) {
                otherLevels.put(e.getKey(), e.getValue());
            }
        }
        if (!otherLevels.isEmpty()) {
            List<GboardPatchesSettingsContract.Row> rows = new ArrayList<>();
            for (Map.Entry<String, Integer> e : otherLevels.entrySet()) {
                String word = e.getKey();
                rows.add(new GboardPatchesSettingsContract.CommandRow(
                        word, null, true,
                        () -> showWordActions(host, word, false, false),
                        null, null, likelinessText(e.getValue())));
            }
            sections.add(new GboardPatchesSettingsContract.Section(
                    sectionLikeliness + " (" + otherLevels.size() + ")", rows));
        }

        // Removed (blocked) words
        List<String> blocked = new ArrayList<>(ThiccTopBarWordBlocklist.snapshot(context));
        if (!blocked.isEmpty()) {
            Collections.sort(blocked, String.CASE_INSENSITIVE_ORDER);
            List<GboardPatchesSettingsContract.Row> rows = new ArrayList<>();
            for (String word : blocked) {
                rows.add(new GboardPatchesSettingsContract.CommandRow(
                        word, null, true, () -> showWordActions(host, word, false, true)));
            }
            sections.add(new GboardPatchesSettingsContract.Section(
                    sectionRemoved + " (" + blocked.size() + ")", rows));
        }

        // Learned from typing
        int learnedWords = 0;
        int learnedPairs = 0;
        try {
            learnedWords = GboardMultiGlideDictionaryManager.learnedWordCount(context);
            learnedPairs = GboardMultiGlideDictionaryManager.learnedBigramCount(context);
        } catch (Throwable t) {
            Log.w(TAG, "learning stats unavailable: " + t.getMessage());
        }
        List<GboardPatchesSettingsContract.Row> learnedRows = new ArrayList<>(2);
        learnedRows.add(new GboardPatchesSettingsContract.InfoRow(
                String.format(Locale.getDefault(), learnedTemplate, learnedWords, learnedPairs),
                null, true));
        learnedRows.add(new GboardPatchesSettingsContract.DangerRow(
                clearLearnedTitle, clearLearnedSummary, learnedWords + learnedPairs > 0,
                () -> {
                    GboardMultiGlideDictionaryManager.clearLearning(context);
                    GboardPatchesSettingsContract.refresh(host);
                    GboardPatchesSettingsContract.showMessage(host, clearLearnedDone);
                },
                clearLearnedTitle, clearLearnedConfirm));
        sections.add(new GboardPatchesSettingsContract.Section(
                sectionLearned, null, GboardPatchesSettingsContract.SectionStyle.ADVANCED,
                learnedRows));

        return new GboardPatchesSettingsContract.Screen(
                title, null, title, summary,
                Collections.emptyList(), sections,
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT);
    }

    // ---- Word actions -----------------------------------------------------------------------

    private void showWordActions(GboardPatchesSettingsContract.FeatureHost host, String word,
            boolean isAdded, boolean isBlocked) {
        Context context = host.getContext();
        List<String> labels = new ArrayList<>();
        List<String> values = new ArrayList<>();
        if (isBlocked) {
            labels.add(actionAllow);
            values.add("allow");
        } else {
            labels.add(actionSetLikeliness + " (" + likelinessText(
                    GinTypePersonalDictionary.importanceOf(context, word)) + ")");
            values.add("likeliness");
            if (isAdded) {
                labels.add(actionDelete);
                values.add("delete");
            } else {
                labels.add(actionReset);
                values.add("reset");
            }
        }
        GboardPatchesSettingsContract.showSingleChoiceDialog(
                host, word, labels.toArray(new String[0]), values.toArray(new String[0]), null,
                choice -> {
                    if ("allow".equals(choice)) {
                        GinTypePersonalDictionary.restoreRemovedWord(context, word);
                        GboardPatchesSettingsContract.refresh(host);
                    } else if ("likeliness".equals(choice)) {
                        showLikelinessDialog(host, word);
                    } else if ("delete".equals(choice)) {
                        runInBackground(host, () -> GinTypePersonalDictionary.deleteAddedWord(context, word),
                                null);
                    } else if ("reset".equals(choice)) {
                        GinTypePersonalDictionary.setImportance(context, word, 0);
                        GboardPatchesSettingsContract.refresh(host);
                    }
                });
    }

    private void showLikelinessDialog(GboardPatchesSettingsContract.FeatureHost host, String word) {
        Context context = host.getContext();
        int count = PersonalDictionaryBackup.MAX_IMPORTANCE - PersonalDictionaryBackup.MIN_IMPORTANCE + 1;
        String[] labels = new String[count];
        String[] values = new String[count];
        for (int i = 0; i < count; i++) {
            int level = PersonalDictionaryBackup.MAX_IMPORTANCE - i;
            labels[i] = likelinessText(level) + (level == 0 ? " (normal)" : "");
            values[i] = String.valueOf(level);
        }
        String current = String.valueOf(GinTypePersonalDictionary.importanceOf(context, word));
        GboardPatchesSettingsContract.showSingleChoiceDialog(
                host, likelinessDialogTitle + " \u201E" + word + "\u201C", labels, values, current,
                choice -> {
                    try {
                        GinTypePersonalDictionary.setImportance(context, word, Integer.parseInt(choice));
                    } catch (NumberFormatException ignored) {
                    }
                    GboardPatchesSettingsContract.refresh(host);
                });
    }

    // ---- Backup -----------------------------------------------------------------------------

    private void exportBackup(GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        String text;
        try {
            text = GinTypePersonalDictionary.exportText(context);
        } catch (Throwable t) {
            Log.w(TAG, "export failed", t);
            GboardPatchesSettingsContract.showMessage(host, importFailed);
            return;
        }
        String date = new java.text.SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date());
        GboardPatchesSettingsContract.createTextDocument(
                host,
                "gintype_personal_dictionary_" + date + ".txt",
                MIME,
                text,
                () -> GboardPatchesSettingsContract.showMessage(host, exportDone));
    }

    private void importBackup(GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        GboardPatchesSettingsContract.openTextDocument(
                host,
                new String[] {"text/plain", "application/octet-stream", "*/*"},
                text -> {
                    final GinTypePersonalDictionary.ImportResult[] result = {null};
                    runInBackground(host, () -> {
                        try {
                            result[0] = GinTypePersonalDictionary.importText(context, text);
                        } catch (Throwable t) {
                            Log.w(TAG, "import failed: " + t.getMessage());
                        }
                    }, () -> {
                        GinTypePersonalDictionary.ImportResult r = result[0];
                        GboardPatchesSettingsContract.showMessage(host, r == null
                                ? importFailed
                                : String.format(Locale.getDefault(), importDoneTemplate,
                                        r.added, r.importance, r.blocked, r.learned));
                    });
                });
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private static void runInBackground(GboardPatchesSettingsContract.FeatureHost host,
            Runnable work, Runnable thenOnMain) {
        Handler main = new Handler(Looper.getMainLooper());
        Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (Throwable t) {
                Log.w(TAG, "background task failed: " + t.getMessage());
            }
            main.post(() -> {
                GboardPatchesSettingsContract.refresh(host);
                if (thenOnMain != null) {
                    thenOnMain.run();
                }
            });
        }, "GinTypePersonalDictSettings");
        thread.setDaemon(true);
        thread.start();
    }

    static String likelinessText(int level) {
        if (level == 0) return "0";
        return (level > 0 ? "+" : "\u2212") + Math.abs(level);
    }

    private static int levelOf(Map<String, Integer> importance, String word) {
        Integer level = importance.get(word.toLowerCase(Locale.ROOT));
        return level == null ? 0 : level;
    }

    private static boolean containsIgnoreCase(Map<String, Long> map, String word) {
        for (String key : map.keySet()) {
            if (key.equalsIgnoreCase(word)) return true;
        }
        return false;
    }

    private static String text(Context context, int resourceId) {
        return GboardSettingsText.get(context, resourceId);
    }
}
