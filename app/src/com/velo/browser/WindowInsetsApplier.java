package com.velo.browser;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Insets;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;

/**
 * Applies Android 15/16 Edge-to-Edge WindowInsets (status bar + camera punch-hole + nav bar + IME)
 * so top toolbars, full-screen overlays, and bottom panels never collide with system bars.
 */
public final class WindowInsetsApplier {

    private WindowInsetsApplier() {
    }

    public static int getStatusBarFallbackPx(Context ctx) {
        if (ctx == null) {
            return 0;
        }
        Resources res = ctx.getResources();
        int resId = res.getIdentifier("status_bar_height", "dimen", "android");
        if (resId > 0) {
            int px = res.getDimensionPixelSize(resId);
            if (px > 0) {
                return px;
            }
        }
        return Math.round(28f * res.getDisplayMetrics().density);
    }

    public static void applyHeaderAndBodyInsets(final View root, final View header, final View body,
                                                final ViewGroup... extraOverlayStacks) {
        if (root == null) {
            return;
        }
        final Context ctx = root.getContext();
        final int fallbackTop = getStatusBarFallbackPx(ctx);
        final int hPadL = header != null ? header.getPaddingLeft() : 0;
        final int hPadT = header != null ? header.getPaddingTop() : 0;
        final int hPadR = header != null ? header.getPaddingRight() : 0;
        final int hPadB = header != null ? header.getPaddingBottom() : 0;

        final int bPadL = body != null ? body.getPaddingLeft() : 0;
        final int bPadT = body != null ? body.getPaddingTop() : 0;
        final int bPadR = body != null ? body.getPaddingRight() : 0;
        final int bPadB = body != null ? body.getPaddingBottom() : 0;

        final int overlayCount = extraOverlayStacks != null ? extraOverlayStacks.length : 0;
        final View[] ovHeaders = new View[overlayCount];
        final View[] ovBodies = new View[overlayCount];
        final int[][] ovBasePad = new int[overlayCount][8];
        for (int i = 0; i < overlayCount; i++) {
            ViewGroup vg = extraOverlayStacks[i];
            if (vg != null && vg.getChildCount() >= 2) {
                View oh = vg.getChildAt(0);
                View ob = vg.getChildAt(vg.getChildCount() - 1);
                ovHeaders[i] = oh;
                ovBodies[i] = ob;
                ovBasePad[i][0] = oh.getPaddingLeft();
                ovBasePad[i][1] = oh.getPaddingTop();
                ovBasePad[i][2] = oh.getPaddingRight();
                ovBasePad[i][3] = oh.getPaddingBottom();
                ovBasePad[i][4] = ob.getPaddingLeft();
                ovBasePad[i][5] = ob.getPaddingTop();
                ovBasePad[i][6] = ob.getPaddingRight();
                ovBasePad[i][7] = ob.getPaddingBottom();
            }
        }

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (insets == null) {
                    return null;
                }
                int sysTop = 0;
                int cutTop = 0;
                int sysBottom = 0;
                int imeBottom = 0;
                int sideL = 0;
                int sideR = 0;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
                    Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    sysTop = bars.top;
                    sysBottom = bars.bottom;
                    sideL = Math.max(bars.left, cut.left);
                    sideR = Math.max(bars.right, cut.right);
                    cutTop = cut.top;
                    imeBottom = ime.bottom;
                } else {
                    sysTop = insets.getSystemWindowInsetTop();
                    sysBottom = insets.getSystemWindowInsetBottom();
                    sideL = insets.getSystemWindowInsetLeft();
                    sideR = insets.getSystemWindowInsetRight();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        DisplayCutout dc = insets.getDisplayCutout();
                        if (dc != null) {
                            cutTop = dc.getSafeInsetTop();
                        }
                    }
                }

                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                int safeTop = WindowInsetsHelper.resolveTopInsetPx(sysTop, cutTop, fallbackTop, loc[1]);
                int safeBottom = WindowInsetsHelper.resolveBottomInsetPx(sysBottom, imeBottom);

                if (header != null) {
                    header.setPadding(hPadL + sideL, hPadT + safeTop, hPadR + sideR, hPadB);
                }
                if (body != null) {
                    body.setPadding(bPadL + sideL, bPadT, bPadR + sideR, bPadB + safeBottom);
                }
                for (int i = 0; i < overlayCount; i++) {
                    if (ovHeaders[i] != null) {
                        ovHeaders[i].setPadding(ovBasePad[i][0] + sideL, ovBasePad[i][1] + safeTop,
                                ovBasePad[i][2] + sideR, ovBasePad[i][3]);
                    }
                    if (ovBodies[i] != null) {
                        ovBodies[i].setPadding(ovBasePad[i][4] + sideL, ovBasePad[i][5],
                                ovBasePad[i][6] + sideR, ovBasePad[i][7] + safeBottom);
                    }
                }
                return insets;
            }
        });
        root.requestApplyInsets();
    }
}
