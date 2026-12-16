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

/**
 * Long-press menu for a top bar word: "Add to dictionary" / "Remove from dictionary".
 *
 * <p>Works in one motion: long-press the word, keep the finger down, slide onto an option and
 * lift. The finger never leaves the keyboard window, so the wheel keeps receiving the touch
 * stream and hit-tests the popup rows in screen coordinates. Lifting without sliding away leaves
 * the menu open so an option can be tapped instead; tapping outside closes it.
 */
final class ThiccTopBarWordMenu implements VerticalWordWheelView.WordLongPressHandler {

    static final ThiccTopBarWordMenu INSTANCE = new ThiccTopBarWordMenu();

    static final int OPTION_ADD = 0;
    static final int OPTION_REMOVE = 1;

    private PopupWindow popup;
    private final TextView[] rows = new TextView[2];
    private final boolean[] rowEnabled = new boolean[2];
    private int highlighted = -1;
    private String word;
    private Context context;
    private View anchorView;
    private float startRawX;
    private float startRawY;
    private boolean movedAway;
    private int highlightColor;

    private ThiccTopBarWordMenu() {
    }

    static void dismissIfShowing() {
        INSTANCE.dismiss();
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

        boolean inPersonal = ThiccTopBarDictionaryActions.isInPersonalDictionary(context, word);
        boolean blocked = ThiccTopBarWordBlocklist.isBlocked(context, word);
        rowEnabled[OPTION_ADD] = blocked || !inPersonal;
        rowEnabled[OPTION_REMOVE] = !blocked;
        String addLabel = rowEnabled[OPTION_ADD] ? "Add to dictionary" : "Already in dictionary";
        String removeLabel = rowEnabled[OPTION_REMOVE] ? "Remove from dictionary" : "Already removed";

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
        setHighlighted(optionAt(rawX, rawY));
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
        int option = optionAt(rawX, rawY);
        if (option >= 0) {
            perform(option);
        } else if (movedAway) {
            dismiss();
        } else {
            // Lifted in place: keep the menu open for a tap.
            setHighlighted(-1);
        }
    }

    private View buildContent(String addLabel, String removeLabel) {
        boolean dark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int bg = dark ? 0xFF2B2D31 : 0xFFFFFFFF;
        int fg = dark ? 0xFFE8EAED : 0xFF1F1F1F;
        int dim = dark ? 0xFF9AA0A6 : 0xFF5F6368;
        int danger = dark ? 0xFFF28B82 : 0xFFC5221F;
        highlightColor = dark ? 0x33FFFFFF : 0x1F000000;

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(bg);
        shape.setCornerRadius(dp(16));
        box.setBackground(shape);
        box.setClipToOutline(true);
        box.setPadding(0, dp(6), 0, dp(6));
        box.setMinimumWidth(dp(220));

        TextView title = new TextView(context);
        title.setText("„" + word + "“");
        title.setTextColor(dim);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(dp(20), dp(6), dp(20), dp(6));
        box.addView(title);

        rows[OPTION_ADD] = buildRow(addLabel, fg, dim, OPTION_ADD);
        rows[OPTION_REMOVE] = buildRow(removeLabel, danger, dim, OPTION_REMOVE);
        box.addView(rows[OPTION_ADD]);
        box.addView(rows[OPTION_REMOVE]);
        return box;
    }

    private TextView buildRow(String label, int color, int disabledColor, int option) {
        TextView row = new TextView(context);
        row.setText(label);
        boolean enabled = rowEnabled[option];
        row.setTextColor(enabled ? color : disabledColor);
        row.setAlpha(enabled ? 1f : 0.6f);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setPadding(dp(20), dp(10), dp(20), dp(10));
        if (enabled) {
            row.setOnClickListener(v -> perform(option));
        }
        return row;
    }

    private int optionAt(float rawX, float rawY) {
        int[] tops = new int[rows.length];
        int[] bottoms = new int[rows.length];
        int left = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int[] loc = new int[2];
        for (int i = 0; i < rows.length; i++) {
            TextView row = rows[i];
            if (row == null || !row.isAttachedToWindow() || row.getHeight() <= 0) {
                return -1;
            }
            row.getLocationOnScreen(loc);
            tops[i] = loc[1];
            bottoms[i] = loc[1] + row.getHeight();
            left = Math.min(left, loc[0]);
            right = Math.max(right, loc[0] + row.getWidth());
        }
        int option = hitTest(rawX, rawY, tops, bottoms, left, right, dp(48));
        return option >= 0 && rowEnabled[option] ? option : -1;
    }

    /** Row under the finger; rows are matched by height, with extra horizontal slack. */
    static int hitTest(float x, float y, int[] tops, int[] bottoms, int left, int right, int slackX) {
        if (x < left - slackX || x > right + slackX) {
            return -1;
        }
        for (int i = 0; i < tops.length; i++) {
            if (y >= tops[i] && y < bottoms[i]) {
                return i;
            }
        }
        return -1;
    }

    private void setHighlighted(int option) {
        if (option == highlighted) {
            return;
        }
        if (highlighted >= 0 && rows[highlighted] != null) {
            rows[highlighted].setBackground(null);
        }
        highlighted = option;
        if (option >= 0 && rows[option] != null) {
            rows[option].setBackground(new ColorDrawable(highlightColor));
            rows[option].performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    private void perform(int option) {
        Context ctx = context;
        String target = word;
        View anchor = anchorView;
        dismiss();
        if (ctx == null || target == null) {
            return;
        }
        if (anchor != null) {
            anchor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        if (option == OPTION_ADD) {
            ThiccTopBarDictionaryActions.add(ctx, target);
        } else if (option == OPTION_REMOVE) {
            ThiccTopBarDictionaryActions.remove(ctx, target);
        }
    }

    private void dismiss() {
        PopupWindow window = popup;
        popup = null;
        highlighted = -1;
        rows[0] = null;
        rows[1] = null;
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
}
