# Velo Browser 1.0.3 (Chrome UI & Pure Native Rebuild) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebuild Velo Browser `1.0.3` (`com.velo.browser`) as a 100% pure native Android Java browser (~1 MB, zero Via/Firebase legacy) with an authentic Chrome Android UI, true video-only Picture-in-Picture, hardened JS bridge & keystore pipeline, fixed SVG arc & launcher icons, and automated unit + APK + live Android Emulator E2E verification.

**Architecture:** Drop `apktool-tree` (Via smali) and `keystore/velo.jks` completely; compile pure Java sources (`app/src/com/velo/browser/`) and standard Android resources (`app/res/`, `app/AndroidManifest.xml`, `app/assets/brave_shields_rules.txt`) directly via `javac` + `d8 --min-api 24` + `aapt2` + `zipalign` + `apksigner`. Preserve and harden the pure-Java Brave Shields adblocker, DoH Secure DNS `VpnService`, and Video Sniffer/Cinema Player while replacing the browser shell with a native Chrome top-toolbar `VeloBrowserActivity`, isolated `:incognito` `VeloIncognitoActivity`, and dual-path video-only OS PiP (`VeloCinemaPlayerActivity` + WebView `onShowCustomView` / ancestor-chain DOM isolation + `sourceRectHint`).

**Tech Stack:** Pure Java 8 targeting Android SDK 35 (`minSdkVersion 24`), `android.webkit.WebView`, `aapt2`, `d8`, `zipalign`, `apksigner`, Python 3 build/icon/gate/ADB E2E scripts.

**Spec:** `/opt/openclaw/velo-browser/docs/superpowers/specs/2026-12-09-velo-chrome-rebuild-design.md`

## Global Constraints

- Package & Version: `package="com.velo.browser"`, `VERSION` = `1.0.3`, `versionName="1.0.3"`, `versionCode=10003`, `minSdkVersion="24"`, `targetSdkVersion="35"`, `d8 --min-api 24`.
- Zero Via & Zero Telemetry: Delete `apktool-tree/` and `mod-java/` after migrating `brave_shields_rules.txt` and core engines into `com.velo.browser`; zero `mark.via` package/strings/icons, zero Firebase/AppMeasurement, zero `AD_ID`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`.
- Manifest Hardening: `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, `android:networkSecurityConfig="@xml/network_security_config"` (cleartext allowed ONLY on `127.0.0.1` and `localhost` for local loopback tests).
- UI Style: Authentic Chrome Android Material 3 neutral palette (Light `#FFFFFF` / `#F1F3F4` / `#0B57D0`, Dark `#1F1F1F` / `#303134` / `#A8C7FA`, Incognito `#202124` / `#35363A`), `sans-serif` / `sans-serif-medium` only — zero `serif`, zero beige `#F4F0E8`, zero grain, zero Unicode emojis (`>= U+2600` except `\u2022`) in source files.
- Error Handling & Security: Zero `catch (Throwable ignored)` or empty `catch` blocks anywhere in Java sources (route caught typed exceptions through `VeloLog.w`/`VeloLog.e`); zero committed `.jks`/`.keystore` files or hardcoded passwords; `__veloBridge` requires per-session 128-bit token, main-frame host match, and `<= 2500ms` touch gesture for privileged actions.

## Review Focus

1. **Compact SVG `A`/`a` arc flags without separators** (`a1.2 1.2 0 01-1.2 1.2`): Parameters 4 and 5 of `A`/`a` (`large-arc-flag`, `sweep-flag`) are single `'0'`/`'1'` bits that may touch each other and the next number; `SvgPathParser` must read single-bit flags so all 17 arc icons parse with exact endpoints and finite coordinates (tested in Task 1).
2. **Untrusted iframe or delayed timer calling `__veloBridge`**: Cross-origin ad iframes, mismatched tokens, or `setTimeout` calls `> 2500ms` after the last real touch must be rejected before `openCinema`, `setOrientation`, `download`, `pip`, or `bgplay` executes (tested in Task 2).
3. **Extreme vertical or `0×0` video dimensions entering Android PiP**: `PictureInPictureParams` crashes with `IllegalArgumentException` outside `[1/2.39, 2.39/1]`; `PipIsolationController` must clamp ratios to `[100/239, 239/100]` and fall back to `16:9` when dimensions are `<= 0` (tested in Task 3).
4. **Ancestor CSS `transform` / `overflow: hidden` trapping `position: fixed` `<video>` in WebView PiP**: `__veloEnterOsPip()` must neutralize `transform`/`contain`/`filter`/`overflow` along `[data-velo-pip-chain]` and hide all non-chain siblings so sticky headers/banners never appear inside the OS PiP window (tested in Task 3 and pixel-verified on `emulator-5556` in Task 7).
5. **Omnibox input edge cases (spaces, bare domains, `http://` links under `usesCleartextTraffic="false"`)**: Any input containing whitespace routes to search; bare hosts (`vnexpress.net`) upgrade to `https://`; explicit external `http://` links attempt `https://` upgrade or render a clear HTTPS-only notice instead of failing silently (tested in Task 2).

---

### Task 1: Pure-Java Foundation, W3C SVG Arc Parser, Chrome Theme & Unified Launcher Icons

**Files:**
- Create: `VERSION` (overwrite with `1.0.3`), `app/src/com/velo/browser/VeloLog.java`, `app/src/com/velo/browser/WindowInsetsHelper.java`, `app/src/com/velo/browser/WindowInsetsApplier.java`, `app/src/com/velo/browser/SvgPathParser.java`, `app/src/com/velo/browser/VeloVideoGlyphs.java`, `app/src/com/velo/browser/VeloIcons.java`, `app/src/com/velo/browser/ChromeTheme.java`, `scripts/generate_launcher_icons.py`
- Create (via script): `app/res/drawable/ic_launcher_background.xml`, `app/res/drawable/ic_launcher_foreground.xml`, `app/res/mipmap-anydpi-v26/ic_launcher.xml`, `app/res/mipmap-anydpi-v26/ic_launcher_round.xml`, `app/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png`, `app/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_round.png`
- Test: `app/test/com/velo/browser/SvgAndIconEngineTest.java`

**Interfaces:**
- Produces:
  - `VeloLog.w(String tag, String msg, Throwable t)` / `VeloLog.e(String tag, String msg, Throwable t)` / `VeloLog.i(String tag, String msg)` (safe in plain JVM tests without Android runtime!)
  - `SvgPathParser.parse(String d) -> List<SvgPathParser.Cmd>` (normalizes `M/m, L/l, H/h, V/v, C/c, S/s, Q/q, T/t, A/a, Z/z` into absolute `M, L, C, Q, Z`)
  - `VeloIcons.ALL_NAMED_PATHS` (`Map<String, String>` of every icon path including Chrome toolbar/menu icons + video glyphs), `VeloIcons.stroke(...)`, `VeloIcons.fill(...)`, `VeloIcons.chip(Context, String, int, int, int) -> Drawable[]` (length 2: `[GradientDrawable(chipColor), StrokePathDrawable(iconColor)]`), `VeloIcons.chipLayer(Context, String, int, int, int) -> LayerDrawable`
  - `ChromeTheme` tokens (` bg(ctx, incognito)`, `toolbarBg(ctx, incognito)`, `omniboxBg(ctx, incognito)`, `surfaceElevated(ctx, incognito)`, `textPrimary(ctx, incognito)`, `textSecondary(ctx, incognito)`, `accent(ctx, incognito)`, `divider(ctx, incognito)`, `dp(ctx, float)`, `rounded(ctx, color, radiusDp, strokePx, strokeColor)`)

- [ ] **Step 1: Write the failing test `app/test/com/velo/browser/SvgAndIconEngineTest.java`**

```java
package com.velo.browser;

import java.util.List;
import java.util.Map;

public class SvgAndIconEngineTest {
    public static void main(String[] args) {
        // 1. Standard & compact-flag elliptical arcs (A/a) must emit cubic Beziers ('C') and reach exact endpoint
        List<SvgPathParser.Cmd> home = SvgPathParser.parse(
                "M4.2 10.3L12 4l7.8 6.3V19a1.2 1.2 0 0 1-1.2 1.2h-4.2v-5.6H9.6v5.6H5.4A1.2 1.2 0 0 1 4.2 19z");
        boolean hasCubic = false;
        for (SvgPathParser.Cmd c : home) {
            if (c.type == 'C') hasCubic = true;
            for (float v : c.args) {
                assert !Float.isNaN(v) && !Float.isInfinite(v) : "Non-finite coord in HOME";
            }
        }
        assert hasCubic : "Arc command A/a in HOME must convert to cubic Bezier segments";

        // Compact flags '01' / '10' without spaces
        List<SvgPathParser.Cmd> compact = SvgPathParser.parse("M10 10a5 5 0 01-5 5 5 5 0 105-5z");
        int cubics = 0;
        float endX = 0f, endY = 0f;
        for (SvgPathParser.Cmd c : compact) {
            if (c.type == 'C') {
                cubics++;
                endX = c.args[4];
                endY = c.args[5];
            }
        }
        assert cubics >= 2 : "Expected >= 2 cubic segments for two compact arcs, got " + cubics;
        assert Math.abs(endX - 10f) < 0.02f && Math.abs(endY - 10f) < 0.02f
                : "Second compact arc must close back to (10,10), got (" + endX + "," + endY + ")";

        // Smooth quadratic T/t
        List<SvgPathParser.Cmd> smoothQ = SvgPathParser.parse("M2 12Q7 2 12 12t10 0");
        assert smoothQ.size() == 3 && smoothQ.get(2).type == 'Q'
                && Math.abs(smoothQ.get(2).args[0] - 17f) < 0.01f
                && Math.abs(smoothQ.get(2).args[2] - 22f) < 0.01f;

        // Every single icon in VeloIcons.ALL_NAMED_PATHS must parse with >= 1 drawing segment and finite coords
        Map<String, String> all = VeloIcons.allPathsForTest();
        assert all.size() >= 32 : "Expected >= 32 browser & video icons";
        for (Map.Entry<String, String> e : all.entrySet()) {
            List<SvgPathParser.Cmd> cmds = SvgPathParser.parse(e.getValue());
            assert cmds.size() >= 2 : "Icon " + e.getKey() + " produced too few commands: " + cmds.size();
            for (SvgPathParser.Cmd c : cmds) {
                for (float v : c.args) {
                    assert Float.isFinite(v) && v >= -8f && v <= 32f
                            : "Out-of-bounds coord " + v + " in icon " + e.getKey();
                }
            }
        }
        System.out.println("SVG_AND_ICON_ENGINE_TEST_PASSED (" + all.size() + " icons)");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `javac -d /tmp/velo-t1 app/test/com/velo/browser/SvgAndIconEngineTest.java`
Expected: FAIL (`cannot find symbol SvgPathParser` / `VeloIcons`)

- [ ] **Step 3: Implement `VeloLog`, `WindowInsetsHelper`, `WindowInsetsApplier`, `SvgPathParser` (with W3C F.6.5/F.6.6 `arcToBeziers` + single-char flag reader + `T/t`), `VeloVideoGlyphs`, `VeloIcons` (with fixed 2-layer `chip()` & `allPathsForTest()`), `ChromeTheme`, `VERSION` (`1.0.3`), and `scripts/generate_launcher_icons.py`**

Key requirements:
- `VeloLog` invokes `android.util.Log` via reflection or catches `RuntimeException` ("Stub!") so pure-JVM tests never crash when logging runs.
- `SvgPathParser` handles `A`/`a` by parsing `(rx, ry, phiDeg)` as floats, `(largeArc, sweep)` via a dedicated single-character `'0'`/`'1'` flag reader skipping optional whitespace/commas, and `(x, y)` as floats; implements W3C SVG 1.1 Appendix F.6.5/F.6.6 endpoint-to-center conversion splitting sweeps into `<= PI/2` cubic Bézier segments (`4/3 * tan(dTheta/4)`), falling back to `Cmd('L', x2, y2)` if `rx == 0 || ry == 0`.
- `VeloIcons.chip(ctx, pathData, sizeDp, iconColor, chipColor)` returns `new Drawable[]{chipBg, glyph}` where `chipBg` is a rounded `GradientDrawable` filled with `chipColor`, and `VeloIcons.chipLayer(...)` wraps them in a `LayerDrawable` with inset padding for the glyph.
- `scripts/generate_launcher_icons.py` writes `app/res/drawable/ic_launcher_{background,foreground}.xml`, `app/res/mipmap-anydpi-v26/ic_launcher{,_round}.xml`, and renders crisp 4×-supersampled PNGs (`48, 72, 96, 144, 192` px) for both rounded-square `ic_launcher.png` and circular `ic_launcher_round.png` across all 5 mipmap densities (`#0B57D0` Chrome-blue badge + crisp geometric white `V` ribbon).

- [ ] **Step 4: Run test and icon generator to verify they pass**

Run:
```bash
rm -rf /tmp/velo-t1 && mkdir -p /tmp/velo-t1
javac -encoding UTF-8 -bootclasspath /root/Android/Sdk/platforms/android-35/android.jar -d /tmp/velo-t1 \
  app/src/com/velo/browser/VeloLog.java \
  app/src/com/velo/browser/WindowInsetsHelper.java \
  app/src/com/velo/browser/WindowInsetsApplier.java \
  app/src/com/velo/browser/SvgPathParser.java \
  app/src/com/velo/browser/VeloVideoGlyphs.java \
  app/src/com/velo/browser/VeloIcons.java \
  app/src/com/velo/browser/ChromeTheme.java \
  app/test/com/velo/browser/SvgAndIconEngineTest.java
java -ea -cp /tmp/velo-t1:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.SvgAndIconEngineTest
python3 -B scripts/generate_launcher_icons.py
```
Expected: `SVG_AND_ICON_ENGINE_TEST_PASSED` and 10 PNGs + 4 XML launcher files created.

- [ ] **Step 5: Commit**

```bash
git add VERSION scripts/generate_launcher_icons.py app/res app/src/com/velo/browser app/test/com/velo/browser/SvgAndIconEngineTest.java
git commit -m "feat(icons): add W3C SVG arc parser, Chrome theme tokens, and unified Velo launcher icons"
```

---

### Task 2: Browser Core Models — URL Classifier, Hardened JS Bridge Guard & Tab/Bookmark/History Storage

**Files:**
- Create: `app/src/com/velo/browser/UrlClassifier.java`, `app/src/com/velo/browser/JsBridgeGuard.java`, `app/src/com/velo/browser/BrowserStorage.java`, `app/src/com/velo/browser/VeloConfig.java`
- Test: `app/test/com/velo/browser/UrlSecurityAndStorageTest.java`

**Interfaces:**
- Produces:
  - `UrlClassifier.resolveInput(String rawInput, String searchTemplate) -> String` (returns `https://...` for bare domains/IPs, `http://127.0.0.1...`/`http://localhost...` unchanged, search URL for anything with spaces or non-host text, `velo://...` for internal commands)
  - `UrlClassifier.formatDisplayHost(String url) -> String`
  - `UrlClassifier.upgradeExternalHttpToHttps(String url) -> String`
  - `JsBridgeGuard` (`newSessionToken() -> String`, `canNotify(String expectedToken, String givenToken, String mainFrameUrl, String reportedPageUrl) -> boolean`, `canRunPrivilegedAction(String expectedToken, String givenToken, String mainFrameUrl, String reportedPageUrl, long lastTouchMs, long nowMs) -> boolean` with `MAX_GESTURE_AGE_MS = 2500L`)
  - `BrowserStorage` (`TabState`, `BookmarkItem`, `HistoryItem`, `ShortcutItem`, `DownloadItem` + pure-Java JSON/line serialization & `File`-backed load/save helpers; `recordHistory` and `saveTabs` are strict no-ops when `incognito == true`)
  - `VeloConfig` (Android `SharedPreferences` config for search engine, theme mode `0=System,1=Light,2=Dark`, desktop mode, Brave Shields, Secure DNS, video bar & background play)

- [ ] **Step 1: Write the failing test `app/test/com/velo/browser/UrlSecurityAndStorageTest.java`**

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `javac -d /tmp/velo-t2 app/test/com/velo/browser/UrlSecurityAndStorageTest.java`
Expected: FAIL (`cannot find symbol UrlClassifier` / `JsBridgeGuard` / `BrowserStorage`)

- [ ] **Step 3: Implement `UrlClassifier.java`, `JsBridgeGuard.java`, `BrowserStorage.java`, and `VeloConfig.java`**

- `JsBridgeGuard` compares tokens in constant time, extracts normalized lowercase host from `mainFrameUrl` and `reportedPageUrl` (rejecting empty/null/`javascript:`/`data:` mismatches), and enforces `lastTouchMs > 0 && nowMs >= lastTouchMs && (nowMs - lastTouchMs) <= 2500L`.
- `BrowserStorage` writes atomically (`tmp` file + `renameTo`) with UTF-8 encoding and logs `IOException` via `VeloLog.w`.

- [ ] **Step 4: Run tests to verify they pass**

Run:
```bash
rm -rf /tmp/velo-t2 && mkdir -p /tmp/velo-t2
javac -encoding UTF-8 -bootclasspath /root/Android/Sdk/platforms/android-35/android.jar -d /tmp/velo-t2 \
  app/src/com/velo/browser/*.java app/test/com/velo/browser/*.java
java -ea -cp /tmp/velo-t2:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.SvgAndIconEngineTest
java -ea -cp /tmp/velo-t2:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.UrlSecurityAndStorageTest
```
Expected: Both `SVG_AND_ICON_ENGINE_TEST_PASSED` and `URL_SECURITY_AND_STORAGE_TEST_PASSED`.

- [ ] **Step 5: Commit**

```bash
git add app/src/com/velo/browser app/test/com/velo/browser/UrlSecurityAndStorageTest.java
git commit -m "feat(security): add HTTPS-first URL classifier, capability-token JS bridge guard, and storage model"
```

---

### Task 3: True Video-Only PiP Controller, Hardened Video Content Script & Privacy Engines Migration

**Files:**
- Create: `app/assets/brave_shields_rules.txt` (copied from `apktool-tree/assets/brave_shields_rules.txt`), `app/src/com/velo/browser/PipIsolationController.java`, `app/src/com/velo/browser/VeloVideoScriptBuilder.java`, `app/src/com/velo/browser/VeloVideoSniffer.java`, `app/src/com/velo/browser/CocCocVideoMath.java`, `app/src/com/velo/browser/BraveShieldsMatcher.java`, `app/src/com/velo/browser/BraveScriptlets.java`, `app/src/com/velo/browser/BraveShieldsEngine.java`, `app/src/com/velo/browser/DnsPacketCodec.java`, `app/src/com/velo/browser/SecureDnsConfig.java`, `app/src/com/velo/browser/DoHClient.java`, `app/src/com/velo/browser/VeloDnsVpnService.java`, `app/src/com/velo/browser/VeloDnsConsentActivity.java`
- Create (migrated & expanded tests): `app/test/com/velo/browser/PipAndVideoScriptTest.java`, `app/test/com/velo/browser/BraveShieldsMatcherTest.java`, `app/test/com/velo/browser/DnsPacketCodecTest.java`, `app/test/com/velo/browser/SecureDnsProviderTest.java`, `app/test/com/velo/browser/VeloVideoSnifferTest.java`

**Interfaces:**
- Consumes: `VeloLog`, `SvgPathParser`, `VeloVideoGlyphs`, `JsBridgeGuard`, `VeloConfig`
- Produces:
  - `PipIsolationController`:
    - `clampAspectRatio(int videoW, int videoH) -> int[]` (`[num, den]`, defaults `[16, 9]` if `<=0`, clamped strictly to `[100, 239]..[239, 100]`)
    - `computeSourceRectOnScreen(int webViewScreenX, int webViewScreenY, int webViewW, int webViewH, float cssLeft, float cssTop, float cssW, float cssH, float pageScale) -> int[]` (`[left, top, right, bottom]` clipped to WebView bounds, or `null` if invalid/offscreen)
    - `buildDomPipIsolationJs() -> String` (defines `window.__veloEnterOsPip()` and `window.__veloExitOsPip()`: tags `<video>` with `data-velo-pip-target="1"` and every ancestor up to `<html>` with `data-velo-pip-chain="1"`, injects `<style id="__velo_pip_isolation">` setting `html,body,[data-velo-pip-chain]{background:#000!important;transform:none!important;contain:none!important;filter:none!important;perspective:none!important;clip-path:none!important;overflow:visible!important;margin:0!important;padding:0!important;border:0!important;position:static!important;}` + `body *:not([data-velo-pip-chain]):not([data-velo-pip-target]){visibility:hidden!important;opacity:0!important;pointer-events:none!important;}` + `video[data-velo-pip-target="1"]{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;object-fit:contain!important;background:#000!important;visibility:visible!important;opacity:1!important;z-index:2147483647!important;margin:0!important;padding:0!important;}`)
  - `VeloVideoScriptBuilder.buildContentScript(String bridgeToken, boolean barEnabled, boolean bgEnabled, String shieldScriptlet) -> String` (uses `window.__veloBridge`, closes over `var TOKEN='...'`, never exposes `TOKEN` on `window`, reports `onVideoRect` on `play`/`loadedmetadata`/`resize`/`scroll`, zero `.innerHTML`, zero emojis)

- [ ] **Step 1: Write the failing test `app/test/com/velo/browser/PipAndVideoScriptTest.java`**

```java
package com.velo.browser;

public class PipAndVideoScriptTest {
    public static void main(String[] args) {
        // 1. Aspect ratio clamping within Android PiP [100/239, 239/100]
        int[] fallback = PipIsolationController.clampAspectRatio(0, 0);
        assert fallback[0] == 16 && fallback[1] == 9;
        int[] normal16x9 = PipIsolationController.clampAspectRatio(1920, 1080);
        assert Math.abs((normal16x9[0] / (double) normal16x9[1]) - (16.0 / 9.0)) < 0.02;
        int[] ultraTall = PipIsolationController.clampAspectRatio(300, 1200); // 0.25 < 0.4184
        double tallR = ultraTall[0] / (double) ultraTall[1];
        assert tallR >= (100.0 / 239.0) - 1e-6 && tallR <= 0.43;
        int[] ultraWide = PipIsolationController.clampAspectRatio(3000, 500); // 6.0 > 2.39
        double wideR = ultraWide[0] / (double) ultraWide[1];
        assert wideR <= (239.0 / 100.0) + 1e-6 && wideR >= 2.38;

        // 2. CSS rect -> Screen sourceRectHint conversion
        int[] rect = PipIsolationController.computeSourceRectOnScreen(0, 168, 1080, 2000, 0f, 50f, 360f, 202.5f, 3.0f);
        assert rect != null && rect[0] == 0 && rect[1] == 318 && rect[2] == 1080 && rect[3] == 926;
        assert PipIsolationController.computeSourceRectOnScreen(0, 168, 1080, 2000, 0f, -500f, 360f, 100f, 3.0f) == null;

        // 3. Hardened JS content script: __veloBridge + closed token + ancestor PiP isolation + zero innerHTML
        String token = "0123456789abcdef0123456789abcdef";
        String js = VeloVideoScriptBuilder.buildContentScript(token, true, true, "");
        assert !js.contains(".innerHTML") : "No innerHTML allowed (TrustedHTML CSP)";
        assert !js.contains("__viaCocCoc") : "Legacy __viaCocCoc bridge name must be gone";
        assert js.contains("__veloBridge") : "Must call __veloBridge";
        assert js.contains("var TOKEN='" + token + "'") && !js.contains("window.TOKEN");
        assert js.contains("data-velo-pip-chain") && js.contains("__velo_pip_isolation")
                && js.contains("transform:none!important") && js.contains("visibility:hidden!important")
                : "Must include ancestor-chain DOM isolation for true video-only PiP";
        assert js.contains("onVideoRect") : "Must report live video bounding rect for Home-gesture sourceRectHint";
        System.out.println("PIP_AND_VIDEO_SCRIPT_TEST_PASSED");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `javac -d /tmp/velo-t3 app/test/com/velo/browser/PipAndVideoScriptTest.java`
Expected: FAIL (`cannot find symbol PipIsolationController`)

- [ ] **Step 3: Implement `PipIsolationController`, updated `VeloVideoScriptBuilder`, and migrate privacy/DNS/video pure engines into `com.velo.browser` with zero `catch (Throwable ignored)`**

- Copy `apktool-tree/assets/brave_shields_rules.txt` -> `app/assets/brave_shields_rules.txt`.
- Replace every `catch (Throwable ignored)` / `catch (IOException ignored)` in migrated `BraveShieldsMatcher`, `BraveShieldsEngine`, `DoHClient`, `VeloDnsVpnService`, etc. with typed catches routed to `VeloLog.w(TAG, "context", e)`.
- Migrate the 4 engine unit tests (`BraveShieldsMatcherTest`, `DnsPacketCodecTest`, `SecureDnsProviderTest`, `VeloVideoSnifferTest`) to `app/test/com/velo/browser/` pointing at `app/assets/brave_shields_rules.txt` (with zero dependency on `apktool-tree`).

- [ ] **Step 4: Run all 7 unit test suites to verify they pass**

Run:
```bash
rm -rf /tmp/velo-t3 && mkdir -p /tmp/velo-t3
javac -encoding UTF-8 -bootclasspath /root/Android/Sdk/platforms/android-35/android.jar -d /tmp/velo-t3 \
  app/src/com/velo/browser/*.java app/test/com/velo/browser/*.java
for t in SvgAndIconEngineTest UrlSecurityAndStorageTest PipAndVideoScriptTest BraveShieldsMatcherTest DnsPacketCodecTest SecureDnsProviderTest VeloVideoSnifferTest; do
  java -ea -cp /tmp/velo-t3:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.$t
done
```
Expected: All 7 suites print `*_PASSED`.

- [ ] **Step 5: Commit**

```bash
git add app/assets/brave_shields_rules.txt app/src/com/velo/browser app/test/com/velo/browser
git commit -m "feat(pip,privacy): add video-only PiP ancestor isolator, token-guarded video script, and clean privacy engines"
```

---

### Task 4: Video Bridge with OS PiP Media Controls, Cinema Player & Chrome-Styled Privacy Activities

**Files:**
- Create: `app/src/com/velo/browser/VeloVideoBridge.java`, `app/src/com/velo/browser/VeloCinemaPlayerActivity.java`, `app/src/com/velo/browser/VeloShieldsActivity.java`, `app/src/com/velo/browser/VeloSecureDnsActivity.java`, `app/src/com/velo/browser/VeloVoiceSearchActivity.java`
- Test: `app/test/com/velo/browser/VideoOrientationAndMathTest.java`

**Interfaces:**
- Consumes: `ChromeTheme`, `VeloIcons`, `JsBridgeGuard`, `PipIsolationController`, `VeloVideoScriptBuilder`, `VeloVideoSniffer`, `CocCocVideoMath`, `BraveShieldsEngine`, `VeloDnsVpnService`, `VeloConfig`
- Produces:
  - `VeloVideoBridge`:
    - `attachToWebView(WebView wv, VideoUiCallback cb)` (registers touch listener recording `SystemClock.uptimeMillis()`, rotates fresh 128-bit `bridgeToken` on main-frame navigation, binds `__veloBridge`)
    - `buildInjectedScriptForWebView(Context ctx, WebView wv) -> String`
    - `onResourceRequest(WebView wv, String resourceUrl, String pageUrl)`
    - `enterVideoOnlyPip(Activity act, WebView wv, View fullscreenCustomView)` (1: if `fullscreenCustomView != null`, hides chrome & enters PiP immediately on fullscreen container; 2: if direct MP4/M3U8 sniffed & user prefers or inline `<video>` is MSE, runs `window.__veloEnterOsPip()`, hides browser chrome, sets `#000000` background, builds `PictureInPictureParams` with `sourceRectHint`, clamped aspect ratio, and 3 `RemoteAction` buttons `ACTION_PIP_REWIND`, `ACTION_PIP_PLAY_PAUSE`, `ACTION_PIP_FORWARD`, waits for JS frame callback on button tap or uses pre-synced `PictureInPictureParams` on `onUserLeaveHint`)
    - `onPipModeChanged(Activity act, WebView wv, boolean inPip)` & `handlePipControlBroadcast(WebView wv, String controlAction)`
    - `showVideoActionSheet(Activity act, WebView wv, View fullscreenCustomView)` (Chrome Material 3 bottom sheet)
  - `VeloCinemaPlayerActivity.launch(Context, String url, String referer, String ua, String title, int posMs)` & `triggerDownload(Context, String url, String referer, String ua, String title)` (hides all HUD/top/bottom bars in `onPictureInPictureModeChanged(true)` and registers OS PiP `RemoteAction` media controls!)
  - `VeloShieldsActivity.launch(Context, String activePageUrl)` & `VeloSecureDnsActivity.launch(Context)` restyled in clean Chrome Material 3 Light/Dark cards & switches.

- [ ] **Step 1: Write the failing test `app/test/com/velo/browser/VideoOrientationAndMathTest.java`**

```java
package com.velo.browser;

public class VideoOrientationAndMathTest {
    public static void main(String[] args) {
        assert CocCocVideoMath.initialOrientation() == 6;
        assert CocCocVideoMath.orientationForVideoSize(1920, 1080, false, 6) == 6;
        assert CocCocVideoMath.orientationForVideoSize(1080, 1920, false, 6) == 1;
        assert CocCocVideoMath.orientationForVideoSize(1080, 1920, true, 6) == 6;
        int[] fit = CocCocVideoMath.computeVideoSize(2400, 1080, 1920, 1080, CocCocVideoMath.MODE_FIT);
        assert fit[0] == 1920 && fit[1] == 1080;
        assert "ACTION_VELO_PIP_PLAY_PAUSE".equals(VeloVideoBridge.ACTION_PIP_PLAY_PAUSE);
        assert "ACTION_VELO_PIP_REWIND".equals(VeloVideoBridge.ACTION_PIP_REWIND);
        assert "ACTION_VELO_PIP_FORWARD".equals(VeloVideoBridge.ACTION_PIP_FORWARD);
        System.out.println("VIDEO_ORIENTATION_AND_MATH_TEST_PASSED");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `javac -d /tmp/velo-t4 app/test/com/velo/browser/VideoOrientationAndMathTest.java`
Expected: FAIL (`cannot find symbol VeloVideoBridge`)

- [ ] **Step 3: Implement `VeloVideoBridge`, `VeloCinemaPlayerActivity`, `VeloShieldsActivity`, `VeloSecureDnsActivity`, and `VeloVoiceSearchActivity`**

- Ensure zero `catch (Throwable ignored)` — every caught exception is typed and logged through `VeloLog`.
- In `VeloCinemaPlayerActivity`, override `onUserLeaveHint()` and `onPictureInPictureModeChanged(boolean)` to hide `topBar`, `bottomBar`, `centerHudBox`, `unlockChip` completely while in PiP and attach Play/Pause/-10s/+10s `RemoteAction` icons built from `VeloIcons` rendered to `Bitmap` -> `Icon.createWithBitmap`.

- [ ] **Step 4: Compile all Android + test classes and run all 8 unit tests**

Run:
```bash
rm -rf /tmp/velo-t4 && mkdir -p /tmp/velo-t4
javac -encoding UTF-8 -bootclasspath /root/Android/Sdk/platforms/android-35/android.jar -d /tmp/velo-t4 \
  app/src/com/velo/browser/*.java app/test/com/velo/browser/*.java
for t in SvgAndIconEngineTest UrlSecurityAndStorageTest PipAndVideoScriptTest BraveShieldsMatcherTest DnsPacketCodecTest SecureDnsProviderTest VeloVideoSnifferTest VideoOrientationAndMathTest; do
  java -ea -cp /tmp/velo-t4:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.$t
done
```
Expected: All 8 suites print `*_PASSED`.

- [ ] **Step 5: Commit**

```bash
git add app/src/com/velo/browser app/test/com/velo/browser/VideoOrientationAndMathTest.java
git commit -m "feat(video): add guarded VeloVideoBridge, RemoteAction video-only PiP, Cinema player, and Chrome privacy screens"
```

---

### Task 5: Complete Chrome Android UI Shell (`VeloBrowserActivity` & `VeloIncognitoActivity`)

**Files:**
- Create: `app/src/com/velo/browser/ChromeNtpView.java`, `app/src/com/velo/browser/ChromeOmniboxOverlay.java`, `app/src/com/velo/browser/ChromeOverflowMenu.java`, `app/src/com/velo/browser/ChromeTabSwitcherView.java`, `app/src/com/velo/browser/ChromeSheets.java`, `app/src/com/velo/browser/VeloBrowserActivity.java`, `app/src/com/velo/browser/VeloIncognitoActivity.java`, `app/AndroidManifest.xml`, `app/res/xml/network_security_config.xml`, `app/res/values/strings.xml`, `app/res/values/styles.xml`
- Test: `app/test/com/velo/browser/ChromeUiContractTest.java`

**Interfaces:**
- Consumes: All classes from Tasks 1–4.
- Produces:
  - `VeloBrowserActivity`:
    - 56dp Chrome Top Toolbar (`tag="chrome_top_toolbar"`): Home button (`contentDescription="Trang chủ"`), 40dp Omnibox capsule (`tag="chrome_omnibox_pill"`, left status icon `contentDescription="Thông tin trang"`, domain/hint `TextView`, contextual Video chip `contentDescription="Video trên trang"`), Chrome rounded-square Tab Counter (`tag="chrome_tab_switcher_btn"`, `contentDescription="Chuyển tab"`, long-press quick menu), and `⋮` button (`contentDescription="Tùy chọn khác"`).
    - `2dp` Chrome blue progress bar along toolbar bottom edge.
    - `ChromeNtpView` (`tag="chrome_ntp_view"`): 0ms native Start Page (`Velo` wordmark / Incognito header, 52dp Chrome search pill + Mic button, 4×2 circular shortcut grid with long-press Edit/Delete & `+ Thêm`, subtle bottom Shields & DNS status chip).
    - `ChromeOmniboxOverlay`: instant URL/query input, select-all on open, `×` clear, Voice button, `"Dán và truy cập"`, live async Google Suggest (`https://suggestqueries.google.com/complete/search?client=firefox&q=...`) + Bookmarks + History matches.
    - `ChromeOverflowMenu`: top 5-icon action bar (`Tiến tới`, `Đánh dấu trang`, `Tệp đã tải xuống`, `Thông tin trang`, `Tải lại`) + vertical Chrome menu rows (`Tab mới`, `Tab ẩn danh mới`, `Lịch sử`, `Tệp đã tải xuống`, `Dấu trang`, `Tìm trong trang`, `Trang web cho máy tính` with checkbox, `Chặn quảng cáo`, `DNS bảo mật`, `Cài đặt`).
    - `ChromeTabSwitcherView`: full-screen 2-column card grid with live `Bitmap` WebView thumbnails, `+ Tab mới`, `[ Tab thường | Ẩn danh ]` switcher, `×` close button, `Đóng tất cả`.
    - `ChromeSheets`: Site Info bottom sheet, Bookmarks manager, History + Clear Browsing Data sheet, Downloads manager (`DownloadManager` + `blob:`/`data:` saver), Settings sheet (Search engine, Theme Light/Dark/System, Shields, DNS, Video bar, Background play, About Velo `1.0.3`), Find-in-Page bar, and Link/Image long-press menu.
    - Full WebView engine: `WebChromeClient.onShowCustomView` dedicated black `fullscreenVideoContainer` (hiding WebView & toolbar completely), `<input type="file">` chooser, `onCreateWindow` popup blocker/new-tab handler, `BraveShieldsEngine.shouldBlockRequest` + cosmetic CSS & `VeloVideoBridge` JS injection, HTTPS-first upgrade + clean HTTPS-only notice card when an external `http://` host refuses TLS, and complete OS PiP lifecycle (`onUserLeaveHint`, `onPictureInPictureModeChanged`, `BroadcastReceiver` for PiP media buttons).
  - `VeloIncognitoActivity extends VeloBrowserActivity` (`android:process=":incognito"`): calls `WebView.setDataDirectorySuffix("velo_incognito")` on API 28+, isolates cookies/DOM storage, applies Chrome dark `#202124` Incognito theme, never writes to `BrowserStorage`, and wipes cookies/storage/cache when closing all incognito tabs.

- [ ] **Step 1: Write the failing test `app/test/com/velo/browser/ChromeUiContractTest.java`**

```java
package com.velo.browser;

import java.util.List;

public class ChromeUiContractTest {
    public static void main(String[] args) {
        // Verify Chrome Overflow Menu items & quick actions exact order and Vietnamese labels
        List<String> quick = ChromeOverflowMenu.quickActionLabels();
        assert quick.size() == 5 && "Tiến tới".equals(quick.get(0)) && "Đánh dấu trang".equals(quick.get(1))
                && "Tải lại".equals(quick.get(4));
        List<String> rows = ChromeOverflowMenu.menuRowLabels();
        assert rows.contains("Tab mới") && rows.contains("Tab ẩn danh mới")
                && rows.contains("Trang web cho máy tính") && rows.contains("Chặn quảng cáo")
                && rows.contains("DNS bảo mật") && rows.contains("Cài đặt");

        // Verify Chrome theme palette avoids legacy beige/serif AI tokens
        assert ChromeTheme.LIGHT_BG == 0xFFFFFFFF : "Chrome light toolbar/page must be pure #FFFFFF";
        assert ChromeTheme.LIGHT_OMNIBOX == 0xFFF1F3F4 : "Chrome light omnibox pill must be #F1F3F4";
        assert ChromeTheme.DARK_BG == 0xFF1F1F1F : "Chrome dark bg must be #1F1F1F";
        assert ChromeTheme.INCOGNITO_BG == 0xFF202124 : "Chrome incognito bg must be #202124";
        System.out.println("CHROME_UI_CONTRACT_TEST_PASSED");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `javac -d /tmp/velo-t5 app/test/com/velo/browser/ChromeUiContractTest.java`
Expected: FAIL (`cannot find symbol ChromeOverflowMenu`)

- [ ] **Step 3: Implement `ChromeNtpView`, `ChromeOmniboxOverlay`, `ChromeOverflowMenu`, `ChromeTabSwitcherView`, `ChromeSheets`, `VeloBrowserActivity`, `VeloIncognitoActivity`, `app/AndroidManifest.xml`, and `app/res/` XMLs**

- `app/AndroidManifest.xml` declares `minSdkVersion="24"`, `targetSdkVersion="35"`, `allowBackup="false"`, `usesCleartextTraffic="false"`, `networkSecurityConfig="@xml/network_security_config"`, `icon="@mipmap/ic_launcher"`, `roundIcon="@mipmap/ic_launcher_round"`, and zero Firebase / `AD_ID` / `QUERY_ALL_PACKAGES` / `REQUEST_INSTALL_PACKAGES` / `mark.via` components.

- [ ] **Step 4: Compile all Android + test sources against `android.jar` and run all 9 unit test suites**

Run:
```bash
rm -rf /tmp/velo-t5 && mkdir -p /tmp/velo-t5
javac -encoding UTF-8 -source 1.8 -target 1.8 -bootclasspath /root/Android/Sdk/platforms/android-35/android.jar \
  -d /tmp/velo-t5 app/src/com/velo/browser/*.java app/test/com/velo/browser/*.java
for t in SvgAndIconEngineTest UrlSecurityAndStorageTest PipAndVideoScriptTest BraveShieldsMatcherTest DnsPacketCodecTest SecureDnsProviderTest VeloVideoSnifferTest VideoOrientationAndMathTest ChromeUiContractTest; do
  java -ea -cp /tmp/velo-t5:/root/Android/Sdk/platforms/android-35/android.jar com.velo.browser.$t
done
```
Expected: Zero compiler errors and all 9 suites print `*_PASSED`.

- [ ] **Step 5: Commit**

```bash
git add app/AndroidManifest.xml app/res app/src/com/velo/browser app/test/com/velo/browser/ChromeUiContractTest.java
git commit -m "feat(chrome-ui): implement pure native Chrome Android browser shell, isolated Incognito process, and clean Manifest"
```

---

### Task 6: Remove Legacy Via/Keystore Files, Pure `aapt2`+`d8` Build Pipeline, Real Security Gates & GitHub Actions CI

**Files:**
- Delete: `apktool-tree/`, `mod-java/`, `keystore/`, `out/`
- Modify: `.gitignore`, `build_velo_apk.py`, `verify_velo_apk.py`, `.github/workflows/android.yml`, `README.md`, `CHANGELOG.md`
- Create (outside repo, chmod 600): `/root/.config/velo/velo-release.jks`, `/root/.config/velo/velo-keystore-secrets.txt`

**Interfaces:**
- Consumes: `VERSION` (`1.0.3`), `app/AndroidManifest.xml`, `app/res/`, `app/assets/`, `app/src/com/velo/browser/*.java`, `app/test/com/velo/browser/*Test.java`
- Produces:
  - `python3 -B build_velo_apk.py` -> runs all 9 unit tests, runs `scripts/generate_launcher_icons.py`, compiles `app/res/` with `aapt2 compile`, links APK + `R.java` with `aapt2 link --min-sdk-version 24 --target-sdk-version 35 --version-code 10003 --version-name 1.0.3 -A app/assets`, compiles Java + `R.java` with `javac`, dexes with `d8 --min-api 24`, `zipalign`, and signs `out/Velo-1.0.3-vi.apk` using `VELO_KEYSTORE_BASE64` / `VELO_KEYSTORE_FILE` (or `/root/.config/velo/velo-release.jks` if configured via env, falling back to ephemeral random `build/debug-ephemeral.jks` with zero hardcoded repo password!).
  - `python3 -B verify_velo_apk.py` -> 10 strict gates checking:
    1. APK Signature v2/v3 verified (`apksigner verify`).
    2. `aapt2 dump badging`: `name='com.velo.browser'`, `versionName='1.0.3'` matching `VERSION`, `versionCode='10003'`, `sdkVersion:'24'` matching `d8 --min-api 24`, `application-label:'Velo'`.
    3. Lightweight native footprint (`0.20 MB < size < 3.50 MB`).
    4. Compiled `AndroidManifest.xml` (`aapt2 dump xmltree`): `allowBackup == false`, `usesCleartextTraffic == false`, zero `AD_ID`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `firebase`, `AppMeasurement`, `mark.via`.
    5. Launcher icons: all 5 mipmap densities (`mdpi..xxxhdpi`) present for BOTH `ic_launcher.png` and distinct `ic_launcher_round.png` + adaptive `mipmap-anydpi-v26`, zero `cc.png`/`cd.png`.
    6. Bytecode DEX check: DEX header version matches API 24 (`035`/`037`), zero `mark/via` or `__viaCocCoc` strings in `classes.dex`, presence of `VeloBrowserActivity`, `VeloIncognitoActivity`, `PipIsolationController`, `JsBridgeGuard`.
    7. Source code hygiene: 0 occurrences of `catch (Throwable ignored)` or empty `catch` blocks, 0 emojis, 0 `.innerHTML`, 0 committed `.jks`/`.keystore` files or `viamod***` anywhere in tracked git files.
    8. Bundled `assets/brave_shields_rules.txt` > 200 KB.

- [ ] **Step 1: Update `verify_velo_apk.py` with the 8 strict gates and run it first to watch it fail against the old state**

Run: `python3 -B verify_velo_apk.py`
Expected: FAIL (`Missing built APK: .../out/Velo-1.0.3-vi.apk`)

- [ ] **Step 2: Delete `apktool-tree/`, `mod-java/`, `keystore/`, `out/`; update `.gitignore`; generate `/root/.config/velo/velo-release.jks` (RSA-4096, random 32-char password saved in `/root/.config/velo/velo-keystore-secrets.txt` chmod 600); implement `build_velo_apk.py`, `.github/workflows/android.yml`, `README.md`, and `CHANGELOG.md`**

- `.github/workflows/android.yml`: removes Apktool download completely (faster CI!), passes `VELO_KEYSTORE_BASE64`, `VELO_KEYSTORE_PASSWORD`, `VELO_KEY_ALIAS`, `VELO_KEY_PASSWORD` from `secrets.*`, always runs `build_velo_apk.py` + `verify_velo_apk.py` + `upload-artifact`, and runs `Publish GitHub Release` **only when `env.HAS_RELEASE_KEYSTORE == 'true'`** (using `softprops/action-gh-release@v2` overwriting/publishing `v${VERSION}` cleanly or creating `v${VERSION}` so pushes with bumped or updated releases work reliably without failing or publishing throwaway debug keys).

- [ ] **Step 3: Run `build_velo_apk.py` and `verify_velo_apk.py` to verify full build & all gates pass**

Run:
```bash
python3 -B build_velo_apk.py
python3 -B verify_velo_apk.py
```
Expected: `BUILD_SUCCESS: .../out/Velo-1.0.3-vi.apk` and `ALL_VERIFICATION_GATES_PASSED`.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "build(native): replace apktool/Via pipeline with pure aapt2+d8 build, remove public keystore, and harden CI gates"
```

---

### Task 7: Live Android Emulator (`emulator-5556`) UI & Video-Only PiP Pixel Verification + Git History Purge

**Files:**
- Create: `scripts/verify_emulator_e2e.py`

**Interfaces:**
- Consumes: `out/Velo-1.0.3-vi.apk` signed with `/root/.config/velo/velo-release.jks` (or ephemeral build key) and connected `emulator-5556`.
- Produces:
  - Automated E2E harness `python3 -B scripts/verify_emulator_e2e.py` that:
    1. Uninstalls old `com.velo.browser` and installs `out/Velo-1.0.3-vi.apk` via `adb -s emulator-5556 install -r`.
    2. Launches `com.velo.browser/.VeloBrowserActivity`, dumps `uiautomator dump`, and asserts Chrome UI elements (`Trang chủ`, `Tìm kiếm hoặc nhập địa chỉ web`, `Chuyển tab`, `Tùy chọn khác`, `Velo` NTP shortcuts, zero `Via` strings, zero crashes in `logcat -b crash`).
    3. Opens Chrome `⋮` Overflow Menu -> verifies `Tab mới`, `Tab ẩn danh mới`, `Trang web cho máy tính`, `Chặn quảng cáo`, `DNS bảo mật`, `Cài đặt`; opens Tab Switcher -> verifies multi-tab grid & opens a second tab.
    4. Starts a local HTTP server bound to `127.0.0.1:18765` (with `adb reverse tcp:18765 tcp:18765`) serving `pip_test.html`: a bright red `#FF0000` webpage header/footer/sidebar wrapping a playing HTML5 `<video>` (generated pure green `#00CC44` canvas-stream / MP4 video) inside a `transform: translate3d(0,0,0); overflow: hidden` container!
    5. Navigates Velo to `http://127.0.0.1:18765/pip_test.html`, starts playback, triggers OS PiP (pressing Home `KEYCODE_HOME` / PiP button), verifies `dumpsys window` / `dumpsys activity activities` reports `inPictureInPictureMode` / pinned task for `com.velo.browser`, captures `screencap -p`, crops the PiP window bounds from `dumpsys`, and asserts **green/black video pixels dominate and bright-red `#FF0000` webpage banner pixels == 0%**!

- [ ] **Step 1: Write `scripts/verify_emulator_e2e.py` and execute it against `emulator-5556`**

Run: `python3 -B scripts/verify_emulator_e2e.py`
Expected: `EMULATOR_E2E_CHROME_UI_AND_VIDEO_ONLY_PIP_PASSED` (if any UI layout or PiP crop defect surfaces on real Android framework, debug systematically via `systematic-debugging`, add regression unit test, rebuild, and re-run until 100% green).

- [ ] **Step 2: Commit E2E verification script**

```bash
git add scripts/verify_emulator_e2e.py
git commit -m "test(e2e): add automated Android emulator Chrome UI and pixel-level video-only PiP verification"
```

- [ ] **Step 3: Purge leaked `velo.jks` & `viamod***` from Git history and push clean `1.0.3` history to `origin`**

- Rewrite git history onto a clean root (or `git filter-repo` / orphan clean branch preserving docs, clean code, and commits without any historical `keystore/velo.jks` or `viamod***` blobs), run `git log --all --stat` & `git grep viamod*** $(git rev-list --all)` to verify **0 matches across all commits**, delete remote `v1.0.0` and `v1.0.1` tags on `origin`, and force-push clean `main` (per user's explicit confirmation).
