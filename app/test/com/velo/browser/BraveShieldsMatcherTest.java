package com.velo.browser;

import java.io.File;
import java.io.FileInputStream;

public class BraveShieldsMatcherTest {

    public static void main(String[] args) throws Exception {
        String sampleRules = String.join("\n",
                "! Brave Shields Test Rules",
                "||doubleclick.net^",
                "||googlesyndication.com^",
                "||google-analytics.com^$third-party",
                "||admicro.vn^$third-party",
                "||widget.adnet.io^$domain=news.vn|~safe.news.vn",
                "@@||allow.doubleclick.net^",
                "/ads/preroll_",
                "##.ad-slot-banner",
                "vnexpress.net,dantri.com.vn##.box_quangcao",
                "othernews.com##.other_only_ad",
                "!#cookie ##.cookie-banner-modal"
        );

        BraveShieldsMatcher matcher = new BraveShieldsMatcher();
        matcher.loadRulesFromString(sampleRules, true);

        assert matcher.shouldBlock(
                "https://securepubads.g.doubleclick.net/gampad/ads?iu=/123",
                "https://vnexpress.net/thoi-su", false, true);
        assert !matcher.shouldBlock(
                "https://allow.doubleclick.net/pixel.gif",
                "https://vnexpress.net/thoi-su", false, true);
        assert matcher.shouldBlock(
                "https://adi.admicro.vn/adt/banners/banner.js",
                "https://dantri.com.vn/xa-hoi.htm", false, false);
        assert !matcher.shouldBlock(
                "https://adi.admicro.vn/static/logo.png",
                "https://admicro.vn/index.html", false, false);
        assert matcher.shouldBlock(
                "https://widget.adnet.io/load.js",
                "https://sport.news.vn/bai-1", false, true);
        assert !matcher.shouldBlock(
                "https://widget.adnet.io/load.js",
                "https://safe.news.vn/bai-1", false, true);
        assert matcher.shouldBlock(
                "https://cdn.videohost.vn/ads/preroll_720p.mp4",
                "https://phimexample.vn/xem", false, true);

        matcher.setSiteShieldsEnabled("https://video.vnexpress.net/watch", false);
        assert !matcher.isSiteShieldsEnabled("https://vnexpress.net/tin-moi");
        assert !matcher.shouldBlock(
                "https://securepubads.g.doubleclick.net/gampad/ads",
                "https://vnexpress.net/tin-moi", false, true);
        matcher.setSiteShieldsEnabled("https://vnexpress.net/", true);
        assert matcher.isSiteShieldsEnabled("https://vnexpress.net/");

        String cssWithCookie = matcher.buildCosmeticCss("https://video.vnexpress.net/clip", true);
        assert cssWithCookie.contains(".ad-slot-banner");
        assert cssWithCookie.contains(".box_quangcao");
        assert cssWithCookie.contains(".cookie-banner-modal");
        assert !cssWithCookie.contains(".other_only_ad");

        String dirtyUrl = "https://vnexpress.net/bai-viet.html?id=99&utm_source=facebook&fbclid=IwAR998877&page=2&gclid=abc";
        assert "https://vnexpress.net/bai-viet.html?id=99&page=2".equals(BraveShieldsMatcher.cleanTrackingUrl(dirtyUrl));

        File realAsset = new File("app/assets/brave_shields_rules.txt");
        if (!realAsset.isFile()) {
            realAsset = new File("/opt/openclaw/velo-browser/app/assets/brave_shields_rules.txt");
        }
        assert realAsset.isFile() && realAsset.length() > 50_000 : "Missing app/assets/brave_shields_rules.txt";
        BraveShieldsMatcher prod = new BraveShieldsMatcher();
        try (FileInputStream fis = new FileInputStream(realAsset)) {
            prod.loadRulesFromStream(fis, true);
        }
        assert prod.getRuleCount() > 4000;
        assert prod.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://dantri.com.vn/", false, true);
        assert prod.shouldBlock("https://jsc.mgid.com/v/n/site.js", "https://24h.com.vn/", false, true);
        assert !prod.shouldBlock("https://vnexpress.net/thoi-su", "https://vnexpress.net/", true, true);

        System.out.println("ALL_BRAVE_SHIELDS_MATCHER_TESTS_PASSED (rules=" + prod.getRuleCount() + ")");
    }
}
