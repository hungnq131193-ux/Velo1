package com.velo.browser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure Native Chrome Android Browser Shell (`com.velo.browser`).
 * Zero Via code, authentic Chrome top toolbar & overflow menu, multi-tab with live thumbnails,
 * Brave Shields adblocker, Secure DNS DoH, and True Video-Only Picture-in-Picture.
 */
public class VeloBrowserActivity extends Activity implements VeloVideoBridge.VideoUiCallback, ChromeSheets.BrowserActions {

    private static final String TAG = "VeloBrowser";
    public static final String EXTRA_INITIAL_URL = "velo_initial_url";
    public static final String ACTION_ENTER_PIP = "com.velo.browser.action.ENTER_PIP";

    private static final int REQ_VOICE_SEARCH = 4101;
    private static final int REQ_FILE_CHOOSER = 4102;
    private static final int MAX_LIVE_WEBVIEWS = 4;

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

    private final java.util.Set<String> httpAllowedHosts =
            java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    protected static final class BrowserTab {
        final String id;
        volatile String url;
        volatile String title;
        boolean desktopMode;
        boolean loading;
        volatile String pendingHttpUpgradeHost;
        WebView webView;
        String defaultMobileUa;
        Bitmap thumbnail;
        long lastUsedSeq;

        BrowserTab(String id, String url, String title, boolean desktopMode) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.url = url != null && !url.isEmpty() ? url : UrlClassifier.NTP_URL;
            this.title = title != null ? title : "";
            this.desktopMode = desktopMode;
        }

        boolean isNtp() {
            return url == null || url.isEmpty() || url.startsWith("velo://newtab");
        }
    }

    private final List<BrowserTab> tabs = new ArrayList<BrowserTab>();
    private int activeTabIndex = 0;
    private long tabAccessClock = 0L;
    private boolean webViewTimersFrozen = false;

    private BrowserStorage storage;
    private FrameLayout rootStack;
    private LinearLayout mainChromeColumn;
    private LinearLayout topToolbar;
    private LinearLayout omniboxPill;
    private ImageView homeBtn;
    private ImageView siteInfoBtn;
    private TextView omniboxText;
    private ImageView videoChipBtn;
    private FrameLayout tabCounterBtn;
    private TextView tabCounterBox;
    private ImageView menuBtn;
    private View toolbarBottomDivider;
    private ProgressBar loadProgressBar;

    private LinearLayout findBar;
    private EditText findInput;
    private TextView findCountTv;

    private FrameLayout viewportContainer;
    private ChromeSwipeRefreshLayout swipeRefreshLayout;
    private ChromeNtpView ntpView;
    private FrameLayout fullscreenVideoContainer;
    private View activeCustomVideoView;
    private WebChromeClient.CustomViewCallback activeCustomVideoCallback;

    private ChromeTabSwitcherView tabSwitcherOverlay;
    private ChromeOmniboxOverlay omniboxOverlay;
    private ValueCallback<Uri[]> pendingFileCallback;
    private boolean pipReceiverRegistered = false;
    private volatile boolean pipSessionFromFullscreen = false;

    private final BroadcastReceiver pipControlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            BrowserTab cur = activeTab();
            if (cur != null && cur.webView != null) {
                VeloVideoBridge.handlePipControlBroadcast(VeloBrowserActivity.this, cur.webView, intent.getAction());
            }
        }
    };

    protected boolean isIncognitoMode() {
        return false;
    }

    @Override
    public final boolean isIncognito() {
        return isIncognitoMode();
    }

    @Override
    public final boolean isVideoFullscreen() {
        return activeCustomVideoView != null;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        ChromeTheme.setThemeMode(VeloConfig.getThemeMode(this));
        BraveShieldsEngine.init(this);
        if (!isIncognitoMode()) {
            VeloDnsVpnService.ensureStartedOnLaunch(this);
        }
        storage = new BrowserStorage(getFilesDir());

        buildBrowserChrome();
        setContentView(rootStack);
        WindowInsetsApplier.applyHeaderAndBodyInsets(rootStack, topToolbar, viewportContainer,
                tabSwitcherOverlay, omniboxOverlay);
        registerPipReceiver();
        VeloVideoBridge.syncBrowserPipState(this, null, null);

        restoreOrInitTabs(getIntent());
    }

    private void registerPipReceiver() {
        IntentFilter f = new IntentFilter();
        f.addAction(VeloVideoBridge.ACTION_PIP_PLAY_PAUSE);
        f.addAction(VeloVideoBridge.ACTION_PIP_REWIND);
        f.addAction(VeloVideoBridge.ACTION_PIP_FORWARD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipControlReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(pipControlReceiver, f);
        }
        pipReceiverRegistered = true;
    }

    private void buildBrowserChrome() {
        final boolean inc = isIncognitoMode();
        updateSystemBars();

        rootStack = new FrameLayout(this);
        rootStack.setBackgroundColor(ChromeTheme.bg(this, inc));

        mainChromeColumn = new LinearLayout(this);
        mainChromeColumn.setOrientation(LinearLayout.VERTICAL);

        // 1. Authentic Chrome 56dp Top Toolbar
        topToolbar = new LinearLayout(this);
        topToolbar.setTag("chrome_top_toolbar");
        topToolbar.setOrientation(LinearLayout.HORIZONTAL);
        topToolbar.setGravity(Gravity.CENTER_VERTICAL);
        topToolbar.setMinimumHeight(dp(56));
        topToolbar.setPadding(dp(4), dp(6), dp(4), dp(6));

        homeBtn = new ImageView(this);
        int hp = dp(11);
        homeBtn.setPadding(hp, hp, hp, hp);
        homeBtn.setContentDescription("Trang chủ");
        homeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrlInCurrentTab(UrlClassifier.NTP_URL);
            }
        });
        topToolbar.addView(homeBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        // Chrome 40dp Omnibox Pill
        omniboxPill = new LinearLayout(this);
        omniboxPill.setTag("chrome_omnibox_pill");
        omniboxPill.setOrientation(LinearLayout.HORIZONTAL);
        omniboxPill.setGravity(Gravity.CENTER_VERTICAL);
        omniboxPill.setMinimumHeight(dp(40));
        omniboxPill.setPadding(dp(4), 0, dp(6), 0);

        siteInfoBtn = new ImageView(this);
        int sip = dp(7);
        siteInfoBtn.setPadding(sip, sip, sip, sip);
        siteInfoBtn.setContentDescription("Thông tin trang");
        siteInfoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab cur = activeTab();
                if (cur == null || cur.isNtp()) {
                    openOmniboxEditor();
                } else {
                    ChromeSheets.showSiteInfoSheet(VeloBrowserActivity.this, cur.url, inc, VeloBrowserActivity.this);
                }
            }
        });
        omniboxPill.addView(siteInfoBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        omniboxText = ChromeTheme.text(this, "Tìm kiếm hoặc nhập địa chỉ web", 14.8f,
                ChromeTheme.textSecondary(this, inc), false);
        omniboxText.setTag("chrome_omnibox_text");
        omniboxText.setSingleLine(true);
        omniboxText.setEllipsize(TextUtils.TruncateAt.END);
        omniboxText.setPadding(dp(4), 0, dp(6), 0);
        omniboxText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOmniboxEditor();
            }
        });
        omniboxPill.addView(omniboxText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Contextual Video Chip inside Omnibox (appears only when video detected on active tab)
        videoChipBtn = new ImageView(this);
        videoChipBtn.setTag("chrome_video_chip");
        videoChipBtn.setContentDescription("Video trên trang");
        videoChipBtn.setVisibility(View.GONE);
        videoChipBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab cur = activeTab();
                VeloVideoBridge.showVideoActionSheet(
                        VeloBrowserActivity.this,
                        cur != null ? cur.webView : null,
                        activeCustomVideoView);
            }
        });
        omniboxPill.addView(videoChipBtn, new LinearLayout.LayoutParams(dp(30), dp(30)));
        omniboxPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOmniboxEditor();
            }
        });

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        pillLp.leftMargin = dp(2);
        pillLp.rightMargin = dp(4);
        topToolbar.addView(omniboxPill, pillLp);

        // Chrome Rounded-Square Tab Counter `[1]`
        tabCounterBtn = new FrameLayout(this);
        tabCounterBtn.setTag("chrome_tab_switcher_btn");
        tabCounterBtn.setContentDescription("Chuyển tab");
        tabCounterBox = ChromeTheme.text(this, "1", 11.5f, ChromeTheme.textPrimary(this, inc), true);
        tabCounterBox.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
        tabCounterBtn.addView(tabCounterBox, boxLp);
        tabCounterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTabSwitcher();
            }
        });
        tabCounterBtn.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showTabQuickMenu();
                return true;
            }
        });
        topToolbar.addView(tabCounterBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        // Chrome 3-Dot Vertical Overflow Button `⋮`
        menuBtn = new ImageView(this);
        menuBtn.setTag("chrome_menu_btn");
        int mp = dp(10);
        menuBtn.setPadding(mp, mp, mp, mp);
        menuBtn.setContentDescription("Tùy chọn khác");
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChromeOverflowMenu();
            }
        });
        topToolbar.addView(menuBtn, new LinearLayout.LayoutParams(dp(40), dp(44)));

        mainChromeColumn.addView(topToolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        toolbarBottomDivider = new View(this);
        mainChromeColumn.addView(toolbarBottomDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        // 2dp Chrome Blue Horizontal Progress Bar
        loadProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loadProgressBar.setMax(100);
        loadProgressBar.setVisibility(View.GONE);
        mainChromeColumn.addView(loadProgressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        // Find-in-page bar (hidden until requested)
        buildFindInPageBar();
        mainChromeColumn.addView(findBar);

        // Main Viewport with Chrome M3 Pull-to-Refresh (NTP or active tab's WebView)
        swipeRefreshLayout = new ChromeSwipeRefreshLayout(this);
        swipeRefreshLayout.setCallback(new ChromeSwipeRefreshLayout.Callback() {
            @Override
            public boolean canStartRefresh() {
                BrowserTab cur = activeTab();
                return cur != null && !cur.isNtp() && cur.webView != null
                        && cur.webView.getVisibility() == View.VISIBLE
                        && activeCustomVideoView == null
                        && !isInPipCompat() && !pipSessionFromFullscreen;
            }

            @Override
            public boolean canActiveContentScrollUp() {
                BrowserTab cur = activeTab();
                return cur == null || cur.webView == null
                        || cur.webView.getScrollY() > 0
                        || cur.webView.canScrollVertically(-1);
            }

            @Override
            public void onRefreshTriggered() {
                reloadCurrentTab();
            }
        });
        viewportContainer = swipeRefreshLayout;
        ntpView = new ChromeNtpView(this, inc, storage, new ChromeNtpView.Listener() {
            @Override
            public void onOpenSearchOverlay() {
                openOmniboxEditor();
            }

            @Override
            public void onOpenVoiceSearch() {
                launchVoiceSearch();
            }

            @Override
            public void onOpenUrl(String url) {
                openUrlInCurrentTab(url);
            }

            @Override
            public void onOpenShields() {
                VeloShieldsActivity.launch(VeloBrowserActivity.this, null);
            }

            @Override
            public void onOpenDns() {
                VeloSecureDnsActivity.launch(VeloBrowserActivity.this);
            }
        });
        viewportContainer.addView(ntpView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mainChromeColumn.addView(viewportContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rootStack.addView(mainChromeColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Dedicated Fullscreen Video Container (100% pure video for WebChromeClient.onShowCustomView & PiP)
        fullscreenVideoContainer = new FrameLayout(this);
        fullscreenVideoContainer.setBackgroundColor(Color.BLACK);
        fullscreenVideoContainer.setVisibility(View.GONE);
        rootStack.addView(fullscreenVideoContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Full-screen Chrome Tab Switcher Overlay
        tabSwitcherOverlay = new ChromeTabSwitcherView(this, inc, new ChromeTabSwitcherView.Listener() {
            @Override
            public void onSelectTab(int index) {
                tabSwitcherOverlay.setVisibility(View.GONE);
                switchToTab(index);
            }

            @Override
            public void onCloseTab(int index) {
                closeTabAt(index);
                if (tabs.isEmpty()) {
                    if (isIncognitoMode()) {
                        wipeIncognitoAndFinish();
                        return;
                    }
                    createNewTab(UrlClassifier.NTP_URL, true);
                    tabSwitcherOverlay.setVisibility(View.GONE);
                } else {
                    refreshTabSwitcherCards();
                }
            }

            @Override
            public void onNewTab() {
                tabSwitcherOverlay.setVisibility(View.GONE);
                createNewTab(UrlClassifier.NTP_URL, true);
            }

            @Override
            public void onSwitchBrowserMode(boolean targetIncognito) {
                tabSwitcherOverlay.setVisibility(View.GONE);
                if (targetIncognito && !isIncognitoMode()) {
                    Intent i = new Intent(VeloBrowserActivity.this, VeloIncognitoActivity.class);
                    startActivity(i);
                } else if (!targetIncognito && isIncognitoMode()) {
                    Intent i = new Intent(VeloBrowserActivity.this, VeloBrowserActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    startActivity(i);
                }
            }

            @Override
            public void onCloseAllTabs() {
                closeAllTabs();
                tabSwitcherOverlay.setVisibility(View.GONE);
            }

            @Override
            public void onDismissSwitcher() {
                tabSwitcherOverlay.setVisibility(View.GONE);
            }
        });
        tabSwitcherOverlay.setVisibility(View.GONE);
        rootStack.addView(tabSwitcherOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Full-screen Chrome Omnibox Search Overlay
        omniboxOverlay = new ChromeOmniboxOverlay(this, inc, storage, new ChromeOmniboxOverlay.Listener() {
            @Override
            public void onSubmitInput(String rawInput) {
                openUserTypedInput(rawInput);
            }

            @Override
            public void onVoiceSearchRequested() {
                launchVoiceSearch();
            }

            @Override
            public void onDismissOverlay() {
                // Returned to active tab
            }
        });
        omniboxOverlay.setVisibility(View.GONE);
        rootStack.addView(omniboxOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        applyThemeColorsToChrome();
    }

    private void buildFindInPageBar() {
        boolean inc = isIncognitoMode();
        findBar = new LinearLayout(this);
        findBar.setOrientation(LinearLayout.HORIZONTAL);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setMinimumHeight(dp(46));
        findBar.setPadding(dp(12), dp(4), dp(8), dp(4));
        findBar.setVisibility(View.GONE);

        findInput = new EditText(this);
        findInput.setHint("Tìm trong trang");
        findInput.setSingleLine(true);
        findInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        findInput.setBackgroundColor(Color.TRANSPARENT);
        findInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                BrowserTab cur = activeTab();
                if (cur != null && cur.webView != null) {
                    String q = s != null ? s.toString() : "";
                    if (q.isEmpty()) {
                        cur.webView.clearMatches();
                        findCountTv.setText("0/0");
                    } else {
                        cur.webView.findAllAsync(q);
                    }
                }
            }
        });
        findBar.addView(findInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        findCountTv = ChromeTheme.text(this, "0/0", 12.5f, ChromeTheme.textSecondary(this, inc), false);
        findCountTv.setPadding(dp(8), 0, dp(8), 0);
        findBar.addView(findCountTv);

        ImageView prevBtn = new ImageView(this);
        prevBtn.setImageDrawable(VeloIcons.stroke(this, VeloIcons.CHEVRON_UP, 18, ChromeTheme.textPrimary(this, inc)));
        int p = dp(8);
        prevBtn.setPadding(p, p, p, p);
        prevBtn.setContentDescription("Kết quả trước");
        prevBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab cur = activeTab();
                if (cur != null && cur.webView != null) cur.webView.findNext(false);
            }
        });
        findBar.addView(prevBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));

        ImageView nextBtn = new ImageView(this);
        nextBtn.setImageDrawable(VeloIcons.stroke(this, VeloIcons.CHEVRON_DOWN, 18, ChromeTheme.textPrimary(this, inc)));
        nextBtn.setPadding(p, p, p, p);
        nextBtn.setContentDescription("Kết quả tiếp theo");
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab cur = activeTab();
                if (cur != null && cur.webView != null) cur.webView.findNext(true);
            }
        });
        findBar.addView(nextBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));

        ImageView closeFind = new ImageView(this);
        closeFind.setImageDrawable(VeloIcons.stroke(this, VeloIcons.CLOSE, 18, ChromeTheme.textPrimary(this, inc)));
        closeFind.setPadding(p, p, p, p);
        closeFind.setContentDescription("Đóng tìm trong trang");
        closeFind.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeFindInPage();
            }
        });
        findBar.addView(closeFind, new LinearLayout.LayoutParams(dp(36), dp(36)));
    }

    private void applyThemeColorsToChrome() {
        boolean inc = isIncognitoMode();
        boolean dark = ChromeTheme.isDark(this, inc);
        updateSystemBars();

        int pri = ChromeTheme.textPrimary(this, inc);
        int sec = ChromeTheme.textSecondary(this, inc);
        int acc = ChromeTheme.accent(this, inc);

        rootStack.setBackgroundColor(ChromeTheme.bg(this, inc));
        topToolbar.setBackgroundColor(ChromeTheme.toolbarBg(this, inc));
        toolbarBottomDivider.setBackgroundColor(ChromeTheme.divider(this, inc));
        omniboxPill.setBackground(ChromeTheme.ripple(this, ChromeTheme.omniboxBg(this, inc), 20f, dark));

        homeBtn.setImageDrawable(VeloIcons.stroke(this, VeloIcons.HOME, 21, pri));
        homeBtn.setBackground(ChromeTheme.ripple(this, Color.TRANSPARENT, 22f, dark));

        menuBtn.setImageDrawable(VeloIcons.stroke(this, VeloIcons.MORE_VERT, 21, pri));
        menuBtn.setBackground(ChromeTheme.ripple(this, Color.TRANSPARENT, 22f, dark));

        tabCounterBox.setTextColor(pri);
        tabCounterBox.setBackground(ChromeTheme.rounded(this, Color.TRANSPARENT, 5.5f,
                Math.max(2, dp(1.8f)), pri));
        tabCounterBtn.setBackground(ChromeTheme.ripple(this, Color.TRANSPARENT, 22f, dark));

        videoChipBtn.setImageDrawable(VeloIcons.chipLayer(this, VeloIcons.VIDEO, 30, 6,
                acc, ChromeTheme.accentSoft(this, inc)));

        if (loadProgressBar.getProgressDrawable() != null) {
            loadProgressBar.getProgressDrawable().setColorFilter(acc, PorterDuff.Mode.SRC_IN);
        }

        findBar.setBackgroundColor(ChromeTheme.surface(this, inc));
        findInput.setTextColor(pri);
        findInput.setHintTextColor(sec);

        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.applyTheme(inc);
        }
        if (ntpView != null) {
            ntpView.rebuild();
        }
        if (omniboxOverlay != null) {
            omniboxOverlay.applyTheme();
        }
        if (tabSwitcherOverlay != null) {
            tabSwitcherOverlay.applyTheme();
        }
        refreshToolbarForActiveTab();
    }

    private void updateSystemBars() {
        boolean inc = isIncognitoMode();
        boolean dark = ChromeTheme.isDark(this, inc);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        int barColor = ChromeTheme.toolbarBg(this, inc);
        w.setStatusBarColor(barColor);
        w.setNavigationBarColor(ChromeTheme.bg(this, inc));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int flags = w.getDecorView().getSystemUiVisibility();
            if (dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private void restoreOrInitTabs(Intent launchIntent) {
        String incomingUrl = extractIntentUrl(launchIntent);
        if (!isIncognitoMode()) {
            List<BrowserStorage.TabState> saved = storage.loadTabs();
            for (BrowserStorage.TabState st : saved) {
                tabs.add(new BrowserTab(st.id, st.url, st.title, VeloConfig.isDesktopDefault(this)));
            }
        }
        if (tabs.isEmpty()) {
            tabs.add(new BrowserTab(null,
                    !TextUtils.isEmpty(incomingUrl) ? incomingUrl : UrlClassifier.NTP_URL,
                    "", VeloConfig.isDesktopDefault(this)));
            activeTabIndex = 0;
        } else if (!TextUtils.isEmpty(incomingUrl)) {
            tabs.add(new BrowserTab(null, incomingUrl, "", VeloConfig.isDesktopDefault(this)));
            activeTabIndex = tabs.size() - 1;
        } else {
            activeTabIndex = tabs.size() - 1;
        }
        switchToTab(activeTabIndex);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && ACTION_ENTER_PIP.equals(intent.getAction())) {
            BrowserTab cur = activeTab();
            VeloVideoBridge.enterVideoOnlyPip(this, cur != null ? cur.webView : null, activeCustomVideoView, false);
            return;
        }
        String incoming = extractIntentUrl(intent);
        if (!TextUtils.isEmpty(incoming)) {
            if (incoming.startsWith("velo://shields") || incoming.startsWith("velo://dns")) {
                openUrlInCurrentTab(incoming);
            } else {
                createNewTab(incoming, true);
            }
        }
    }

    private String extractIntentUrl(Intent intent) {
        if (intent == null) {
            return null;
        }
        String explicit = intent.getStringExtra(EXTRA_INITIAL_URL);
        if (!TextUtils.isEmpty(explicit)) {
            return UrlClassifier.resolveInput(explicit, VeloConfig.getSearchTemplate(this));
        }
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            return UrlClassifier.resolveInput(intent.getDataString(), VeloConfig.getSearchTemplate(this));
        }
        if (Intent.ACTION_WEB_SEARCH.equals(action)) {
            String q = intent.getStringExtra("query");
            if (!TextUtils.isEmpty(q)) {
                return UrlClassifier.resolveInput(q, VeloConfig.getSearchTemplate(this));
            }
        }
        if (Intent.ACTION_SEND.equals(action)) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (!TextUtils.isEmpty(shared)) {
                return UrlClassifier.resolveInput(shared, VeloConfig.getSearchTemplate(this));
            }
        }
        return null;
    }

    private BrowserTab activeTab() {
        if (tabs.isEmpty()) {
            return null;
        }
        if (activeTabIndex < 0 || activeTabIndex >= tabs.size()) {
            activeTabIndex = Math.max(0, tabs.size() - 1);
        }
        return tabs.get(activeTabIndex);
    }

    private void createNewTab(String initialUrl, boolean selectImmediately) {
        String target = TextUtils.isEmpty(initialUrl) ? UrlClassifier.NTP_URL : initialUrl;
        BrowserTab tab = new BrowserTab(null, target, "", VeloConfig.isDesktopDefault(this));
        tabs.add(tab);
        persistNormalTabs();
        if (selectImmediately) {
            switchToTab(tabs.size() - 1);
        } else {
            refreshToolbarForActiveTab();
        }
    }

    private void switchToTab(int index) {
        if (tabs.isEmpty()) {
            return;
        }
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setRefreshing(false);
        }
        captureActiveTabThumbnail();
        activeTabIndex = Math.max(0, Math.min(index, tabs.size() - 1));
        BrowserTab cur = tabs.get(activeTabIndex);
        cur.lastUsedSeq = ++tabAccessClock;
        resumeWebViewTimersIfFrozen();

        for (int i = 0; i < viewportContainer.getChildCount(); i++) {
            View child = viewportContainer.getChildAt(i);
            if (child instanceof WebView) {
                WebView childWv = (WebView) child;
                childWv.setVisibility(View.GONE);
                if (childWv != cur.webView && !VeloVideoBridge.shouldKeepWebViewAwake(this, childWv)) {
                    childWv.onPause();
                }
            }
        }

        if (cur.isNtp()) {
            ntpView.rebuild();
            ntpView.setVisibility(View.VISIBLE);
        } else {
            ntpView.setVisibility(View.GONE);
            WebView wv = ensureWebView(cur);
            if (wv.getParent() == null) {
                viewportContainer.addView(wv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            wv.onResume();
            wv.setVisibility(View.VISIBLE);
            if (TextUtils.isEmpty(wv.getUrl())) {
                wv.loadUrl(cur.url);
            }
        }
        hibernateExcessBackgroundTabs();
        refreshToolbarForActiveTab();
    }

    private void closeTabAt(int index) {
        if (index < 0 || index >= tabs.size()) {
            return;
        }
        BrowserTab removed = tabs.remove(index);
        destroyTabWebView(removed);
        if (removed.thumbnail != null && !removed.thumbnail.isRecycled()) {
            removed.thumbnail.recycle();
        }
        if (activeTabIndex >= tabs.size()) {
            activeTabIndex = Math.max(0, tabs.size() - 1);
        }
        persistNormalTabs();
        if (!tabs.isEmpty()) {
            switchToTab(activeTabIndex);
        }
    }

    private void closeAllTabs() {
        for (BrowserTab t : tabs) {
            destroyTabWebView(t);
        }
        tabs.clear();
        persistNormalTabs();
        if (isIncognitoMode()) {
            wipeIncognitoAndFinish();
        } else {
            createNewTab(UrlClassifier.NTP_URL, true);
        }
    }

    protected void wipeIncognitoAndFinish() {
        finish();
    }

    private void destroyTabWebView(BrowserTab tab) {
        if (tab != null && tab.webView != null) {
            WebView wv = tab.webView;
            tab.webView = null;
            if (wv.getParent() instanceof ViewGroup) {
                ((ViewGroup) wv.getParent()).removeView(wv);
            }
            wv.stopLoading();
            wv.loadUrl("about:blank");
            wv.destroy();
        }
    }

    private void captureActiveTabThumbnail() {
        BrowserTab cur = activeTab();
        if (cur == null) {
            return;
        }
        View source = cur.isNtp() ? ntpView : cur.webView;
        if (source == null || source.getWidth() < 32 || source.getHeight() < 32) {
            return;
        }
        try {
            int tw = 270;
            int th = 338;
            Bitmap bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(bmp);
            float scale = (float) tw / (float) source.getWidth();
            canvas.scale(scale, scale);
            source.draw(canvas);
            if (cur.thumbnail != null && !cur.thumbnail.isRecycled()) {
                cur.thumbnail.recycle();
            }
            cur.thumbnail = bmp;
        } catch (RuntimeException e) {
            VeloLog.w(TAG, "Thumbnail capture skipped", e);
        }
    }

    private void showTabSwitcher() {
        captureActiveTabThumbnail();
        refreshTabSwitcherCards();
        tabSwitcherOverlay.setVisibility(View.VISIBLE);
    }

    private void refreshTabSwitcherCards() {
        List<ChromeTabSwitcherView.TabCardModel> cards = new ArrayList<ChromeTabSwitcherView.TabCardModel>(tabs.size());
        for (int i = 0; i < tabs.size(); i++) {
            BrowserTab t = tabs.get(i);
            cards.add(new ChromeTabSwitcherView.TabCardModel(i, t.title, t.url, t.thumbnail, i == activeTabIndex));
        }
        tabSwitcherOverlay.renderTabs(cards);
    }

    private void showTabQuickMenu() {
        String[] opts = isIncognitoMode()
                ? new String[]{"Tab ẩn danh mới", "Đóng tab hiện tại", "Đóng tất cả tab ẩn danh"}
                : new String[]{"Tab mới", "Tab ẩn danh mới", "Đóng tab hiện tại"};
        new AlertDialog.Builder(this)
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (isIncognitoMode()) {
                            if (which == 0) createNewTab(UrlClassifier.NTP_URL, true);
                            else if (which == 1) closeCurrentOrReset();
                            else closeAllTabs();
                        } else {
                            if (which == 0) createNewTab(UrlClassifier.NTP_URL, true);
                            else if (which == 1) startActivity(new Intent(VeloBrowserActivity.this, VeloIncognitoActivity.class));
                            else closeCurrentOrReset();
                        }
                    }
                })
                .show();
    }

    private void closeCurrentOrReset() {
        closeTabAt(activeTabIndex);
        if (tabs.isEmpty()) {
            if (isIncognitoMode()) wipeIncognitoAndFinish();
            else createNewTab(UrlClassifier.NTP_URL, true);
        }
    }

    private void openOmniboxEditor() {
        BrowserTab cur = activeTab();
        omniboxOverlay.show(cur != null ? cur.url : "");
    }

    private void openChromeOverflowMenu() {
        final BrowserTab cur = activeTab();
        boolean canFwd = cur != null && !cur.isNtp() && cur.webView != null && cur.webView.canGoForward();
        boolean bookmarked = cur != null && !cur.isNtp() && storage.isBookmarked(cur.url);
        boolean loading = cur != null && cur.loading;
        boolean desktop = cur != null && cur.desktopMode;

        ChromeOverflowMenu.show(this, menuBtn, isIncognitoMode(),
                canFwd, bookmarked, loading, desktop, BraveShieldsEngine.getTotalBlockedCount(),
                new ChromeOverflowMenu.Callback() {
                    @Override
                    public void onMenuAction(int actionId) {
                        handleOverflowAction(actionId);
                    }
                });
    }

    private void handleOverflowAction(int actionId) {
        final BrowserTab cur = activeTab();
        switch (actionId) {
            case ChromeOverflowMenu.ACTION_FORWARD:
                if (cur != null && cur.webView != null && cur.webView.canGoForward()) {
                    cur.webView.goForward();
                }
                break;
            case ChromeOverflowMenu.ACTION_TOGGLE_BOOKMARK:
                if (cur != null && !cur.isNtp()) {
                    boolean added = storage.toggleBookmark(cur.title, cur.url);
                    Toast.makeText(this, added ? "Đã lưu vào dấu trang" : "Đã xóa khỏi dấu trang", Toast.LENGTH_SHORT).show();
                }
                break;
            case ChromeOverflowMenu.ACTION_DOWNLOADS:
                ChromeSheets.showDownloadsSheet(this, isIncognitoMode(), storage);
                break;
            case ChromeOverflowMenu.ACTION_SITE_INFO:
                ChromeSheets.showSiteInfoSheet(this, cur != null ? cur.url : "", isIncognitoMode(), this);
                break;
            case ChromeOverflowMenu.ACTION_RELOAD_OR_STOP:
                if (cur != null && cur.webView != null && !cur.isNtp()) {
                    if (cur.loading) cur.webView.stopLoading();
                    else cur.webView.reload();
                } else if (cur != null && cur.isNtp()) {
                    ntpView.rebuild();
                }
                break;
            case ChromeOverflowMenu.ACTION_NEW_TAB:
                if (isIncognitoMode()) {
                    Intent norm = new Intent(this, VeloBrowserActivity.class);
                    norm.putExtra(EXTRA_INITIAL_URL, UrlClassifier.NTP_URL);
                    startActivity(norm);
                } else {
                    createNewTab(UrlClassifier.NTP_URL, true);
                }
                break;
            case ChromeOverflowMenu.ACTION_NEW_INCOGNITO_TAB:
                if (isIncognitoMode()) {
                    createNewTab(UrlClassifier.NTP_URL, true);
                } else {
                    startActivity(new Intent(this, VeloIncognitoActivity.class));
                }
                break;
            case ChromeOverflowMenu.ACTION_HISTORY:
                ChromeSheets.showHistorySheet(this, isIncognitoMode(), storage, this);
                break;
            case ChromeOverflowMenu.ACTION_BOOKMARKS:
                ChromeSheets.showBookmarksSheet(this, isIncognitoMode(), storage, this);
                break;
            case ChromeOverflowMenu.ACTION_FIND_IN_PAGE:
                openFindInPage();
                break;
            case ChromeOverflowMenu.ACTION_TOGGLE_DESKTOP:
                if (cur != null) {
                    cur.desktopMode = !cur.desktopMode;
                    if (cur.webView != null) {
                        applyDesktopUserAgent(cur);
                        if (!cur.isNtp()) cur.webView.reload();
                    }
                }
                break;
            case ChromeOverflowMenu.ACTION_SHIELDS:
                VeloShieldsActivity.launch(this, !isIncognitoMode() && cur != null && !cur.isNtp() ? cur.url : null);
                break;
            case ChromeOverflowMenu.ACTION_SECURE_DNS:
                VeloSecureDnsActivity.launch(this);
                break;
            case ChromeOverflowMenu.ACTION_SETTINGS:
                VeloSettingsActivity.launch(this, isIncognitoMode(),
                        cur != null && !cur.isNtp() ? cur.url : null);
                break;
            default:
                break;
        }
    }

    private void openFindInPage() {
        BrowserTab cur = activeTab();
        if (cur == null || cur.isNtp() || cur.webView == null) {
            Toast.makeText(this, "Mở một trang web trước khi tìm kiếm", Toast.LENGTH_SHORT).show();
            return;
        }
        findBar.setVisibility(View.VISIBLE);
        findInput.setText("");
        findInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void closeFindInPage() {
        findBar.setVisibility(View.GONE);
        BrowserTab cur = activeTab();
        if (cur != null && cur.webView != null) {
            cur.webView.clearMatches();
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(findInput.getWindowToken(), 0);
        }
    }

    private boolean isHostAllowedCleartext(String urlOrHost) {
        if (UrlClassifier.isLoopbackUrl(urlOrHost)) {
            return true;
        }
        String host = UrlClassifier.extractHost(urlOrHost);
        if (host.isEmpty()) {
            return false;
        }
        String clean = host.startsWith("www.") && host.length() > 4 ? host.substring(4) : host;
        return httpAllowedHosts.contains(host) || httpAllowedHosts.contains(clean);
    }

    private void allowCleartextForHost(String urlOrHost) {
        String host = UrlClassifier.extractHost(urlOrHost);
        if (!host.isEmpty()) {
            httpAllowedHosts.add(host);
            if (host.startsWith("www.") && host.length() > 4) {
                httpAllowedHosts.add(host.substring(4));
            }
        }
    }

    private void openUserTypedInput(String rawInput) {
        String trimmed = rawInput != null ? rawInput.trim() : "";
        boolean explicitHttps = trimmed.regionMatches(true, 0, "https://", 0, 8);
        String resolved = UrlClassifier.resolveInput(trimmed, VeloConfig.getSearchTemplate(this));
        openUrlInternal(resolved, !explicitHttps);
    }

    @Override
    public void openUrlInCurrentTab(String rawUrl) {
        boolean explicitHttps = rawUrl != null && rawUrl.trim().regionMatches(true, 0, "https://", 0, 8);
        openUrlInternal(rawUrl, !explicitHttps);
    }

    private void openUrlInternal(String rawUrl, boolean allowHttpFallbackOnTlsFailure) {
        BrowserTab cur = activeTab();
        if (cur == null) {
            createNewTab(rawUrl, true);
            return;
        }
        String url = TextUtils.isEmpty(rawUrl) ? UrlClassifier.NTP_URL : rawUrl;
        if (url.startsWith("velo://shields")) {
            VeloShieldsActivity.launch(this, !isIncognitoMode() && !cur.isNtp() ? cur.url : null);
            return;
        }
        if (url.startsWith("velo://dns")) {
            VeloSecureDnsActivity.launch(this);
            return;
        }
        if (url.startsWith("velo://newtab")) {
            if (swipeRefreshLayout != null) {
                swipeRefreshLayout.setRefreshing(false);
            }
            cur.url = UrlClassifier.NTP_URL;
            cur.title = "";
            cur.loading = false;
            cur.pendingHttpUpgradeHost = null;
            if (cur.webView != null) {
                cur.webView.stopLoading();
                VeloVideoBridge.onMainFrameNavigation(cur.webView, "about:blank");
                cur.webView.loadUrl("about:blank");
                cur.webView.onPause();
                cur.webView.setVisibility(View.GONE);
            }
            ntpView.rebuild();
            ntpView.setVisibility(View.VISIBLE);
            persistNormalTabs();
            refreshToolbarForActiveTab();
            return;
        }

        if (url.regionMatches(true, 0, "http://", 0, 7)) {
            if (isHostAllowedCleartext(url)) {
                cur.pendingHttpUpgradeHost = null;
                cur.url = url;
            } else {
                cur.pendingHttpUpgradeHost = UrlClassifier.extractHost(url);
                cur.url = UrlClassifier.upgradeExternalHttpToHttps(url);
            }
        } else if (allowHttpFallbackOnTlsFailure && url.regionMatches(true, 0, "https://", 0, 8)
                && !isHostAllowedCleartext(url)) {
            cur.pendingHttpUpgradeHost = UrlClassifier.extractHost(url);
            cur.url = url;
        } else if (url.regionMatches(true, 0, "https://", 0, 8) && isHostAllowedCleartext(url) && allowHttpFallbackOnTlsFailure) {
            cur.pendingHttpUpgradeHost = null;
            cur.url = UrlClassifier.toHttpFallbackUrl(url);
        } else {
            cur.pendingHttpUpgradeHost = null;
            cur.url = url;
        }
        ntpView.setVisibility(View.GONE);
        WebView wv = ensureWebView(cur);
        if (wv.getParent() == null) {
            viewportContainer.addView(wv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        wv.onResume();
        wv.setVisibility(View.VISIBLE);
        VeloVideoBridge.onMainFrameNavigation(wv, cur.url);
        wv.loadUrl(cur.url);
        persistNormalTabs();
        refreshToolbarForActiveTab();
    }

    @Override
    public void openUrlInNewTab(String url, boolean incognitoTarget) {
        if (incognitoTarget && !isIncognitoMode()) {
            Intent i = new Intent(this, VeloIncognitoActivity.class);
            i.putExtra(EXTRA_INITIAL_URL, url);
            startActivity(i);
            return;
        }
        createNewTab(url, true);
    }

    @Override
    public void reloadCurrentTab() {
        BrowserTab cur = activeTab();
        if (cur != null && cur.webView != null && !cur.isNtp()) {
            cur.webView.reload();
        }
    }

    @Override
    public void clearAllWebViewCaches() {
        for (BrowserTab t : tabs) {
            if (t.webView != null) {
                t.webView.clearCache(true);
                t.webView.clearHistory();
                t.webView.clearFormData();
            }
        }
        ntpView.rebuild();
    }

    @Override
    public void onThemeChanged() {
        applyThemeColorsToChrome();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView ensureWebView(final BrowserTab tab) {
        if (tab.webView != null) {
            return tab.webView;
        }
        final boolean inc = isIncognitoMode();
        final WebView wv = new WebView(this) {
            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                if (visibility != View.VISIBLE && VeloVideoBridge.shouldKeepWebViewAwake(getContext(), this)) {
                    super.onWindowVisibilityChanged(View.VISIBLE);
                    return;
                }
                super.onWindowVisibilityChanged(visibility);
            }
        };
        tab.webView = wv;

        WebSettings s = wv.getSettings();
        tab.defaultMobileUa = UrlClassifier.buildCleanMobileUserAgent(s.getUserAgentString());
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(!inc || Build.VERSION.SDK_INT >= Build.VERSION_CODES.P);
        s.setDatabaseEnabled(!inc);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (inc) {
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);
            s.setSaveFormData(false);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                CookieManager.getInstance().setAcceptCookie(false);
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false);
        } else {
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            s.setAlgorithmicDarkeningAllowed(ChromeTheme.isDark(this, inc));
        }
        applyDesktopUserAgent(tab);

        VeloVideoBridge.attachToWebView(wv, this);
        wv.addJavascriptInterface(new BlobDownloadBridge(), "__veloBlobDl");

        wv.setFindListener(new WebView.FindListener() {
            @Override
            public void onFindResultReceived(int activeMatchOrdinal, int numberOfMatches, boolean isDoneCounting) {
                if (numberOfMatches == 0) {
                    findCountTv.setText("0/0");
                } else {
                    findCountTv.setText((activeMatchOrdinal + 1) + "/" + numberOfMatches);
                }
            }
        });

        wv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                WebView.HitTestResult hit = wv.getHitTestResult();
                if (hit != null && hit.getType() != WebView.HitTestResult.UNKNOWN_TYPE
                        && hit.getType() != WebView.HitTestResult.EDIT_TEXT_TYPE) {
                    ChromeSheets.resolveLinkHrefThenShowMenu(
                            VeloBrowserActivity.this, wv, hit, inc, VeloBrowserActivity.this);
                    return true;
                }
                return false;
            }
        });

        wv.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimeType, long contentLength) {
                enqueueStandardDownload(wv, url, userAgent, contentDisposition, mimeType, contentLength, tab.url);
            }
        });

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) {
                    return null;
                }
                String pageUrl = tab.url;
                if (BraveShieldsEngine.shouldBlockRequest(request, pageUrl)) {
                    return BraveShieldsEngine.createBlockedResponse(request);
                }
                VeloVideoBridge.onResourceRequest(view, request, pageUrl);
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) {
                    return false;
                }
                String target = request.getUrl().toString();
                if (target.startsWith("velo://")) {
                    openUrlInCurrentTab(target);
                    return true;
                }
                if (target.startsWith("http://") && !isHostAllowedCleartext(target)) {
                    if (UrlClassifier.shouldFallbackToHttpsNotice(tab.pendingHttpUpgradeHost, target)) {
                        tab.pendingHttpUpgradeHost = null;
                        allowCleartextForHost(target);
                        return false;
                    }
                    tab.pendingHttpUpgradeHost = UrlClassifier.extractHost(target);
                    String upgraded = UrlClassifier.upgradeExternalHttpToHttps(target);
                    view.loadUrl(upgraded);
                    return true;
                }
                if (!target.startsWith("https://") && !target.startsWith("http://")
                        && !target.startsWith("about:") && !target.startsWith("blob:")
                        && !target.startsWith("data:")) {
                    handleExternalScheme(view, target);
                    return true;
                }
                if (VeloConfig.isBraveCleanUrlsEnabled(VeloBrowserActivity.this) && request.isForMainFrame()) {
                    String cleaned = BraveShieldsMatcher.cleanTrackingUrl(target);
                    if (!cleaned.equals(target)) {
                        view.loadUrl(cleaned);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tab.loading = true;
                if (!TextUtils.isEmpty(url) && !url.startsWith("data:")) {
                    tab.url = url;
                    BraveShieldsEngine.setLastActivePageUrl(url);
                    VeloVideoBridge.onMainFrameNavigation(view, url);
                }
                if (tab == activeTab()) {
                    loadProgressBar.setProgress(12);
                    loadProgressBar.setVisibility(View.VISIBLE);
                    refreshToolbarForActiveTab();
                }
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (!TextUtils.isEmpty(url) && !url.startsWith("about:") && !url.startsWith("data:")) {
                    tab.url = url;
                    injectShieldsAndMediaScripts(view, url);
                    if (tab == activeTab()) {
                        refreshToolbarForActiveTab();
                    }
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                tab.loading = false;
                if (!TextUtils.isEmpty(url) && !url.startsWith("about:") && !url.startsWith("data:")) {
                    if (url.startsWith("https://")) {
                        tab.pendingHttpUpgradeHost = null;
                    }
                    tab.url = url;
                    if (!TextUtils.isEmpty(view.getTitle())) {
                        tab.title = view.getTitle();
                    }
                    storage.recordHistory(tab.title, url, System.currentTimeMillis(), inc);
                    persistNormalTabs();
                    injectShieldsAndMediaScripts(view, url);
                }
                if (tab == activeTab()) {
                    loadProgressBar.setVisibility(View.GONE);
                    if (swipeRefreshLayout != null) {
                        swipeRefreshLayout.setRefreshing(false);
                    }
                    refreshToolbarForActiveTab();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    if (tab == activeTab() && swipeRefreshLayout != null) {
                        swipeRefreshLayout.setRefreshing(false);
                    }
                    String failing = request.getUrl() != null ? request.getUrl().toString() : "";
                    int errCode = error != null ? error.getErrorCode() : 0;
                    boolean dnsOrOffline = errCode == WebViewClient.ERROR_HOST_LOOKUP;
                    if (!dnsOrOffline && failing.startsWith("https://")
                            && UrlClassifier.shouldFallbackToHttpsNotice(tab.pendingHttpUpgradeHost, failing)) {
                        tab.pendingHttpUpgradeHost = null;
                        allowCleartextForHost(failing);
                        String httpUrl = UrlClassifier.toHttpFallbackUrl(failing);
                        tab.url = httpUrl;
                        view.loadUrl(httpUrl);
                    }
                }
            }

            @Override
            public void onReceivedSslError(final WebView view, final SslErrorHandler handler, SslError error) {
                String failing = (error != null && !TextUtils.isEmpty(error.getUrl())) ? error.getUrl() : tab.url;
                if (UrlClassifier.shouldFallbackToHttpsNotice(tab.pendingHttpUpgradeHost, failing)) {
                    if (handler != null) {
                        handler.cancel();
                    }
                    tab.pendingHttpUpgradeHost = null;
                    allowCleartextForHost(failing);
                    String httpUrl = UrlClassifier.toHttpFallbackUrl(failing);
                    tab.url = httpUrl;
                    view.loadUrl(httpUrl);
                    return;
                }
                if (handler == null) {
                    return;
                }
                String sslHost = UrlClassifier.extractHost(failing);
                String pageHost = UrlClassifier.extractHost(tab.url);
                if (isFinishing() || (!sslHost.isEmpty() && !pageHost.isEmpty() && !BraveShieldsMatcher.isSameSite(sslHost, pageHost))) {
                    handler.cancel();
                    return;
                }
                new AlertDialog.Builder(VeloBrowserActivity.this)
                        .setTitle("Chứng chỉ bảo mật chưa xác thực")
                        .setMessage("Chứng chỉ HTTPS của " + UrlClassifier.formatDisplayHost(failing)
                                + " không hợp lệ hoặc tự ký. Bạn có muốn quay lại an toàn?")
                        .setPositiveButton("Quay lại an toàn", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                handler.cancel();
                            }
                        })
                        .setNegativeButton("Vẫn tiếp tục", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                handler.proceed();
                            }
                        })
                        .setOnCancelListener(new DialogInterface.OnCancelListener() {
                            @Override
                            public void onCancel(DialogInterface d) {
                                handler.cancel();
                            }
                        })
                        .show();
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (tab == activeTab()) {
                    if (newProgress >= 100) {
                        loadProgressBar.setVisibility(View.GONE);
                        if (swipeRefreshLayout != null && swipeRefreshLayout.isRefreshing()) {
                            swipeRefreshLayout.setRefreshing(false);
                        }
                    } else {
                        if (loadProgressBar.getVisibility() != View.VISIBLE) {
                            loadProgressBar.setVisibility(View.VISIBLE);
                        }
                        loadProgressBar.setProgress(Math.max(10, newProgress));
                    }
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (!TextUtils.isEmpty(title) && !"about:blank".equals(title)) {
                    tab.title = title;
                    persistNormalTabs();
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, final boolean isUserGesture, Message resultMsg) {
                if (resultMsg == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) {
                    return false;
                }
                WebView.HitTestResult hit = view.getHitTestResult();
                int hitType = hit != null ? hit.getType() : WebView.HitTestResult.UNKNOWN_TYPE;
                String extra = (hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE
                        || hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) ? hit.getExtra() : null;
                if (!TextUtils.isEmpty(extra)) {
                    String pageHost = UrlClassifier.extractHost(tab.url);
                    String destHost = UrlClassifier.extractHost(extra);
                    boolean sameSite = !pageHost.isEmpty() && !destHost.isEmpty()
                            && BraveShieldsMatcher.isSameSite(pageHost, destHost);
                    if ((!isUserGesture && !sameSite) || (!sameSite && BraveShieldsEngine.shouldBlockPopup(extra, tab.url))) {
                        return false;
                    }
                    createNewTab(extra, true);
                    return false;
                }
                final WebView transportWv = new WebView(VeloBrowserActivity.this);
                final java.util.concurrent.atomic.AtomicBoolean handled = new java.util.concurrent.atomic.AtomicBoolean(false);
                transportWv.setWebViewClient(new WebViewClient() {
                    private void routePopupUrl(String u) {
                        if (!handled.compareAndSet(false, true)) {
                            return;
                        }
                        transportWv.stopLoading();
                        transportWv.destroy();
                        if (TextUtils.isEmpty(u) || "about:blank".equals(u)) {
                            return;
                        }
                        String pageHost = UrlClassifier.extractHost(tab.url);
                        String destHost = UrlClassifier.extractHost(u);
                        boolean sameSite = !pageHost.isEmpty() && !destHost.isEmpty()
                                && BraveShieldsMatcher.isSameSite(pageHost, destHost);
                        if (!isUserGesture && !sameSite) {
                            return;
                        }
                        if (!sameSite && BraveShieldsEngine.shouldBlockPopup(u, tab.url)) {
                            return;
                        }
                        createNewTab(u, true);
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        String u = (req != null && req.getUrl() != null) ? req.getUrl().toString() : null;
                        if (!TextUtils.isEmpty(u) && !"about:blank".equals(u)) {
                            routePopupUrl(u);
                        }
                        return true;
                    }

                    @Override
                    public void onPageStarted(WebView v, String url, Bitmap favicon) {
                        if (!TextUtils.isEmpty(url) && !"about:blank".equals(url)) {
                            routePopupUrl(url);
                        }
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(transportWv);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (activeCustomVideoView != null) {
                    if (callback != null) callback.onCustomViewHidden();
                    return;
                }
                activeCustomVideoView = view;
                activeCustomVideoCallback = callback;
                fullscreenVideoContainer.removeAllViews();
                fullscreenVideoContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenVideoContainer.setVisibility(View.VISIBLE);
                mainChromeColumn.setVisibility(View.GONE);
                applyFullscreenVideoSystemBars();
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                VeloVideoBridge.syncBrowserPipState(VeloBrowserActivity.this, tab.webView, activeCustomVideoView);
            }

            @Override
            public void onHideCustomView() {
                if (activeCustomVideoView == null) {
                    return;
                }
                fullscreenVideoContainer.removeAllViews();
                fullscreenVideoContainer.setVisibility(View.GONE);
                activeCustomVideoView = null;
                if (activeCustomVideoCallback != null) {
                    activeCustomVideoCallback.onCustomViewHidden();
                    activeCustomVideoCallback = null;
                }
                if (pipSessionFromFullscreen || isInPipCompat()) {
                    // Chromium WebView exits CustomView when shrinking into the OS PiP window;
                    // reveal viewportContainer (with toolbar hidden and __veloEnterOsPip active) so pure video continues!
                    mainChromeColumn.setVisibility(View.VISIBLE);
                    topToolbar.setVisibility(View.GONE);
                    toolbarBottomDivider.setVisibility(View.GONE);
                    loadProgressBar.setVisibility(View.GONE);
                    findBar.setVisibility(View.GONE);
                    rootStack.setBackgroundColor(Color.BLACK);
                    viewportContainer.setBackgroundColor(Color.BLACK);
                    viewportContainer.setPadding(0, 0, 0, 0);
                    if (tab.webView != null) {
                        tab.webView.onResume();
                        tab.webView.evaluateJavascript(
                                "if(window.__veloSetFsPipClean)window.__veloSetFsPipClean(true,true);", null);
                    }
                } else {
                    VeloVideoBridge.syncBrowserPipState(VeloBrowserActivity.this, tab.webView, null);
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                    mainChromeColumn.setVisibility(View.VISIBLE);
                    updateSystemBars();
                }
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback,
                                             FileChooserParams fileChooserParams) {
                if (pendingFileCallback != null) {
                    pendingFileCallback.onReceiveValue(null);
                }
                pendingFileCallback = filePathCallback;
                try {
                    Intent chooser = fileChooserParams != null
                            ? fileChooserParams.createIntent()
                            : new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(chooser, REQ_FILE_CHOOSER);
                    return true;
                } catch (ActivityNotFoundException e) {
                    VeloLog.w(TAG, "File chooser unavailable", e);
                    pendingFileCallback = null;
                    return false;
                }
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(final String origin,
                                                           final GeolocationPermissions.Callback callback) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        && checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION") != PackageManager.PERMISSION_GRANTED) {
                    if (callback != null) {
                        callback.invoke(origin, false, false);
                    }
                    return;
                }
                new AlertDialog.Builder(VeloBrowserActivity.this)
                        .setTitle("Quyền truy cập vị trí")
                        .setMessage("Cho phép " + UrlClassifier.formatDisplayHost(origin) + " truy cập vị trí của bạn?")
                        .setPositiveButton("Cho phép", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                callback.invoke(origin, true, false);
                            }
                        })
                        .setNegativeButton("Từ chối", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                callback.invoke(origin, false, false);
                            }
                        })
                        .show();
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                if (request == null) {
                    return;
                }
                String[] res = request.getResources();
                if (res == null || res.length == 0) {
                    request.deny();
                    return;
                }
                final List<String> drmOnly = new ArrayList<String>(1);
                boolean needsMic = false;
                for (String r : res) {
                    if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(r)) {
                        drmOnly.add(r);
                    } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                        needsMic = true;
                    }
                }
                if (!needsMic && !drmOnly.isEmpty() && drmOnly.size() == res.length) {
                    request.grant(drmOnly.toArray(new String[0]));
                    return;
                }
                if (needsMic && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                        || checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED)) {
                    String host = request.getOrigin() != null ? UrlClassifier.formatDisplayHost(request.getOrigin().toString()) : "";
                    new AlertDialog.Builder(VeloBrowserActivity.this)
                            .setTitle("Quyền sử dụng micro")
                            .setMessage("Cho phép " + host + " sử dụng micro?")
                            .setPositiveButton("Cho phép", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    List<String> granted = new ArrayList<String>(drmOnly);
                                    granted.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
                                    request.grant(granted.toArray(new String[0]));
                                }
                            })
                            .setNegativeButton("Từ chối", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    if (!drmOnly.isEmpty()) {
                                        request.grant(drmOnly.toArray(new String[0]));
                                    } else {
                                        request.deny();
                                    }
                                }
                            })
                            .show();
                    return;
                }
                if (!drmOnly.isEmpty()) {
                    request.grant(drmOnly.toArray(new String[0]));
                } else {
                    request.deny();
                }
            }
        });

        return wv;
    }

    private void applyDesktopUserAgent(BrowserTab tab) {
        if (tab.webView == null) {
            return;
        }
        WebSettings s = tab.webView.getSettings();
        s.setUserAgentString(tab.desktopMode ? DESKTOP_UA : tab.defaultMobileUa);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
    }

    private void injectShieldsAndMediaScripts(WebView view, String url) {
        String b64 = BraveShieldsEngine.getCosmeticCssBase64(url);
        if (!TextUtils.isEmpty(b64)) {
            String cssInjector = "(function(){if(window.__veloCosmApplied)return;window.__veloCosmApplied=true;"
                    + "var css=atob('" + b64 + "');var ok=false;"
                    + "try{if(window.CSSStyleSheet&&document.adoptedStyleSheets!==undefined){"
                    + "var sh=new CSSStyleSheet();sh.replaceSync(css);"
                    + "document.adoptedStyleSheets=document.adoptedStyleSheets.concat([sh]);ok=true;}}catch(e){}"
                    + "if(!ok){var root=document.head||document.documentElement;if(!root)return;"
                    + "var s=document.createElement('style');s.id='__velo_cosmetic';s.textContent=css;"
                    + "root.appendChild(s);}})();";
            view.evaluateJavascript(cssInjector, null);
        }
        String mediaJs = VeloVideoBridge.buildInjectedScriptForWebView(this, view);
        if (!TextUtils.isEmpty(mediaJs)) {
            view.evaluateJavascript(mediaJs, null);
        }
    }

    private final Map<String, String> pendingBlobTokens = new ConcurrentHashMap<String, String>();

    private final class BlobDownloadBridge {
        @JavascriptInterface
        public void onBlobData(final String oneShotToken, final String dataUri) {
            final String fileName = oneShotToken != null ? pendingBlobTokens.remove(oneShotToken) : null;
            if (fileName == null) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    saveDataUriDownload(VeloBrowserActivity.this, dataUri, fileName, isIncognitoMode());
                }
            });
        }
    }

    public static void saveDataUriDownload(Context ctx, String dataUri, String suggestedName, boolean incognito) {
        BrowserStorage.DecodedDataUri decoded = BrowserStorage.decodeDataUri(dataUri);
        if (ctx == null || decoded == null) {
            if (ctx != null) {
                Toast.makeText(ctx, "Không thể giải mã tệp tải xuống", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        String base = (suggestedName != null && !suggestedName.trim().isEmpty())
                ? suggestedName.trim().replaceAll("[\\\\/:*?\"<>|\\s]+", "_")
                : ("velo_download_" + (System.currentTimeMillis() % 100000));
        if (!base.toLowerCase(java.util.Locale.ROOT).endsWith(decoded.extension)) {
            base = base + decoded.extension;
        }
        try {
            String savedUriStr = "";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, base);
                cv.put(MediaStore.Downloads.MIME_TYPE, decoded.mimeType);
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri outUri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (outUri != null) {
                    try (OutputStream os = ctx.getContentResolver().openOutputStream(outUri)) {
                        if (os != null) {
                            os.write(decoded.bytes);
                        }
                    }
                    savedUriStr = outUri.toString();
                } else {
                    savedUriStr = writeAppDownloadFile(ctx, base, decoded.bytes).getAbsolutePath();
                }
            } else {
                savedUriStr = writeAppDownloadFile(ctx, base, decoded.bytes).getAbsolutePath();
            }
            new BrowserStorage(ctx.getFilesDir()).recordDownload(
                    new BrowserStorage.DownloadItem(base, "data:" + decoded.mimeType,
                            System.currentTimeMillis(), -1L, decoded.bytes.length, savedUriStr),
                    incognito);
            Toast.makeText(ctx, "Đã tải xuống: " + base, Toast.LENGTH_SHORT).show();
        } catch (IOException | RuntimeException e) {
            VeloLog.e(TAG, "Failed saving data/blob download", e);
            Toast.makeText(ctx, "Không thể lưu tệp xuống", Toast.LENGTH_SHORT).show();
        }
    }

    private static File writeAppDownloadFile(Context ctx, String fileName, byte[] bytes) throws IOException {
        File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) {
            dir = ctx.getFilesDir();
        }
        if (!dir.exists() && !dir.mkdirs()) {
            VeloLog.i(TAG, "Download dir check: " + dir);
        }
        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(bytes);
        }
        return out;
    }

    private void enqueueStandardDownload(WebView wv, String url, String ua, String contentDisposition,
                                         String mimeType, long contentLength, String referer) {
        if (TextUtils.isEmpty(url)) {
            return;
        }
        String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
        if (url.regionMatches(true, 0, "data:", 0, 5)) {
            saveDataUriDownload(this, url, fileName, isIncognitoMode());
            return;
        }
        if (url.regionMatches(true, 0, "blob:", 0, 5)) {
            if (wv == null) {
                return;
            }
            String oneShot = JsBridgeGuard.newSessionToken();
            pendingBlobTokens.put(oneShot, fileName);
            String safeBlob = url.replace("\\", "\\\\").replace("'", "\\'");
            String js = "(function(){var tok='" + oneShot + "';"
                    + "fetch('" + safeBlob + "').then(function(r){return r.blob();}).then(function(b){"
                    + "var fr=new FileReader();fr.onloadend=function(){"
                    + "if(window.__veloBlobDl&&typeof fr.result==='string')window.__veloBlobDl.onBlobData(tok,fr.result);};"
                    + "fr.readAsDataURL(b);}).catch(function(){});})();";
            wv.evaluateJavascript(js, null);
            return;
        }
        try {
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setTitle(fileName);
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                if (!TextUtils.isEmpty(ua)) req.addRequestHeader("User-Agent", ua);
                if (!TextUtils.isEmpty(referer)) req.addRequestHeader("Referer", referer);
                if (!isIncognitoMode() || Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (!TextUtils.isEmpty(cookie)) req.addRequestHeader("Cookie", cookie);
                }
                VeloCinemaPlayerActivity.applySafeDownloadDestination(this, req, fileName);
                long dlId = dm.enqueue(req);
                storage.recordDownload(new BrowserStorage.DownloadItem(
                        fileName, url, System.currentTimeMillis(), dlId,
                        contentLength > 0L ? contentLength : -1L, ""), isIncognitoMode());
                Toast.makeText(this, "Đang tải xuống: " + fileName, Toast.LENGTH_SHORT).show();
            }
        } catch (RuntimeException e) {
            VeloLog.e(TAG, "Standard download failed", e);
            Toast.makeText(this, "Không thể tải tệp xuống", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleExternalScheme(WebView view, String uriStr) {
        String fallbackUrl = UrlClassifier.extractIntentFallbackUrl(uriStr);
        try {
            Intent ext;
            if (uriStr.regionMatches(true, 0, "intent:", 0, 7)) {
                ext = Intent.parseUri(uriStr, Intent.URI_INTENT_SCHEME);
                ext.addCategory(Intent.CATEGORY_BROWSABLE);
                ext.setComponent(null);
                ext.setSelector(null);
                if (fallbackUrl == null) {
                    String extraFb = ext.getStringExtra("browser_fallback_url");
                    if (extraFb != null && (extraFb.startsWith("https://") || extraFb.startsWith("http://"))) {
                        fallbackUrl = extraFb;
                    }
                }
            } else {
                ext = new Intent(Intent.ACTION_VIEW, Uri.parse(uriStr));
            }
            startActivity(ext);
        } catch (Exception e) {
            VeloLog.w(TAG, "External scheme unhandled, checking fallback: " + uriStr, e);
            if (!TextUtils.isEmpty(fallbackUrl) && view != null) {
                openUrlInCurrentTab(fallbackUrl);
            }
        }
    }

    private void refreshToolbarForActiveTab() {
        boolean inc = isIncognitoMode();
        BrowserTab cur = activeTab();
        VeloVideoBridge.syncBrowserPipState(this, cur != null ? cur.webView : null, activeCustomVideoView);
        tabCounterBox.setText(tabs.size() > 99 ? "99+" : String.valueOf(Math.max(1, tabs.size())));

        if (cur == null || cur.isNtp()) {
            omniboxText.setText("Tìm kiếm hoặc nhập địa chỉ web");
            omniboxText.setTextColor(ChromeTheme.textSecondary(this, inc));
            siteInfoBtn.setImageDrawable(VeloIcons.stroke(this,
                    inc ? VeloIcons.INCOGNITO : VeloIcons.SEARCH, 17, ChromeTheme.textSecondary(this, inc)));
            videoChipBtn.setVisibility(View.GONE);
            loadProgressBar.setVisibility(View.GONE);
            return;
        }

        String host = UrlClassifier.formatDisplayHost(cur.url);
        omniboxText.setText(host.isEmpty() ? cur.url : host);
        omniboxText.setTextColor(ChromeTheme.textPrimary(this, inc));
        boolean https = cur.url.startsWith("https://");
        siteInfoBtn.setImageDrawable(VeloIcons.stroke(this,
                https ? VeloIcons.LOCK : VeloIcons.INFO, 17, ChromeTheme.textSecondary(this, inc)));

        boolean hasVid = cur.webView != null && VeloVideoBridge.isVideoAvailable(cur.webView);
        videoChipBtn.setVisibility(hasVid ? View.VISIBLE : View.GONE);
    }

    private void persistNormalTabs() {
        if (isIncognitoMode() || storage == null) {
            return;
        }
        List<BrowserStorage.TabState> list = new ArrayList<BrowserStorage.TabState>(tabs.size());
        for (BrowserTab t : tabs) {
            list.add(new BrowserStorage.TabState(t.id, t.title, t.url));
        }
        storage.saveTabs(list, false);
    }

    private void launchVoiceSearch() {
        try {
            startActivityForResult(new Intent(this, VeloVoiceSearchActivity.class), REQ_VOICE_SEARCH);
        } catch (RuntimeException e) {
            VeloLog.w(TAG, "Voice search launch failed", e);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE_SEARCH && resultCode == RESULT_OK && data != null) {
            String q = data.getStringExtra(VeloVoiceSearchActivity.EXTRA_QUERY_RESULT);
            if (!TextUtils.isEmpty(q)) {
                omniboxOverlay.setVisibility(View.GONE);
                openUrlInCurrentTab(UrlClassifier.resolveInput(q, VeloConfig.getSearchTemplate(this)));
            }
        } else if (requestCode == REQ_FILE_CHOOSER) {
            if (pendingFileCallback != null) {
                Uri[] uris = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                pendingFileCallback.onReceiveValue(uris);
                pendingFileCallback = null;
            }
        }
    }

    @Override
    public void onVideoAvailableChanged(WebView webView, boolean available) {
        BrowserTab cur = activeTab();
        if (cur != null && cur.webView == webView) {
            videoChipBtn.setVisibility(available ? View.VISIBLE : View.GONE);
        }
    }

    private void applyFullscreenVideoSystemBars() {
        Window w = getWindow();
        w.setStatusBarColor(Color.BLACK);
        w.setNavigationBarColor(Color.BLACK);
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onPipChromeHiddenChanged(boolean hiddenForPip) {
        if (hiddenForPip) {
            pipSessionFromFullscreen = true;
            if (activeCustomVideoView != null) {
                mainChromeColumn.setVisibility(View.GONE);
                fullscreenVideoContainer.setVisibility(View.VISIBLE);
            } else {
                mainChromeColumn.setVisibility(View.VISIBLE);
            }
            topToolbar.setVisibility(View.GONE);
            toolbarBottomDivider.setVisibility(View.GONE);
            loadProgressBar.setVisibility(View.GONE);
            findBar.setVisibility(View.GONE);
            tabSwitcherOverlay.setVisibility(View.GONE);
            omniboxOverlay.setVisibility(View.GONE);
            rootStack.setBackgroundColor(Color.BLACK);
            viewportContainer.setBackgroundColor(Color.BLACK);
            viewportContainer.setPadding(0, 0, 0, 0);
        } else {
            pipSessionFromFullscreen = false;
            if (activeCustomVideoView != null) {
                mainChromeColumn.setVisibility(View.GONE);
                fullscreenVideoContainer.setVisibility(View.VISIBLE);
                applyFullscreenVideoSystemBars();
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                mainChromeColumn.setVisibility(View.VISIBLE);
                topToolbar.setVisibility(View.VISIBLE);
                toolbarBottomDivider.setVisibility(View.VISIBLE);
                applyThemeColorsToChrome();
                rootStack.requestApplyInsets();
            }
        }
    }

    private boolean isInPipCompat() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (activeCustomVideoView != null) {
            pipSessionFromFullscreen = true;
        }
        BrowserTab cur = activeTab();
        if (!VeloVideoBridge.onUserLeaveHint(this, cur != null ? cur.webView : null, activeCustomVideoView)) {
            pipSessionFromFullscreen = false;
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        pipSessionFromFullscreen = isInPictureInPictureMode;
        BrowserTab cur = activeTab();
        VeloVideoBridge.onPipModeChanged(this, cur != null ? cur.webView : null,
                activeCustomVideoView, isInPictureInPictureMode);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (activeCustomVideoView != null) {
            BrowserTab cur = activeTab();
            fullscreenVideoContainer.removeAllViews();
            fullscreenVideoContainer.setVisibility(View.GONE);
            activeCustomVideoView = null;
            if (activeCustomVideoCallback != null) {
                activeCustomVideoCallback.onCustomViewHidden();
                activeCustomVideoCallback = null;
            }
            VeloVideoBridge.syncBrowserPipState(this, cur != null ? cur.webView : null, null);
            mainChromeColumn.setVisibility(View.VISIBLE);
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            updateSystemBars();
            return;
        }
        if (omniboxOverlay.getVisibility() == View.VISIBLE) {
            omniboxOverlay.hide();
            return;
        }
        if (tabSwitcherOverlay.getVisibility() == View.VISIBLE) {
            tabSwitcherOverlay.setVisibility(View.GONE);
            return;
        }
        if (findBar.getVisibility() == View.VISIBLE) {
            closeFindInPage();
            return;
        }
        BrowserTab cur = activeTab();
        if (cur != null && !cur.isNtp() && cur.webView != null) {
            if (cur.webView.canGoBack()) {
                cur.webView.goBack();
                return;
            }
            openUrlInCurrentTab(UrlClassifier.NTP_URL);
            return;
        }
        super.onBackPressed();
    }

    public static boolean shouldFreezeWebViewTimersOnBackground(boolean inPip,
                                                                boolean hasFullscreenVideo,
                                                                boolean anyBgAudioPlaying) {
        return !inPip && !hasFullscreenVideo && !anyBgAudioPlaying;
    }

    public static int selectTabIndexToHibernate(int tabCount, int activeIndex,
                                                boolean[] hasLiveWebView, boolean[] keepAwake,
                                                long[] lastUsedSeq, int maxLiveWebViews) {
        if (tabCount <= 0 || hasLiveWebView == null || keepAwake == null || lastUsedSeq == null) {
            return -1;
        }
        int liveCount = 0;
        for (int i = 0; i < tabCount; i++) {
            if (hasLiveWebView[i]) {
                liveCount++;
            }
        }
        if (liveCount <= maxLiveWebViews) {
            return -1;
        }
        int victim = -1;
        long oldestSeq = Long.MAX_VALUE;
        for (int i = 0; i < tabCount; i++) {
            if (i == activeIndex || !hasLiveWebView[i] || keepAwake[i]) {
                continue;
            }
            if (lastUsedSeq[i] < oldestSeq) {
                oldestSeq = lastUsedSeq[i];
                victim = i;
            }
        }
        return victim;
    }

    private void hibernateExcessBackgroundTabs() {
        int n = tabs.size();
        if (n <= MAX_LIVE_WEBVIEWS) {
            return;
        }
        boolean[] live = new boolean[n];
        boolean[] awake = new boolean[n];
        long[] seq = new long[n];
        for (int i = 0; i < n; i++) {
            BrowserTab t = tabs.get(i);
            live[i] = t.webView != null;
            awake[i] = t.loading || (t.webView != null && VeloVideoBridge.shouldKeepWebViewAwake(this, t.webView));
            seq[i] = t.lastUsedSeq;
        }
        int victimIdx = selectTabIndexToHibernate(n, activeTabIndex, live, awake, seq, MAX_LIVE_WEBVIEWS);
        if (victimIdx >= 0 && victimIdx < n) {
            destroyTabWebView(tabs.get(victimIdx));
        }
    }

    private boolean anyTabKeepingMediaAwake() {
        for (int i = 0; i < tabs.size(); i++) {
            WebView wv = tabs.get(i).webView;
            if (wv != null && VeloVideoBridge.shouldKeepWebViewAwake(this, wv)) {
                return true;
            }
        }
        return false;
    }

    private void resumeWebViewTimersIfFrozen() {
        if (!webViewTimersFrozen) {
            return;
        }
        for (int i = 0; i < tabs.size(); i++) {
            WebView wv = tabs.get(i).webView;
            if (wv != null) {
                wv.resumeTimers();
                webViewTimersFrozen = false;
                return;
            }
        }
        webViewTimersFrozen = false;
    }

    @Override
    protected void onStart() {
        super.onStart();
        resumeWebViewTimersIfFrozen();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (swipeRefreshLayout != null && swipeRefreshLayout.isRefreshing()) {
            swipeRefreshLayout.setRefreshing(false);
        }
        if (!pipSessionFromFullscreen && !isInPipCompat() && activeCustomVideoView == null) {
            BrowserTab cur = activeTab();
            if (cur != null && cur.webView != null && !VeloVideoBridge.shouldKeepWebViewAwake(this, cur.webView)) {
                cur.webView.onPause();
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        boolean inPip = pipSessionFromFullscreen || isInPipCompat();
        boolean hasFs = activeCustomVideoView != null;
        boolean bgAudio = anyTabKeepingMediaAwake();
        if (!isChangingConfigurations() && shouldFreezeWebViewTimersOnBackground(inPip, hasFs, bgAudio)) {
            WebView anyLive = null;
            for (int i = 0; i < tabs.size(); i++) {
                WebView wv = tabs.get(i).webView;
                if (wv != null) {
                    wv.onPause();
                    anyLive = wv;
                }
            }
            if (anyLive != null && !webViewTimersFrozen) {
                anyLive.pauseTimers();
                webViewTimersFrozen = true;
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumeWebViewTimersIfFrozen();
        BrowserTab cur = activeTab();
        if (cur != null && cur.webView != null && !cur.isNtp()) {
            cur.webView.onResume();
        }
        if (!isInPipCompat() && activeCustomVideoView == null) {
            applyThemeColorsToChrome();
        }
    }

    @Override
    protected void onDestroy() {
        if (pipReceiverRegistered) {
            try {
                unregisterReceiver(pipControlReceiver);
            } catch (IllegalArgumentException e) {
                VeloLog.w(TAG, "PiP receiver already unregistered", e);
            }
            pipReceiverRegistered = false;
        }
        for (BrowserTab t : tabs) {
            destroyTabWebView(t);
        }
        if (!isIncognitoMode()) {
            VeloDnsVpnService.onBrowserDestroy(this);
        }
        super.onDestroy();
    }

    private int dp(float v) {
        return ChromeTheme.dp(this, v);
    }
}
