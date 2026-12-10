package com.velo.browser;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 0ms native New Tab Page (Normal & Incognito).
 * Clean system typography, capsule search bar, 4x2 circular shortcuts, subtle privacy status chip.
 */
public final class NewTabPageView extends ScrollView {

    public interface Listener {
        void onOpenSearchOverlay();
        void onOpenVoiceSearch();
        void onOpenUrl(String url);
        void onOpenShields();
        void onOpenDns();
    }

    private static final int[] TILE_ACCENTS_LIGHT = {
            0xFF1A73E8, 0xFFD93025, 0xFF188038, 0xFF8E24AA,
            0xFFE37400, 0xFF007B83, 0xFF3C4043, 0xFF1967D2
    };
    private static final int[] TILE_ACCENTS_DARK = {
            0xFF8AB4F8, 0xFFF28B82, 0xFF81C995, 0xFFD7AEFB,
            0xFFFCAD70, 0xFF78D9EC, 0xFFBDC1C6, 0xFFA8C7FA
    };

    private final boolean incognito;
    private final BrowserStorage storage;
    private final Listener listener;
    private final LinearLayout container;

    public NewTabPageView(Context ctx, boolean incognito, BrowserStorage storage, Listener listener) {
        super(ctx);
        this.incognito = incognito;
        this.storage = storage;
        this.listener = listener;
        setTag("velo_ntp_view");
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuild();
    }

    public void rebuild() {
        Context ctx = getContext();
        boolean dark = VeloTheme.isDark(ctx, incognito);
        setBackgroundColor(VeloTheme.bg(ctx, incognito));
        container.removeAllViews();

        int sidePad = VeloTheme.dp(ctx, 20);
        container.setPadding(sidePad, VeloTheme.dp(ctx, 36), sidePad, VeloTheme.dp(ctx, 24));

        if (incognito) {
            buildIncognitoBody(ctx, dark);
        } else {
            buildNormalBody(ctx, dark);
        }
    }

    private void buildNormalBody(final Context ctx, boolean dark) {
        LinearLayout topAccountRow = new LinearLayout(ctx);
        topAccountRow.setOrientation(LinearLayout.HORIZONTAL);
        topAccountRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        boolean gSigned = VeloGoogleSyncManager.isGoogleSignedIn(ctx);
        String gEmail = VeloGoogleSyncManager.getAccountEmail(ctx);
        String chipLabel = gSigned
                ? (!TextUtils.isEmpty(gEmail) ? gEmail : "Đã đồng bộ Google")
                : "Đăng nhập Google";
        if (chipLabel.length() > 22) {
            chipLabel = chipLabel.substring(0, 21) + "...";
        }
        LinearLayout gChip = new LinearLayout(ctx);
        gChip.setTag("ntp_google_sync_btn");
        gChip.setOrientation(LinearLayout.HORIZONTAL);
        gChip.setGravity(Gravity.CENTER_VERTICAL);
        gChip.setPadding(VeloTheme.dp(ctx, 10), VeloTheme.dp(ctx, 6),
                VeloTheme.dp(ctx, 12), VeloTheme.dp(ctx, 6));
        gChip.setBackground(VeloTheme.ripple(ctx, VeloTheme.surface(ctx, false), 18f, dark));
        ImageView gIc = new ImageView(ctx);
        gIc.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.USER, 16, VeloTheme.accent(ctx, false)));
        gChip.addView(gIc, new LinearLayout.LayoutParams(VeloTheme.dp(ctx, 16), VeloTheme.dp(ctx, 16)));
        TextView gTv = VeloTheme.text(ctx, chipLabel, 12f, VeloTheme.textPrimary(ctx, false), true);
        gTv.setPadding(VeloTheme.dp(ctx, 6), 0, 0, 0);
        gChip.addView(gTv);
        gChip.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                VeloGoogleSyncActivity.launch(ctx);
            }
        });
        topAccountRow.addView(gChip);
        container.addView(topAccountRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView brand = VeloTheme.text(ctx, "Velo", 32f, VeloTheme.textPrimary(ctx, false), true);
        brand.setLetterSpacing(-0.02f);
        brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = VeloTheme.dp(ctx, 10);
        blp.bottomMargin = VeloTheme.dp(ctx, 24);
        container.addView(brand, blp);

        container.addView(buildSearchCapsule(ctx, dark));

        // 4x2 Circular Shortcuts Grid
        List<BrowserStorage.ShortcutItem> items = storage != null
                ? storage.loadShortcuts() : new ArrayList<BrowserStorage.ShortcutItem>();
        LinearLayout gridWrap = new LinearLayout(ctx);
        gridWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gwlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gwlp.topMargin = VeloTheme.dp(ctx, 28);

        int maxShortcuts = Math.min(7, items.size());
        int totalCells = maxShortcuts + 1; // +1 for "Thêm" button
        LinearLayout currentRow = null;
        for (int i = 0; i < 8; i++) {
            if (i % 4 == 0) {
                currentRow = new LinearLayout(ctx);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    rlp.topMargin = VeloTheme.dp(ctx, 18);
                }
                gridWrap.addView(currentRow, rlp);
            }
            View cell;
            if (i < maxShortcuts) {
                cell = buildShortcutTile(ctx, dark, items.get(i), i);
            } else if (i == maxShortcuts) {
                cell = buildAddShortcutTile(ctx, dark);
            } else {
                cell = new View(ctx);
            }
            currentRow.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        container.addView(gridWrap, gwlp);

        View spacer = new View(ctx);
        container.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        // Subtle single-line privacy status pill at bottom
        LinearLayout statusRow = new LinearLayout(ctx);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER);
        statusRow.setPadding(VeloTheme.dp(ctx, 12), VeloTheme.dp(ctx, 8),
                VeloTheme.dp(ctx, 12), VeloTheme.dp(ctx, 8));
        statusRow.setBackground(VeloTheme.rounded(ctx, VeloTheme.surface(ctx, false),
                20f, 1, VeloTheme.divider(ctx, false)));

        ImageView shieldIc = new ImageView(ctx);
        shieldIc.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.SHIELD, 15, VeloTheme.accent(ctx, false)));
        statusRow.addView(shieldIc, new LinearLayout.LayoutParams(VeloTheme.dp(ctx, 15), VeloTheme.dp(ctx, 15)));

        long blocked = ShieldsEngine.getTotalBlockedCount();
        TextView shieldTv = VeloTheme.text(ctx, "Đã chặn " + blocked, 12f,
                VeloTheme.textSecondary(ctx, false), true);
        shieldTv.setPadding(VeloTheme.dp(ctx, 6), 0, VeloTheme.dp(ctx, 10), 0);
        shieldTv.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenShields();
            }
        });
        statusRow.addView(shieldTv);

        View dot = new View(ctx);
        dot.setBackground(VeloTheme.rounded(ctx, VeloTheme.divider(ctx, false), 4f, 0, 0));
        statusRow.addView(dot, new LinearLayout.LayoutParams(VeloTheme.dp(ctx, 4), VeloTheme.dp(ctx, 4)));

        String dns = VeloDnsVpnService.getSecureDnsSubtitle(ctx);
        if (dns.length() > 18) {
            dns = dns.substring(0, 17) + "...";
        }
        TextView dnsTv = VeloTheme.text(ctx, "DNS: " + dns, 12f,
                VeloTheme.textSecondary(ctx, false), false);
        dnsTv.setPadding(VeloTheme.dp(ctx, 10), 0, 0, 0);
        dnsTv.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenDns();
            }
        });
        statusRow.addView(dnsTv);

        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = VeloTheme.dp(ctx, 28);
        container.addView(statusRow, slp);
    }

    private void buildIncognitoBody(Context ctx, boolean dark) {
        ImageView hat = new ImageView(ctx);
        hat.setImageDrawable(VeloIcons.chipLayer(ctx, VeloIcons.INCOGNITO, 64, 14,
                VeloTheme.DARK_TEXT, VeloTheme.INCOGNITO_TOOLBAR));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                VeloTheme.dp(ctx, 64), VeloTheme.dp(ctx, 64));
        hlp.topMargin = VeloTheme.dp(ctx, 24);
        hlp.bottomMargin = VeloTheme.dp(ctx, 16);
        container.addView(hat, hlp);

        TextView title = VeloTheme.text(ctx, "Bạn đã chuyển sang chế độ ẩn danh", 19f,
                VeloTheme.DARK_TEXT, true);
        title.setGravity(Gravity.CENTER);
        container.addView(title);

        TextView desc = VeloTheme.text(ctx,
                "Tab ẩn danh chạy trên vùng dữ liệu tách biệt. Lịch sử, cookie và dữ liệu trang sẽ bị xóa sạch ngay khi bạn đóng tất cả tab ẩn danh.",
                13.5f, VeloTheme.DARK_SECONDARY, false);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(VeloTheme.dp(ctx, 3), 1f);
        desc.setPadding(VeloTheme.dp(ctx, 8), VeloTheme.dp(ctx, 10),
                VeloTheme.dp(ctx, 8), VeloTheme.dp(ctx, 26));
        container.addView(desc);

        container.addView(buildSearchCapsule(ctx, dark));
    }

    private View buildSearchCapsule(Context ctx, boolean dark) {
        LinearLayout pill = new LinearLayout(ctx);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        int h = VeloTheme.dp(ctx, 52);
        pill.setMinimumHeight(h);
        pill.setPadding(VeloTheme.dp(ctx, 16), 0, VeloTheme.dp(ctx, 8), 0);
        int bgColor = incognito ? VeloTheme.INCOGNITO_TOOLBAR : VeloTheme.omniboxBg(ctx, false);
        pill.setBackground(VeloTheme.ripple(ctx, bgColor, 26f, dark));
        pill.setContentDescription("Tìm kiếm hoặc nhập địa chỉ web");

        ImageView searchIc = new ImageView(ctx);
        searchIc.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.SEARCH, 20,
                VeloTheme.textSecondary(ctx, incognito)));
        pill.addView(searchIc, new LinearLayout.LayoutParams(VeloTheme.dp(ctx, 20), VeloTheme.dp(ctx, 20)));

        TextView hint = VeloTheme.text(ctx, "Tìm kiếm hoặc nhập địa chỉ web", 15f,
                VeloTheme.textSecondary(ctx, incognito), false);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setPadding(VeloTheme.dp(ctx, 12), 0, VeloTheme.dp(ctx, 8), 0);
        pill.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView mic = new ImageView(ctx);
        mic.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.MIC, 20,
                VeloTheme.textPrimary(ctx, incognito)));
        int mp = VeloTheme.dp(ctx, 10);
        mic.setPadding(mp, mp, mp, mp);
        mic.setContentDescription("Tìm bằng giọng nói");
        mic.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenVoiceSearch();
            }
        });
        pill.addView(mic, new LinearLayout.LayoutParams(VeloTheme.dp(ctx, 40), VeloTheme.dp(ctx, 40)));

        pill.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenSearchOverlay();
            }
        });

        return pill;
    }

    private View buildShortcutTile(final Context ctx, boolean dark,
                                   final BrowserStorage.ShortcutItem item, final int index) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(VeloTheme.dp(ctx, 4), VeloTheme.dp(ctx, 4),
                VeloTheme.dp(ctx, 4), VeloTheme.dp(ctx, 4));

        int circleBg = VeloTheme.omniboxBg(ctx, false);
        int fg = dark
                ? TILE_ACCENTS_DARK[index % TILE_ACCENTS_DARK.length]
                : TILE_ACCENTS_LIGHT[index % TILE_ACCENTS_LIGHT.length];

        TextView badge = VeloTheme.text(ctx, monogram(item.title, item.url), 18f, fg, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(VeloTheme.ripple(ctx, circleBg, 24f, dark));
        int sz = VeloTheme.dp(ctx, 48);
        col.addView(badge, new LinearLayout.LayoutParams(sz, sz));

        String lblText = item.title.isEmpty() ? UrlClassifier.formatDisplayHost(item.url) : item.title;
        TextView lbl = VeloTheme.text(ctx, lblText, 12f, VeloTheme.textPrimary(ctx, false), false);
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, VeloTheme.dp(ctx, 7), 0, 0);
        col.addView(lbl, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OnClickListener openClick = new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenUrl(item.url);
            }
        };
        OnLongClickListener editLong = new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showEditShortcutDialog(ctx, index, item);
                return true;
            }
        };
        col.setOnClickListener(openClick);
        badge.setOnClickListener(openClick);
        col.setOnLongClickListener(editLong);
        badge.setOnLongClickListener(editLong);
        return col;
    }

    private View buildAddShortcutTile(final Context ctx, boolean dark) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(VeloTheme.dp(ctx, 4), VeloTheme.dp(ctx, 4),
                VeloTheme.dp(ctx, 4), VeloTheme.dp(ctx, 4));

        ImageView plus = new ImageView(ctx);
        plus.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.PLUS, 20, VeloTheme.textSecondary(ctx, false)));
        int p = VeloTheme.dp(ctx, 14);
        plus.setPadding(p, p, p, p);
        plus.setBackground(VeloTheme.ripple(ctx, VeloTheme.omniboxBg(ctx, false), 24f, dark));
        plus.setContentDescription("Thêm lối tắt");
        int sz = VeloTheme.dp(ctx, 48);
        col.addView(plus, new LinearLayout.LayoutParams(sz, sz));

        TextView lbl = VeloTheme.text(ctx, "Thêm lối tắt", 12f, VeloTheme.textSecondary(ctx, false), false);
        lbl.setSingleLine(true);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, VeloTheme.dp(ctx, 7), 0, 0);
        col.addView(lbl);

        OnClickListener addClick = new OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditShortcutDialog(ctx, -1, null);
            }
        };
        col.setOnClickListener(addClick);
        plus.setOnClickListener(addClick);
        return col;
    }

    private void showEditShortcutDialog(final Context ctx, final int index, BrowserStorage.ShortcutItem existing) {
        if (storage == null) {
            return;
        }
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = VeloTheme.dp(ctx, 18);
        box.setPadding(p, VeloTheme.dp(ctx, 12), p, VeloTheme.dp(ctx, 6));

        final EditText nameIn = new EditText(ctx);
        nameIn.setHint("Tên trang (ví dụ: Báo mới)");
        nameIn.setSingleLine(true);
        if (existing != null) nameIn.setText(existing.title);
        box.addView(nameIn);

        final EditText urlIn = new EditText(ctx);
        urlIn.setHint("Địa chỉ URL (ví dụ: baomoi.com)");
        urlIn.setSingleLine(true);
        urlIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (existing != null) urlIn.setText(existing.url);
        box.addView(urlIn);

        AlertDialog.Builder b = new AlertDialog.Builder(ctx)
                .setTitle(index >= 0 ? "Sửa lối tắt" : "Thêm lối tắt")
                .setView(box)
                .setPositiveButton("Lưu", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String rawU = urlIn.getText() != null ? urlIn.getText().toString().trim() : "";
                        if (rawU.isEmpty()) return;
                        String resolved = UrlClassifier.resolveInput(rawU, UrlClassifier.DEFAULT_SEARCH_TEMPLATE);
                        String title = nameIn.getText() != null ? nameIn.getText().toString().trim() : "";
                        if (title.isEmpty()) title = UrlClassifier.formatDisplayHost(resolved);
                        List<BrowserStorage.ShortcutItem> list = new ArrayList<BrowserStorage.ShortcutItem>(storage.loadShortcuts());
                        BrowserStorage.ShortcutItem item = new BrowserStorage.ShortcutItem(title, resolved);
                        if (index >= 0 && index < list.size()) {
                            list.set(index, item);
                        } else {
                            list.add(item);
                        }
                        storage.saveShortcuts(list);
                        rebuild();
                    }
                })
                .setNegativeButton("Hủy", null);
        if (index >= 0) {
            b.setNeutralButton("Xóa", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    List<BrowserStorage.ShortcutItem> list = new ArrayList<BrowserStorage.ShortcutItem>(storage.loadShortcuts());
                    if (index < list.size()) {
                        list.remove(index);
                        storage.saveShortcuts(list);
                        rebuild();
                    }
                }
            });
        }
        b.show();
    }

    private static String monogram(String title, String url) {
        String src = !TextUtils.isEmpty(title) ? title : UrlClassifier.formatDisplayHost(url);
        for (int i = 0; i < src.length(); i++) {
            char c = src.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                return String.valueOf(c).toUpperCase(Locale.ROOT);
            }
        }
        return Color.WHITE != 0 ? "W" : "V";
    }
}
