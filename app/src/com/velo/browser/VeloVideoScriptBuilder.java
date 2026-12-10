package com.velo.browser;

/**
 * Pure-Java CSP-safe (zero innerHTML, TrustedHTML-compliant) JavaScript builder for:
 * 1. Capability-token guarded {@code window.__veloBridge} communication (TOKEN closed inside IIFE)
 * 2. Continuous {@code <video>} screen-rect & aspect tracking for instant Home-gesture video-only PiP
 * 3. Ancestor-chain DOM isolation ({@link PipIsolationController#buildDomPipIsolationJs()})
 * 4. In-page video bar & draggable in-app Mini Player
 */
public final class VeloVideoScriptBuilder {

    private VeloVideoScriptBuilder() {
    }

    private static String jsEsc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("'", "\\'");
    }

    public static String buildContentScript(String bridgeToken, boolean barEnabled,
                                            boolean bgEnabled, String shieldScriptlet) {
        String prefix = shieldScriptlet != null ? shieldScriptlet : "";
        String tok = jsEsc(bridgeToken);
        String pMini = jsEsc(VeloVideoGlyphs.MONITOR);
        String pFs = jsEsc(VeloVideoGlyphs.FULLSCREEN);
        String pRot = jsEsc(VeloVideoGlyphs.ROTATE);
        String pDl = jsEsc(VeloVideoGlyphs.DOWNLOAD);
        String pClose = jsEsc(VeloVideoGlyphs.CLOSE);

        return prefix + "(function(){"
                + "if(window.__veloMediaBooted)return;window.__veloMediaBooted=true;"
                + "if(window.top!==window.self)return;"
                + "var BRIDGE=window.__veloBridge;"
                + "var TOKEN='" + tok + "';"
                + "var BAR_ON=" + (barEnabled ? "true" : "false") + ";"
                + "var BG_ON=" + (bgEnabled ? "true" : "false") + ";"
                + "var NS='http://www.w3.org/2000/svg';"
                + "var activeVid=null,bar=null,hideT=null,fsForced=false,scanT=null;"
                + "var miniBox=null,miniOrigParent=null,miniOrigNext=null,miniSavedStyle='',miniVid=null;"
                + "function isDocFs(){return !!(document.fullscreenElement||document.webkitFullscreenElement);}"
                + "function bestSrc(v){if(!v)return '';var s=v.currentSrc||v.src||'';if(!s){var q=v.querySelector('source');if(q)s=q.src||'';}return s;}"
                + "function reportRect(v){if(!v||fsPipActive)return;try{var r=v.getBoundingClientRect();"
                + "if(BRIDGE&&r.width>24&&r.height>24){"
                + "BRIDGE.onVideoRect(TOKEN,location.href,r.left,r.top,r.width,r.height,v.videoWidth||0,v.videoHeight||0);}}catch(e){}}"
                + "function notifyPlay(p,v){try{if(BRIDGE){"
                + "BRIDGE.onMediaState(TOKEN,!!p,v?bestSrc(v):'',location.href,document.title||'');"
                + "if(p&&v)reportRect(v);}}catch(e){}}"
                + "function notifyFound(v){try{if(BRIDGE){"
                + "BRIDGE.onVideoDetected(TOKEN,v?bestSrc(v):'',location.href,document.title||'');"
                + "if(v)reportRect(v);}}catch(e){}}"
                + "var _vh=Object.getOwnPropertyDescriptor(Document.prototype,'hidden');"
                + "var _vhg=_vh&&_vh.get;"
                + "var _vv=Object.getOwnPropertyDescriptor(Document.prototype,'visibilityState');"
                + "var _vvg=_vv&&_vv.get;"
                + "function keepVis(){return BG_ON||fsPipActive||isDocFs();}"
                + "function veloHidden(){return keepVis()?false:(_vhg?_vhg.call(document):false);}"
                + "function veloVis(){return keepVis()?'visible':(_vvg?_vvg.call(document):'visible');}"
                + "try{"
                + "if(_vhg)Object.defineProperty(document,'hidden',{configurable:true,get:veloHidden});"
                + "if(_vvg)Object.defineProperty(document,'visibilityState',{configurable:true,get:veloVis});"
                + "document.addEventListener('visibilitychange',function(e){if(fsPipActive||isDocFs()||(BG_ON&&activeVid&&!activeVid.paused)){e.stopImmediatePropagation();}},true);"
                + "window.addEventListener('pagehide',function(e){if(fsPipActive||isDocFs()||(BG_ON&&activeVid&&!activeVid.paused)){e.stopImmediatePropagation();}},true);"
                + "window.addEventListener('blur',function(e){if(fsPipActive||isDocFs())e.stopImmediatePropagation();},true);"
                + "}catch(e){}"
                + "function mkSvg(pathD,sz){"
                + "var s=document.createElementNS(NS,'svg');"
                + "s.setAttribute('width',String(sz));s.setAttribute('height',String(sz));"
                + "s.setAttribute('viewBox','0 0 24 24');s.setAttribute('fill','none');"
                + "s.setAttribute('stroke','currentColor');s.setAttribute('stroke-width','1.85');"
                + "s.setAttribute('stroke-linecap','round');s.setAttribute('stroke-linejoin','round');"
                + "s.style.cssText='display:block;flex-shrink:0;';"
                + "var p=document.createElementNS(NS,'path');p.setAttribute('d',pathD);"
                + "s.appendChild(p);return s;}"
                + "function onFsChange(){var inFs=isDocFs();"
                + "if(inFs){if(bar)bar.style.display='none';var v=activeVid||document.querySelector('video');"
                + "if(v&&(!v.videoHeight||v.videoWidth>=v.videoHeight)){fsForced=true;try{if(BRIDGE)BRIDGE.setOrientation(TOKEN,location.href,1);}catch(e){}}}"
                + "else if(fsForced){fsForced=false;try{if(BRIDGE)BRIDGE.setOrientation(TOKEN,location.href,0);}catch(e){}}}"
                + "document.addEventListener('fullscreenchange',onFsChange,true);"
                + "document.addEventListener('webkitfullscreenchange',onFsChange,true);"
                + PipIsolationController.buildFullscreenPipCleanJs()
                + "window.__veloPipControl=function(cmd){"
                + "var v=miniVid||activeVid||document.querySelector('video');if(!v)return;"
                + "if(cmd==='toggle'){if(v.paused)v.play();else v.pause();}"
                + "else if(cmd==='rw'){v.currentTime=Math.max(0,(v.currentTime||0)-10);}"
                + "else if(cmd==='ff'){v.currentTime=Math.min(v.duration||1e9,(v.currentTime||0)+10);}};"
                + "window.__veloRequestVideoFullscreen=function(){"
                + "var v=miniVid||activeVid||document.querySelector('video');if(!v)return false;"
                + "if(miniVid)exitInAppMini();"
                + "try{if(v.requestFullscreen){v.requestFullscreen();return true;}"
                + "if(v.webkitRequestFullscreen){v.webkitRequestFullscreen();return true;}"
                + "if(v.webkitEnterFullscreen){v.webkitEnterFullscreen();return true;}}catch(e){}"
                + "return false;};"
                + "window.__veloEnterMini=function(){var v=activeVid||document.querySelector('video');if(v)enterInAppMini(v);};"
                + "window.__veloOpenCinema=function(){var v=activeVid||document.querySelector('video');openCinemaFor(v);};"
                + "function openCinemaFor(v){"
                + "var s=v?bestSrc(v):'';var pos=v?Math.floor((v.currentTime||0)*1000):0;"
                + "if(miniVid)exitInAppMini();"
                + "var opened=false;try{if(BRIDGE)opened=BRIDGE.openCinema(TOKEN,s,location.href,document.title||'',pos);}catch(e){}"
                + "if(opened){if(v){try{v.pause();}catch(e){}}}"
                + "else if(v){fsForced=true;try{if(BRIDGE)BRIDGE.setOrientation(TOKEN,location.href,1);}catch(e){}"
                + "try{if(v.requestFullscreen)v.requestFullscreen();else if(v.webkitRequestFullscreen)v.webkitRequestFullscreen();else if(v.webkitEnterFullscreen)v.webkitEnterFullscreen();}catch(e){}}}"
                + "function exitInAppMini(){"
                + "if(!miniVid)return;"
                + "try{miniVid.style.cssText=miniSavedStyle||'';"
                + "if(miniOrigParent){if(miniOrigNext&&miniOrigNext.parentNode===miniOrigParent)miniOrigParent.insertBefore(miniVid,miniOrigNext);else miniOrigParent.appendChild(miniVid);}"
                + "}catch(e){}"
                + "if(miniBox&&miniBox.parentNode)miniBox.parentNode.removeChild(miniBox);"
                + "miniBox=null;miniVid=null;miniOrigParent=null;miniOrigNext=null;}"
                + "function enterInAppMini(v){"
                + "if(!v)return;if(miniVid===v)return;if(miniVid)exitInAppMini();"
                + "if(bar)bar.style.display='none';"
                + "miniVid=v;miniOrigParent=v.parentNode;miniOrigNext=v.nextSibling;miniSavedStyle=v.style.cssText||'';"
                + "miniBox=document.createElement('div');miniBox.id='__velo_mini';"
                + "miniBox.style.cssText='position:fixed;right:12px;bottom:72px;width:224px;height:126px;z-index:2147483646;background:#000;border-radius:12px;overflow:hidden;box-shadow:0 8px 24px rgba(0,0,0,0.38);border:1px solid #3C4043;touch-action:none;user-select:none;';"
                + "v.style.cssText='width:100%!important;height:100%!important;object-fit:contain!important;background:#000!important;display:block!important;position:static!important;';"
                + "miniBox.appendChild(v);"
                + "var ctrl=document.createElement('div');"
                + "ctrl.style.cssText='position:absolute;inset:0;display:flex;align-items:flex-start;justify-content:space-between;padding:6px;background:transparent;';"
                + "function mkMiniIc(pathD,fn){var b=document.createElement('span');b.style.cssText='width:28px;height:28px;border-radius:14px;background:rgba(32,33,36,0.82);color:#FFFFFF;display:inline-flex;align-items:center;justify-content:center;cursor:pointer;';b.appendChild(mkSvg(pathD,15));b.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();fn();},true);return b;}"
                + "var leftG=document.createElement('div');leftG.style.cssText='display:flex;gap:6px;';"
                + "leftG.appendChild(mkMiniIc('" + pFs + "',function(){var cur=miniVid;exitInAppMini();openCinemaFor(cur);}));"
                + "ctrl.appendChild(leftG);"
                + "ctrl.appendChild(mkMiniIc('" + pClose + "',function(){exitInAppMini();}));"
                + "miniBox.appendChild(ctrl);"
                + "var dx=0,dy=0,sx=0,sy=0,moved=false;"
                + "miniBox.addEventListener('touchstart',function(ev){if(!ev.touches||!ev.touches[0])return;var r=miniBox.getBoundingClientRect();sx=ev.touches[0].clientX;sy=ev.touches[0].clientY;dx=r.left;dy=r.top;moved=false;},{passive:true});"
                + "miniBox.addEventListener('touchmove',function(ev){if(!ev.touches||!ev.touches[0])return;var mx=ev.touches[0].clientX-sx,my=ev.touches[0].clientY-sy;if(Math.abs(mx)>6||Math.abs(my)>6)moved=true;if(!moved)return;var nl=Math.max(6,Math.min(window.innerWidth-230,dx+mx));var nt=Math.max(6,Math.min(window.innerHeight-132,dy+my));miniBox.style.left=nl+'px';miniBox.style.top=nt+'px';miniBox.style.right='auto';miniBox.style.bottom='auto';},{passive:true});"
                + "miniBox.addEventListener('click',function(){if(!moved&&miniVid){if(miniVid.paused)miniVid.play();else miniVid.pause();}});"
                + "var mRoot=document.body||document.documentElement;if(mRoot)mRoot.appendChild(miniBox);"
                + "if(v.paused){try{v.play();}catch(e){}}}"
                + "function bindVid(v){if(!v||v.__veloBound)return;v.__veloBound=true;activeVid=v;notifyFound(v);"
                + "try{if(window.ResizeObserver){new ResizeObserver(function(){if(activeVid===v)reportRect(v);}).observe(v);}}catch(e){}"
                + "if(BAR_ON&&v.readyState>=1)showBar(v);}"
                + "document.addEventListener('loadedmetadata',function(e){if(e.target&&e.target.tagName==='VIDEO'){bindVid(e.target);reportRect(e.target);if(BAR_ON)showBar(e.target);}},true);"
                + "document.addEventListener('canplay',function(e){if(e.target&&e.target.tagName==='VIDEO'){bindVid(e.target);reportRect(e.target);if(BAR_ON)showBar(e.target);}},true);"
                + "document.addEventListener('play',function(e){var t=e.target;if(t&&(t.tagName==='VIDEO'||t.tagName==='AUDIO')){if(t.tagName==='VIDEO'){notifyPlay(true,t);bindVid(t);activeVid=t;reportRect(t);if(BAR_ON&&miniVid!==t)showBar(t);}}},true);"
                + "document.addEventListener('playing',function(e){var t=e.target;if(t&&(t.tagName==='VIDEO'||t.tagName==='AUDIO')){if(t.tagName==='VIDEO'){notifyPlay(true,t);bindVid(t);activeVid=t;reportRect(t);if(BAR_ON&&miniVid!==t)showBar(t);}}},true);"
                + "document.addEventListener('pause',function(e){var t=e.target;if(t&&t.tagName==='VIDEO'){if(!document.hidden&&!fsPipActive)notifyPlay(false,t);}},true);"
                + "document.addEventListener('ended',function(e){if(e.target&&e.target.tagName==='VIDEO')notifyPlay(false,e.target);},true);"
                + "function scanVideos(){scanT=null;var list=document.getElementsByTagName('video');for(var i=0;i<list.length;i++)bindVid(list[i]);}"
                + "function scheduleScan(){if(scanT)return;scanT=setTimeout(scanVideos,500);}"
                + "if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',scanVideos,{once:true});else scanVideos();"
                + "try{if(document.documentElement)new MutationObserver(function(ms){for(var i=0;i<ms.length;i++){if(ms[i].addedNodes&&ms[i].addedNodes.length){scheduleScan();return;}}}).observe(document.documentElement,{childList:true,subtree:true});}catch(e){}"
                + "if(!BAR_ON)return;"
                + "function ensureBar(){"
                + "if(bar)return bar;"
                + "bar=document.createElement('div');bar.id='__velo_vbar';"
                + "bar.style.cssText='position:fixed;z-index:2147483645;display:none;align-items:center;gap:2px;padding:4px 5px;border-radius:20px;background:#202124;border:1px solid #3C4043;box-shadow:0 4px 16px rgba(0,0,0,0.32);font:500 12px/1 Roboto,-apple-system,sans-serif;color:#E8EAED;user-select:none;';"
                + "function mkBtn(pathD,lbl,primary,fn){"
                + "var b=document.createElement('span');"
                + "b.style.cssText='display:inline-flex;align-items:center;gap:4px;height:28px;padding:0 '+(lbl?'9px':'7px')+';border-radius:14px;cursor:pointer;white-space:nowrap;color:'+(primary?'#FFFFFF':'#E8EAED')+';background:'+(primary?'#0B57D0':'transparent')+';';"
                + "b.appendChild(mkSvg(pathD,15));"
                + "if(lbl){var sp=document.createElement('span');sp.textContent=lbl;b.appendChild(sp);}"
                + "b.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();fn();},true);"
                + "return b;}"
                + "bar.appendChild(mkBtn('" + pMini + "','Thu nhỏ',false,function(){if(activeVid)enterInAppMini(activeVid);}));"
                + "bar.appendChild(mkBtn('" + pFs + "','Toàn màn',false,function(){if(activeVid)openCinemaFor(activeVid);}));"
                + "bar.appendChild(mkBtn('" + pRot + "','',false,function(){try{if(BRIDGE)BRIDGE.setOrientation(TOKEN,location.href,2);}catch(e){}}));"
                + "bar.appendChild(mkBtn('" + pDl + "','Tải về',true,function(){if(!activeVid)return;try{if(BRIDGE)BRIDGE.onAction(TOKEN,'download',bestSrc(activeVid),location.href,document.title||'',0);}catch(e){}}));"
                + "bar.appendChild(mkBtn('" + pClose + "','',false,function(){bar.style.display='none';bar.__dismissed=activeVid;}));"
                + "var bRoot=document.body||document.documentElement;if(bRoot)bRoot.appendChild(bar);"
                + "return bar;}"
                + "function posBar(){if(!bar||bar.style.display==='none'||!activeVid||miniVid===activeVid||fsPipActive)return;if(isDocFs()){bar.style.display='none';return;}var r=activeVid.getBoundingClientRect();if(r.width<110||r.height<64||r.bottom<36||r.top>window.innerHeight-24){bar.style.display='none';return;}var top=Math.max(8,r.top+8);var right=Math.max(8,window.innerWidth-r.right+8);bar.style.top=top+'px';bar.style.right=right+'px';}"
                + "function showBar(v){if(!v||miniVid===v||fsPipActive||isDocFs())return;var r=v.getBoundingClientRect();if(r.width<110||r.height<64)return;var b=ensureBar();if(b.__dismissed===v)return;if(!b.parentNode){var r2=document.body||document.documentElement;if(r2)r2.appendChild(b);}b.style.display='flex';posBar();clearTimeout(hideT);hideT=setTimeout(function(){if(bar)bar.style.display='none';},5500);}"
                + "window.addEventListener('scroll',posBar,{passive:true});"
                + "window.addEventListener('resize',posBar,{passive:true});"
                + "document.addEventListener('touchstart',function(e){var t=e.target;if(t&&t.tagName==='VIDEO'){activeVid=t;reportRect(t);if(bar&&bar.__dismissed===t)bar.__dismissed=null;showBar(t);}else if(activeVid&&miniVid!==activeVid){var r=activeVid.getBoundingClientRect();var tc=e.touches&&e.touches[0];if(tc&&tc.clientX>=r.left&&tc.clientX<=r.right&&tc.clientY>=r.top&&tc.clientY<=r.bottom){showBar(activeVid);}}},{passive:true,capture:true});"
                + "})();";
    }
}
