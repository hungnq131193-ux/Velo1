package com.velo.browser;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Atomic file-backed persistence for Normal Tabs, Bookmarks, History, Quick Shortcuts, and Downloads.
 * Strictly refuses to persist tabs or history when {@code incognito == true}.
 */
public final class BrowserStorage {

    private static final String TAG = "BrowserStorage";
    private static final int MAX_HISTORY = 500;

    public static final class TabState {
        public final String id;
        public final String title;
        public final String url;

        public TabState(String id, String title, String url) {
            this.id = safe(id);
            this.title = safe(title);
            this.url = safe(url);
        }
    }

    public static final class BookmarkItem {
        public final String title;
        public final String url;

        public BookmarkItem(String title, String url) {
            this.title = safe(title);
            this.url = safe(url);
        }
    }

    public static final class HistoryItem {
        public final String title;
        public final String url;
        public final long timestampMs;

        public HistoryItem(String title, String url, long timestampMs) {
            this.title = safe(title);
            this.url = safe(url);
            this.timestampMs = timestampMs;
        }
    }

    public static final class ShortcutItem {
        public final String title;
        public final String url;

        public ShortcutItem(String title, String url) {
            this.title = safe(title);
            this.url = safe(url);
        }
    }

    public static final class DownloadItem {
        public final String fileName;
        public final String sourceUrl;
        public final long timestampMs;
        public final long systemDownloadId;
        public final long sizeBytes;
        public final String localUri;

        public DownloadItem(String fileName, String sourceUrl, long timestampMs) {
            this(fileName, sourceUrl, timestampMs, -1L, -1L, "");
        }

        public DownloadItem(String fileName, String sourceUrl, long timestampMs,
                            long systemDownloadId, long sizeBytes, String localUri) {
            this.fileName = safe(fileName);
            this.sourceUrl = safe(sourceUrl);
            this.timestampMs = timestampMs;
            this.systemDownloadId = systemDownloadId;
            this.sizeBytes = sizeBytes;
            this.localUri = safe(localUri);
        }
    }

    private static final List<DownloadItem> INCOGNITO_DOWNLOADS =
            Collections.synchronizedList(new ArrayList<DownloadItem>());

    public static void clearIncognitoDownloads() {
        INCOGNITO_DOWNLOADS.clear();
    }

    public static final class DecodedDataUri {
        public final String mimeType;
        public final String extension;
        public final byte[] bytes;

        public DecodedDataUri(String mimeType, String extension, byte[] bytes) {
            this.mimeType = mimeType;
            this.extension = extension;
            this.bytes = bytes;
        }
    }

    public static DecodedDataUri decodeDataUri(String dataUri) {
        if (dataUri == null || !dataUri.regionMatches(true, 0, "data:", 0, 5)) {
            return null;
        }
        int comma = dataUri.indexOf(',');
        if (comma < 5 || dataUri.length() - comma > 32 * 1024 * 1024) {
            return null;
        }
        String meta = dataUri.substring(5, comma).trim();
        String payload = dataUri.substring(comma + 1);
        boolean isBase64 = false;
        String mime = "text/plain";
        if (!meta.isEmpty()) {
            String[] parts = meta.split(";");
            int idx = 0;
            if (parts.length > 0 && parts[0].contains("/")) {
                mime = parts[0].trim().toLowerCase(Locale.ROOT);
                idx = 1;
            }
            for (int i = idx; i < parts.length; i++) {
                if ("base64".equalsIgnoreCase(parts[i].trim())) {
                    isBase64 = true;
                }
            }
        }
        final byte[] raw;
        if (isBase64) {
            raw = decodeBase64Pure(payload);
            if (raw == null) {
                return null;
            }
        } else {
            try {
                String unescaped = URLDecoder.decode(payload.replace("+", "%2B"), "UTF-8");
                raw = unescaped.getBytes(StandardCharsets.UTF_8);
            } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                VeloLog.w(TAG, "Failed decoding URL-encoded data URI", e);
                return null;
            }
        }
        return new DecodedDataUri(mime, extensionForMime(mime), raw);
    }

    private static String extensionForMime(String mime) {
        if ("image/png".equals(mime)) return ".png";
        if ("image/jpeg".equals(mime) || "image/jpg".equals(mime)) return ".jpg";
        if ("image/webp".equals(mime)) return ".webp";
        if ("image/gif".equals(mime)) return ".gif";
        if ("image/svg+xml".equals(mime)) return ".svg";
        if ("application/pdf".equals(mime)) return ".pdf";
        if ("application/json".equals(mime)) return ".json";
        if ("text/csv".equals(mime)) return ".csv";
        if ("text/html".equals(mime)) return ".html";
        if ("video/mp4".equals(mime)) return ".mp4";
        if ("video/webm".equals(mime)) return ".webm";
        if ("audio/mpeg".equals(mime)) return ".mp3";
        if (mime != null && mime.startsWith("text/")) return ".txt";
        return ".bin";
    }

    private static byte[] decodeBase64Pure(String s) {
        if (s == null) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream((s.length() * 3) / 4 + 4);
        int acc = 0;
        int bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c <= ' ' || c == '=') {
                continue;
            }
            int v;
            if (c >= 'A' && c <= 'Z') v = c - 'A';
            else if (c >= 'a' && c <= 'z') v = c - 'a' + 26;
            else if (c >= '0' && c <= '9') v = c - '0' + 52;
            else if (c == '+' || c == '-') v = 62;
            else if (c == '/' || c == '_') v = 63;
            else return null;
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((acc >>> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    private static final List<ShortcutItem> DEFAULT_SHORTCUTS = Collections.unmodifiableList(Arrays.asList(
            new ShortcutItem("Google", "https://www.google.com"),
            new ShortcutItem("YouTube", "https://m.youtube.com"),
            new ShortcutItem("VnExpress", "https://vnexpress.net"),
            new ShortcutItem("Dân Trí", "https://dantri.com.vn"),
            new ShortcutItem("Tinh Tế", "https://tinhte.vn"),
            new ShortcutItem("Wikipedia", "https://vi.wikipedia.org"),
            new ShortcutItem("GitHub", "https://github.com")
    ));

    private final File baseDir;

    public BrowserStorage(File baseDir) {
        this.baseDir = baseDir;
        if (baseDir != null && !baseDir.exists() && !baseDir.mkdirs()) {
            VeloLog.i(TAG, "Storage dir check: " + baseDir);
        }
    }

    public synchronized void saveTabs(List<TabState> tabs, boolean incognito) {
        if (incognito || baseDir == null) {
            return;
        }
        List<String> lines = new ArrayList<String>();
        if (tabs != null) {
            for (TabState t : tabs) {
                if (t != null && !t.url.isEmpty()) {
                    lines.add(enc(t.id) + "\t" + enc(t.title) + "\t" + enc(t.url));
                }
            }
        }
        writeLinesAtomic(new File(baseDir, "velo_tabs.tsv"), lines);
    }

    public synchronized List<TabState> loadTabs() {
        List<TabState> out = new ArrayList<TabState>();
        for (String line : readLines(new File(baseDir, "velo_tabs.tsv"))) {
            String[] p = line.split("\t", -1);
            if (p.length >= 3 && !dec(p[2]).isEmpty()) {
                out.add(new TabState(dec(p[0]), dec(p[1]), dec(p[2])));
            }
        }
        return out;
    }

    public synchronized void recordHistory(String title, String url, long timestampMs, boolean incognito) {
        if (incognito || baseDir == null || url == null || url.isEmpty() || url.startsWith("velo://")) {
            return;
        }
        List<HistoryItem> existing = loadHistory();
        List<HistoryItem> updated = new ArrayList<HistoryItem>(Math.min(MAX_HISTORY, existing.size() + 1));
        updated.add(new HistoryItem(title == null || title.isEmpty() ? url : title, url, timestampMs));
        for (HistoryItem it : existing) {
            if (!it.url.equals(url) && updated.size() < MAX_HISTORY) {
                updated.add(it);
            }
        }
        saveHistoryList(updated);
    }

    public synchronized List<HistoryItem> loadHistory() {
        List<HistoryItem> out = new ArrayList<HistoryItem>();
        for (String line : readLines(new File(baseDir, "velo_history.tsv"))) {
            String[] p = line.split("\t", -1);
            if (p.length >= 3) {
                long ts = 0L;
                try {
                    ts = Long.parseLong(p[2]);
                } catch (NumberFormatException e) {
                    VeloLog.w(TAG, "Invalid history timestamp", e);
                }
                out.add(new HistoryItem(dec(p[0]), dec(p[1]), ts));
            }
        }
        return out;
    }

    public synchronized void deleteHistoryItem(String url) {
        List<HistoryItem> cur = loadHistory();
        List<HistoryItem> kept = new ArrayList<HistoryItem>();
        for (HistoryItem it : cur) {
            if (!it.url.equals(url)) {
                kept.add(it);
            }
        }
        saveHistoryList(kept);
    }

    public synchronized void clearHistory() {
        File f = new File(baseDir, "velo_history.tsv");
        if (f.exists() && !f.delete()) {
            writeLinesAtomic(f, Collections.<String>emptyList());
        }
    }

    private void saveHistoryList(List<HistoryItem> list) {
        List<String> lines = new ArrayList<String>(list.size());
        for (HistoryItem it : list) {
            lines.add(enc(it.title) + "\t" + enc(it.url) + "\t" + it.timestampMs);
        }
        writeLinesAtomic(new File(baseDir, "velo_history.tsv"), lines);
    }

    public synchronized boolean isBookmarked(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        for (BookmarkItem b : loadBookmarks()) {
            if (b.url.equals(url)) {
                return true;
            }
        }
        return false;
    }

    public synchronized boolean toggleBookmark(String title, String url) {
        if (url == null || url.isEmpty() || url.startsWith("velo://")) {
            return false;
        }
        List<BookmarkItem> list = new ArrayList<BookmarkItem>(loadBookmarks());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).url.equals(url)) {
                list.remove(i);
                saveBookmarks(list);
                return false;
            }
        }
        list.add(0, new BookmarkItem(title == null || title.isEmpty() ? UrlClassifier.formatDisplayHost(url) : title, url));
        saveBookmarks(list);
        return true;
    }

    public synchronized List<BookmarkItem> loadBookmarks() {
        List<BookmarkItem> out = new ArrayList<BookmarkItem>();
        for (String line : readLines(new File(baseDir, "velo_bookmarks.tsv"))) {
            String[] p = line.split("\t", -1);
            if (p.length >= 2 && !dec(p[1]).isEmpty()) {
                out.add(new BookmarkItem(dec(p[0]), dec(p[1])));
            }
        }
        return out;
    }

    public synchronized void saveBookmarks(List<BookmarkItem> list) {
        List<String> lines = new ArrayList<String>();
        for (BookmarkItem b : list) {
            lines.add(enc(b.title) + "\t" + enc(b.url));
        }
        writeLinesAtomic(new File(baseDir, "velo_bookmarks.tsv"), lines);
    }

    public synchronized List<ShortcutItem> loadShortcuts() {
        File f = new File(baseDir, "velo_shortcuts.tsv");
        if (!f.isFile()) {
            return new ArrayList<ShortcutItem>(DEFAULT_SHORTCUTS);
        }
        List<ShortcutItem> out = new ArrayList<ShortcutItem>();
        for (String line : readLines(f)) {
            String[] p = line.split("\t", -1);
            if (p.length >= 2 && !dec(p[1]).isEmpty()) {
                out.add(new ShortcutItem(dec(p[0]), dec(p[1])));
            }
        }
        return out;
    }

    public synchronized void saveShortcuts(List<ShortcutItem> list) {
        List<String> lines = new ArrayList<String>();
        if (list != null) {
            for (ShortcutItem s : list) {
                if (s != null && !s.url.isEmpty()) {
                    lines.add(enc(s.title) + "\t" + enc(s.url));
                }
            }
        }
        writeLinesAtomic(new File(baseDir, "velo_shortcuts.tsv"), lines);
    }

    public synchronized void recordDownload(String fileName, String sourceUrl, long timestampMs, boolean incognito) {
        recordDownload(new DownloadItem(fileName, sourceUrl, timestampMs), incognito);
    }

    public synchronized void recordDownload(DownloadItem item, boolean incognito) {
        if (item == null || item.fileName.isEmpty()) {
            return;
        }
        if (incognito) {
            synchronized (INCOGNITO_DOWNLOADS) {
                removeMatchingDownload(INCOGNITO_DOWNLOADS, item.timestampMs, item.fileName);
                INCOGNITO_DOWNLOADS.add(0, item);
                while (INCOGNITO_DOWNLOADS.size() > 100) {
                    INCOGNITO_DOWNLOADS.remove(INCOGNITO_DOWNLOADS.size() - 1);
                }
            }
            return;
        }
        if (baseDir == null) {
            return;
        }
        List<DownloadItem> cur = new ArrayList<DownloadItem>(loadDownloads(false));
        removeMatchingDownload(cur, item.timestampMs, item.fileName);
        cur.add(0, item);
        saveNormalDownloadsList(cur);
    }

    public synchronized void updateDownloadCompletion(long timestampMs, String fileName,
                                                      long finalSizeBytes, String finalLocalUri,
                                                      boolean incognito) {
        if (incognito) {
            synchronized (INCOGNITO_DOWNLOADS) {
                for (int i = 0; i < INCOGNITO_DOWNLOADS.size(); i++) {
                    DownloadItem d = INCOGNITO_DOWNLOADS.get(i);
                    if (d.timestampMs == timestampMs && d.fileName.equals(fileName)) {
                        INCOGNITO_DOWNLOADS.set(i, new DownloadItem(
                                d.fileName, d.sourceUrl, d.timestampMs, -1L, finalSizeBytes, finalLocalUri));
                        return;
                    }
                }
            }
            return;
        }
        if (baseDir == null) {
            return;
        }
        List<DownloadItem> cur = new ArrayList<DownloadItem>(loadDownloads(false));
        boolean updated = false;
        for (int i = 0; i < cur.size(); i++) {
            DownloadItem d = cur.get(i);
            if (d.timestampMs == timestampMs && d.fileName.equals(fileName)) {
                cur.set(i, new DownloadItem(
                        d.fileName, d.sourceUrl, d.timestampMs, -1L, finalSizeBytes, finalLocalUri));
                updated = true;
                break;
            }
        }
        if (updated) {
            saveNormalDownloadsList(cur);
        }
    }

    public synchronized void deleteDownloadItem(long timestampMs, String fileName, boolean incognito) {
        if (incognito) {
            synchronized (INCOGNITO_DOWNLOADS) {
                removeMatchingDownload(INCOGNITO_DOWNLOADS, timestampMs, fileName);
            }
            return;
        }
        if (baseDir == null) {
            return;
        }
        List<DownloadItem> cur = new ArrayList<DownloadItem>(loadDownloads(false));
        if (removeMatchingDownload(cur, timestampMs, fileName)) {
            saveNormalDownloadsList(cur);
        }
    }

    public synchronized void clearDownloads(boolean incognito) {
        if (incognito) {
            clearIncognitoDownloads();
            return;
        }
        if (baseDir == null) {
            return;
        }
        File f = new File(baseDir, "velo_downloads.tsv");
        if (f.exists() && !f.delete()) {
            writeLinesAtomic(f, Collections.<String>emptyList());
        }
    }

    private static boolean removeMatchingDownload(List<DownloadItem> list, long timestampMs, String fileName) {
        boolean removed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            DownloadItem d = list.get(i);
            if (d.timestampMs == timestampMs && d.fileName.equals(fileName)) {
                list.remove(i);
                removed = true;
            }
        }
        return removed;
    }

    private void saveNormalDownloadsList(List<DownloadItem> list) {
        List<String> lines = new ArrayList<String>();
        for (int i = 0; i < Math.min(200, list.size()); i++) {
            DownloadItem d = list.get(i);
            lines.add(enc(d.fileName) + "\t" + enc(d.sourceUrl) + "\t" + d.timestampMs
                    + "\t" + d.systemDownloadId + "\t" + d.sizeBytes + "\t" + enc(d.localUri));
        }
        writeLinesAtomic(new File(baseDir, "velo_downloads.tsv"), lines);
    }

    public synchronized List<DownloadItem> loadDownloads() {
        return loadDownloads(false);
    }

    public synchronized List<DownloadItem> loadDownloads(boolean incognito) {
        if (incognito) {
            synchronized (INCOGNITO_DOWNLOADS) {
                return new ArrayList<DownloadItem>(INCOGNITO_DOWNLOADS);
            }
        }
        List<DownloadItem> out = new ArrayList<DownloadItem>();
        if (baseDir == null) {
            return out;
        }
        for (String line : readLines(new File(baseDir, "velo_downloads.tsv"))) {
            String[] p = line.split("\t", -1);
            if (p.length >= 3) {
                long ts = parseLongOrDefault(p[2], 0L);
                long dlId = p.length >= 4 ? parseLongOrDefault(p[3], -1L) : -1L;
                long sz = p.length >= 5 ? parseLongOrDefault(p[4], -1L) : -1L;
                String uri = p.length >= 6 ? dec(p[5]) : "";
                out.add(new DownloadItem(dec(p[0]), dec(p[1]), ts, dlId, sz, uri));
            }
        }
        return out;
    }

    private static long parseLongOrDefault(String s, long fallback) {
        if (s == null || s.isEmpty()) {
            return fallback;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            VeloLog.w(TAG, "Invalid numeric field in TSV", e);
            return fallback;
        }
    }

    private static List<String> readLines(File f) {
        List<String> out = new ArrayList<String>();
        if (f == null || !f.isFile()) {
            return out;
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.isEmpty()) {
                    out.add(line);
                }
            }
        } catch (IOException e) {
            VeloLog.w(TAG, "Failed reading " + f.getName(), e);
        }
        return out;
    }

    private static void writeLinesAtomic(File target, List<String> lines) {
        if (target == null) {
            return;
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            VeloLog.i(TAG, "Parent dir exists check: " + parent);
        }
        File tmp = new File(target.getAbsolutePath() + ".tmp");
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            fos.getFD().sync();
        } catch (IOException e) {
            VeloLog.w(TAG, "Failed writing " + tmp.getName(), e);
            return;
        }
        if (!tmp.renameTo(target)) {
            try (FileOutputStream fos = new FileOutputStream(target, false)) {
                fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                VeloLog.w(TAG, "Fallback write failed for " + target.getName(), e);
            }
            if (tmp.exists() && !tmp.delete()) {
                VeloLog.i(TAG, "Temp cleanup pending: " + tmp.getName());
            }
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String enc(String s) {
        return safe(s).replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    private static String dec(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 't') out.append('\t');
                else if (n == 'n') out.append('\n');
                else out.append(n);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
