package com.velo.browser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Authentic Chrome Android Top-Right Overflow Menu (`⋮`):
 * - Top 5-icon Quick Action Bar (Forward, Bookmark, Downloads, Site Info, Reload/Stop)
 * - Clean Vertical Menu List (New Tab, Incognito, History, Downloads, Bookmarks, Find, Desktop checkbox, Shields, DNS, Settings)
 */
public final class ChromeOverflowMenu {

    public static final int ACTION_FORWARD = 1;
    public static final int ACTION_TOGGLE_BOOKMARK = 2;
    public static final int ACTION_DOWNLOADS = 3;
    public static final int ACTION_SITE_INFO = 4;
    public static final int ACTION_RELOAD_OR_STOP = 5;

    public static final int ACTION_NEW_TAB = 10;
    public static final int ACTION_NEW_INCOGNITO_TAB = 11;
    public static final int ACTION_HISTORY = 12;
    public static final int ACTION_BOOKMARKS = 13;
    public static final int ACTION_FIND_IN_PAGE = 14;
    public static final int ACTION_TOGGLE_DESKTOP = 15;
    public static final int ACTION_SHIELDS = 16;
    public static final int ACTION_SECURE_DNS = 17;
    public static final int ACTION_SETTINGS = 18;

    public interface Callback {
        void onMenuAction(int actionId);
    }

    private static final List<String> QUICK_LABELS = Collections.unmodifiableList(Arrays.asList(
            "Tiến tới",
            "Đánh dấu trang",
            "Tệp đã tải xuống",
            "Thông tin trang",
            "Tải lại"
    ));

    private static final List<String> ROW_LABELS = Collections.unmodifiableList(Arrays.asList(
            "Tab mới",
            "Tab ẩn danh mới",
            "Lịch sử",
            "Tệp đã tải xuống",
            "Dấu trang",
            "Tìm trong trang",
            "Trang web cho máy tính",
            "Chặn quảng cáo",
            "DNS bảo mật",
            "Cài đặt"
    ));

    private ChromeOverflowMenu() {
    }

    public static List<String> quickActionLabels() {
        return QUICK_LABELS;
    }

    public static List<String> menuRowLabels() {
        return ROW_LABELS;
    }

    public static void show(Context ctx, View anchor, boolean incognito,
                            boolean canGoForward, boolean isBookmarked, boolean isLoading,
                            boolean isDesktopSite, long blockedCount, final Callback cb) {
        if (ctx == null || anchor == null) {
            return;
        }
        boolean dark = ChromeTheme.isDark(ctx, incognito);
        int cardBg = ChromeTheme.surfaceElevated(ctx, incognito);
        int border = ChromeTheme.divider(ctx, incognito);
        int textPri = ChromeTheme.textPrimary(ctx, incognito);
        int textSec = ChromeTheme.textSecondary(ctx, incognito);
        int accent = ChromeTheme.accent(ctx, incognito);

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(ChromeTheme.rounded(ctx, cardBg, 16f, 1, border));
        card.setPadding(1, ChromeTheme.dp(ctx, 4), 1, ChromeTheme.dp(ctx, 6));

        int width = ChromeTheme.dp(ctx, 272);
        final PopupWindow popup = new PopupWindow(card, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(ChromeTheme.dp(ctx, 12));
        popup.setOutsideTouchable(true);

        // 1. Top 5-icon Quick Action Bar (exact Chrome layout)
        LinearLayout quickBar = new LinearLayout(ctx);
        quickBar.setOrientation(LinearLayout.HORIZONTAL);
        quickBar.setGravity(Gravity.CENTER_VERTICAL);
        quickBar.setMinimumHeight(ChromeTheme.dp(ctx, 48));
        quickBar.setPadding(ChromeTheme.dp(ctx, 6), ChromeTheme.dp(ctx, 2),
                ChromeTheme.dp(ctx, 6), ChromeTheme.dp(ctx, 2));

        quickBar.addView(quickIcon(ctx, dark, VeloIcons.FORWARD, QUICK_LABELS.get(0),
                canGoForward ? textPri : textSec, canGoForward, popup, cb, ACTION_FORWARD));
        quickBar.addView(quickIcon(ctx, dark, VeloIcons.STAR, QUICK_LABELS.get(1),
                isBookmarked ? accent : textPri, true, popup, cb, ACTION_TOGGLE_BOOKMARK));
        quickBar.addView(quickIcon(ctx, dark, VeloIcons.DOWNLOAD, QUICK_LABELS.get(2),
                textPri, true, popup, cb, ACTION_DOWNLOADS));
        quickBar.addView(quickIcon(ctx, dark, VeloIcons.INFO, QUICK_LABELS.get(3),
                textPri, true, popup, cb, ACTION_SITE_INFO));
        quickBar.addView(quickIcon(ctx, dark, isLoading ? VeloIcons.CLOSE : VeloIcons.REFRESH,
                isLoading ? "Dừng tải" : QUICK_LABELS.get(4),
                textPri, true, popup, cb, ACTION_RELOAD_OR_STOP));
        card.addView(quickBar);

        card.addView(dividerView(ctx, border));

        // 2. Scrollable vertical list
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);

        list.addView(menuRow(ctx, dark, VeloIcons.PLUS, "Tab mới", null, textPri, textSec, popup, cb, ACTION_NEW_TAB));
        list.addView(menuRow(ctx, dark, VeloIcons.INCOGNITO, "Tab ẩn danh mới", null, textPri, textSec, popup, cb, ACTION_NEW_INCOGNITO_TAB));
        list.addView(dividerView(ctx, border));
        list.addView(menuRow(ctx, dark, VeloIcons.CLOCK, "Lịch sử", null, textPri, textSec, popup, cb, ACTION_HISTORY));
        list.addView(menuRow(ctx, dark, VeloIcons.DOWNLOAD, "Tệp đã tải xuống", null, textPri, textSec, popup, cb, ACTION_DOWNLOADS));
        list.addView(menuRow(ctx, dark, VeloIcons.BOOKMARK, "Dấu trang", null, textPri, textSec, popup, cb, ACTION_BOOKMARKS));
        list.addView(dividerView(ctx, border));
        list.addView(menuRow(ctx, dark, VeloIcons.FIND, "Tìm trong trang", null, textPri, textSec, popup, cb, ACTION_FIND_IN_PAGE));
        list.addView(desktopRow(ctx, dark, isDesktopSite, textPri, textSec, accent, popup, cb));
        list.addView(dividerView(ctx, border));
        list.addView(menuRow(ctx, dark, VeloIcons.SHIELD, "Chặn quảng cáo",
                String.valueOf(blockedCount), textPri, accent, popup, cb, ACTION_SHIELDS));
        list.addView(menuRow(ctx, dark, VeloIcons.DNS, "DNS bảo mật", null, textPri, textSec, popup, cb, ACTION_SECURE_DNS));
        list.addView(menuRow(ctx, dark, VeloIcons.SETTINGS, "Cài đặt", null, textPri, textSec, popup, cb, ACTION_SETTINGS));

        scroll.addView(list);
        int maxMenuH = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.72f);
        int scrollH = maxMenuH >= ChromeTheme.dp(ctx, 540)
                ? ViewGroup.LayoutParams.WRAP_CONTENT
                : maxMenuH;
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                scrollH));

        popup.showAsDropDown(anchor, -width + anchor.getWidth() - ChromeTheme.dp(ctx, 6),
                -anchor.getHeight() + ChromeTheme.dp(ctx, 6));
    }

    private static View quickIcon(Context ctx, boolean dark, String path, String desc,
                                  int tint, final boolean enabled, final PopupWindow popup,
                                  final Callback cb, final int actionId) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(VeloIcons.stroke(ctx, path, 20, tint));
        int p = ChromeTheme.dp(ctx, 11);
        iv.setPadding(p, p, p, p);
        iv.setContentDescription(desc);
        iv.setAlpha(enabled ? 1.0f : 0.35f);
        iv.setEnabled(enabled);
        if (enabled) {
            iv.setBackground(ChromeTheme.ripple(ctx, Color.TRANSPARENT, 20f, dark));
            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popup.dismiss();
                    if (cb != null) cb.onMenuAction(actionId);
                }
            });
        }
        return new LinearLayout.LayoutParams(0, ChromeTheme.dp(ctx, 44), 1f) != null ? applyWeight(iv, ctx) : iv;
    }

    private static View applyWeight(View v, Context ctx) {
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ChromeTheme.dp(ctx, 44), 1f));
        return v;
    }

    private static View menuRow(Context ctx, boolean dark, String iconPath,
                                String label, String badge, int textPri, int badgeColor,
                                final PopupWindow popup, final Callback cb, final int actionId) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ChromeTheme.dp(ctx, 45));
        row.setPadding(ChromeTheme.dp(ctx, 16), ChromeTheme.dp(ctx, 10),
                ChromeTheme.dp(ctx, 16), ChromeTheme.dp(ctx, 10));
        row.setBackground(ChromeTheme.ripple(ctx, Color.TRANSPARENT, 0f, dark));

        ImageView ic = new ImageView(ctx);
        ic.setImageDrawable(VeloIcons.stroke(ctx, iconPath, 20, textPri));
        row.addView(ic, new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 22), ChromeTheme.dp(ctx, 22)));

        TextView tv = ChromeTheme.text(ctx, label, 15f, textPri, false);
        tv.setPadding(ChromeTheme.dp(ctx, 16), 0, ChromeTheme.dp(ctx, 8), 0);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (badge != null && !badge.isEmpty()) {
            TextView b = ChromeTheme.text(ctx, badge, 12f, badgeColor, true);
            row.addView(b);
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popup.dismiss();
                if (cb != null) cb.onMenuAction(actionId);
            }
        });
        return row;
    }

    private static View desktopRow(Context ctx, boolean dark, boolean checked,
                                   int textPri, int textSec, int accent,
                                   final PopupWindow popup, final Callback cb) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ChromeTheme.dp(ctx, 45));
        row.setPadding(ChromeTheme.dp(ctx, 16), ChromeTheme.dp(ctx, 6),
                ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 6));
        row.setBackground(ChromeTheme.ripple(ctx, Color.TRANSPARENT, 0f, dark));

        ImageView ic = new ImageView(ctx);
        ic.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.MONITOR, 20, textPri));
        row.addView(ic, new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 22), ChromeTheme.dp(ctx, 22)));

        TextView tv = ChromeTheme.text(ctx, "Trang web cho máy tính", 15f, textPri, false);
        tv.setPadding(ChromeTheme.dp(ctx, 16), 0, ChromeTheme.dp(ctx, 8), 0);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        CheckBox box = new CheckBox(ctx);
        box.setChecked(checked);
        box.setButtonTintList(ColorStateList.valueOf(checked ? accent : textSec));
        box.setClickable(false);
        box.setFocusable(false);
        row.addView(box);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popup.dismiss();
                if (cb != null) cb.onMenuAction(ACTION_TOGGLE_DESKTOP);
            }
        });
        return row;
    }

    private static View dividerView(Context ctx, int color) {
        View v = new View(ctx);
        v.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = ChromeTheme.dp(ctx, 3);
        lp.bottomMargin = ChromeTheme.dp(ctx, 3);
        v.setLayoutParams(lp);
        return v;
    }
}
