package com.velo.browser;

import android.content.Context;

/**
 * Page-level Brave Shields scriptlets:
 * 1. Clean URLs (strips fbclid, gclid, utm_*, mc_eid, igshid via history.replaceState)
 * 2. YouTube Mobile video ad auto-skip & promoted feed renderer cleanup
 */
public final class BraveScriptlets {

    private BraveScriptlets() {
    }

    public static String getPageScriptlet(Context ctx) {
        if (ctx == null || !VeloConfig.isBraveShieldsEnabled(ctx)) {
            return "";
        }
        boolean cleanUrls = VeloConfig.isBraveCleanUrlsEnabled(ctx);
        return "(function(){"
                + "if(window.__veloShieldBooted)return;window.__veloShieldBooted=true;"
                + "var host=(location.hostname||'').toLowerCase();"
                + (cleanUrls
                ? "try{if(location.search&&location.search.length>1){"
                + "var BAD={fbclid:1,gclid:1,dclid:1,msclkid:1,twclid:1,yclid:1,mc_eid:1,igshid:1,"
                + "utm_source:1,utm_medium:1,utm_campaign:1,utm_term:1,utm_content:1,utm_id:1,_hsenc:1,_hsmi:1,mkt_tok:1,vero_id:1};"
                + "var u=new URL(location.href),ch=false;"
                + "Array.from(u.searchParams.keys()).forEach(function(k){if(BAD[k.toLowerCase()]){u.searchParams.delete(k);ch=true;}});"
                + "if(ch&&history.replaceState)history.replaceState(null,'',u.toString());}}catch(e){}"
                : "")
                + "if(host.indexOf('youtube.com')>=0||host==='youtu.be'){"
                + "var ytRule='ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-companion-ad-renderer,"
                + "ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,#masthead-ad,.ytp-ad-overlay-container,"
                + ".ytp-ad-message-container,ytm-statement-banner-renderer{display:none!important;}';"
                + "var ytOk=false;try{if(window.CSSStyleSheet&&document.adoptedStyleSheets!==undefined){"
                + "var ys=new CSSStyleSheet();ys.replaceSync(ytRule);"
                + "document.adoptedStyleSheets=document.adoptedStyleSheets.concat([ys]);ytOk=true;}}catch(e){}"
                + "if(!ytOk){var ytCss=document.createElement('style');ytCss.textContent=ytRule;"
                + "var yr=document.head||document.documentElement;if(yr)yr.appendChild(ytCss);}"
                + "setInterval(function(){try{"
                + "var player=document.querySelector('#movie_player.ad-showing,.html5-video-player.ad-showing');"
                + "if(!player)return;"
                + "var btn=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');"
                + "if(btn)btn.click();"
                + "var v=player.querySelector('video');if(v&&v.duration>0&&v.duration<180){v.muted=true;v.currentTime=v.duration;}"
                + "}catch(e){}},500);"
                + "}"
                + "})();";
    }
}
