package com.velo.browser;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Unified browser & privacy configuration backed by private {@link SharedPreferences}.
 */
public final class VeloConfig {

    private static final String PREFS_NAME = "velo_browser_prefs";

    private static final String KEY_SEARCH_ENGINE = "search_engine_idx";
    private static final String KEY_THEME_MODE = "theme_mode"; // 0=System, 1=Light, 2=Dark
    private static final String KEY_DESKTOP_DEFAULT = "desktop_default";

    private static final String KEY_DNS_ENABLED = "dns_enabled";
    private static final String KEY_DNS_DECLINED = "dns_consent_declined";
    private static final String KEY_DNS_MODE = "dns_mode"; // 0=Automatic, 1=CustomProvider
    private static final String KEY_DNS_PROVIDER = "dns_provider"; // 3=Cloudflare default
    private static final String KEY_DNS_CUSTOM_URL = "dns_custom_url";

    private static final String KEY_VIDEO_BAR_ENABLED = "video_bar_enabled";
    private static final String KEY_BG_PLAY_ENABLED = "bg_play_enabled";

    private static final String KEY_SHIELDS_ENABLED = "brave_shields_enabled";
    private static final String KEY_SHIELDS_AGGRESSIVE = "brave_shields_aggressive";
    private static final String KEY_SHIELDS_COOKIE_BLOCK = "brave_cookie_notices_block";
    private static final String KEY_SHIELDS_CLEAN_URLS = "brave_clean_urls_enabled";

    public static final String[] SEARCH_LABELS = {
            "Google",
            "DuckDuckGo",
            "Bing",
            "Brave Search"
    };

    public static final String[] SEARCH_TEMPLATES = {
            "https://www.google.com/search?q=%s",
            "https://duckduckgo.com/?q=%s",
            "https://www.bing.com/search?q=%s",
            "https://search.brave.com/search?q=%s"
    };

    private VeloConfig() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getSearchEngineIndex(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_SEARCH_ENGINE, 0);
        return (idx >= 0 && idx < SEARCH_TEMPLATES.length) ? idx : 0;
    }

    public static void setSearchEngineIndex(Context ctx, int idx) {
        int clean = (idx >= 0 && idx < SEARCH_TEMPLATES.length) ? idx : 0;
        prefs(ctx).edit().putInt(KEY_SEARCH_ENGINE, clean).apply();
    }

    public static String getSearchTemplate(Context ctx) {
        return SEARCH_TEMPLATES[getSearchEngineIndex(ctx)];
    }

    public static int getThemeMode(Context ctx) {
        return prefs(ctx).getInt(KEY_THEME_MODE, 0);
    }

    public static void setThemeMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt(KEY_THEME_MODE, mode).apply();
        ChromeTheme.setThemeMode(mode);
    }

    public static boolean isDesktopDefault(Context ctx) {
        return prefs(ctx).getBoolean(KEY_DESKTOP_DEFAULT, false);
    }

    public static void setDesktopDefault(Context ctx, boolean desktop) {
        prefs(ctx).edit().putBoolean(KEY_DESKTOP_DEFAULT, desktop).apply();
    }

    public static boolean isDnsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_DNS_ENABLED, true);
    }

    public static void setDnsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit()
                .putBoolean(KEY_DNS_ENABLED, enabled)
                .putBoolean(KEY_DNS_DECLINED, !enabled && isDnsConsentDeclined(ctx))
                .apply();
    }

    public static int getDnsMode(Context ctx) {
        return prefs(ctx).getInt(KEY_DNS_MODE, 1);
    }

    public static void setDnsMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt(KEY_DNS_MODE, mode).apply();
    }

    public static int getDnsProviderIndex(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_DNS_PROVIDER, 3);
        return (idx >= 0 && idx < SecureDnsConfig.DROPDOWN_LABELS.length) ? idx : 3;
    }

    public static void setDnsProviderIndex(Context ctx, int idx) {
        prefs(ctx).edit().putInt(KEY_DNS_PROVIDER, idx).apply();
    }

    public static String getDnsCustomUrl(Context ctx) {
        return prefs(ctx).getString(KEY_DNS_CUSTOM_URL, "");
    }

    public static void setDnsCustomUrl(Context ctx, String url) {
        prefs(ctx).edit().putString(KEY_DNS_CUSTOM_URL, url != null ? url.trim() : "").apply();
    }

    public static boolean isDnsConsentDeclined(Context ctx) {
        return prefs(ctx).getBoolean(KEY_DNS_DECLINED, false);
    }

    public static void setDnsConsentDeclined(Context ctx, boolean declined) {
        prefs(ctx).edit().putBoolean(KEY_DNS_DECLINED, declined).apply();
    }

    public static boolean isVideoBarEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_VIDEO_BAR_ENABLED, true);
    }

    public static void setVideoBarEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_VIDEO_BAR_ENABLED, enabled).apply();
    }

    public static boolean isBgPlayEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_BG_PLAY_ENABLED, true);
    }

    public static void setBgPlayEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_BG_PLAY_ENABLED, enabled).apply();
    }

    public static boolean isBraveShieldsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHIELDS_ENABLED, true);
    }

    public static void setBraveShieldsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SHIELDS_ENABLED, enabled).apply();
    }

    public static boolean isBraveAggressive(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHIELDS_AGGRESSIVE, true);
    }

    public static void setBraveAggressive(Context ctx, boolean aggressive) {
        prefs(ctx).edit().putBoolean(KEY_SHIELDS_AGGRESSIVE, aggressive).apply();
    }

    public static boolean isBraveCookieBlockEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHIELDS_COOKIE_BLOCK, true);
    }

    public static void setBraveCookieBlockEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SHIELDS_COOKIE_BLOCK, enabled).apply();
    }

    public static boolean isBraveCleanUrlsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHIELDS_CLEAN_URLS, true);
    }

    public static void setBraveCleanUrlsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SHIELDS_CLEAN_URLS, enabled).apply();
    }
}
