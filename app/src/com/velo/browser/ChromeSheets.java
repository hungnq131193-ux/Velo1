package com.velo.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Clean Chrome Material 3 bottom sheets & dialogs:
 * Site Info, Bookmarks, History + Clear Browsing Data, Downloads, Settings, and Long-Press Context Menu.
 */
public final class ChromeSheets {

    public interface BrowserActions {
        void openUrlInCurrentTab(String url);
        void openUrlInNewTab(String url, boolean incognito);
        void reloadCurrentTab();
        void clearAllWebViewCaches();
        void onThemeChanged();
    }

    private ChromeSheets() {
    }

    public static void showSiteInfoSheet(final Activity act, final String currentUrl,
                                         final boolean incognito, final BrowserActions actions) {
        if (act == null) {
            return;
        }
        final Dialog d = bottomDialog(act);
        LinearLayout sheet = sheetRoot(act, incognito);

        boolean isNtp = currentUrl == null || currentUrl.startsWith("velo://");
        boolean isHttps = !isNtp && currentUrl.startsWith("https://");
        boolean isLoopback = !isNtp && UrlClassifier.isLoopbackUrl(currentUrl);

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView lockIc = new ImageView(act);
        lockIc.setImageDrawable(VeloIcons.stroke(act,
                isHttps ? VeloIcons.LOCK : (isNtp ? VeloIcons.INFO : VeloIcons.WARNING), 21,
                isHttps ? ChromeTheme.accent(act, incognito) : ChromeTheme.textPrimary(act, incognito)));
        head.addView(lockIc, new LinearLayout.LayoutParams(ChromeTheme.dp(act, 24), ChromeTheme.dp(act, 24)));

        LinearLayout titleCol = new LinearLayout(act);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(ChromeTheme.dp(act, 12), 0, 0, 0);
        String statusTitle = isNtp ? "Trang Tab mới Velo"
                : (isHttps ? "Kết nối an toàn (HTTPS)" : (isLoopback ? "Máy chủ cục bộ (Loopback)" : "Kết nối không mã hóa"));
        titleCol.addView(ChromeTheme.text(act, statusTitle, 16f, ChromeTheme.textPrimary(act, incognito), true));
        TextView fullUrlTv = ChromeTheme.text(act, isNtp ? "velo://newtab" : currentUrl, 12f,
                ChromeTheme.textSecondary(act, incognito), false);
        fullUrlTv.setMaxLines(2);
        fullUrlTv.setEllipsize(TextUtils.TruncateAt.END);
        fullUrlTv.setPadding(0, ChromeTheme.dp(act, 2), 0, 0);
        titleCol.addView(fullUrlTv);
        head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(head);

        if (!isNtp) {
            final String host = UrlClassifier.extractHost(currentUrl);
            boolean shieldsOn = BraveShieldsEngine.isSiteShieldsEnabled(currentUrl);
            int blockedHere = BraveShieldsEngine.getSiteBlockedCount(currentUrl);

            LinearLayout shieldRow = new LinearLayout(act);
            shieldRow.setOrientation(LinearLayout.HORIZONTAL);
            shieldRow.setGravity(Gravity.CENTER_VERTICAL);
            shieldRow.setPadding(ChromeTheme.dp(act, 12), ChromeTheme.dp(act, 12),
                    ChromeTheme.dp(act, 12), ChromeTheme.dp(act, 12));
            shieldRow.setBackground(ChromeTheme.rounded(act, ChromeTheme.surface(act, incognito),
                    14f, 1, ChromeTheme.divider(act, incognito)));

            LinearLayout sCol = new LinearLayout(act);
            sCol.setOrientation(LinearLayout.VERTICAL);
            sCol.addView(ChromeTheme.text(act, "Chặn quảng cáo trên " + host, 14.5f,
                    ChromeTheme.textPrimary(act, incognito), true));
            sCol.addView(ChromeTheme.text(act, "Đã chặn " + blockedHere + " mục trên tên miền này",
                    12f, ChromeTheme.textSecondary(act, incognito), false));
            shieldRow.addView(sCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Switch sw = new Switch(act);
            sw.setChecked(shieldsOn);
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton btn, boolean checked) {
                    BraveShieldsEngine.setSiteShieldsEnabled(act, currentUrl, checked, incognito);
                    if (actions != null) actions.reloadCurrentTab();
                }
            });
            shieldRow.addView(sw);
            LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            srlp.topMargin = ChromeTheme.dp(act, 14);
            sheet.addView(shieldRow, srlp);

            sheet.addView(sheetActionRow(act, incognito, VeloIcons.COPY, "Sao chép địa chỉ trang", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    copyText(act, currentUrl);
                }
            }));

            sheet.addView(sheetActionRow(act, incognito, VeloIcons.SHARE, "Chia sẻ liên kết", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    shareUrl(act, currentUrl);
                }
            }));

            sheet.addView(sheetActionRow(act, incognito, VeloIcons.DELETE, "Xóa cookie & dữ liệu trang", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    clearSiteCookiesAndStorage(act, currentUrl, incognito);
                    if (actions != null) actions.reloadCurrentTab();
                }
            }));
        }

        d.setContentView(sheet);
        d.show();
    }

    public static void showBookmarksSheet(final Activity act, final boolean incognito,
                                          final BrowserStorage storage, final BrowserActions actions) {
        if (act == null || storage == null) {
            return;
        }
        final Dialog d = bottomDialog(act);
        final LinearLayout sheet = sheetRoot(act, incognito);
        sheet.addView(ChromeTheme.text(act, "Dấu trang", 18f, ChromeTheme.textPrimary(act, incognito), true));

        ScrollView scroll = new ScrollView(act);
        final LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, ChromeTheme.dp(act, 10), 0, 0);

        final Runnable render = new Runnable() {
            @Override
            public void run() {
                listBox.removeAllViews();
                List<BrowserStorage.BookmarkItem> items = storage.loadBookmarks();
                if (items.isEmpty()) {
                    TextView empty = ChromeTheme.text(act, "Chưa có dấu trang nào đã lưu.", 14f,
                            ChromeTheme.textSecondary(act, incognito), false);
                    empty.setPadding(0, ChromeTheme.dp(act, 18), 0, ChromeTheme.dp(act, 18));
                    listBox.addView(empty);
                    return;
                }
                for (final BrowserStorage.BookmarkItem b : items) {
                    final Runnable self = this;
                    listBox.addView(urlItemRow(act, incognito, b.title, b.url, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            d.dismiss();
                            if (actions != null) actions.openUrlInCurrentTab(b.url);
                        }
                    }, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            storage.toggleBookmark(b.title, b.url);
                            self.run();
                        }
                    }));
                }
            }
        };
        render.run();
        scroll.addView(listBox);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.62f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        d.setContentView(sheet);
        d.show();
    }

    public static void showHistorySheet(final Activity act, final boolean incognito,
                                        final BrowserStorage storage, final BrowserActions actions) {
        if (act == null || storage == null) {
            return;
        }
        final Dialog d = bottomDialog(act);
        LinearLayout sheet = sheetRoot(act, incognito);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ChromeTheme.text(act, "Lịch sử duyệt web", 18f,
                ChromeTheme.textPrimary(act, incognito), true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView clearBtn = ChromeTheme.text(act, "Xóa dữ liệu...", 13.5f,
                ChromeTheme.accent(act, incognito), true);
        clearBtn.setPadding(ChromeTheme.dp(act, 10), ChromeTheme.dp(act, 6),
                ChromeTheme.dp(act, 4), ChromeTheme.dp(act, 6));
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                confirmClearBrowsingData(act, storage, actions);
            }
        });
        top.addView(clearBtn);
        sheet.addView(top);

        ScrollView scroll = new ScrollView(act);
        final LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, ChromeTheme.dp(act, 10), 0, 0);

        final Runnable render = new Runnable() {
            @Override
            public void run() {
                listBox.removeAllViews();
                List<BrowserStorage.HistoryItem> items = storage.loadHistory();
                if (items.isEmpty()) {
                    TextView empty = ChromeTheme.text(act, "Lịch sử duyệt web trống.", 14f,
                            ChromeTheme.textSecondary(act, incognito), false);
                    empty.setPadding(0, ChromeTheme.dp(act, 18), 0, ChromeTheme.dp(act, 18));
                    listBox.addView(empty);
                    return;
                }
                for (final BrowserStorage.HistoryItem h : items) {
                    final Runnable self = this;
                    listBox.addView(urlItemRow(act, incognito, h.title, h.url, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            d.dismiss();
                            if (actions != null) actions.openUrlInCurrentTab(h.url);
                        }
                    }, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            storage.deleteHistoryItem(h.url);
                            self.run();
                        }
                    }));
                }
            }
        };
        render.run();
        scroll.addView(listBox);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.62f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        d.setContentView(sheet);
        d.show();
    }

    private static void confirmClearBrowsingData(final Activity act, final BrowserStorage storage,
                                                 final BrowserActions actions) {
        new AlertDialog.Builder(act)
                .setTitle("Xóa dữ liệu duyệt web")
                .setMessage("Xóa toàn bộ lịch sử duyệt web, bộ nhớ đệm hình ảnh, cookie và dữ liệu trang web?")
                .setPositiveButton("Xóa dữ liệu", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        storage.clearHistory();
                        try {
                            CookieManager cm = CookieManager.getInstance();
                            cm.removeAllCookies(null);
                            cm.flush();
                            WebStorage.getInstance().deleteAllData();
                        } catch (RuntimeException e) {
                            VeloLog.w("ChromeSheets", "Cookie/WebStorage clear warning", e);
                        }
                        if (actions != null) {
                            actions.clearAllWebViewCaches();
                        }
                        Toast.makeText(act, "Đã xóa dữ liệu duyệt web", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    public static void showDownloadsSheet(final Activity act, boolean incognito, BrowserStorage storage) {
        if (act == null) {
            return;
        }
        final Dialog d = bottomDialog(act);
        LinearLayout sheet = sheetRoot(act, incognito);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ChromeTheme.text(act, "Tệp đã tải xuống", 18f,
                ChromeTheme.textPrimary(act, incognito), true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView sysBtn = ChromeTheme.text(act, "Mở thư mục", 13.5f,
                ChromeTheme.accent(act, incognito), true);
        sysBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                try {
                    act.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                } catch (ActivityNotFoundException e) {
                    VeloLog.w("ChromeSheets", "System Downloads UI unavailable", e);
                    Toast.makeText(act, "Tệp được lưu trong thư mục Download của máy", Toast.LENGTH_SHORT).show();
                }
            }
        });
        top.addView(sysBtn);
        sheet.addView(top);

        ScrollView scroll = new ScrollView(act);
        LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, ChromeTheme.dp(act, 10), 0, 0);

        List<BrowserStorage.DownloadItem> items = storage != null ? storage.loadDownloads() : null;
        if (items == null || items.isEmpty()) {
            TextView empty = ChromeTheme.text(act, "Chưa có tệp tải xuống nào.", 14f,
                    ChromeTheme.textSecondary(act, incognito), false);
            empty.setPadding(0, ChromeTheme.dp(act, 18), 0, ChromeTheme.dp(act, 18));
            listBox.addView(empty);
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm dd/MM", Locale.ROOT);
            for (BrowserStorage.DownloadItem it : items) {
                String sub = fmt.format(new Date(it.timestampMs)) + " • " + UrlClassifier.formatDisplayHost(it.sourceUrl);
                listBox.addView(urlItemRow(act, incognito, it.fileName, sub, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        try {
                            act.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                        } catch (ActivityNotFoundException e) {
                            VeloLog.w("ChromeSheets", "System Downloads UI unavailable", e);
                        }
                    }
                }, null));
            }
        }
        scroll.addView(listBox);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.55f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        d.setContentView(sheet);
        d.show();
    }

    public static void showSettingsSheet(final Activity act, final boolean incognito,
                                         final String activeUrl, final BrowserActions actions) {
        if (act == null) {
            return;
        }
        final Dialog d = bottomDialog(act);
        LinearLayout sheet = sheetRoot(act, incognito);
        sheet.addView(ChromeTheme.text(act, "Cài đặt", 19f, ChromeTheme.textPrimary(act, incognito), true));

        final String[] themeNames = {"Theo hệ thống", "Sáng", "Tối"};
        sheet.addView(sheetActionRow(act, incognito, VeloIcons.SEARCH,
                "Công cụ tìm kiếm: " + VeloConfig.SEARCH_LABELS[VeloConfig.getSearchEngineIndex(act)],
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        new AlertDialog.Builder(act)
                                .setTitle("Công cụ tìm kiếm trên thanh địa chỉ")
                                .setSingleChoiceItems(VeloConfig.SEARCH_LABELS, VeloConfig.getSearchEngineIndex(act),
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface dlg, int which) {
                                                VeloConfig.setSearchEngineIndex(act, which);
                                                dlg.dismiss();
                                            }
                                        })
                                .show();
                    }
                }));

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.SUN,
                "Giao diện: " + themeNames[Math.max(0, Math.min(2, VeloConfig.getThemeMode(act)))],
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        new AlertDialog.Builder(act)
                                .setTitle("Giao diện")
                                .setSingleChoiceItems(themeNames, VeloConfig.getThemeMode(act),
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface dlg, int which) {
                                                VeloConfig.setThemeMode(act, which);
                                                dlg.dismiss();
                                                if (actions != null) actions.onThemeChanged();
                                            }
                                        })
                                .show();
                    }
                }));

        sheet.addView(sheetSwitchRow(act, incognito, "Thanh công cụ nổi trên video",
                VeloConfig.isVideoBarEnabled(act), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        VeloConfig.setVideoBarEnabled(act, checked);
                    }
                }));

        sheet.addView(sheetSwitchRow(act, incognito, "Phát âm thanh nền khi tắt màn hình",
                VeloConfig.isBgPlayEnabled(act), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        VeloConfig.setBgPlayEnabled(act, checked);
                    }
                }));

        sheet.addView(sheetSwitchRow(act, incognito, "Mặc định mở trang web cho máy tính",
                VeloConfig.isDesktopDefault(act), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        VeloConfig.setDesktopDefault(act, checked);
                    }
                }));

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.SHIELD, "Chặn quảng cáo & quyền riêng tư",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        VeloShieldsActivity.launch(act, incognito ? null : activeUrl);
                    }
                }));

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.DNS, "Sử dụng DNS bảo mật (DoH)",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        VeloSecureDnsActivity.launch(act);
                    }
                }));

        TextView about = ChromeTheme.text(act, "Velo Browser 1.0.3 • com.velo.browser", 12f,
                ChromeTheme.textSecondary(act, incognito), false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, ChromeTheme.dp(act, 16), 0, ChromeTheme.dp(act, 4));
        sheet.addView(about);

        d.setContentView(sheet);
        d.show();
    }

    public static void showLongPressMenu(final Activity act, WebView.HitTestResult hit,
                                         final String linkUrl, final boolean incognito,
                                         final BrowserActions actions) {
        if (act == null || hit == null) {
            return;
        }
        int type = hit.getType();
        final String extra = hit.getExtra();
        final String targetUrl = !TextUtils.isEmpty(linkUrl) ? linkUrl : extra;
        if (TextUtils.isEmpty(targetUrl)) {
            return;
        }
        final boolean isImage = (type == WebView.HitTestResult.IMAGE_TYPE
                || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE);

        final Dialog d = bottomDialog(act);
        LinearLayout sheet = sheetRoot(act, incognito);
        TextView head = ChromeTheme.text(act, targetUrl, 12.5f, ChromeTheme.textSecondary(act, incognito), false);
        head.setMaxLines(2);
        head.setEllipsize(TextUtils.TruncateAt.END);
        head.setPadding(0, 0, 0, ChromeTheme.dp(act, 8));
        sheet.addView(head);

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.PLUS, "Mở trong tab mới", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                if (actions != null) actions.openUrlInNewTab(targetUrl, incognito);
            }
        }));

        if (!incognito) {
            sheet.addView(sheetActionRow(act, false, VeloIcons.INCOGNITO, "Mở trong tab ẩn danh", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    if (actions != null) actions.openUrlInNewTab(targetUrl, true);
                }
            }));
        }

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.COPY, "Sao chép địa chỉ liên kết", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                copyText(act, targetUrl);
            }
        }));

        if (isImage && !TextUtils.isEmpty(extra)) {
            sheet.addView(sheetActionRow(act, incognito, VeloIcons.DOWNLOAD, "Tải hình ảnh xuống", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    VeloCinemaPlayerActivity.triggerDownload(act, extra, targetUrl, null, "velo_image", incognito);
                }
            }));
        }

        sheet.addView(sheetActionRow(act, incognito, VeloIcons.SHARE, "Chia sẻ liên kết", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                shareUrl(act, targetUrl);
            }
        }));

        d.setContentView(sheet);
        d.show();
    }

    public static void resolveLinkHrefThenShowMenu(final Activity act, final WebView wv,
                                                   final WebView.HitTestResult hit,
                                                   final boolean incognito,
                                                   final BrowserActions actions) {
        int type = hit.getType();
        if (type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE || type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
            Handler h = new Handler(Looper.getMainLooper()) {
                @Override
                public void handleMessage(android.os.Message msg) {
                    String url = msg.getData().getString("url");
                    showLongPressMenu(act, hit, url, incognito, actions);
                }
            };
            wv.requestFocusNodeHref(h.obtainMessage());
        } else {
            showLongPressMenu(act, hit, null, incognito, actions);
        }
    }

    private static Dialog bottomDialog(Context ctx) {
        Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.BOTTOM;
            lp.dimAmount = 0.45f;
            w.setAttributes(lp);
        }
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    private static LinearLayout sheetRoot(Context ctx, boolean incognito) {
        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(ChromeTheme.rounded(ctx, ChromeTheme.surfaceElevated(ctx, incognito),
                24f, 1, ChromeTheme.divider(ctx, incognito)));
        int p = ChromeTheme.dp(ctx, 18);
        sheet.setPadding(p, ChromeTheme.dp(ctx, 12), p, ChromeTheme.dp(ctx, 20));

        View handle = new View(ctx);
        handle.setBackground(ChromeTheme.rounded(ctx, ChromeTheme.divider(ctx, incognito), 99f, 0, 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 36), ChromeTheme.dp(ctx, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = ChromeTheme.dp(ctx, 14);
        sheet.addView(handle, hlp);
        return sheet;
    }

    private static View sheetActionRow(Context ctx, boolean incognito, String iconPath,
                                       String label, View.OnClickListener listener) {
        boolean dark = ChromeTheme.isDark(ctx, incognito);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ChromeTheme.dp(ctx, 48));
        row.setPadding(ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 10),
                ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 10));
        row.setBackground(ChromeTheme.ripple(ctx, ChromeTheme.surfaceElevated(ctx, incognito), 12f, dark));

        ImageView ic = new ImageView(ctx);
        ic.setImageDrawable(VeloIcons.stroke(ctx, iconPath, 20, ChromeTheme.textPrimary(ctx, incognito)));
        row.addView(ic, new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 22), ChromeTheme.dp(ctx, 22)));

        TextView tv = ChromeTheme.text(ctx, label, 15f, ChromeTheme.textPrimary(ctx, incognito), false);
        tv.setPadding(ChromeTheme.dp(ctx, 14), 0, 0, 0);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(listener);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ChromeTheme.dp(ctx, 4);
        row.setLayoutParams(lp);
        return row;
    }

    private static View sheetSwitchRow(Context ctx, boolean incognito, String label,
                                       boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ChromeTheme.dp(ctx, 48));
        row.setPadding(ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 8),
                ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 8));

        TextView tv = ChromeTheme.text(ctx, label, 15f, ChromeTheme.textPrimary(ctx, incognito), false);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(ctx);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.setChecked(!sw.isChecked());
            }
        });
        return row;
    }

    private static View urlItemRow(Context ctx, boolean incognito, String title, String subtitle,
                                   View.OnClickListener openClick, View.OnClickListener deleteClick) {
        boolean dark = ChromeTheme.isDark(ctx, incognito);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ChromeTheme.dp(ctx, 8), ChromeTheme.dp(ctx, 10),
                ChromeTheme.dp(ctx, 4), ChromeTheme.dp(ctx, 10));
        row.setBackground(ChromeTheme.ripple(ctx, ChromeTheme.surfaceElevated(ctx, incognito), 10f, dark));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = ChromeTheme.text(ctx, TextUtils.isEmpty(title) ? subtitle : title,
                14.5f, ChromeTheme.textPrimary(ctx, incognito), true);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);
        TextView t2 = ChromeTheme.text(ctx, subtitle, 12f, ChromeTheme.textSecondary(ctx, incognito), false);
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t2);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (deleteClick != null) {
            ImageView del = new ImageView(ctx);
            del.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.CLOSE, 17, ChromeTheme.textSecondary(ctx, incognito)));
            int p = ChromeTheme.dp(ctx, 9);
            del.setPadding(p, p, p, p);
            del.setContentDescription("Xóa mục");
            del.setOnClickListener(deleteClick);
            row.addView(del, new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 36), ChromeTheme.dp(ctx, 36)));
        }
        row.setOnClickListener(openClick);
        return row;
    }

    private static void clearSiteCookiesAndStorage(Context ctx, String pageUrl, boolean incognito) {
        String host = UrlClassifier.extractHost(pageUrl);
        if (TextUtils.isEmpty(host)) {
            return;
        }
        try {
            if (!incognito || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                CookieManager cm = CookieManager.getInstance();
                for (String originUrl : new String[]{"https://" + host, "http://" + host, pageUrl}) {
                    String raw = cm.getCookie(originUrl);
                    if (!TextUtils.isEmpty(raw)) {
                        for (String pair : raw.split(";")) {
                            int eq = pair.indexOf('=');
                            String name = (eq > 0 ? pair.substring(0, eq) : pair).trim();
                            if (!name.isEmpty()) {
                                cm.setCookie(originUrl, name + "=; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Path=/");
                                cm.setCookie(originUrl, name + "=; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Domain=." + host + "; Path=/");
                            }
                        }
                    }
                }
                cm.flush();
                WebStorage ws = WebStorage.getInstance();
                ws.deleteOrigin("https://" + host);
                ws.deleteOrigin("http://" + host);
                String norm = UrlClassifier.extractNormalizedOrigin(pageUrl);
                if (!norm.isEmpty()) {
                    ws.deleteOrigin(norm);
                }
            }
            Toast.makeText(ctx, "Đã xóa cookie & dữ liệu của " + host, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) {
            VeloLog.w("ChromeSheets", "Failed clearing site cookies/storage", e);
        }
    }

    private static void copyText(Context ctx, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("URL", text));
            Toast.makeText(ctx, "Đã sao chép liên kết", Toast.LENGTH_SHORT).show();
        }
    }

    private static void shareUrl(Context ctx, String url) {
        try {
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("text/plain");
            s.putExtra(Intent.EXTRA_TEXT, url);
            ctx.startActivity(Intent.createChooser(s, "Chia sẻ liên kết"));
        } catch (ActivityNotFoundException e) {
            VeloLog.w("ChromeSheets", "Share target unavailable", e);
        }
    }
}
