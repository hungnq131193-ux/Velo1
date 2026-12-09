package com.velo.browser;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-speed Brave Shields filter engine (domain hash-suffix index + token-bucketed URL matcher
 * + per-domain/generic/cookie cosmetic CSS generator + Clean URLs tracking query cleaner).
 */
public final class BraveShieldsMatcher {

    private static final Set<String> TRACKING_PARAMS = new HashSet<String>(Arrays.asList(
            "fbclid", "gclid", "dclid", "msclkid", "twclid", "yclid", "mc_eid", "igshid",
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
            "_hsenc", "_hsmi", "mkt_tok", "vero_id", "oly_anon_id", "oly_enc_id", "rb_clickid", "s_kwcid"
    ));

    private static final Set<String> TWO_PART_TLDS = new HashSet<String>(Arrays.asList(
            "com.vn", "net.vn", "org.vn", "edu.vn", "gov.vn", "int.vn", "biz.vn", "info.vn", "name.vn", "pro.vn", "health.vn",
            "co.uk", "org.uk", "ac.uk", "com.au", "net.au", "co.jp", "co.kr", "com.br", "com.cn", "com.tw", "com.hk", "com.sg"
    ));

    private static final class NetRule {
        final String pattern;
        final boolean domainAnchor;
        final String pathPart;
        final boolean thirdPartyOnly;
        final boolean firstPartyOnly;
        final String[] includeDomains;
        final String[] excludeDomains;

        NetRule(String pattern, boolean domainAnchor, String pathPart,
                boolean thirdPartyOnly, boolean firstPartyOnly,
                String[] includeDomains, String[] excludeDomains) {
            this.pattern = pattern;
            this.domainAnchor = domainAnchor;
            this.pathPart = pathPart;
            this.thirdPartyOnly = thirdPartyOnly;
            this.firstPartyOnly = firstPartyOnly;
            this.includeDomains = includeDomains;
            this.excludeDomains = excludeDomains;
        }
    }

    private static final class CompiledIndex {
        final Set<String> fastBlockDomains = new HashSet<String>(4096);
        final Set<String> fastThirdPartyDomains = new HashSet<String>(4096);
        final Set<String> exceptionDomains = new HashSet<String>(512);
        final Map<String, List<NetRule>> conditionalDomainRules = new HashMap<String, List<NetRule>>(512);
        final Map<String, List<NetRule>> tokenBuckets = new HashMap<String, List<NetRule>>(1024);
        final List<NetRule> fallbackSubstringRules = new ArrayList<NetRule>();
        final List<NetRule> exceptionPatternRules = new ArrayList<NetRule>();

        final List<String> genericCosmetics = new ArrayList<String>(1024);
        final Map<String, List<String>> domainCosmetics = new HashMap<String, List<String>>(1024);
        final List<String> genericCookieCosmetics = new ArrayList<String>(256);
        final Map<String, List<String>> domainCookieCosmetics = new HashMap<String, List<String>>(256);
        String cachedGenericCssChunk = "";
        String cachedGenericCookieChunk = "";
        int totalRules = 0;
    }

    private volatile CompiledIndex index = new CompiledIndex();
    private final Set<String> disabledSiteBaseDomains = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    public int getRuleCount() {
        return index.totalRules;
    }

    public static final class DiagnosticReport {
        public final int blockedAds;
        public final int allowedClean;
        public final String summary;

        public DiagnosticReport(int blockedAds, int allowedClean, String summary) {
            this.blockedAds = blockedAds;
            this.allowedClean = allowedClean;
            this.summary = summary;
        }
    }

    public DiagnosticReport runSelfDiagnostic() {
        String[][] adProbes = {
                {"https://securepubads.g.doubleclick.net/gampad/ads", "https://vnexpress.net/"},
                {"https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://dantri.com.vn/"},
                {"https://adi.admicro.vn/adt/banners/banner.js", "https://dantri.com.vn/"},
                {"https://jsc.mgid.com/site/123.js", "https://24h.com.vn/"}
        };
        String[][] cleanProbes = {
                {"https://vnexpress.net/thoi-su", "https://vnexpress.net/"},
                {"https://m.youtube.com/watch?v=123", "https://m.youtube.com/"}
        };
        int blocked = 0;
        for (String[] p : adProbes) {
            if (shouldBlock(p[0], p[1], false, true)) {
                blocked++;
            }
        }
        int allowed = 0;
        for (String[] p : cleanProbes) {
            if (!shouldBlock(p[0], p[1], true, true)) {
                allowed++;
            }
        }
        String sum = "Đã chặn " + blocked + "/" + adProbes.length + " mẫu quảng cáo • Cho qua "
                + allowed + "/" + cleanProbes.length + " trang sạch";
        return new DiagnosticReport(blocked, allowed, sum);
    }

    public Set<String> getDisabledSitesSnapshot() {
        return new LinkedHashSet<String>(disabledSiteBaseDomains);
    }

    public void setDisabledSites(Set<String> domains) {
        disabledSiteBaseDomains.clear();
        if (domains != null) {
            for (String d : domains) {
                if (d != null && !d.trim().isEmpty()) {
                    disabledSiteBaseDomains.add(registrableDomain(extractHost(d)));
                }
            }
        }
    }

    public void setSiteShieldsEnabled(String pageUrlOrHost, boolean enabled) {
        String host = extractHost(pageUrlOrHost);
        if (host.isEmpty()) {
            return;
        }
        String base = registrableDomain(host);
        if (enabled) {
            disabledSiteBaseDomains.remove(base);
        } else {
            disabledSiteBaseDomains.add(base);
        }
    }

    public boolean isSiteShieldsEnabled(String pageUrlOrHost) {
        String host = extractHost(pageUrlOrHost);
        if (host.isEmpty()) {
            return true;
        }
        return !disabledSiteBaseDomains.contains(registrableDomain(host));
    }

    public void loadRulesFromString(String rulesText, boolean reset) throws IOException {
        if (rulesText == null) {
            return;
        }
        loadRulesFromStream(new ByteArrayInputStream(rulesText.getBytes(StandardCharsets.UTF_8)), reset);
    }

    public synchronized void loadRulesFromStream(InputStream in, boolean reset) throws IOException {
        CompiledIndex next = reset ? new CompiledIndex() : cloneBase(this.index);
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 16384);
        Set<String> seenGeneric = new LinkedHashSet<String>(next.genericCosmetics);
        Set<String> seenCookieGeneric = new LinkedHashSet<String>(next.genericCookieCosmetics);

        String rawLine;
        while ((rawLine = br.readLine()) != null) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            boolean isCookieRule = false;
            if (line.startsWith("!#cookie ")) {
                isCookieRule = true;
                line = line.substring(9).trim();
            } else if (line.charAt(0) == '!' || line.charAt(0) == '[') {
                continue;
            }

            int hashIdx = line.indexOf("##");
            if (hashIdx >= 0) {
                if (line.contains("#?#") || line.contains("#@#") || line.contains("##+js(")) {
                    continue;
                }
                String domPart = line.substring(0, hashIdx).trim();
                String selector = line.substring(hashIdx + 2).trim();
                if (selector.isEmpty() || selector.length() > 180) {
                    continue;
                }
                if (domPart.isEmpty()) {
                    if (isCookieRule) {
                        if (seenCookieGeneric.add(selector)) {
                            next.genericCookieCosmetics.add(selector);
                            next.totalRules++;
                        }
                    } else if (seenGeneric.add(selector)) {
                        next.genericCosmetics.add(selector);
                        next.totalRules++;
                    }
                } else {
                    String[] doms = domPart.split(",");
                    Map<String, List<String>> targetMap = isCookieRule ? next.domainCookieCosmetics : next.domainCosmetics;
                    for (String d : doms) {
                        d = d.trim().toLowerCase(Locale.ROOT);
                        if (d.isEmpty() || d.charAt(0) == '~') {
                            continue;
                        }
                        List<String> list = targetMap.get(d);
                        if (list == null) {
                            list = new ArrayList<String>(4);
                            targetMap.put(d, list);
                        }
                        if (!list.contains(selector)) {
                            list.add(selector);
                        }
                    }
                    next.totalRules++;
                }
                continue;
            }

            boolean isException = line.startsWith("@@");
            String body = isException ? line.substring(2) : line;
            if (body.isEmpty()) {
                continue;
            }
            String opts = null;
            int dollarIdx = body.lastIndexOf('$');
            if (dollarIdx > 0) {
                opts = body.substring(dollarIdx + 1);
                body = body.substring(0, dollarIdx);
            }

            boolean thirdParty = false;
            boolean firstParty = false;
            List<String> incDom = null;
            List<String> excDom = null;
            boolean unsupportedOpt = false;

            if (opts != null && !opts.isEmpty()) {
                String[] optTokens = opts.toLowerCase(Locale.ROOT).split(",");
                for (String tok : optTokens) {
                    tok = tok.trim();
                    if ("third-party".equals(tok) || "3p".equals(tok)) {
                        thirdParty = true;
                    } else if ("~third-party".equals(tok) || "first-party".equals(tok) || "1p".equals(tok)) {
                        firstParty = true;
                    } else if (tok.startsWith("domain=")) {
                        String[] dList = tok.substring(7).split("\\|");
                        for (String dm : dList) {
                            dm = dm.trim();
                            if (dm.isEmpty()) continue;
                            if (dm.charAt(0) == '~') {
                                if (excDom == null) excDom = new ArrayList<String>(2);
                                excDom.add(dm.substring(1));
                            } else {
                                if (incDom == null) incDom = new ArrayList<String>(2);
                                incDom.add(dm);
                            }
                        }
                    } else if (tok.startsWith("csp=") || tok.startsWith("redirect") || tok.startsWith("removeparam")
                            || tok.startsWith("rewrite") || "popup".equals(tok) || "elemhide".equals(tok)
                            || "generichide".equals(tok) || "specifichide".equals(tok)) {
                        unsupportedOpt = true;
                        break;
                    }
                }
            }
            if (unsupportedOpt) {
                continue;
            }

            String[] incArr = incDom != null ? incDom.toArray(new String[0]) : null;
            String[] excArr = excDom != null ? excDom.toArray(new String[0]) : null;

            if (body.startsWith("||")) {
                String rem = body.substring(2).toLowerCase(Locale.ROOT);
                String host;
                String pathPart = null;
                int caret = rem.indexOf('^');
                int slash = rem.indexOf('/');
                if (caret >= 0 && (slash < 0 || caret < slash)) {
                    host = rem.substring(0, caret);
                    String after = rem.substring(caret + 1);
                    if (!after.isEmpty()) {
                        pathPart = after;
                    }
                } else if (slash >= 0) {
                    host = rem.substring(0, slash);
                    String after = rem.substring(slash);
                    if (after.length() > 1) {
                        pathPart = after;
                    }
                } else {
                    host = rem;
                }
                if (host.isEmpty() || host.indexOf('*') >= 0 || host.indexOf('.') < 0) {
                    continue;
                }
                if (isException) {
                    if (pathPart == null && incArr == null && excArr == null) {
                        next.exceptionDomains.add(host);
                    } else {
                        next.exceptionPatternRules.add(new NetRule(host, true, pathPart, thirdParty, firstParty, incArr, excArr));
                    }
                    next.totalRules++;
                } else {
                    if (pathPart == null && incArr == null && excArr == null && !firstParty) {
                        if (thirdParty) {
                            next.fastThirdPartyDomains.add(host);
                        } else {
                            next.fastBlockDomains.add(host);
                        }
                    } else {
                        List<NetRule> list = next.conditionalDomainRules.get(host);
                        if (list == null) {
                            list = new ArrayList<NetRule>(2);
                            next.conditionalDomainRules.put(host, list);
                        }
                        list.add(new NetRule(host, true, pathPart, thirdParty, firstParty, incArr, excArr));
                    }
                    next.totalRules++;
                }
            } else {
                String pat = body.toLowerCase(Locale.ROOT).replace("^", "");
                if (pat.startsWith("*")) pat = pat.substring(1);
                if (pat.endsWith("*")) pat = pat.substring(0, pat.length() - 1);
                if (pat.length() < 5 || pat.indexOf('*') >= 0) {
                    continue;
                }
                NetRule rule = new NetRule(pat, false, null, thirdParty, firstParty, incArr, excArr);
                if (isException) {
                    next.exceptionPatternRules.add(rule);
                } else {
                    String bestToken = extractBestToken(pat);
                    if (bestToken != null) {
                        List<NetRule> bucket = next.tokenBuckets.get(bestToken);
                        if (bucket == null) {
                            bucket = new ArrayList<NetRule>(2);
                            next.tokenBuckets.put(bestToken, bucket);
                        }
                        bucket.add(rule);
                    } else {
                        next.fallbackSubstringRules.add(rule);
                    }
                }
                next.totalRules++;
            }
        }

        next.cachedGenericCssChunk = joinSelectorsCss(next.genericCosmetics);
        next.cachedGenericCookieChunk = joinSelectorsCss(next.genericCookieCosmetics);
        this.index = next;
    }

    private static CompiledIndex cloneBase(CompiledIndex src) {
        CompiledIndex c = new CompiledIndex();
        c.fastBlockDomains.addAll(src.fastBlockDomains);
        c.fastThirdPartyDomains.addAll(src.fastThirdPartyDomains);
        c.exceptionDomains.addAll(src.exceptionDomains);
        c.conditionalDomainRules.putAll(src.conditionalDomainRules);
        c.tokenBuckets.putAll(src.tokenBuckets);
        c.fallbackSubstringRules.addAll(src.fallbackSubstringRules);
        c.exceptionPatternRules.addAll(src.exceptionPatternRules);
        c.genericCosmetics.addAll(src.genericCosmetics);
        c.domainCosmetics.putAll(src.domainCosmetics);
        c.genericCookieCosmetics.addAll(src.genericCookieCosmetics);
        c.domainCookieCosmetics.putAll(src.domainCookieCosmetics);
        c.totalRules = src.totalRules;
        return c;
    }

    public boolean shouldBlock(String requestUrl, String pageUrl, boolean isMainFrame, boolean aggressiveMode) {
        if (requestUrl == null || requestUrl.isEmpty()) {
            return false;
        }
        char c0 = requestUrl.charAt(0);
        if (c0 == 'd' || c0 == 'b' || c0 == 'a' || c0 == 'j') {
            if (requestUrl.startsWith("data:") || requestUrl.startsWith("blob:")
                    || requestUrl.startsWith("about:") || requestUrl.startsWith("javascript:")) {
                return false;
            }
        }
        String reqHost = extractHost(requestUrl);
        if (reqHost.isEmpty()) {
            return false;
        }
        String pageHost = extractHost(pageUrl);
        if (!pageHost.isEmpty() && disabledSiteBaseDomains.contains(registrableDomain(pageHost))) {
            return false;
        }
        if (isMainFrame && !aggressiveMode) {
            return false;
        }

        boolean isThirdParty = !pageHost.isEmpty() && !isSameSite(reqHost, pageHost);
        if (!aggressiveMode && !isThirdParty && !pageHost.isEmpty()) {
            return false;
        }

        CompiledIndex idx = this.index;
        String lowerUrl = null;

        for (String suffix = reqHost; suffix != null; suffix = nextParentDomain(suffix)) {
            if (idx.exceptionDomains.contains(suffix)) {
                return false;
            }
        }
        if (!idx.exceptionPatternRules.isEmpty()) {
            lowerUrl = requestUrl.toLowerCase(Locale.ROOT);
            for (int i = 0; i < idx.exceptionPatternRules.size(); i++) {
                if (matchesNetRule(idx.exceptionPatternRules.get(i), reqHost, lowerUrl, pageHost, isThirdParty)) {
                    return false;
                }
            }
        }

        for (String suffix = reqHost; suffix != null; suffix = nextParentDomain(suffix)) {
            if (!isMainFrame && idx.fastBlockDomains.contains(suffix)) {
                return true;
            }
            if (isThirdParty && idx.fastThirdPartyDomains.contains(suffix)) {
                return true;
            }
            List<NetRule> cond = idx.conditionalDomainRules.get(suffix);
            if (cond != null) {
                if (lowerUrl == null) {
                    lowerUrl = requestUrl.toLowerCase(Locale.ROOT);
                }
                for (int i = 0; i < cond.size(); i++) {
                    if (matchesNetRule(cond.get(i), reqHost, lowerUrl, pageHost, isThirdParty)) {
                        return true;
                    }
                }
            }
        }
        if (isMainFrame) {
            return false;
        }

        if (!idx.tokenBuckets.isEmpty() || !idx.fallbackSubstringRules.isEmpty()) {
            if (lowerUrl == null) {
                lowerUrl = requestUrl.toLowerCase(Locale.ROOT);
            }
            int len = lowerUrl.length();
            int tokStart = -1;
            for (int i = 0; i <= len; i++) {
                char ch = (i < len) ? lowerUrl.charAt(i) : '/';
                if (isTokenChar(ch)) {
                    if (tokStart < 0) {
                        tokStart = i;
                    }
                } else if (tokStart >= 0) {
                    int tokLen = i - tokStart;
                    if (tokLen >= 4) {
                        String tok = lowerUrl.substring(tokStart, Math.min(i, tokStart + 16));
                        List<NetRule> bucket = idx.tokenBuckets.get(tok);
                        if (bucket != null) {
                            for (int k = 0; k < bucket.size(); k++) {
                                if (matchesNetRule(bucket.get(k), reqHost, lowerUrl, pageHost, isThirdParty)) {
                                    return true;
                                }
                            }
                        }
                    }
                    tokStart = -1;
                }
            }
            for (int i = 0; i < idx.fallbackSubstringRules.size(); i++) {
                if (matchesNetRule(idx.fallbackSubstringRules.get(i), reqHost, lowerUrl, pageHost, isThirdParty)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesNetRule(NetRule r, String reqHost, String lowerUrl, String pageHost, boolean isThirdParty) {
        if (r.thirdPartyOnly && !isThirdParty) {
            return false;
        }
        if (r.firstPartyOnly && isThirdParty) {
            return false;
        }
        if (r.excludeDomains != null && !pageHost.isEmpty()) {
            for (String ex : r.excludeDomains) {
                if (domainMatches(pageHost, ex)) {
                    return false;
                }
            }
        }
        if (r.includeDomains != null) {
            if (pageHost.isEmpty()) {
                return false;
            }
            boolean matchedInc = false;
            for (String inc : r.includeDomains) {
                if (domainMatches(pageHost, inc)) {
                    matchedInc = true;
                    break;
                }
            }
            if (!matchedInc) {
                return false;
            }
        }
        if (r.domainAnchor) {
            if (!domainMatches(reqHost, r.pattern)) {
                return false;
            }
            return r.pathPart == null || lowerUrl.contains(r.pathPart);
        }
        return lowerUrl.contains(r.pattern);
    }

    public String buildCosmeticCss(String pageUrl, boolean blockCookieNotices) {
        String host = extractHost(pageUrl);
        if (host.isEmpty() || disabledSiteBaseDomains.contains(registrableDomain(host))) {
            return "";
        }
        CompiledIndex idx = this.index;
        StringBuilder sb = new StringBuilder(idx.cachedGenericCssChunk.length() + 512);
        sb.append(idx.cachedGenericCssChunk);
        if (blockCookieNotices && !idx.cachedGenericCookieChunk.isEmpty()) {
            sb.append(idx.cachedGenericCookieChunk);
        }
        List<String> domSels = new ArrayList<String>();
        for (String suffix = host; suffix != null; suffix = nextParentDomain(suffix)) {
            List<String> s1 = idx.domainCosmetics.get(suffix);
            if (s1 != null) {
                domSels.addAll(s1);
            }
            if (blockCookieNotices) {
                List<String> s2 = idx.domainCookieCosmetics.get(suffix);
                if (s2 != null) {
                    domSels.addAll(s2);
                }
            }
        }
        if (!domSels.isEmpty()) {
            sb.append(joinSelectorsCss(domSels));
        }
        return sb.toString();
    }

    private static String joinSelectorsCss(List<String> selectors) {
        if (selectors == null || selectors.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(selectors.size() * 28);
        int batch = 0;
        for (int i = 0; i < selectors.size(); i++) {
            String sel = selectors.get(i);
            if (sel == null || sel.isEmpty()) {
                continue;
            }
            if (batch > 0) {
                sb.append(',');
            }
            sb.append(sel);
            batch++;
            if (batch >= 40) {
                sb.append("{display:none!important;visibility:hidden!important;}\n");
                batch = 0;
            }
        }
        if (batch > 0) {
            sb.append("{display:none!important;visibility:hidden!important;}\n");
        }
        return sb.toString();
    }

    public static String cleanTrackingUrl(String url) {
        if (url == null || url.indexOf('?') < 0) {
            return url;
        }
        int qIdx = url.indexOf('?');
        int hashIdx = url.indexOf('#', qIdx);
        String base = url.substring(0, qIdx);
        String query = hashIdx >= 0 ? url.substring(qIdx + 1, hashIdx) : url.substring(qIdx + 1);
        String frag = hashIdx >= 0 ? url.substring(hashIdx) : "";
        if (query.isEmpty()) {
            return url;
        }
        String[] pairs = query.split("&");
        StringBuilder kept = new StringBuilder(query.length());
        boolean strippedAny = false;
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = (eq >= 0 ? pair.substring(0, eq) : pair).toLowerCase(Locale.ROOT);
            if (TRACKING_PARAMS.contains(key)) {
                strippedAny = true;
            } else {
                if (kept.length() > 0) {
                    kept.append('&');
                }
                kept.append(pair);
            }
        }
        if (!strippedAny) {
            return url;
        }
        return kept.length() > 0 ? (base + "?" + kept + frag) : (base + frag);
    }

    public static String extractHost(String urlOrHost) {
        if (urlOrHost == null || urlOrHost.isEmpty()) {
            return "";
        }
        String s = urlOrHost.trim();
        int schemeEnd = s.indexOf("://");
        int start = schemeEnd >= 0 ? schemeEnd + 3 : 0;
        int end = s.length();
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == ':') {
                end = i;
                break;
            }
        }
        if (end <= start) {
            return "";
        }
        String host = s.substring(start, end).toLowerCase(Locale.ROOT);
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    public static String registrableDomain(String host) {
        if (host == null || host.isEmpty()) {
            return "";
        }
        int lastDot = host.lastIndexOf('.');
        if (lastDot <= 0) {
            return host;
        }
        int prevDot = host.lastIndexOf('.', lastDot - 1);
        if (prevDot < 0) {
            return host;
        }
        String lastTwo = host.substring(prevDot + 1);
        if (TWO_PART_TLDS.contains(lastTwo)) {
            int thirdDot = host.lastIndexOf('.', prevDot - 1);
            return thirdDot >= 0 ? host.substring(thirdDot + 1) : host;
        }
        return lastTwo;
    }

    public static boolean isSameSite(String hostA, String hostB) {
        return hostA.equals(hostB) || registrableDomain(hostA).equals(registrableDomain(hostB));
    }

    private static boolean domainMatches(String host, String ruleDomain) {
        if (host.equals(ruleDomain)) {
            return true;
        }
        return host.length() > ruleDomain.length()
                && host.endsWith(ruleDomain)
                && host.charAt(host.length() - ruleDomain.length() - 1) == '.';
    }

    private static String nextParentDomain(String domain) {
        int dot = domain.indexOf('.');
        if (dot < 0) {
            return null;
        }
        String parent = domain.substring(dot + 1);
        return parent.indexOf('.') >= 0 ? parent : null;
    }

    private static boolean isTokenChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    private static String extractBestToken(String pattern) {
        String best = null;
        int len = pattern.length();
        int start = -1;
        for (int i = 0; i <= len; i++) {
            char c = (i < len) ? pattern.charAt(i) : '/';
            if (isTokenChar(c)) {
                if (start < 0) {
                    start = i;
                }
            } else if (start >= 0) {
                int tokLen = i - start;
                if (tokLen >= 4) {
                    String cand = pattern.substring(start, Math.min(i, start + 16));
                    if (!"http".equals(cand) && !"https".equals(cand) && !"html".equals(cand)) {
                        if (best == null || cand.length() > best.length()) {
                            best = cand;
                        }
                    }
                }
                start = -1;
            }
        }
        return best;
    }
}
