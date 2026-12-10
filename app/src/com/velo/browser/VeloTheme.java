package com.velo.browser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.widget.TextView;

/**
 * Material 3 Neutral design tokens (Light, Dark, Incognito).
 * Pure system sans-serif typography, clean flat neutral surfaces, zero decorative AI clutter.
 */
public final class VeloTheme {

    // Light tokens (M3)
    public static final int LIGHT_BG = 0xFFFFFFFF;
    public static final int LIGHT_TOOLBAR = 0xFFFFFFFF;
    public static final int LIGHT_OMNIBOX = 0xFFF1F3F4;
    public static final int LIGHT_SURFACE = 0xFFF8F9FA;
    public static final int LIGHT_ELEVATED = 0xFFFFFFFF;
    public static final int LIGHT_TEXT = 0xFF1F1F1F;
    public static final int LIGHT_SECONDARY = 0xFF5F6368;
    public static final int LIGHT_DIVIDER = 0xFFE0E2E7;
    public static final int LIGHT_ACCENT = 0xFF0B57D0;
    public static final int LIGHT_ACCENT_SOFT = 0xFFD3E3FD;

    // Dark tokens (M3 Dark)
    public static final int DARK_BG = 0xFF1F1F1F;
    public static final int DARK_TOOLBAR = 0xFF1F1F1F;
    public static final int DARK_OMNIBOX = 0xFF303134;
    public static final int DARK_SURFACE = 0xFF28292C;
    public static final int DARK_ELEVATED = 0xFF2E3034;
    public static final int DARK_TEXT = 0xFFE3E3E3;
    public static final int DARK_SECONDARY = 0xFF9AA0A6;
    public static final int DARK_DIVIDER = 0xFF3C4043;
    public static final int DARK_ACCENT = 0xFFA8C7FA;
    public static final int DARK_ACCENT_SOFT = 0xFF0842A0;

    // Incognito tokens (Incognito)
    public static final int INCOGNITO_BG = 0xFF202124;
    public static final int INCOGNITO_TOOLBAR = 0xFF35363A;
    public static final int INCOGNITO_OMNIBOX = 0xFF202124;
    public static final int INCOGNITO_SURFACE = 0xFF292A2D;
    public static final int INCOGNITO_ELEVATED = 0xFF35363A;

    private static volatile int forcedThemeMode = 0; // 0=System, 1=Light, 2=Dark
    private static volatile Typeface cachedRegular;
    private static volatile Typeface cachedMedium;

    private VeloTheme() {
    }

    public static void setThemeMode(int mode) {
        forcedThemeMode = mode;
    }

    /**
     * Sets status + navigation bar colours and picks dark icons on light backgrounds, so the
     * system bar icons never disappear (white-on-white) in light mode.
     */
    public static void applySystemBars(android.view.Window w, int statusColor, int navColor, boolean darkTheme) {
        if (w == null) {
            return;
        }
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(statusColor);
        w.setNavigationBarColor(navColor);
        w.getDecorView().setSystemUiVisibility(
                VeloBrowserActivity.computeBrowserSystemUiFlags(darkTheme, android.os.Build.VERSION.SDK_INT));
    }

    public static boolean isDark(Context ctx, boolean incognito) {
        if (incognito || forcedThemeMode == 2) {
            return true;
        }
        if (forcedThemeMode == 1) {
            return false;
        }
        if (ctx == null) {
            return false;
        }
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int bg(Context ctx, boolean incognito) {
        if (incognito) {
            return INCOGNITO_BG;
        }
        return isDark(ctx, false) ? DARK_BG : LIGHT_BG;
    }

    public static int toolbarBg(Context ctx, boolean incognito) {
        if (incognito) {
            return INCOGNITO_TOOLBAR;
        }
        return isDark(ctx, false) ? DARK_TOOLBAR : LIGHT_TOOLBAR;
    }

    public static int omniboxBg(Context ctx, boolean incognito) {
        if (incognito) {
            return INCOGNITO_OMNIBOX;
        }
        return isDark(ctx, false) ? DARK_OMNIBOX : LIGHT_OMNIBOX;
    }

    public static int surface(Context ctx, boolean incognito) {
        if (incognito) {
            return INCOGNITO_SURFACE;
        }
        return isDark(ctx, false) ? DARK_SURFACE : LIGHT_SURFACE;
    }

    public static int surfaceElevated(Context ctx, boolean incognito) {
        if (incognito) {
            return INCOGNITO_ELEVATED;
        }
        return isDark(ctx, false) ? DARK_ELEVATED : LIGHT_ELEVATED;
    }

    public static int textPrimary(Context ctx, boolean incognito) {
        return isDark(ctx, incognito) ? DARK_TEXT : LIGHT_TEXT;
    }

    public static int textSecondary(Context ctx, boolean incognito) {
        return isDark(ctx, incognito) ? DARK_SECONDARY : LIGHT_SECONDARY;
    }

    public static int divider(Context ctx, boolean incognito) {
        return isDark(ctx, incognito) ? DARK_DIVIDER : LIGHT_DIVIDER;
    }

    public static int accent(Context ctx, boolean incognito) {
        return isDark(ctx, incognito) ? DARK_ACCENT : LIGHT_ACCENT;
    }

    public static int accentSoft(Context ctx, boolean incognito) {
        return isDark(ctx, incognito) ? DARK_ACCENT_SOFT : LIGHT_ACCENT_SOFT;
    }

    public static int dp(Context ctx, float value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static Typeface regular() {
        Typeface tf = cachedRegular;
        if (tf == null) {
            tf = Typeface.create("sans-serif", Typeface.NORMAL);
            cachedRegular = tf;
        }
        return tf;
    }

    public static Typeface medium() {
        Typeface tf = cachedMedium;
        if (tf == null) {
            tf = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            cachedMedium = tf;
        }
        return tf;
    }

    public static GradientDrawable rounded(Context ctx, int fillColor, float radiusDp, int strokePx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    public static Drawable ripple(Context ctx, int fillColor, float radiusDp, boolean dark) {
        GradientDrawable content = (fillColor == 0) ? null : rounded(ctx, fillColor, radiusDp, 0, 0);
        GradientDrawable mask = rounded(ctx, 0xFFFFFFFF, radiusDp, 0, 0);
        int rippleColor = dark ? 0x26FFFFFF : 0x1A1F1F1F;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
        }
        return content != null ? content : rounded(ctx, 0, radiusDp, 0, 0);
    }

    public static TextView text(Context ctx, String str, float sp, int color, boolean mediumWeight) {
        TextView tv = new TextView(ctx);
        tv.setText(str);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(mediumWeight ? medium() : regular());
        tv.setIncludeFontPadding(false);
        return tv;
    }
}
