package com.velo.browser;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;

/**
 * Full-screen Chrome Address & Search Omnibox Overlay with clipboard Paste-and-Go,
 * local Bookmarks/History suggestions, and live Google Search autocomplete.
 */
public final class ChromeOmniboxOverlay extends LinearLayout {

    public interface Listener {
        void onSubmitInput(String rawInput);
        void onVoiceSearchRequested();
        void onDismissOverlay();
    }

    private final boolean incognito;
    private final BrowserStorage storage;
    private final Listener listener;
    private final LinearLayout topHeader;
    private final ImageView backBtn;
    private final LinearLayout pillBox;
    private final View dividerLine;
    private final EditText inputField;
    private final ImageView clearOrMicBtn;
    private final LinearLayout suggestionsBox;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int querySeq = 0;

    public ChromeOmniboxOverlay(final Context ctx, boolean incognito, BrowserStorage storage, final Listener listener) {
        super(ctx);
        this.incognito = incognito;
        this.storage = storage;
        this.listener = listener;
        setOrientation(VERTICAL);
        setTag("chrome_omnibox_overlay");
        setClickable(true);
        setFocusable(true);
        setBackgroundColor(ChromeTheme.bg(ctx, incognito));

        // Top 56dp input header
        topHeader = new LinearLayout(ctx);
        topHeader.setOrientation(HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setMinimumHeight(ChromeTheme.dp(ctx, 56));
        topHeader.setPadding(ChromeTheme.dp(ctx, 6), ChromeTheme.dp(ctx, 6),
                ChromeTheme.dp(ctx, 8), ChromeTheme.dp(ctx, 6));
        topHeader.setBackgroundColor(ChromeTheme.toolbarBg(ctx, incognito));

        backBtn = new ImageView(ctx);
        backBtn.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.BACK, 21, ChromeTheme.textPrimary(ctx, incognito)));
        int bp = ChromeTheme.dp(ctx, 11);
        backBtn.setPadding(bp, bp, bp, bp);
        backBtn.setContentDescription("Đóng thanh nhập địa chỉ");
        backBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                hide();
            }
        });
        topHeader.addView(backBtn, new LayoutParams(ChromeTheme.dp(ctx, 44), ChromeTheme.dp(ctx, 44)));

        pillBox = new LinearLayout(ctx);
        pillBox.setOrientation(HORIZONTAL);
        pillBox.setGravity(Gravity.CENTER_VERTICAL);
        pillBox.setMinimumHeight(ChromeTheme.dp(ctx, 42));
        pillBox.setPadding(ChromeTheme.dp(ctx, 14), 0, ChromeTheme.dp(ctx, 6), 0);
        pillBox.setBackground(ChromeTheme.rounded(ctx, ChromeTheme.omniboxBg(ctx, incognito), 21f, 0, 0));

        inputField = new EditText(ctx);
        inputField.setTag("chrome_omnibox_edit");
        inputField.setHint("Tìm kiếm hoặc nhập địa chỉ web");
        inputField.setHintTextColor(ChromeTheme.textSecondary(ctx, incognito));
        inputField.setTextColor(ChromeTheme.textPrimary(ctx, incognito));
        inputField.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        inputField.setTypeface(ChromeTheme.regular());
        inputField.setSingleLine(true);
        inputField.setSelectAllOnFocus(true);
        inputField.setBackgroundColor(0x00000000);
        inputField.setPadding(0, 0, 0, 0);
        inputField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        inputField.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        inputField.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                boolean enterKey = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN;
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH
                        || actionId == EditorInfo.IME_ACTION_DONE || enterKey) {
                    submitCurrent();
                    return true;
                }
                return false;
            }
        });
        pillBox.addView(inputField, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearOrMicBtn = new ImageView(ctx);
        int cp = ChromeTheme.dp(ctx, 9);
        clearOrMicBtn.setPadding(cp, cp, cp, cp);
        clearOrMicBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                CharSequence cur = inputField.getText();
                if (cur != null && cur.length() > 0) {
                    inputField.setText("");
                } else if (listener != null) {
                    hideKeyboard();
                    listener.onVoiceSearchRequested();
                }
            }
        });
        pillBox.addView(clearOrMicBtn, new LayoutParams(ChromeTheme.dp(ctx, 38), ChromeTheme.dp(ctx, 38)));

        topHeader.addView(pillBox, new LayoutParams(0, ChromeTheme.dp(ctx, 42), 1f));
        addView(topHeader, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dividerLine = new View(ctx);
        dividerLine.setBackgroundColor(ChromeTheme.divider(ctx, incognito));
        addView(dividerLine, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        suggestionsBox = new LinearLayout(ctx);
        suggestionsBox.setOrientation(VERTICAL);
        scroll.addView(suggestionsBox, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        inputField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString() : "";
                refreshActionIcon(q);
                updateSuggestions(q);
            }
        });
        refreshActionIcon("");
    }

    public void applyTheme() {
        Context ctx = getContext();
        setBackgroundColor(ChromeTheme.bg(ctx, incognito));
        topHeader.setBackgroundColor(ChromeTheme.toolbarBg(ctx, incognito));
        dividerLine.setBackgroundColor(ChromeTheme.divider(ctx, incognito));
        pillBox.setBackground(ChromeTheme.rounded(ctx, ChromeTheme.omniboxBg(ctx, incognito), 21f, 0, 0));
        backBtn.setImageDrawable(VeloIcons.stroke(ctx, VeloIcons.BACK, 21, ChromeTheme.textPrimary(ctx, incognito)));
        inputField.setTextColor(ChromeTheme.textPrimary(ctx, incognito));
        inputField.setHintTextColor(ChromeTheme.textSecondary(ctx, incognito));
        CharSequence cur = inputField.getText();
        refreshActionIcon(cur != null ? cur.toString() : "");
    }

    public void show(String currentUrl) {
        applyTheme();
        setVisibility(VISIBLE);
        String editable = (currentUrl == null || currentUrl.startsWith("velo://")) ? "" : currentUrl;
        inputField.setText(editable);
        inputField.requestFocus();
        if (!editable.isEmpty()) {
            inputField.selectAll();
        }
        updateSuggestions(editable);
        inputField.post(new Runnable() {
            @Override
            public void run() {
                InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(inputField, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });
    }

    public void hide() {
        querySeq++;
        hideKeyboard();
        setVisibility(GONE);
        if (listener != null) {
            listener.onDismissOverlay();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(inputField.getWindowToken(), 0);
        }
    }

    private void submitCurrent() {
        String text = inputField.getText() != null ? inputField.getText().toString().trim() : "";
        if (text.isEmpty()) {
            return;
        }
        hideKeyboard();
        setVisibility(GONE);
        if (listener != null) {
            listener.onSubmitInput(text);
        }
    }

    private void refreshActionIcon(String text) {
        Context ctx = getContext();
        boolean hasText = !TextUtils.isEmpty(text);
        clearOrMicBtn.setImageDrawable(VeloIcons.stroke(ctx,
                hasText ? VeloIcons.CLOSE : VeloIcons.MIC, 19,
                ChromeTheme.textSecondary(ctx, incognito)));
        clearOrMicBtn.setContentDescription(hasText ? "Xóa văn bản" : "Tìm bằng giọng nói");
    }

    private void updateSuggestions(final String query) {
        final int seq = ++querySeq;
        final String trimmed = query != null ? query.trim() : "";
        final List<RowItem> local = collectLocalMatches(trimmed);
        renderRows(local, trimmed);

        if (incognito || trimmed.isEmpty() || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return;
        }
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (seq != querySeq) return;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final List<String> remote = fetchRemoteSuggest(trimmed);
                        if (remote.isEmpty()) return;
                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (seq != querySeq || getVisibility() != VISIBLE) return;
                                List<RowItem> merged = new ArrayList<RowItem>(local);
                                for (String s : remote) {
                                    if (merged.size() >= 9) break;
                                    merged.add(new RowItem(VeloIcons.SEARCH, s, null, s));
                                }
                                renderRows(merged, trimmed);
                            }
                        });
                    }
                }, "VeloSuggest").start();
            }
        }, 160L);
    }

    private List<RowItem> collectLocalMatches(String q) {
        List<RowItem> out = new ArrayList<RowItem>();
        String clip = readClipboardText();
        if (!TextUtils.isEmpty(clip) && q.isEmpty()) {
            String preview = clip.length() > 48 ? (clip.substring(0, 47) + "...") : clip;
            out.add(new RowItem(VeloIcons.COPY, "Dán và truy cập", preview, clip));
        }
        if (storage == null) {
            return out;
        }
        String lower = q.toLowerCase(Locale.ROOT);
        for (BrowserStorage.BookmarkItem b : storage.loadBookmarks()) {
            if (out.size() >= 6) break;
            if (lower.isEmpty() || b.title.toLowerCase(Locale.ROOT).contains(lower)
                    || b.url.toLowerCase(Locale.ROOT).contains(lower)) {
                out.add(new RowItem(VeloIcons.STAR, b.title, b.url, b.url));
            }
        }
        if (!incognito) {
            for (BrowserStorage.HistoryItem h : storage.loadHistory()) {
                if (out.size() >= 6) break;
                if (lower.isEmpty() || h.title.toLowerCase(Locale.ROOT).contains(lower)
                        || h.url.toLowerCase(Locale.ROOT).contains(lower)) {
                    out.add(new RowItem(VeloIcons.CLOCK, h.title, h.url, h.url));
                }
            }
        }
        return out;
    }

    private String readClipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null) {
                    String s = cd.getItemAt(0).getText().toString().trim();
                    if (!s.isEmpty() && s.length() < 1024) {
                        return s;
                    }
                }
            }
        } catch (RuntimeException e) {
            VeloLog.w("Omnibox", "Clipboard read skipped", e);
        }
        return null;
    }

    private static List<String> fetchRemoteSuggest(String q) {
        List<String> out = new ArrayList<String>();
        HttpURLConnection conn = null;
        try {
            String u = "https://suggestqueries.google.com/complete/search?client=firefox&hl=vi&q="
                    + URLEncoder.encode(q, "UTF-8");
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(2200);
            conn.setReadTimeout(2500);
            if (conn.getResponseCode() == 200) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                }
                JSONArray root = new JSONArray(sb.toString());
                if (root.length() >= 2) {
                    JSONArray arr = root.getJSONArray(1);
                    for (int i = 0; i < Math.min(6, arr.length()); i++) {
                        String s = arr.optString(i, "").trim();
                        if (!s.isEmpty()) {
                            out.add(s);
                        }
                    }
                }
            }
        } catch (IOException | JSONException e) {
            VeloLog.w("Omnibox", "Remote suggest unavailable", e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return out;
    }

    private void renderRows(List<RowItem> rows, String typed) {
        Context ctx = getContext();
        boolean dark = ChromeTheme.isDark(ctx, incognito);
        suggestionsBox.removeAllViews();

        if (!typed.isEmpty()) {
            suggestionsBox.addView(buildSuggestionRow(ctx, dark,
                    new RowItem(VeloIcons.SEARCH, typed, "Tìm kiếm hoặc mở trang", typed)));
        }
        for (RowItem r : rows) {
            suggestionsBox.addView(buildSuggestionRow(ctx, dark, r));
        }
    }

    private View buildSuggestionRow(Context ctx, boolean dark, final RowItem item) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ChromeTheme.dp(ctx, 50));
        row.setPadding(ChromeTheme.dp(ctx, 16), ChromeTheme.dp(ctx, 8),
                ChromeTheme.dp(ctx, 12), ChromeTheme.dp(ctx, 8));
        row.setBackground(ChromeTheme.ripple(ctx, ChromeTheme.bg(ctx, incognito), 0f, dark));

        ImageView ic = new ImageView(ctx);
        ic.setImageDrawable(VeloIcons.stroke(ctx, item.icon, 19, ChromeTheme.textSecondary(ctx, incognito)));
        row.addView(ic, new LayoutParams(ChromeTheme.dp(ctx, 22), ChromeTheme.dp(ctx, 22)));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(VERTICAL);
        col.setPadding(ChromeTheme.dp(ctx, 14), 0, ChromeTheme.dp(ctx, 8), 0);
        TextView t1 = ChromeTheme.text(ctx, item.title, 14.5f, ChromeTheme.textPrimary(ctx, incognito), false);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);
        if (!TextUtils.isEmpty(item.subtitle)) {
            TextView t2 = ChromeTheme.text(ctx, item.subtitle, 12f, ChromeTheme.textSecondary(ctx, incognito), false);
            t2.setSingleLine(true);
            t2.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t2);
        }
        row.addView(col, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard();
                setVisibility(GONE);
                if (listener != null) {
                    listener.onSubmitInput(item.target);
                }
            }
        });
        return row;
    }

    private static final class RowItem {
        final String icon;
        final String title;
        final String subtitle;
        final String target;

        RowItem(String icon, String title, String subtitle, String target) {
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
            this.target = target;
        }
    }
}
