package dev.srwi.gintype.extension.thicctopbar;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.Locale;

import dev.srwi.gintype.extension.personaldictionary.GinTypePersonalDictionary;
import dev.srwi.gintype.extension.personaldictionary.PersonalDictionaryBackup;

/**
 * Long-press menu for a top bar word: an importance stepper (-3..+3) plus "Add to dictionary"
 * and "Remove from dictionary".
 *
 * <p>Works in one motion: long-press the word, keep the finger down, slide onto a stepper cell or
 * an option and lift. The finger never leaves the keyboard window, so the wheel keeps receiving
 * the touch stream and hit-tests the popup in screen coordinates. Lifting without sliding away
 * leaves the menu open so it can be tapped instead; tapping outside closes it.
 */
final class ThiccTopBarWordMenu implements VerticalWordWheelView.WordLongPressHandler {

    static final ThiccTopBarWordMenu INSTANCE = new ThiccTopBarWordMenu();

    /** Target ids: 0..6 are importance cells (-3..+3), then the two options. */
    static final int CELL_COUNT = PersonalDictionaryBackup.MAX_IMPORTANCE
            - PersonalDictionaryBackup.MIN_IMPORTANCE + 1;
    static final int OPTION_ADD = CELL_COUNT;
    static final int OPTION_REMOVE = CELL_COUNT + 1;
    private static final int TARGET_COUNT = CELL_COUNT + 2;

    private PopupWindow popup;
    private final View[] targets = new View[TARGET_COUNT];
    private final boolean[] targetEnabled = new boolean[TARGET_COUNT];
    private TextView importanceLabel;
    private int highlighted = -1;
    private int currentLevel;
    private String word;
    private Context context;
    private View anchorView;
    private float startRawX;
    private float startRawY;
    private boolean movedAway;
    private int highlightColor;
    private int accentColor;
    private int fgColor;

    private ThiccTopBarWordMenu() {
    }

    static void dismissIfShowing() {
        INSTANCE.dismiss();
    }

    static int levelForCell(int cell) {
        return cell + PersonalDictionaryBackup.MIN_IMPORTANCE;
    }

    static String levelText(int level) {
        if (level == 0) return "0";
        return (level > 0 ? "+" : "\u2212") + Math.abs(level);
    }

    @Override
    public boolean onWordLongPressStart(VerticalWordWheelView wheel, String pressedWord, float rawX, float rawY) {
        dismiss();
        if (wheel == null || pressedWord == null || pressedWord.trim().isEmpty()
                || wheel.getWindowToken() == null) {
            return false;
        }
        context = wheel.getContext();
        word = pressedWord.trim();
        anchorView = wheel;
        startRawX = rawX;
        startRawY = rawY;
        movedAway = false;
        highlighted = -1;
        currentLevel = GinTypePersonalDictionary.importanceOf(context, word);

        boolean inPersonal = ThiccTopBarDictionaryActions.isInPersonalDictionary(context, word);
        boolean blocked = ThiccTopBarWordBlocklist.isBlocked(context, word);
        for (int i = 0; i < CELL_COUNT; i++) {
            targetEnabled[i] = !blocked;
        }
        targetEnabled[OPTION_ADD] = blocked || !inPersonal;
        targetEnabled[OPTION_REMOVE] = !blocked;
        String addLabel = targetEnabled[OPTION_ADD] ? "Add to dictionary" : "Already in dictionary";
        String removeLabel = targetEnabled[OPTION_REMOVE] ? "Remove from dictionary" : "Already removed";

        try {
            View content = buildContent(addLabel, removeLabel);
            PopupWindow window = new PopupWindow(
                    content,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    false);
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setOutsideTouchable(true);
            window.setTouchable(true);
            window.setElevation(dp(8));
            window.setOnDismissListener(() -> {
                if (popup == window) {
                    popup = null;
                }
            });
            content.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int xOff = (wheel.getWidth() - content.getMeasuredWidth()) / 2;
            popup = window;
            window.showAsDropDown(wheel, xOff, dp(2));
            wheel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    v.removeOnAttachStateChangeListener(this);
                    if (popup == window) {
                        dismiss();
                    }
                }
            });
            return true;
        } catch (Throwable t) {
            popup = null;
            return false;
        }
    }

    @Override
    public void onWordLongPressMove(float rawX, float rawY) {
        if (popup == null) {
            return;
        }
        if (Math.hypot(rawX - startRawX, rawY - startRawY) > dp(16)) {
            movedAway = true;
        }
        setHighlighted(targetAt(rawX, rawY));
    }

    @Override
    public void onWordLongPressEnd(float rawX, float rawY, boolean cancelled) {
        if (popup == null) {
            return;
        }
        if (cancelled) {
            dismiss();
            return;
        }
        int target = targetAt(rawX, rawY);
        if (target >= 0) {
            perform(target);
        } else if (movedAway) {
            dismiss();
        } else {
            // Lifted in place: keep the menu open for a tap.
            setHighlighted(-1);
        }
    }

    // ---- Layout -----------------------------------------------------------------------------

    private View buildContent(String addLabel, String removeLabel) {
        boolean dark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int bg = dark ? 0xFF2B2D31 : 0xFFFFFFFF;
        fgColor = dark ? 0xFFE8EAED : 0xFF1F1F1F;
        int dim = dark ? 0xFF9AA0A6 : 0xFF5F6368;
        int danger = dark ? 0xFFF28B82 : 0xFFC5221F;
        accentColor = dark ? 0xFF8AB4F8 : 0xFF1A73E8;
        highlightColor = dark ? 0x33FFFFFF : 0x1F000000;

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(bg);
        shape.setCornerRadius(dp(16));
        box.setBackground(shape);
        box.setClipToOutline(true);
        box.setPadding(0, dp(6), 0, dp(6));
        box.setMinimumWidth(dp(260));

        TextView title = new TextView(context);
        title.setText("\u201E" + word + "\u201C");
        title.setTextColor(dim);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(dp(20), dp(6), dp(20), dp(2));
        box.addView(title);

        importanceLabel = new TextView(context);
        importanceLabel.setTextColor(dim);
        importanceLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        importanceLabel.setGravity(Gravity.CENTER);
        importanceLabel.setPadding(dp(20), dp(4), dp(20), dp(2));
        box.addView(importanceLabel);
        updateImportanceLabel(currentLevel, false);

        LinearLayout stepper = new LinearLayout(context);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setPadding(dp(12), dp(2), dp(12), dp(6));
        for (int i = 0; i < CELL_COUNT; i++) {
            TextView cell = new TextView(context);
            int level = levelForCell(i);
            cell.setText(levelText(level));
            cell.setGravity(Gravity.CENTER);
            cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            cell.setMinHeight(dp(44));
            cell.setAlpha(targetEnabled[i] ? 1f : 0.4f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp.leftMargin = dp(2);
            lp.rightMargin = dp(2);
            stepper.addView(cell, lp);
            targets[i] = cell;
            final int target = i;
            if (targetEnabled[i]) {
                cell.setOnClickListener(v -> perform(target));
            }
        }
        box.addView(stepper);
        refreshCells();

        targets[OPTION_ADD] = buildRow(addLabel, fgColor, dim, OPTION_ADD);
        targets[OPTION_REMOVE] = buildRow(removeLabel, danger, dim, OPTION_REMOVE);
        box.addView(targets[OPTION_ADD]);
        box.addView(targets[OPTION_REMOVE]);
        return box;
    }

    private TextView buildRow(String label, int color, int disabledColor, int target) {
        TextView row = new TextView(context);
        row.setText(label);
        boolean enabled = targetEnabled[target];
        row.setTextColor(enabled ? color : disabledColor);
        row.setAlpha(enabled ? 1f : 0.6f);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setPadding(dp(20), dp(10), dp(20), dp(10));
        if (enabled) {
            row.setOnClickListener(v -> perform(target));
        }
        return row;
    }

    private void updateImportanceLabel(int level, boolean preview) {
        if (importanceLabel == null) return;
        String text = "Likeliness: " + levelText(level)
                + (level == 0 ? " (normal)" : "")
                + (preview && level != currentLevel ? "  \u2190 release to set" : "");
        importanceLabel.setText(text);
    }

    /** Current level gets a filled pill, the hovered cell an outline. */
    private void refreshCells() {
        for (int i = 0; i < CELL_COUNT; i++) {
            TextView cell = (TextView) targets[i];
            if (cell == null) continue;
            int level = levelForCell(i);
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(12));
            if (level == currentLevel) {
                pill.setColor(accentColor);
                cell.setTextColor(0xFFFFFFFF);
                cell.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                pill.setColor(i == highlighted ? highlightColor : 0);
                cell.setTextColor(fgColor);
                cell.setTypeface(Typeface.DEFAULT);
            }
            if (i == highlighted) {
                pill.setStroke(dp(2), accentColor);
            }
            cell.setBackground(pill);
        }
    }

    // ---- Hit testing ------------------------------------------------------------------------

    private int targetAt(float rawX, float rawY) {
        int[][] rects = new int[TARGET_COUNT][];
        int[] loc = new int[2];
        int slack = dp(48);
        for (int i = 0; i < TARGET_COUNT; i++) {
            View v = targets[i];
            if (v == null || !v.isAttachedToWindow() || v.getHeight() <= 0) {
                return -1;
            }
            v.getLocationOnScreen(loc);
            int left = loc[0];
            int right = loc[0] + v.getWidth();
            int top = loc[1];
            int bottom = loc[1] + v.getHeight();
            // Outer cells and full-width rows reach a little past the popup's sides.
            if (i == 0 || i >= CELL_COUNT) left -= slack;
            if (i == CELL_COUNT - 1 || i >= CELL_COUNT) right += slack;
            rects[i] = new int[] {left, top, right, bottom};
        }
        int target = hitTest(rawX, rawY, rects);
        return target >= 0 && targetEnabled[target] ? target : -1;
    }

    /** Index of the first rect {left, top, right, bottom} containing the point, or -1. */
    static int hitTest(float x, float y, int[][] rects) {
        for (int i = 0; i < rects.length; i++) {
            int[] r = rects[i];
            if (r != null && x >= r[0] && x < r[2] && y >= r[1] && y < r[3]) {
                return i;
            }
        }
        return -1;
    }

    private void setHighlighted(int target) {
        if (target == highlighted) {
            return;
        }
        int previous = highlighted;
        highlighted = target;
        if (previous >= CELL_COUNT && targets[previous] != null) {
            targets[previous].setBackground(null);
        }
        if (target >= CELL_COUNT && targets[target] != null) {
            targets[target].setBackground(new ColorDrawable(highlightColor));
        }
        refreshCells();
        updateImportanceLabel(target >= 0 && target < CELL_COUNT ? levelForCell(target) : currentLevel,
                target >= 0 && target < CELL_COUNT);
        if (target >= 0 && targets[target] != null) {
            targets[target].performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    private void perform(int target) {
        Context ctx = context;
        String targetWord = word;
        View anchor = anchorView;
        dismiss();
        if (ctx == null || targetWord == null) {
            return;
        }
        if (anchor != null) {
            anchor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        if (target >= 0 && target < CELL_COUNT) {
            ThiccTopBarDictionaryActions.setImportance(ctx, targetWord, levelForCell(target));
        } else if (target == OPTION_ADD) {
            ThiccTopBarDictionaryActions.add(ctx, targetWord);
        } else if (target == OPTION_REMOVE) {
            ThiccTopBarDictionaryActions.remove(ctx, targetWord);
        }
    }

    private void dismiss() {
        PopupWindow window = popup;
        popup = null;
        highlighted = -1;
        for (int i = 0; i < TARGET_COUNT; i++) {
            targets[i] = null;
        }
        importanceLabel = null;
        anchorView = null;
        if (window != null) {
            try {
                window.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    private int dp(float value) {
        Context ctx = context;
        if (ctx == null) {
            return Math.round(value * 2f);
        }
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    /** Used by the wheel to mark words: e.g. "▲2" for +2. Empty for 0. */
    static String indicatorText(int level) {
        if (level == 0) return "";
        String arrow = level > 0 ? "\u25B2" : "\u25BC";
        int n = Math.abs(level);
        return n == 1 ? arrow : arrow + String.format(Locale.ROOT, "%d", n);
    }
}
