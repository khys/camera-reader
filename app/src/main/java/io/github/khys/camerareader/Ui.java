package io.github.khys.camerareader;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Flat white cards with a thin light-gray border and no elevation
 * shadow, matching the family app standard. */
final class Ui {
    static final int BG = 0xFFF7F8FA;
    static final int CARD = 0xFFFFFFFF;
    static final int BORDER = 0xFFE7EBEF;
    static final int INK = 0xFF232F3E;
    static final int MUTED = 0xFF6B7684;
    static final int ACCENT = 0xFF147D82;
    static final int ACCENT_LIGHT = 0xFFE7F2F2;

    private Ui() {
    }

    static int dp(Activity activity, int value) {
        return Math.round(value
                * activity.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Activity activity) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams matchWrapTop(Activity activity,
                                                  int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(activity, topDp);
        return params;
    }

    static GradientDrawable rounded(int fill, int stroke, float radiusDp,
                                    Activity activity) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(activity, Math.round(radiusDp)));
        if (stroke != 0) {
            drawable.setStroke(Math.max(1, dp(activity, 1)), stroke);
        }
        return drawable;
    }

    static LinearLayout card(Activity activity) {
        LinearLayout card = column(activity);
        card.setBackground(rounded(CARD, BORDER, 12, activity));
        int pad = dp(activity, 16);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    static TextView text(Activity activity, String value, float sizeSp,
                         int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(view.getTypeface(), Typeface.BOLD);
        }
        return view;
    }

    /** Large flat scan button: light ground, thin border, no shadow. */
    static Button scanButton(Activity activity, String label,
                             String subLabel) {
        Button button = new Button(activity);
        button.setText(label + "\n" + subLabel);
        button.setTextSize(18);
        button.setTextColor(INK);
        button.setTypeface(button.getTypeface(), Typeface.BOLD);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(ACCENT_LIGHT, BORDER, 12, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 76));
        int pad = dp(activity, 12);
        button.setPadding(pad, pad, pad, pad);
        return button;
    }

    /** Compact flat button for the 2x2 home grid: one short
     * label, 56dp tall so the tap target stays comfortable
     * while the history card keeps its space. */
    static Button compactButton(Activity activity, String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(INK);
        button.setTypeface(button.getTypeface(), Typeface.BOLD);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(ACCENT_LIGHT, BORDER, 12, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 56));
        int pad = dp(activity, 8);
        button.setPadding(pad, pad, pad, pad);
        return button;
    }

    static Button primaryButton(Activity activity, String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(0xFFFFFFFF);
        button.setTypeface(button.getTypeface(), Typeface.BOLD);
        button.setAllCaps(false);
        button.setBackground(rounded(ACCENT, 0, 10, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 52));
        return button;
    }

    static Button plainButton(Activity activity, String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(INK);
        button.setAllCaps(false);
        button.setBackground(rounded(CARD, BORDER, 10, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 52));
        return button;
    }

    static View spacer(Activity activity, int heightDp) {
        View view = new View(activity);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, heightDp)));
        return view;
    }

    /** Status-bar / navigation-bar insets so content never slides
     * under the system bars (edge-to-edge on targetSdk 36). */
    static void applyInsets(final View root, final int basePadDp,
                            final Activity activity) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int base = dp(activity, basePadDp);
            view.setPadding(base,
                    base + insets.getSystemWindowInsetTop(),
                    base,
                    base + insets.getSystemWindowInsetBottom());
            return insets;
        });
    }
}
