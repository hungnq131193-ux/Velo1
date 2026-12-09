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
        assert js.contains("will-change:none!important") && js.contains("backdrop-filter:none!important")
                && js.contains("window.scrollTo(0,0)")
                : "PiP isolation must neutralize will-change/backdrop-filter and scroll to (0,0)";

        // Even when both optional UI switches (video bar & background play) are OFF,
        // video detection, sourceRectHint reporting, and __veloEnterOsPip DOM isolation MUST remain active!
        String jsBothOff = VeloVideoScriptBuilder.buildContentScript(token, false, false, "");
        assert jsBothOff.contains("__veloEnterOsPip") && jsBothOff.contains("onVideoRect")
                && jsBothOff.contains("var BRIDGE=window.__veloBridge;")
                : "PiP DOM isolation and video detection must remain active when bar & bgplay are off";
        for (int i = 0; i < js.length(); i++) {
            char ch = js.charAt(i);
            assert ch < 0x2600 || ch == '\u2022' : "No emoji allowed in JS";
        }
        System.out.println("PIP_AND_VIDEO_SCRIPT_TEST_PASSED");
    }
}
