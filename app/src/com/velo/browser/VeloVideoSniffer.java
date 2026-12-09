package com.velo.browser;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Per-tab & global video stream sniffer capturing direct progressive (.mp4/.webm/.mkv)
 * and adaptive master playlists (.m3u8/.mpd) without letting .ts/.m4s segments overwrite them.
 */
public final class VeloVideoSniffer {

    private static final int MAX_PAGES = 48;

    private static final class StreamRecord {
        final String url;
        final int priority;

        StreamRecord(String url, int priority) {
            this.url = url;
            this.priority = priority;
        }
    }

    private final Map<String, StreamRecord> perPage = new LinkedHashMap<String, StreamRecord>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, StreamRecord> eldest) {
            return size() > MAX_PAGES;
        }
    };
    private volatile StreamRecord latestGlobal;

    public static int classifyMediaUrl(String url) {
        if (url == null || url.length() < 10) {
            return 0;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return 0;
        }
        String path = stripQueryAndFragment(lower);
        if (path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".png")
                || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".webp")
                || path.endsWith(".gif") || path.endsWith(".svg") || path.endsWith(".ico")
                || path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf")
                || path.endsWith(".json") || path.endsWith(".html") || path.endsWith(".htm")
                || path.endsWith(".vtt") || path.endsWith(".srt")) {
            return 0;
        }
        if (path.endsWith(".mp4") || path.endsWith(".m3u8") || path.endsWith(".webm")
                || path.endsWith(".mkv") || path.endsWith(".m4v") || path.endsWith(".mov")
                || path.endsWith(".mpd") || path.endsWith(".3gp")) {
            return 3;
        }
        if (lower.contains(".m3u8?") || lower.contains(".mp4?")
                || (lower.contains("/hls/") && lower.contains("playlist"))) {
            return 3;
        }
        if (lower.contains("mime=video%2f") || lower.contains("mime=video/")
                || lower.contains("content_type=video")) {
            return 2;
        }
        return 0;
    }

    public synchronized void onResourceRequest(String resourceUrl, String pageUrl) {
        int prio = classifyMediaUrl(resourceUrl);
        if (prio <= 0) {
            return;
        }
        StreamRecord rec = new StreamRecord(resourceUrl, prio);
        if (pageUrl != null && !pageUrl.isEmpty()) {
            String key = normalizePageKey(pageUrl);
            StreamRecord existing = perPage.get(key);
            if (existing == null || prio >= existing.priority) {
                perPage.put(key, rec);
            }
        }
        StreamRecord glob = latestGlobal;
        if (glob == null || prio >= glob.priority) {
            latestGlobal = rec;
        }
    }

    public synchronized String resolveBestUrl(String pageUrl, String domVideoSrc) {
        if (domVideoSrc != null) {
            String trimmed = domVideoSrc.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if ((lower.startsWith("http://") || lower.startsWith("https://"))
                    && !lower.endsWith(".ts") && !lower.endsWith(".m4s")) {
                return trimmed;
            }
        }
        if (pageUrl != null && !pageUrl.isEmpty()) {
            StreamRecord rec = perPage.get(normalizePageKey(pageUrl));
            return rec != null ? rec.url : null;
        }
        return latestGlobal != null ? latestGlobal.url : null;
    }

    public static String suggestFileName(String mediaUrl, String pageTitle) {
        String ext = ".mp4";
        if (mediaUrl != null) {
            String path = stripQueryAndFragment(mediaUrl.toLowerCase(Locale.ROOT));
            for (String candidate : new String[]{".m3u8", ".mp4", ".webm", ".mkv", ".m4v", ".mov", ".mpd"}) {
                if (path.endsWith(candidate)) {
                    ext = candidate;
                    break;
                }
            }
        }
        String base = null;
        if (pageTitle != null && !pageTitle.trim().isEmpty()) {
            base = pageTitle.trim().replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
            if (base.length() > 48) {
                base = base.substring(0, 48);
            }
        }
        if (base == null || base.isEmpty()) {
            if (mediaUrl != null) {
                String path = stripQueryAndFragment(mediaUrl);
                int slash = path.lastIndexOf('/');
                String seg = slash >= 0 ? path.substring(slash + 1) : path;
                int dot = seg.lastIndexOf('.');
                if (dot > 0) {
                    seg = seg.substring(0, dot);
                }
                base = seg.replaceAll("[^a-zA-Z0-9._-]+", "_");
            }
            if (base == null || base.isEmpty()) {
                base = "velo_video_" + (System.currentTimeMillis() % 100000);
            }
        }
        if (base.toLowerCase(Locale.ROOT).endsWith(ext)) {
            return base;
        }
        return base + ext;
    }

    private static String normalizePageKey(String pageUrl) {
        int hash = pageUrl.indexOf('#');
        return hash >= 0 ? pageUrl.substring(0, hash) : pageUrl;
    }

    private static String stripQueryAndFragment(String url) {
        int q = url.indexOf('?');
        if (q >= 0) {
            url = url.substring(0, q);
        }
        int h = url.indexOf('#');
        if (h >= 0) {
            url = url.substring(0, h);
        }
        return url;
    }
}
