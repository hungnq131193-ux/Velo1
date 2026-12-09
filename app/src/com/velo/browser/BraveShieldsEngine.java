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

    private static final String ASSET_RULES = "brave_shields_rules.txt";
    private static final String LIVE_RULES_FILE = "brave_shields_live.txt";
    private static final String CUSTOM_RULES_FILE = "brave_custom_rules.txt";

    public static final String[] BRAVE_UPDATE_URLS = {
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-specific.txt",
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-android-specific.txt",
            "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/filters-mirror.txt",
            "https://easylist-downloads.adblockplus.org/abpvn.txt"
    };

    private static final BraveShieldsMatcher MATCHER = new BraveShieldsMatcher();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static final AtomicLong TOTAL_BLOCKED = new AtomicLong(0);
    private static final AtomicLong BYTES_SAVED = new AtomicLong(0);
    private static final ConcurrentHashMap<String, Integer> SITE_BLOCKED_COUNTS = new ConcurrentHashMap<String, Integer>();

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
        reloadRulesSync(appContext);
    }

    private static void ensureInitialized() {
        if (!INITIALIZED.get() && appContext != null) {
            init(appContext);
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
        boolean isMainFrame = req.isForMainFrame();
        if (isMainFrame && !incognitoProcess) {
            String u = uri.toString();
            if (u.startsWith("http://") || u.startsWith("https://")) {
                lastActivePageUrl = u;
            }
        }
        return evaluateBlock(uri.toString(), pageUrl, isMainFrame);
    }

    public static boolean shouldBlockPopup(String url, String pageUrl) {
        return evaluateBlock(url, pageUrl, false);
    }

    private static boolean evaluateBlock(String url, String pageUrl, boolean isMainFrame) {
        Context ctx = appContext;
        if (ctx != null && !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return false;
        }
        ensureInitialized();
        boolean aggressive = ctx == null || VeloConfig.isBraveAggressive(ctx);
        boolean blocked = MATCHER.shouldBlock(url, pageUrl, isMainFrame, aggressive);
        if (blocked) {
            recordBlocked(pageUrl);
        }
        return blocked;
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
        return ctx != null ? statsPrefs(ctx).getLong(KEY_LAST_UPDATE_MS, 0L) : 0L;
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
                conn.setRequestProperty("User-Agent", "Velo/1.0.3 Android");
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
