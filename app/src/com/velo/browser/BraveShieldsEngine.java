package com.velo.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Brave Shields runtime controller loading bundled + live + custom rulesets.
 */
public final class BraveShieldsEngine {

    private static final String TAG = "BraveShields";
    private static final String PREFS_STATS = "velo_shields_stats";
    private static final String KEY_TOTAL_BLOCKED = "total_blocked";
    private static final String KEY_BYTES_SAVED = "bytes_saved";
    private static final String KEY_DISABLED_SITES = "disabled_sites";
    private static final String KEY_LAST_UPDATE_MS = "last_update_ms";
    private static final String KEY_LAST_SYNCED_VCODE = "last_synced_vcode";

    /** Epoch timestamp of the pre-updated Brave + ABPVN + AdServer ruleset bundled in assets. */
    public static final long BUNDLED_RULES_TIMESTAMP_MS = 1796867562859L;
    private static final long AUTO_SYNC_INTERVAL_MS = 7L * 24L * 3600L * 1000L;

    private static final String ASSET_RULES = "brave_shields_rules.txt";
    private static final String LIVE_RULES_FILE = "brave_shields_live.txt";
    private static final String CUSTOM_RULES_FILE = "brave_custom_rules.txt";

    public static final String[] BRAVE_UPDATE_URLS = {
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-specific.txt",
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-android-specific.txt",
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-unbreak.txt",
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/filters-mirror.txt",
            "https://easylist-downloads.adblockplus.org/abpvn.txt",
            "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext"
    };

    private static final BraveShieldsMatcher MATCHER = new BraveShieldsMatcher();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static final java.util.concurrent.CountDownLatch INIT_LATCH = new java.util.concurrent.CountDownLatch(1);
    private static final AtomicLong TOTAL_BLOCKED = new AtomicLong(0);
    private static final AtomicLong BYTES_SAVED = new AtomicLong(0);
    private static final ConcurrentHashMap<String, Integer> SITE_BLOCKED_COUNTS = new ConcurrentHashMap<String, Integer>();

    private static volatile String cachedLastCssUrl = "";
    private static volatile boolean cachedLastCookieFlag = true;
    private static volatile String cachedLastCssB64 = "";

    private static volatile Context appContext;
    private static volatile String lastActivePageUrl = "";
    private static volatile boolean incognitoProcess = false;

    private BraveShieldsEngine() {
    }

    public static void setIncognitoProcess(boolean incognito) {
        incognitoProcess = incognito;
    }

    public static void init(Context ctx) {
        if (ctx == null) {
            return;
        }
        appContext = ctx.getApplicationContext();
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        SharedPreferences sp = statsPrefs(appContext);
        TOTAL_BLOCKED.set(sp.getLong(KEY_TOTAL_BLOCKED, 0L));
        BYTES_SAVED.set(sp.getLong(KEY_BYTES_SAVED, 0L));
        Set<String> disabled = sp.getStringSet(KEY_DISABLED_SITES, null);
        if (disabled != null) {
            MATCHER.setDisabledSites(disabled);
        }
        Thread loader = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    reloadRulesSync(appContext);
                } finally {
                    INIT_LATCH.countDown();
                }
                autoSyncOnInstallIfNeeded(appContext);
            }
        }, "VeloShieldsInit");
        loader.setDaemon(true);
        loader.start();
    }

    private static void ensureInitialized() {
        if (!INITIALIZED.get() && appContext != null) {
            init(appContext);
        }
        if (INIT_LATCH.getCount() > 0L) {
            try {
                INIT_LATCH.await(1500L, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static synchronized void reloadRulesSync(Context ctx) {
        if (ctx == null) {
            return;
        }
        long t0 = System.currentTimeMillis();
        try {
            try (InputStream assetIn = ctx.getAssets().open(ASSET_RULES)) {
                MATCHER.loadRulesFromStream(assetIn, true);
            }
            File liveFile = new File(ctx.getFilesDir(), LIVE_RULES_FILE);
            if (liveFile.isFile() && liveFile.length() > 0) {
                try (InputStream liveIn = new FileInputStream(liveFile)) {
                    MATCHER.loadRulesFromStream(liveIn, false);
                }
            }
            File customFile = new File(ctx.getFilesDir(), CUSTOM_RULES_FILE);
            if (customFile.isFile() && customFile.length() > 0) {
                try (InputStream custIn = new FileInputStream(customFile)) {
                    MATCHER.loadRulesFromStream(custIn, false);
                }
            }
            VeloLog.i(TAG, "Loaded " + MATCHER.getRuleCount() + " rules in " + (System.currentTimeMillis() - t0) + "ms");
            cachedLastCssUrl = "";
            cachedLastCssB64 = "";
        } catch (IOException e) {
            VeloLog.e(TAG, "Error loading Brave Shields rules", e);
        }
    }

    public static boolean isShieldsActiveForPage(String pageUrl) {
        Context ctx = appContext;
        if (ctx != null && !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return false;
        }
        ensureInitialized();
        return MATCHER.isSiteShieldsEnabled(pageUrl);
    }

    public static BraveShieldsMatcher.DiagnosticReport runDiagnostic() {
        ensureInitialized();
        return MATCHER.runSelfDiagnostic();
    }

    public static boolean shouldBlockRequest(WebResourceRequest req, String pageUrl) {
        if (req == null) {
            return false;
        }
        Uri uri = req.getUrl();
        if (uri == null) {
            return false;
        }
        String reqUrl = uri.toString();
        boolean isMainFrame = req.isForMainFrame();
        String effectivePage = pageUrl;
        if (isMainFrame) {
            effectivePage = reqUrl;
            if (!incognitoProcess && (reqUrl.startsWith("http://") || reqUrl.startsWith("https://"))) {
                lastActivePageUrl = reqUrl;
            }
        } else if (effectivePage == null || effectivePage.isEmpty() || effectivePage.startsWith("velo://")) {
            java.util.Map<String, String> hdrs = req.getRequestHeaders();
            if (hdrs != null) {
                String ref = hdrs.get("Referer");
                if (ref != null && !ref.isEmpty()) {
                    effectivePage = ref;
                }
            }
        }
        return evaluateBlock(reqUrl, effectivePage, isMainFrame, false);
    }

    public static boolean shouldBlockPopup(String url, String pageUrl) {
        return evaluateBlock(url, pageUrl, false, true);
    }

    private static boolean evaluateBlock(String url, String pageUrl, boolean isMainFrame, boolean isPopup) {
        Context ctx = appContext;
        if (ctx != null && !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return false;
        }
        ensureInitialized();
        boolean aggressive = ctx == null || VeloConfig.isBraveAggressive(ctx);
        boolean blocked = isPopup
                ? MATCHER.shouldBlockPopup(url, pageUrl, aggressive)
                : MATCHER.shouldBlock(url, pageUrl, isMainFrame, aggressive);
        if (blocked) {
            recordBlocked(pageUrl);
        }
        return blocked;
    }

    public static String getCosmeticCssBase64(String pageUrl) {
        Context ctx = appContext;
        if (ctx != null && !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return "";
        }
        ensureInitialized();
        boolean cookieBlock = ctx == null || VeloConfig.isBraveCookieBlockEnabled(ctx);
        String host = BraveShieldsMatcher.extractHost(pageUrl);
        if (host.isEmpty()) {
            return "";
        }
        if (host.equals(cachedLastCssUrl) && cookieBlock == cachedLastCookieFlag) {
            return cachedLastCssB64;
        }
        String css = MATCHER.buildCosmeticCss(pageUrl, cookieBlock);
        String b64 = css.isEmpty() ? ""
                : android.util.Base64.encodeToString(css.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
        cachedLastCssUrl = host;
        cachedLastCookieFlag = cookieBlock;
        cachedLastCssB64 = b64;
        return b64;
    }

    private static final byte[] TRANSPARENT_GIF_1X1 = {
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00, (byte) 0x80, 0x00, 0x00,
            0x00, 0x00, 0x00, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x21, (byte) 0xF9, 0x04,
            0x01, 0x00, 0x00, 0x00, 0x00, 0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00,
            0x00, 0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
    };

    public static android.webkit.WebResourceResponse createBlockedResponse(WebResourceRequest req) {
        String path = "";
        String accept = "";
        if (req != null) {
            if (req.getUrl() != null && req.getUrl().getPath() != null) {
                path = req.getUrl().getPath().toLowerCase(java.util.Locale.ROOT);
            }
            java.util.Map<String, String> hdrs = req.getRequestHeaders();
            if (hdrs != null && hdrs.get("Accept") != null) {
                accept = hdrs.get("Accept").toLowerCase(java.util.Locale.ROOT);
            }
        }
        java.util.Map<String, String> respHeaders = new java.util.HashMap<String, String>(4);
        respHeaders.put("Access-Control-Allow-Origin", "*");
        respHeaders.put("Cache-Control", "no-store");
        if (accept.startsWith("image/") || path.endsWith(".gif") || path.endsWith(".png")
                || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".webp")
                || path.endsWith(".ico")) {
            return new android.webkit.WebResourceResponse("image/gif", null, 200, "OK",
                    respHeaders, new java.io.ByteArrayInputStream(TRANSPARENT_GIF_1X1));
        }
        if (path.endsWith(".js") || accept.contains("javascript")) {
            return new android.webkit.WebResourceResponse("application/javascript", "UTF-8", 200, "OK",
                    respHeaders, new java.io.ByteArrayInputStream(new byte[0]));
        }
        return new android.webkit.WebResourceResponse("text/plain", "UTF-8", 200, "OK",
                respHeaders, new java.io.ByteArrayInputStream(new byte[0]));
    }

    public static String getCosmeticCss(String pageUrl) {
        Context ctx = appContext;
        if (ctx != null && !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return "";
        }
        ensureInitialized();
        boolean cookieBlock = ctx == null || VeloConfig.isBraveCookieBlockEnabled(ctx);
        return MATCHER.buildCosmeticCss(pageUrl, cookieBlock);
    }

    private static void recordBlocked(String pageUrl) {
        long total = TOTAL_BLOCKED.incrementAndGet();
        long saved = BYTES_SAVED.addAndGet(14_500L);
        String host = BraveShieldsMatcher.extractHost(pageUrl);
        if (!host.isEmpty()) {
            String base = BraveShieldsMatcher.registrableDomain(host);
            Integer prev = SITE_BLOCKED_COUNTS.get(base);
            SITE_BLOCKED_COUNTS.put(base, Integer.valueOf((prev != null ? prev.intValue() : 0) + 1));
        }
        Context ctx = appContext;
        if (!incognitoProcess && ctx != null && (total % 10L == 0L || total <= 5L)) {
            statsPrefs(ctx).edit()
                    .putLong(KEY_TOTAL_BLOCKED, total)
                    .putLong(KEY_BYTES_SAVED, saved)
                    .apply();
        }
    }

    public static long getTotalBlockedCount() {
        return TOTAL_BLOCKED.get();
    }

    public static long getBytesSaved() {
        return BYTES_SAVED.get();
    }

    public static int getLoadedRuleCount() {
        return MATCHER.getRuleCount();
    }

    public static String getLastActiveDomain() {
        String host = BraveShieldsMatcher.extractHost(lastActivePageUrl);
        return host.isEmpty() ? "" : BraveShieldsMatcher.registrableDomain(host);
    }

    public static void setLastActivePageUrl(String url) {
        if (!incognitoProcess && url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
            lastActivePageUrl = url;
        }
    }

    public static int getSiteBlockedCount(String domainOrUrl) {
        if (domainOrUrl == null || domainOrUrl.isEmpty()) {
            return 0;
        }
        String host = BraveShieldsMatcher.extractHost(domainOrUrl);
        if (host.isEmpty()) {
            return 0;
        }
        Integer c = SITE_BLOCKED_COUNTS.get(BraveShieldsMatcher.registrableDomain(host));
        return c != null ? c.intValue() : 0;
    }

    public static boolean isSiteShieldsEnabled(String domainOrUrl) {
        return MATCHER.isSiteShieldsEnabled(domainOrUrl);
    }

    public static void setSiteShieldsEnabled(Context ctx, String domainOrUrl, boolean enabled) {
        setSiteShieldsEnabled(ctx, domainOrUrl, enabled, incognitoProcess);
    }

    public static void setSiteShieldsEnabled(Context ctx, String domainOrUrl, boolean enabled, boolean incognito) {
        MATCHER.setSiteShieldsEnabled(domainOrUrl, enabled);
        cachedLastCssUrl = "";
        cachedLastCssB64 = "";
        if (!incognito && !incognitoProcess && ctx != null) {
            statsPrefs(ctx).edit()
                    .putStringSet(KEY_DISABLED_SITES, new HashSet<String>(MATCHER.getDisabledSitesSnapshot()))
                    .apply();
        }
    }

    public static Set<String> getDisabledSites() {
        return MATCHER.getDisabledSitesSnapshot();
    }

    public static String readCustomRules(Context ctx) {
        if (ctx == null) {
            return "";
        }
        File f = new File(ctx.getFilesDir(), CUSTOM_RULES_FILE);
        if (!f.isFile()) {
            return "";
        }
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int r;
            while ((r = in.read(buf)) != -1) {
                baos.write(buf, 0, r);
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            VeloLog.w(TAG, "Failed reading custom rules", e);
            return "";
        }
    }

    public static void saveCustomRules(Context ctx, String rules) {
        if (ctx == null) {
            return;
        }
        File f = new File(ctx.getFilesDir(), CUSTOM_RULES_FILE);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write((rules != null ? rules : "").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            VeloLog.w(TAG, "Failed saving custom rules", e);
        }
        reloadRulesSync(ctx);
    }

    public static long getLastUpdateTimeMs(Context ctx) {
        long saved = ctx != null ? statsPrefs(ctx).getLong(KEY_LAST_UPDATE_MS, 0L) : 0L;
        return Math.max(BUNDLED_RULES_TIMESTAMP_MS, saved);
    }

    public static boolean shouldAutoSyncOnInstall(int currentVersionCode, int lastSyncedVersionCode,
                                                  long lastSyncMs, long nowMs) {
        if (currentVersionCode > lastSyncedVersionCode) {
            return true;
        }
        return lastSyncMs <= 0L || (nowMs - lastSyncMs) >= AUTO_SYNC_INTERVAL_MS;
    }

    @SuppressWarnings("deprecation")
    private static boolean isNetworkConnected(Context ctx) {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (RuntimeException e) {
            VeloLog.w(TAG, "Network state check skipped", e);
            return false;
        }
    }

    private static void autoSyncOnInstallIfNeeded(Context ctx) {
        if (ctx == null || incognitoProcess || !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return;
        }
        int curVCode = 10006;
        try {
            curVCode = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;
        } catch (RuntimeException | android.content.pm.PackageManager.NameNotFoundException e) {
            VeloLog.w(TAG, "VersionCode lookup fallback", e);
        }
        SharedPreferences sp = statsPrefs(ctx);
        int lastSyncedVCode = sp.getInt(KEY_LAST_SYNCED_VCODE, 0);
        long savedMs = sp.getLong(KEY_LAST_UPDATE_MS, 0L);
        long nowMs = System.currentTimeMillis();
        if (!shouldAutoSyncOnInstall(curVCode, lastSyncedVCode, savedMs, nowMs) || !isNetworkConnected(ctx)) {
            return;
        }
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        } catch (RuntimeException e) {
            VeloLog.w(TAG, "Background thread priority skipped", e);
        }
        if (updateListsOnlineSync(ctx) > 0) {
            sp.edit().putInt(KEY_LAST_SYNCED_VCODE, curVCode).apply();
        }
    }

    public static int updateListsOnlineSync(Context ctx) {
        if (ctx == null) {
            return -1;
        }
        StringBuilder combined = new StringBuilder(262144);
        int fetchedSources = 0;
        for (String urlStr : BRAVE_UPDATE_URLS) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "Velo/1.0.6 Android");
                if (conn.getResponseCode() == 200) {
                    try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384)) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int r;
                        while ((r = in.read(buf)) != -1 && baos.size() < 1_500_000) {
                            baos.write(buf, 0, r);
                        }
                        combined.append(new String(baos.toByteArray(), StandardCharsets.UTF_8)).append('\n');
                        fetchedSources++;
                    }
                }
            } catch (IOException e) {
                VeloLog.w(TAG, "Failed updating list: " + urlStr, e);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        if (fetchedSources == 0) {
            return -1;
        }
        File liveFile = new File(ctx.getFilesDir(), LIVE_RULES_FILE);
        try (FileOutputStream out = new FileOutputStream(liveFile)) {
            out.write(combined.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            VeloLog.w(TAG, "Failed writing live rules file", e);
            return -1;
        }
        statsPrefs(ctx).edit().putLong(KEY_LAST_UPDATE_MS, System.currentTimeMillis()).apply();
        reloadRulesSync(ctx);
        return MATCHER.getRuleCount();
    }

    private static SharedPreferences statsPrefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_STATS, Context.MODE_PRIVATE);
    }
}
