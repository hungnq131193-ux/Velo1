package com.velo.browser;

/**
 * Pure-Java video-only Picture-in-Picture geometry, aspect-ratio clamping,
 * screen-space sourceRectHint calculator, and CSP-safe DOM ancestor isolator.
 */
public final class PipIsolationController {

    // Android PiP aspect ratio hard bounds: [1/2.39, 2.39/1] => [100/239, 239/100]
    private static final double MIN_RATIO = 100.0 / 239.0;
    private static final double MAX_RATIO = 239.0 / 100.0;

    private PipIsolationController() {
    }

    public static int[] clampAspectRatio(int videoW, int videoH) {
        if (videoW <= 0 || videoH <= 0) {
            return new int[]{16, 9};
        }
        double r = (double) videoW / (double) videoH;
        if (r < MIN_RATIO) {
            return new int[]{100, 239};
        }
        if (r > MAX_RATIO) {
            return new int[]{239, 100};
        }
        int num = (int) Math.round(r * 100.0);
        num = Math.max(42, Math.min(239, num));
        return new int[]{num, 100};
    }

    /**
     * Converts CSS viewport coordinates of a playing {@code <video>} element into absolute
     * screen pixel coordinates clipped to the WebView's visible screen bounds for {@code setSourceRectHint}.
     */
    public static int[] computeSourceRectOnScreen(int webViewScreenX, int webViewScreenY,
                                                  int webViewW, int webViewH,
                                                  float cssLeft, float cssTop,
                                                  float cssW, float cssH,
                                                  float pageScale) {
        if (webViewW <= 0 || webViewH <= 0 || cssW < 32f || cssH < 24f || pageScale <= 0f) {
            return null;
        }
        int rawL = webViewScreenX + Math.round(cssLeft * pageScale);
        int rawT = webViewScreenY + Math.round(cssTop * pageScale);
        int rawR = webViewScreenX + Math.round((cssLeft + cssW) * pageScale);
        int rawB = webViewScreenY + Math.round((cssTop + cssH) * pageScale);

        int clipL = Math.max(webViewScreenX, rawL);
        int clipT = Math.max(webViewScreenY, rawT);
        int clipR = Math.min(webViewScreenX + webViewW, rawR);
        int clipB = Math.min(webViewScreenY + webViewH, rawB);

        if (clipR - clipL < 48 || clipB - clipT < 36) {
            return null;
        }
        return new int[]{clipL, clipT, clipR, clipB};
    }

    /**
     * CSP-safe JS snippet defining {@code window.__veloEnterOsPip()} and {@code window.__veloExitOsPip()}.
     * Isolates the active {@code <video>} in place without detaching it from MSE/React/YouTube controllers,
     * neutralizing ancestor transforms/clipping and hiding 100% of non-ancestor webpage DOM.
     */
    public static String buildDomPipIsolationJs() {
        return "var pipVid=null,pipScrollX=0,pipScrollY=0,pipSheet=null,pipSavedStyle='';"
                + "function clearPipIsolation(){"
                + "var st=document.getElementById('__velo_pip_isolation');"
                + "if(st&&st.parentNode)st.parentNode.removeChild(st);"
                + "if(pipSheet&&document.adoptedStyleSheets){try{var a=document.adoptedStyleSheets,b=[];"
                + "for(var i=0;i<a.length;i++)if(a[i]!==pipSheet)b.push(a[i]);"
                + "document.adoptedStyleSheets=b;}catch(e){}}"
                + "pipSheet=null;"
                + "var ch=document.querySelectorAll('[data-velo-pip-chain],[data-velo-pip-target]');"
                + "for(var i=0;i<ch.length;i++){ch[i].removeAttribute('data-velo-pip-chain');ch[i].removeAttribute('data-velo-pip-target');}"
                + "if(pipVid){try{pipVid.style.cssText=pipSavedStyle||'';}catch(e){}pipVid=null;try{window.scrollTo(pipScrollX,pipScrollY);}catch(e){}}}"
                + "window.__veloEnterOsPip=function(resume){"
                + "var v=miniVid||activeVid||document.querySelector('video');"
                + "if(v&&v.isConnected===false)v=null;"
                + "if(!v){var vs=document.querySelectorAll('video');"
                + "for(var i=0;i<vs.length;i++){if(vs[i].isConnected!==false&&!vs[i].paused){v=vs[i];break;}}"
                + "if(!v&&vs.length)v=vs[0];}"
                + "if(!v)return false;"
                + "if(miniVid)exitInAppMini();"
                + "clearPipIsolation();"
                + "pipVid=v;pipScrollX=window.scrollX||0;pipScrollY=window.scrollY||0;"
                + "try{window.scrollTo(0,0);}catch(e){}"
                + "v.setAttribute('data-velo-pip-target','1');"
                + "pipSavedStyle=v.style.cssText||'';"
                + "try{v.style.cssText='position:fixed!important;left:0!important;top:0!important;right:0!important;bottom:0!important;"
                + "inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;"
                + "object-fit:contain!important;background:#000!important;display:block!important;visibility:visible!important;"
                + "opacity:1!important;z-index:2147483647!important;margin:0!important;padding:0!important;border:0!important;"
                + "transform:none!important;will-change:none!important;';}catch(e){}"
                + "var anc=v.parentNode;"
                + "while(anc){if(anc.nodeType===1)anc.setAttribute('data-velo-pip-chain','1');"
                + "anc=(anc.nodeType===11&&anc.host)?anc.host:anc.parentNode;}"
                + "var css='html,body,[data-velo-pip-chain]{background:#000!important;background-image:none!important;"
                + "color:transparent!important;transform:none!important;contain:none!important;filter:none!important;"
                + "will-change:none!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important;container-type:normal!important;"
                + "perspective:none!important;clip-path:none!important;overflow:hidden!important;margin:0!important;"
                + "padding:0!important;border:0!important;box-shadow:none!important;position:static!important;"
                + "width:100vw!important;height:100vh!important;min-height:0!important;max-width:none!important;max-height:none!important;}"
                + "html::before,html::after,body::before,body::after,[data-velo-pip-chain]::before,[data-velo-pip-chain]::after{"
                + "display:none!important;content:none!important;}"
                + "body *:not([data-velo-pip-chain]):not([data-velo-pip-target]),"
                + "html>*:not(head):not(body):not([data-velo-pip-chain]):not([data-velo-pip-target]){"
                + "display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important;}"
                + "video[data-velo-pip-target=\"1\"]{display:block!important;position:fixed!important;left:0!important;top:0!important;"
                + "right:0!important;bottom:0!important;inset:0!important;width:100vw!important;height:100vh!important;"
                + "max-width:none!important;max-height:none!important;object-fit:contain!important;background:#000!important;"
                + "visibility:visible!important;opacity:1!important;z-index:2147483647!important;margin:0!important;"
                + "padding:0!important;border:0!important;transform:none!important;will-change:none!important;}';"
                + "var applied=false;"
                + "try{if(window.CSSStyleSheet&&document.adoptedStyleSheets!==undefined){"
                + "var sh=new CSSStyleSheet();sh.replaceSync(css);"
                + "document.adoptedStyleSheets=document.adoptedStyleSheets.concat([sh]);pipSheet=sh;applied=true;}}catch(e){}"
                + "if(!applied){var root=document.head||document.documentElement;if(!root)return false;"
                + "var st=document.createElement('style');st.id='__velo_pip_isolation';st.textContent=css;root.appendChild(st);}"
                + "if(bar)bar.style.display='none';"
                + "if(resume&&v.paused){try{var _p=v.play();if(_p&&typeof _p.catch==='function')_p.catch(function(){});}catch(e){}}"
                + "return true;};"
                + "window.__veloExitOsPip=function(){clearPipIsolation();};";
    }
}
