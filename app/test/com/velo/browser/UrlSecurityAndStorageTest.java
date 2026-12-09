package com.velo.browser;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class UrlSecurityAndStorageTest {
    public static void main(String[] args) throws Exception {
        String tpl = "https://www.google.com/search?q=%s";

        // 1. URL Classifier & HTTPS-first
        assert "https://vnexpress.net/thoi-su".equals(UrlClassifier.resolveInput("vnexpress.net/thoi-su", tpl));
        assert "https://www.google.com/search?q=c%C3%A1ch+n%E1%BA%A5u+ph%E1%BB%9F.vn"
                .equals(UrlClassifier.resolveInput("cách nấu phở.vn", tpl));
        assert "http://127.0.0.1:8765/pip.html".equals(UrlClassifier.resolveInput("http://127.0.0.1:8765/pip.html", tpl));
        assert "https://example.com/a".equals(UrlClassifier.upgradeExternalHttpToHttps("http://example.com/a"));
        assert "http://127.0.0.1:8080/x".equals(UrlClassifier.upgradeExternalHttpToHttps("http://127.0.0.1:8080/x"));
        assert "vnexpress.net".equals(UrlClassifier.formatDisplayHost("https://www.vnexpress.net/tin-tuc?a=1"));

        // 2. JS Bridge Guard: token + main-frame origin + 2500ms user gesture
        String tok = JsBridgeGuard.newSessionToken();
        assert tok.length() == 32;
        assert JsBridgeGuard.canNotify(tok, tok, "https://m.youtube.com/watch?v=1", "https://m.youtube.com/watch?v=1");
        assert !JsBridgeGuard.canNotify(tok, "wrong_token", "https://m.youtube.com/watch?v=1", "https://m.youtube.com/watch?v=1");
        assert !JsBridgeGuard.canNotify(tok, tok, "https://vnexpress.net/", "https://ads.doubleclick.net/frame.html");

        // Privileged action: allowed within 2500ms of touch, blocked after 2500ms or without touch (lastTouchMs=0)
        assert JsBridgeGuard.canRunPrivilegedAction(tok, tok, "https://phim.vn/x", "https://phim.vn/x", 10_000L, 12_200L);
        assert !JsBridgeGuard.canRunPrivilegedAction(tok, tok, "https://phim.vn/x", "https://phim.vn/x", 10_000L, 12_600L);
        assert !JsBridgeGuard.canRunPrivilegedAction(tok, tok, "https://phim.vn/x", "https://phim.vn/x", 0L, 1_000L);
        assert !JsBridgeGuard.canRunPrivilegedAction(tok, tok, "https://phim.vn/x", "https://evil-ad.io/f", 10_000L, 10_100L);

        // Opaque schemes (about:, data:, javascript:, blob:) & userinfo:port@evil authority spoofing
        assert "".equals(UrlClassifier.extractHost("about:blank")) : "Opaque about: must have empty host";
        assert "".equals(UrlClassifier.extractHost("data:text/html,<h1>hi</h1>")) : "Opaque data: must have empty host";
        assert "".equals(UrlClassifier.extractHost("javascript:alert(1)")) : "Opaque javascript: must have empty host";
        assert "evil.example".equals(UrlClassifier.extractHost("https://vnexpress.net:443@evil.example/a b"))
                : "Userinfo before @ must never spoof host";
        assert !JsBridgeGuard.canNotify(tok, tok, "about:blank", "about:srcdoc")
                : "Opaque about: URIs must never pass JsBridgeGuard";
        assert !JsBridgeGuard.canNotify(tok, tok, "data:text/html,1", "data:text/html,2")
                : "Opaque data: URIs must never pass JsBridgeGuard";
        assert !JsBridgeGuard.canNotify(tok, tok, "https://vnexpress.net/news", "http://vnexpress.net/news")
                : "Scheme downgrade https -> http must not match origin";
        assert !JsBridgeGuard.canNotify(tok, tok, "http://127.0.0.1:8080/a", "http://127.0.0.1:9090/a")
                : "Different ports must not match origin";
        assert !JsBridgeGuard.canNotify(tok, tok, "https://vnexpress.net/", "https://vnexpress.net:443@evil.example/a b")
                : "Userinfo authority spoof must be rejected";

        // 3. BrowserStorage round-trip & strict Incognito non-persistence
        File dir = Files.createTempDirectory("velo_store_test").toFile();
        BrowserStorage store = new BrowserStorage(dir);
        store.saveTabs(Arrays.asList(new BrowserStorage.TabState("t1", "VnExpress", "https://vnexpress.net")), false);
        store.saveTabs(Arrays.asList(new BrowserStorage.TabState("inc1", "Secret", "https://secret.example")), true);
        List<BrowserStorage.TabState> loaded = store.loadTabs();
        assert loaded.size() == 1 && "https://vnexpress.net".equals(loaded.get(0).url);

        store.recordHistory("VnExpress", "https://vnexpress.net", 1000L, false);
        store.recordHistory("Secret", "https://secret.example", 2000L, true);
        assert store.loadHistory().size() == 1 && "https://vnexpress.net".equals(store.loadHistory().get(0).url);

        store.toggleBookmark("GitHub", "https://github.com");
        assert store.isBookmarked("https://github.com");
        store.toggleBookmark("GitHub", "https://github.com");
        assert !store.isBookmarked("https://github.com");

        System.out.println("URL_SECURITY_AND_STORAGE_TEST_PASSED");
    }
}
