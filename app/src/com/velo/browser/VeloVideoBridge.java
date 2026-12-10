package com.velo.browser;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Rational;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Capability-token guarded {@code __veloBridge} controller + True Video-Only Picture-in-Picture
 * manager with live {@code sourceRectHint}, ancestor-chain DOM isolation, and OS PiP media controls.
 */
public final class VeloVideoBridge {

    private static final String TAG = "VeloVideoBridge";
    public static final String BRIDGE_NAME = "__veloBridge";

    public static final String ACTION_PIP_PLAY_PAUSE = "ACTION_VELO_PIP_PLAY_PAUSE";
    public static final String ACTION_PIP_REWIND = "ACTION_VELO_PIP_REWIND";
    public static final String ACTION_PIP_FORWARD = "ACTION_VELO_PIP_FORWARD";

    public interface VideoUiCallback {
        void onVideoAvailableChanged(WebView webView, boolean available);
        void onPipChromeHiddenChanged(boolean hiddenForPip);
        boolean isIncognito();
    }

    private static final class TabMediaState {
        volatile String bridgeToken = JsBridgeGuard.newSessionToken();
        volatile long lastTouchUptimeMs = 0L;
        volatile boolean playing = false;
        volatile boolean hasVideo = false;
        volatile String domSrc = "";
        volatile String pageUrl = "";
        volatile String title = "";
        volatile int videoW = 16;
        volatile int videoH = 9;
        volatile Rect lastScreenRect = null;
        final VideoUiCallback callback;

        TabMediaState(VideoUiCallback callback) {
            this.callback = callback;
        }
    }

    private static final VeloVideoSniffer SNIFFER = new VeloVideoSniffer();
    private static final Map<WebView, TabMediaState> STATES =
            Collections.synchronizedMap(new WeakHashMap<WebView, TabMediaState>());
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            h = new Handler(Looper.getMainLooper());
            mainHandler = h;
        }
        return h;
    }

    private VeloVideoBridge() {
    }

    public static void attachToWebView(final WebView webView, VideoUiCallback callback) {
        if (webView == null) {
            return;
        }
        TabMediaState existing = STATES.get(webView);
        if (existing != null) {
            return;
        }
        final TabMediaState state = new TabMediaState(callback);
        STATES.put(webView, state);

        webView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event != null) {
                    int a = event.getActionMasked();
                    if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_UP) {
                        state.lastTouchUptimeMs = SystemClock.uptimeMillis();
                    }
                }
                return false;
            }
        });
        webView.addJavascriptInterface(new JsApi(webView, state), BRIDGE_NAME);
    }

    public static void onMainFrameNavigation(WebView webView, String newUrl) {
        if (webView == null) {
            return;
        }
        TabMediaState st = STATES.get(webView);
        if (st == null) {
            return;
        }
        if (newUrl != null && !newUrl.startsWith("javascript:")) {
            st.bridgeToken = JsBridgeGuard.newSessionToken();
            st.playing = false;
            st.hasVideo = false;
            st.domSrc = "";
            st.pageUrl = newUrl;
            st.lastScreenRect = null;
            if (st.callback != null) {
                st.callback.onVideoAvailableChanged(webView, false);
            }
        }
    }

    public static String buildInjectedScriptForWebView(Context ctx, WebView webView) {
        if (ctx == null || webView == null) {
            return "";
        }
        TabMediaState st = STATES.get(webView);
        String token = st != null ? st.bridgeToken : JsBridgeGuard.newSessionToken();
        boolean barOn = VeloConfig.isVideoBarEnabled(ctx);
        boolean bgOn = VeloConfig.isBgPlayEnabled(ctx);
        String shieldJs = BraveScriptlets.getPageScriptlet(ctx);
        return VeloVideoScriptBuilder.buildContentScript(token, barOn, bgOn, shieldJs);
    }

    public static void onResourceRequest(final WebView webView, String resourceUrl, String pageUrl) {
        if (resourceUrl == null) {
            return;
        }
        String before = pageUrl != null ? SNIFFER.resolveBestUrl(pageUrl, null) : null;
        SNIFFER.onResourceRequest(resourceUrl, pageUrl);
        String after = pageUrl != null ? SNIFFER.resolveBestUrl(pageUrl, null) : null;
        if (after != null && !after.equals(before) && webView != null) {
            final TabMediaState st = STATES.get(webView);
            if (st != null) {
                st.hasVideo = true;
                mainHandler().post(new Runnable() {
                    @Override
                    public void run() {
                        if (st.callback != null) {
                            st.callback.onVideoAvailableChanged(webView, true);
                        }
                    }
                });
            }
        }
    }

    public static boolean isVideoAvailable(WebView webView) {
        TabMediaState st = webView != null ? STATES.get(webView) : null;
        return st != null && st.hasVideo;
    }

    public static boolean isVideoPlaying(WebView webView) {
        TabMediaState st = webView != null ? STATES.get(webView) : null;
        return st != null && st.playing;
    }

    public static boolean shouldKeepWebViewAwake(Context ctx, WebView webView) {
        return ctx != null && VeloConfig.isBgPlayEnabled(ctx) && isVideoPlaying(webView);
    }

    /**
     * Enters True Video-Only Picture-in-Picture when user presses Home while video plays.
     */
    public static boolean onUserLeaveHint(Activity act, WebView activeWebView, View fullscreenCustomView) {
        if (act == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O || act.isInPictureInPictureMode()) {
            return false;
        }
        if (fullscreenCustomView != null || isVideoPlaying(activeWebView)) {
            enterVideoOnlyPip(act, activeWebView, fullscreenCustomView, true);
            return true;
        }
        return false;
    }

    public static boolean isDomPipIsolatedResult(String jsEvalResult) {
        return "true".equals(jsEvalResult);
    }

    public static void enterVideoOnlyPip(final Activity act, final WebView webView,
                                         final View fullscreenCustomView, boolean immediateForHomeLeave) {
        if (act == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (act != null) {
                Toast.makeText(act, "Thiết bị không hỗ trợ PiP", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        final TabMediaState st = webView != null ? STATES.get(webView) : null;
        if (st != null && st.callback != null) {
            st.callback.onPipChromeHiddenChanged(true);
        }

        // Case 1: WebChromeClient fullscreen video view is active -> already 100% pure video container
        if (fullscreenCustomView != null) {
            doEnterOsPip(act, st, false);
            return;
        }

        if (webView == null) {
            doEnterOsPip(act, st, true);
            return;
        }

        // Case 2: Inline WebView video (MSE / YouTube / HTML5) -> apply ancestor-chain DOM isolation
        if (immediateForHomeLeave) {
            // On Home gesture, OS requires enterPictureInPictureMode synchronously during onUserLeaveHint;
            // pre-synced sourceRectHint crops immediately to the video box while JS strips surrounding DOM.
            webView.evaluateJavascript("if(window.__veloEnterOsPip)window.__veloEnterOsPip("
                    + (st != null && st.playing) + ");", null);
            doEnterOsPip(act, st, true);
            return;
        }

        // On explicit PiP button tap, wait for __veloEnterOsPip() + 1 animation frame so 0% webpage ever flashes!
        webView.evaluateJavascript("if(window.__veloEnterOsPip)window.__veloEnterOsPip("
                + (st != null && st.playing) + ");else false;",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (!isDomPipIsolatedResult(value)) {
                            if (st != null && st.callback != null) {
                                st.callback.onPipChromeHiddenChanged(false);
                            }
                            String fallbackStream = st != null ? SNIFFER.resolveBestUrl(st.pageUrl, st.domSrc) : null;
                            if (!TextUtils.isEmpty(fallbackStream)) {
                                boolean inc = st != null && st.callback != null && st.callback.isIncognito();
                                String ua = webView.getSettings().getUserAgentString();
                                VeloCinemaPlayerActivity.launch(act, fallbackStream,
                                        st != null ? st.pageUrl : "", ua, st != null ? st.title : "", 0, inc);
                            } else {
                                Toast.makeText(act, "Chưa tìm thấy khung hình video để ghim PiP", Toast.LENGTH_SHORT).show();
                            }
                            return;
                        }
                        webView.postOnAnimation(new Runnable() {
                            @Override
                            public void run() {
                                // After __veloEnterOsPip pins video to full viewport, pass full WebView rect
                                doEnterOsPip(act, st, false);
                            }
                        });
                    }
                });
    }

    private static void doEnterOsPip(Activity act, TabMediaState st, boolean useInlineSourceRect) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            PictureInPictureParams params = buildPipParams(act, st, st != null && st.playing, useInlineSourceRect);
            boolean entered = act.enterPictureInPictureMode(params);
            if (!entered && st != null && st.callback != null) {
                st.callback.onPipChromeHiddenChanged(false);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            VeloLog.w(TAG, "Failed entering OS PiP", e);
            if (st != null && st.callback != null) {
                st.callback.onPipChromeHiddenChanged(false);
            }
        }
    }

    private static PictureInPictureParams buildPipParams(Activity act, TabMediaState st,
                                                         boolean autoEnter, boolean includeSourceRect) {
        int vw = st != null ? st.videoW : 16;
        int vh = st != null ? st.videoH : 9;
        int[] clamped = PipIsolationController.clampAspectRatio(vw, vh);
        PictureInPictureParams.Builder b = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(clamped[0], clamped[1]))
                .setActions(buildPipRemoteActions(act, st == null || st.playing));
        if (includeSourceRect && st != null && st.lastScreenRect != null) {
            b.setSourceRectHint(st.lastScreenRect);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setAutoEnterEnabled(autoEnter);
            b.setSeamlessResizeEnabled(true);
        }
        return b.build();
    }

    public static List<RemoteAction> buildPipRemoteActions(Context ctx, boolean isPlaying) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx == null) {
            return Collections.emptyList();
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        List<RemoteAction> actions = new ArrayList<RemoteAction>(3);

        PendingIntent rwPi = PendingIntent.getBroadcast(
                ctx, 9101, new Intent(ACTION_PIP_REWIND).setPackage(ctx.getPackageName()), flags);
        Icon rwIcon = Icon.createWithBitmap(VeloIcons.renderBitmap(ctx, VeloIcons.REWIND, 24, Color.WHITE));
        actions.add(new RemoteAction(rwIcon, "Lùi 10s", "Lùi 10 giây", rwPi));

        PendingIntent ppPi = PendingIntent.getBroadcast(
                ctx, 9102, new Intent(ACTION_PIP_PLAY_PAUSE).setPackage(ctx.getPackageName()), flags);
        Icon ppIcon = Icon.createWithBitmap(VeloIcons.renderBitmap(
                ctx, isPlaying ? VeloIcons.PAUSE : VeloIcons.PLAY, 24, Color.WHITE));
        actions.add(new RemoteAction(ppIcon, isPlaying ? "Tạm dừng" : "Phát", "Phát hoặc tạm dừng", ppPi));

        PendingIntent ffPi = PendingIntent.getBroadcast(
                ctx, 9103, new Intent(ACTION_PIP_FORWARD).setPackage(ctx.getPackageName()), flags);
        Icon ffIcon = Icon.createWithBitmap(VeloIcons.renderBitmap(ctx, VeloIcons.FORWARD_10, 24, Color.WHITE));
        actions.add(new RemoteAction(ffIcon, "Tới 10s", "Tới 10 giây", ffPi));
        return actions;
    }

    private static void syncLivePipParams(Activity act, TabMediaState st) {
        if (act == null || st == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            act.setPictureInPictureParams(buildPipParams(act, st, st.playing, !act.isInPictureInPictureMode()));
        } catch (IllegalStateException | IllegalArgumentException e) {
            VeloLog.w(TAG, "Failed syncing live PiP params", e);
        }
    }

    public static void onPipModeChanged(Activity act, WebView webView, boolean inPip) {
        TabMediaState st = webView != null ? STATES.get(webView) : null;
        if (st != null && st.callback != null) {
            st.callback.onPipChromeHiddenChanged(inPip);
        }
        if (webView != null) {
            if (inPip) {
                webView.evaluateJavascript("if(window.__veloEnterOsPip)window.__veloEnterOsPip("
                        + (st != null && st.playing) + ");", null);
            } else {
                webView.evaluateJavascript("if(window.__veloExitOsPip)window.__veloExitOsPip();", null);
            }
        }
        if (st != null) {
            syncLivePipParams(act, st);
        }
    }

    public static void handlePipControlBroadcast(Activity act, WebView webView, String action) {
        if (webView == null || action == null) {
            return;
        }
        String cmd = null;
        if (ACTION_PIP_PLAY_PAUSE.equals(action)) {
            cmd = "toggle";
        } else if (ACTION_PIP_REWIND.equals(action)) {
            cmd = "rw";
        } else if (ACTION_PIP_FORWARD.equals(action)) {
            cmd = "ff";
        }
        if (cmd != null) {
            webView.evaluateJavascript("if(window.__veloPipControl)window.__veloPipControl('" + cmd + "');", null);
            TabMediaState st = STATES.get(webView);
            if (st != null && ACTION_PIP_PLAY_PAUSE.equals(action)) {
                st.playing = !st.playing;
                syncLivePipParams(act, st);
            }
        }
    }

    public static void showVideoActionSheet(final Activity act, final WebView wv, final View fullscreenCustomView) {
        if (act == null) {
            return;
        }
        final TabMediaState st = wv != null ? STATES.get(wv) : null;
        final boolean incognito = st != null && st.callback != null && st.callback.isIncognito();
        final boolean dark = ChromeTheme.isDark(act, incognito);

        String curUrl = st != null ? st.pageUrl : "";
        String curTitle = st != null ? st.title : "";
        String ua = null;
        if (wv != null) {
            if (!TextUtils.isEmpty(wv.getUrl())) {
                curUrl = wv.getUrl();
            }
            if (!TextUtils.isEmpty(wv.getTitle())) {
                curTitle = wv.getTitle();
            }
            ua = wv.getSettings().getUserAgentString();
        }
        final String pageUrl = curUrl;
        final String title = curTitle;
        final String userAgent = ua;
        final String sniffedUrl = SNIFFER.resolveBestUrl(pageUrl, st != null ? st.domSrc : "");
        final boolean bgOn = VeloConfig.isBgPlayEnabled(act);

        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(act);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(ChromeTheme.rounded(act, ChromeTheme.surfaceElevated(act, incognito),
                24f, 1, ChromeTheme.divider(act, incognito)));
        int pad = ChromeTheme.dp(act, 18);
        sheet.setPadding(pad, ChromeTheme.dp(act, 12), pad, ChromeTheme.dp(act, 20));

        View handle = new View(act);
        handle.setBackground(ChromeTheme.rounded(act, ChromeTheme.divider(act, incognito), 99f, 0, 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ChromeTheme.dp(act, 36), ChromeTheme.dp(act, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = ChromeTheme.dp(act, 14);
        sheet.addView(handle, hlp);

        TextView heading = ChromeTheme.text(act, "Trình phát & tải video", 17f,
                ChromeTheme.textPrimary(act, incognito), true);
        sheet.addView(heading);

        TextView sub = ChromeTheme.text(act,
                TextUtils.isEmpty(sniffedUrl) ? "Đã phát hiện video HTML5 trên trang" : "Đã bắt được luồng tải video trực tiếp",
                12.5f, ChromeTheme.textSecondary(act, incognito), false);
        sub.setPadding(0, ChromeTheme.dp(act, 4), 0, ChromeTheme.dp(act, 12));
        sheet.addView(sub);

        sheet.addView(actionRow(act, incognito, dark, VeloIcons.PIP, "Ghim hình trong hình (PiP)",
                "Chỉ hiển thị đúng khung hình video nổi trên màn hình",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (!TextUtils.isEmpty(sniffedUrl) && fullscreenCustomView == null) {
                            enterVideoOnlyPip(act, wv, null, false);
                        } else {
                            enterVideoOnlyPip(act, wv, fullscreenCustomView, false);
                        }
                    }
                }));

        sheet.addView(actionRow(act, incognito, dark, VeloIcons.PLAY, "Mở trình phát Cinema toàn màn hình",
                "Xoay ngang, cử chỉ vuốt độ sáng, âm lượng và tua nhanh",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (!TextUtils.isEmpty(sniffedUrl)) {
                            if (wv != null) {
                                wv.evaluateJavascript("(function(){var v=document.querySelector('video');if(v)v.pause();})();", null);
                            }
                            VeloCinemaPlayerActivity.launch(act, sniffedUrl, pageUrl, userAgent, title, 0, incognito);
                        } else if (wv != null) {
                            wv.evaluateJavascript("if(window.__veloOpenCinema)window.__veloOpenCinema();", null);
                        }
                    }
                }));

        sheet.addView(actionRow(act, incognito, dark, VeloIcons.MONITOR, "Thu nhỏ thành Mini Player",
                "Kéo thả video góc màn hình ngay trong trình duyệt",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (wv != null) {
                            wv.evaluateJavascript("if(window.__veloEnterMini)window.__veloEnterMini();", null);
                        }
                    }
                }));

        sheet.addView(actionRow(act, incognito, dark, VeloIcons.MOON, "Nghe tiếp khi tắt màn hình",
                bgOn ? "Đang bật" : "Đang tắt",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        boolean next = !VeloConfig.isBgPlayEnabled(act);
                        VeloConfig.setBgPlayEnabled(act, next);
                        Toast.makeText(act, next ? "Đã bật nghe nền khi tắt màn hình"
                                : "Đã tắt nghe nền khi tắt màn hình", Toast.LENGTH_SHORT).show();
                    }
                }));

        sheet.addView(actionRow(act, incognito, dark, VeloIcons.DOWNLOAD,
                TextUtils.isEmpty(sniffedUrl) ? "Tải video" : "Tải video về máy",
                TextUtils.isEmpty(sniffedUrl) ? "Phát video vài giây để bắt luồng MP4/HLS"
                        : VeloVideoSniffer.suggestFileName(sniffedUrl, title),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (!TextUtils.isEmpty(sniffedUrl)) {
                            VeloCinemaPlayerActivity.triggerDownload(act, sniffedUrl, pageUrl, userAgent, title, incognito);
                        } else {
                            Toast.makeText(act, "Luồng video mã hóa MSE, hãy phát thêm vài giây", Toast.LENGTH_SHORT).show();
                        }
                    }
                }));

        dialog.setContentView(sheet);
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
        dialog.show();
    }

    private static View actionRow(Context ctx, boolean incognito, boolean dark, String iconPath,
                                  String title, String sub, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = ChromeTheme.dp(ctx, 12);
        row.setPadding(p, ChromeTheme.dp(ctx, 11), p, ChromeTheme.dp(ctx, 11));
        row.setBackground(ChromeTheme.ripple(ctx, ChromeTheme.surface(ctx, incognito), 14f, dark));

        ImageView ic = new ImageView(ctx);
        ic.setImageDrawable(VeloIcons.chipLayer(ctx, iconPath, 36, 8,
                ChromeTheme.accent(ctx, incognito), ChromeTheme.accentSoft(ctx, incognito)));
        row.addView(ic, new LinearLayout.LayoutParams(ChromeTheme.dp(ctx, 36), ChromeTheme.dp(ctx, 36)));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(ChromeTheme.dp(ctx, 12), 0, ChromeTheme.dp(ctx, 8), 0);
        col.addView(ChromeTheme.text(ctx, title, 14.5f, ChromeTheme.textPrimary(ctx, incognito), true));
        TextView s = ChromeTheme.text(ctx, sub, 12f, ChromeTheme.textSecondary(ctx, incognito), false);
        s.setPadding(0, ChromeTheme.dp(ctx, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ChromeTheme.dp(ctx, 8);
        row.setLayoutParams(lp);
        return row;
    }

    public static final class JsApi {
        private final WebView webView;
        private final TabMediaState state;

        JsApi(WebView webView, TabMediaState state) {
            this.webView = webView;
            this.state = state;
        }

        @JavascriptInterface
        public void onVideoDetected(final String token, final String domSrc,
                                    final String pageUrl, final String title) {
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canNotify(state.bridgeToken, token, webView.getUrl(), pageUrl)) {
                        return;
                    }
                    state.hasVideo = true;
                    if (!TextUtils.isEmpty(domSrc)) state.domSrc = domSrc;
                    if (!TextUtils.isEmpty(pageUrl)) state.pageUrl = pageUrl;
                    if (!TextUtils.isEmpty(title)) state.title = title;
                    if (state.callback != null) {
                        state.callback.onVideoAvailableChanged(webView, true);
                    }
                }
            });
        }

        @JavascriptInterface
        public void onMediaState(final String token, final boolean playing,
                                 final String domSrc, final String pageUrl, final String title) {
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canNotify(state.bridgeToken, token, webView.getUrl(), pageUrl)) {
                        return;
                    }
                    state.playing = playing;
                    if (playing) {
                        state.hasVideo = true;
                        if (state.callback != null) {
                            state.callback.onVideoAvailableChanged(webView, true);
                        }
                    }
                    if (!TextUtils.isEmpty(domSrc)) state.domSrc = domSrc;
                    if (!TextUtils.isEmpty(pageUrl)) state.pageUrl = pageUrl;
                    if (!TextUtils.isEmpty(title)) state.title = title;
                    if (webView.getContext() instanceof Activity) {
                        syncLivePipParams((Activity) webView.getContext(), state);
                    }
                }
            });
        }

        @JavascriptInterface
        public void onVideoRect(final String token, final String pageUrl,
                                final float left, final float top, final float width, final float height,
                                final int intrinsicW, final int intrinsicH) {
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canNotify(state.bridgeToken, token, webView.getUrl(), pageUrl)) {
                        return;
                    }
                    if (intrinsicW > 0 && intrinsicH > 0) {
                        state.videoW = intrinsicW;
                        state.videoH = intrinsicH;
                    } else if (width > 0 && height > 0) {
                        state.videoW = Math.round(width);
                        state.videoH = Math.round(height);
                    }
                    int[] loc = new int[2];
                    webView.getLocationOnScreen(loc);
                    @SuppressWarnings("deprecation")
                    float scale = webView.getScale();
                    if (scale <= 0f) {
                        scale = webView.getResources().getDisplayMetrics().density;
                    }
                    int[] r = PipIsolationController.computeSourceRectOnScreen(
                            loc[0], loc[1], webView.getWidth(), webView.getHeight(),
                            left, top, width, height, scale);
                    if (r != null) {
                        state.lastScreenRect = new Rect(r[0], r[1], r[2], r[3]);
                    }
                    if (webView.getContext() instanceof Activity) {
                        syncLivePipParams((Activity) webView.getContext(), state);
                    }
                }
            });
        }

        @JavascriptInterface
        public void setOrientation(final String token, final String pageUrl, final int mode) {
            final long callTime = SystemClock.uptimeMillis();
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canRunPrivilegedAction(state.bridgeToken, token,
                            webView.getUrl(), pageUrl, state.lastTouchUptimeMs, callTime)) {
                        return;
                    }
                    if (!(webView.getContext() instanceof Activity)) {
                        return;
                    }
                    Activity act = (Activity) webView.getContext();
                    if (mode == 0) {
                        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                    } else if (mode == 1) {
                        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    } else if (mode == 2) {
                        int cur = act.getResources().getConfiguration().orientation;
                        act.setRequestedOrientation(cur == Configuration.ORIENTATION_LANDSCAPE
                                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    }
                }
            });
        }

        @JavascriptInterface
        public boolean openCinema(final String token, final String domSrc,
                                  final String pageUrl, final String title, final int posMs) {
            final long callTime = SystemClock.uptimeMillis();
            if (!JsBridgeGuard.canRunPrivilegedAction(state.bridgeToken, token,
                    state.pageUrl, pageUrl, state.lastTouchUptimeMs, callTime)) {
                return false;
            }
            final String resolved = SNIFFER.resolveBestUrl(pageUrl, domSrc);
            if (TextUtils.isEmpty(resolved)) {
                return false;
            }
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canRunPrivilegedAction(state.bridgeToken, token,
                            webView.getUrl(), pageUrl, state.lastTouchUptimeMs, callTime)) {
                        return;
                    }
                    boolean inc = state.callback != null && state.callback.isIncognito();
                    String ua = webView.getSettings().getUserAgentString();
                    VeloCinemaPlayerActivity.launch(webView.getContext(), resolved, pageUrl, ua, title, posMs, inc);
                }
            });
            return true;
        }

        @JavascriptInterface
        public void onAction(final String token, final String action, final String domSrc,
                             final String pageUrl, final String title, final int posMs) {
            final long callTime = SystemClock.uptimeMillis();
            mainHandler().post(new Runnable() {
                @Override
                public void run() {
                    if (!JsBridgeGuard.canRunPrivilegedAction(state.bridgeToken, token,
                            webView.getUrl(), pageUrl, state.lastTouchUptimeMs, callTime)) {
                        return;
                    }
                    Context ctx = webView.getContext();
                    if (ctx == null) {
                        return;
                    }
                    boolean inc = state.callback != null && state.callback.isIncognito();
                    String ua = webView.getSettings().getUserAgentString();
                    String resolved = SNIFFER.resolveBestUrl(pageUrl, domSrc);
                    if ("pip".equals(action)) {
                        if (ctx instanceof Activity) {
                            enterVideoOnlyPip((Activity) ctx, webView, null, false);
                        }
                    } else if ("download".equals(action)) {
                        if (TextUtils.isEmpty(resolved)) {
                            Toast.makeText(ctx, "Phát video thêm vài giây để bắt luồng tải", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        VeloCinemaPlayerActivity.triggerDownload(ctx, resolved, pageUrl, ua, title, inc);
                    }
                }
            });
        }
    }
}
