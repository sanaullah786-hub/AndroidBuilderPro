package com.androidbuilderpro;

import com.androidbuilderpro.editor.Highlighter;
import com.androidbuilderpro.editor.CodeFormatter;
import com.androidbuilderpro.editor.Lint;
import com.androidbuilderpro.editor.Lang;
import com.androidbuilderpro.editor.CodeEditText;
import com.androidbuilderpro.editor.XmlPreview;
import com.androidbuilderpro.editor.Snippets;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Multi-tab code editor: syntax highlighting, line numbers, find/replace, undo/redo, format, live preview. */
public class EditorActivity extends BaseActivity {

    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_PREVIEW = "preview";

    private static final class Tab {
        File file;
        String lang;
        String saved = "";
        String text = "";
        CodeEditText.History hist = new CodeEditText.History();
        int sel;
        boolean dirty;
        com.androidbuilderpro.editor.TextCodec.Format fmt = com.androidbuilderpro.editor.TextCodec.Format.defaults();
    }

    private final List<Tab> tabs = new ArrayList<Tab>();
    private int cur = -1;
    private CodeEditText editor;
    private boolean loading;
    private boolean previewOn;
    private ImageButton actPreview;
    private LinearLayout tabBar;
    private TextView status, count, prevErr;
    private View findBar, previewHost;
    private WebView web;
    private View xmlScroll;
    private FrameLayout xmlFrame;
    private XmlPreview.Res xmlRes;

    private final Runnable highlightRun = new Runnable() {
        public void run() {
            afterEditSettled();
        }
    };
    private final Runnable previewRun = new Runnable() {
        public void run() {
            updatePreview();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_editor);
        setupToolbar("Editor", 0, true);
        tabBar = (LinearLayout) findViewById(R.id.ed_tabs);
        status = (TextView) findViewById(R.id.ed_status);
        findBar = findViewById(R.id.ed_find);
        count = (TextView) findViewById(R.id.ed_find_count);
        previewHost = findViewById(R.id.ed_preview_host);
        web = (WebView) findViewById(R.id.ed_web);
        xmlScroll = findViewById(R.id.ed_xml_scroll);
        xmlFrame = (FrameLayout) findViewById(R.id.ed_xml_frame);
        prevErr = (TextView) findViewById(R.id.ed_prev_err);

        buildEditor();
        buildToolbar();
        buildSymbolBar();
        buildFindBar();
        configureWeb();

        findViewById(R.id.ed_add).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                addTabMenu(v);
            }
        });

        String path = getIntent().getStringExtra(EXTRA_PATH);
        if (path == null) path = Prefs.lastFile();
        File f = path == null || path.length() == 0 ? null : new File(path);
        if (f == null || !f.isFile()) {
            toast("No file to open");
            finish();
            return;
        }
        previewOn = getIntent().getBooleanExtra(EXTRA_PREVIEW, false);
        if (!openFile(f)) {
            finish();
        }
    }

    // ---------------------------------------------------------------- construction

    private void buildEditor() {
        boolean dark = Prefs.dark();
        editor = new CodeEditText(this);
        editor.setTextColor(attrColor(R.attr.abText));
        editor.setHighlightColor(0x663D7BFF);
        editor.setLineNumbers(Prefs.lineNumbers());
        editor.setAutoIndent(Prefs.autoIndent());
        editor.setAutoClose(Prefs.autoClose());
        editor.setTabSize(Prefs.tabSize());
        editor.setFontSp(Prefs.fontSize());
        editor.setHorizontallyScrolling(!Prefs.wordWrap());
        if (dark) editor.applyColors(0xFF0A0F26, 0xFF6B7BA8, 0x18FFFFFF, 0xFF1F2A5A);
        else editor.applyColors(0xFFE7EBF7, 0xFF7B86A8, 0x12000000, 0xFFD5DBEE);
        FrameLayout host = (FrameLayout) findViewById(R.id.ed_editor_host);
        host.addView(editor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable e) {
                if (loading || cur < 0) return;
                tabs.get(cur).dirty = true;
                ui.removeCallbacks(highlightRun);
                ui.postDelayed(highlightRun, 220);
                ui.removeCallbacks(previewRun);
                if (previewOn) ui.postDelayed(previewRun, 700);
            }
        });
        editor.setSelectionListener(new CodeEditText.SelectionListener() {
            public void onSelection(int line, int col) {
                updateStatus();
                updateSuggestions();
            }
        });
        editor.setScrollListener(new Runnable() {
            public void run() {
                if (cur >= 0 && editor.length() > Highlighter.FULL_LIMIT) {
                    ui.removeCallbacks(highlightRun);
                    ui.postDelayed(highlightRun, 150);
                }
            }
        });
    }

    private LinearLayout suggestBar;

    /** Word suggestions from the current file (not a language server). Tap to insert. */
    private void updateSuggestions() {
        if (suggestBar == null || cur < 0) return;
        suggestBar.removeAllViews();
        int sel = editor.getSelectionStart();
        if (sel < 0 || sel != editor.getSelectionEnd() || editor.length() > 400000) {
            suggestBar.setVisibility(View.GONE);
            return;
        }
        final String text = editor.getText().toString();
        final String prefix = com.androidbuilderpro.editor.Completion.prefixAt(text, sel);
        List<String> words = prefix.length() < 2 ? new ArrayList<String>()
                : com.androidbuilderpro.editor.Completion.suggest(text, sel, tabs.get(cur).lang, 8);
        if (words.isEmpty()) {
            suggestBar.setVisibility(View.GONE);
            return;
        }
        for (final String w : words) {
            TextView tv = new TextView(this);
            tv.setText(w);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(14);
            tv.setPadding(dp(12), dp(6), dp(12), dp(6));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int c = editor.getSelectionStart();
                    editor.replaceRange(c - prefix.length(), c, w);
                    editor.setSelection(c - prefix.length() + w.length());
                }
            });
            suggestBar.addView(tv);
        }
        suggestBar.setVisibility(View.VISIBLE);
    }

    private void buildToolbar() {
        actPreview = addAction(R.drawable.ic_play, R.string.preview, new View.OnClickListener() {
            public void onClick(View v) {
                togglePreview();
            }
        });
        actPreview.setColorFilter(0xFF2EDB5B);
        addAction(R.drawable.ic_save, R.string.save, new View.OnClickListener() {
            public void onClick(View v) {
                saveCurrent(true);
            }
        });
        addAction(R.drawable.ic_more, R.string.more, new View.OnClickListener() {
            public void onClick(View v) {
                showMore(v);
            }
        });
    }

    private void buildSymbolBar() {
        suggestBar = (LinearLayout) findViewById(R.id.ed_suggest);
        LinearLayout bar = (LinearLayout) findViewById(R.id.ed_symbols);
        addSymbolIcon(bar, R.drawable.ic_undo, new Runnable() {
            public void run() {
                if (!editor.undo()) toast("Nothing to undo");
                else afterEditSettled();
            }
        });
        addSymbolIcon(bar, R.drawable.ic_redo, new Runnable() {
            public void run() {
                if (!editor.redo()) toast("Nothing to redo");
                else afterEditSettled();
            }
        });
        addSymbolIcon(bar, R.drawable.ic_search, new Runnable() {
            public void run() {
                showFind(true);
            }
        });
        addSymbol(bar, "Tab", new Runnable() {
            public void run() {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Prefs.tabSize(); i++) sb.append(' ');
                editor.insertText(sb.toString());
            }
        });
        String[] syms = {"{", "}", "(", ")", "[", "]", "<", ">", "/", ";", ":", "\"", "'", "=", "+", "-", "*", "_", "!", "&", "|", "\\", "#", "$", "%", ",", ".", "?", "@"};
        for (final String s : syms) {
            addSymbol(bar, s, new Runnable() {
                public void run() {
                    editor.insertText(s);
                }
            });
        }
    }

    private void addSymbol(LinearLayout bar, String label, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(17);
        t.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(40));
        t.setPadding(dp(8), 0, dp(8), 0);
        t.setBackgroundResource(android.R.drawable.list_selector_background);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.run();
            }
        });
        bar.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addSymbolIcon(LinearLayout bar, int icon, final Runnable r) {
        ImageButton ib = new ImageButton(this);
        ib.setImageResource(icon);
        ib.setBackgroundColor(Color.TRANSPARENT);
        ib.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ib.setPadding(dp(11), dp(11), dp(11), dp(11));
        ib.setColorFilter(0xFF7FA6FF);
        ib.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.run();
            }
        });
        bar.addView(ib, new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWeb() {
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        web.setWebViewClient(new WebViewClient());
        web.setBackgroundColor(Color.WHITE);
    }

    // ---------------------------------------------------------------- tabs

    private boolean openFile(File f) {
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).file.equals(f)) {
                switchTo(i);
                return true;
            }
        }
        Tab t = new Tab();
        t.file = f;
        t.lang = Lang.of(f);
        try {
            byte[] raw = FileUtil.readBytes(f);
            if (com.androidbuilderpro.editor.TextCodec.looksBinary(raw)) {
                toast(f.getName() + " looks like a binary file and cannot be edited as text");
                return false;
            }
            com.androidbuilderpro.editor.TextCodec.Decoded d = com.androidbuilderpro.editor.TextCodec.decode(raw);
            t.text = d.text;
            t.fmt = d.format;
            if (d.format.mixedEol) toast("Mixed line endings: will be saved as " + d.format.label());
        } catch (IOException e) {
            showError("Cannot open " + f.getName(), e);
            return false;
        }
        t.saved = t.text;
        tabs.add(t);
        switchTo(tabs.size() - 1);
        return true;
    }

    private void stashCurrent() {
        if (cur < 0 || cur >= tabs.size()) return;
        Tab t = tabs.get(cur);
        t.text = editor.getText().toString();
        t.sel = Math.max(0, editor.getSelectionStart());
        t.hist = editor.getHistory();
    }

    private void switchTo(int i) {
        stashCurrent();
        cur = i;
        Tab t = tabs.get(i);
        loading = true;
        try {
            editor.setAutoClose(Prefs.autoClose() && !t.lang.equals(Lang.PLAIN));
            editor.setLang(t.lang);
            editor.setHistory(t.hist);
            editor.loadText(t.text, t.sel);
            highlightNow(t);
        } finally {
            loading = false;
        }
        Prefs.setLastFile(t.file.getAbsolutePath());
        int icon = R.drawable.ic_file;
        if (t.lang.equals(Lang.JAVA)) icon = R.drawable.ic_java;
        else if (t.lang.equals(Lang.KOTLIN)) icon = R.drawable.ic_kotlin;
        else if (t.lang.equals(Lang.XML)) icon = R.drawable.ic_xml;
        else if (t.lang.equals(Lang.HTML)) icon = R.drawable.ic_html;
        else if (t.lang.equals(Lang.CSS)) icon = R.drawable.ic_css;
        else if (t.lang.equals(Lang.JS)) icon = R.drawable.ic_js;
        setupToolbar(Lang.label(t.lang) + " Editor", icon, true);
        ((ImageView) findViewById(R.id.tb_icon)).setColorFilter(ProjectsActivity.iconFor(t.file)[1]);
        boolean canPreview = t.lang.equals(Lang.HTML) || t.lang.equals(Lang.XML) || t.lang.equals(Lang.CSS) || t.lang.equals(Lang.JS);
        actPreview.setVisibility(canPreview ? View.VISIBLE : View.GONE);
        if (!(t.lang.equals(Lang.HTML) || t.lang.equals(Lang.XML))) previewOn = false;
        applyPreviewVisibility();
        rebuildTabs();
        updateStatus();
        editor.requestFocus();
    }

    private void rebuildTabs() {
        tabBar.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            Tab t = tabs.get(i);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.setBackgroundResource(i == cur ? R.drawable.tab_selected : R.drawable.tab_normal);
            TextView name = new TextView(this);
            name.setText(t.file.getName() + (t.dirty ? " •" : ""));
            name.setTextColor(i == cur ? 0xFFFFFFFF : 0xFF9AA6D0);
            name.setTextSize(13);
            name.setSingleLine(true);
            name.setPadding(dp(12), 0, dp(4), 0);
            cell.addView(name);
            ImageButton x = new ImageButton(this);
            x.setImageResource(R.drawable.ic_close);
            x.setBackgroundColor(Color.TRANSPARENT);
            x.setScaleType(ImageView.ScaleType.FIT_CENTER);
            x.setPadding(dp(8), dp(8), dp(8), dp(8));
            x.setColorFilter(i == cur ? 0xFFFFFFFF : 0xFF9AA6D0);
            x.setContentDescription(getString(R.string.close));
            cell.addView(x, new LinearLayout.LayoutParams(dp(30), dp(30)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lp.rightMargin = dp(4);
            tabBar.addView(cell, lp);
            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (idx != cur) switchTo(idx);
                }
            });
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    closeTab(idx);
                }
            });
        }
    }

    private void closeTab(final int idx) {
        stashCurrent();
        final Tab t = tabs.get(idx);
        Runnable doClose = new Runnable() {
            public void run() {
                tabs.remove(idx);
                if (tabs.isEmpty()) {
                    finish();
                    return;
                }
                cur = -1;
                switchTo(Math.min(idx, tabs.size() - 1));
            }
        };
        if (!t.dirty) {
            doClose.run();
            return;
        }
        final Runnable close = doClose;
        dlg().setTitle(t.file.getName()).setMessage("This file has unsaved changes.")
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (saveTab(t)) close.run();
                    }
                })
                .setNeutralButton("Discard", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        close.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void addTabMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, "Open file…");
        pm.getMenu().add(0, 2, 1, "New file…");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                if (it.getItemId() == 1) openFileDialog();
                else newFileDialog();
                return true;
            }
        });
        pm.show();
    }

    private File projectRoot() {
        File f = cur >= 0 ? tabs.get(cur).file : null;
        File p = f == null ? null : Storage.projectOf(this, f.getParentFile() == null ? f : f.getParentFile());
        if (p == null && f != null) p = f.getParentFile();
        return p;
    }

    private void openFileDialog() {
        final File root = projectRoot();
        if (root == null) return;
        List<File> all = new ArrayList<File>();
        FileUtil.walk(root, all);
        final List<File> texts = new ArrayList<File>();
        for (File f : all) if (Lang.isText(f)) texts.add(f);
        if (texts.isEmpty()) {
            toast("No editable files in this project");
            return;
        }
        Launcher.pickFile(this, "Open file", texts, root, new Launcher.FileCb() {
            public void on(File f) {
                openFile(f);
            }
        }, null);
    }

    private void newFileDialog() {
        final File dir = cur >= 0 ? tabs.get(cur).file.getParentFile() : projectRoot();
        promptText("New file", "e.g. Utils.java", "", new TextCb() {
            public void onText(String n) {
                n = n.trim();
                String err = FileUtil.validateName(n);
                if (err != null) {
                    toast(err);
                    return;
                }
                File f = new File(dir, n);
                if (f.exists()) {
                    toast("A file with this name already exists");
                    return;
                }
                try {
                    FileUtil.writeText(f, Launcher.starterContent(n));
                    openFile(f);
                } catch (IOException e) {
                    showError("Cannot create file", e);
                }
            }
        });
    }

    // ---------------------------------------------------------------- save

    private boolean saveTab(Tab t) {
        String text = (cur >= 0 && tabs.get(cur) == t) ? editor.getText().toString() : t.text;
        try {
            if (!com.androidbuilderpro.editor.TextCodec.canEncode(text, t.fmt)) {
                toast("Text has characters " + t.fmt.charset + " cannot store; saved as UTF-8");
                t.fmt = new com.androidbuilderpro.editor.TextCodec.Format("UTF-8", false, t.fmt.eol, false);
            }
            FileUtil.writeBytes(t.file, com.androidbuilderpro.editor.TextCodec.encode(text, t.fmt));
        } catch (IOException e) {
            showError("Cannot save " + t.file.getName(), e);
            return false;
        }
        t.text = text;
        t.saved = text;
        t.dirty = false;
        if (t.file.getPath().contains("/values")) xmlRes = null;
        rebuildTabs();
        updateStatus();
        return true;
    }

    private void saveCurrent(boolean announce) {
        if (cur < 0) return;
        if (saveTab(tabs.get(cur)) && announce) toast("Saved " + tabs.get(cur).file.getName());
    }

    private boolean saveAll(boolean announce) {
        stashCurrent();
        boolean ok = true;
        int n = 0;
        for (Tab t : tabs) {
            if (t.dirty) {
                if (saveTab(t)) n++;
                else ok = false;
            }
        }
        if (announce && ok && n > 0) toast("Saved " + n + (n == 1 ? " file" : " files"));
        return ok;
    }

    private boolean anyDirty() {
        for (Tab t : tabs) if (t.dirty) return true;
        return false;
    }

    // ---------------------------------------------------------------- status / settle

    /** Runs a moment after typing stops: re-highlight, recompute dirty flag, refresh status. */
    private void afterEditSettled() {
        if (cur < 0) return;
        Tab t = tabs.get(cur);
        loading = true;
        try {
            highlightNow(t);
        } finally {
            loading = false;
        }
        boolean was = t.dirty;
        t.dirty = !editor.getText().toString().equals(t.saved);
        if (was != t.dirty) rebuildTabs();
        updateStatus();
        if (previewOn) {
            ui.removeCallbacks(previewRun);
            ui.postDelayed(previewRun, 300);
        }
    }

    private void highlightNow(Tab t) {
        Editable e = editor.getText();
        if (e.length() <= Highlighter.FULL_LIMIT) {
            Highlighter.apply(e, t.lang, Prefs.dark());
            return;
        }
        int[] v = editor.visibleRange();
        Highlighter.applyVisible(e, t.lang, Prefs.dark(), v[0], v[1]);
    }

    private void updateStatus() {
        if (cur < 0) return;
        Tab t = tabs.get(cur);
        int sel = Math.max(0, editor.getSelectionStart());
        status.setText("Ln " + editor.lineOf(sel) + ", Col " + editor.colOf(sel) + "   •   " + Lang.label(t.lang)
                + "   •   " + t.fmt.label() + "   •   " + (t.dirty ? "Modified" : "Saved"));
    }

    // ---------------------------------------------------------------- preview

    private void togglePreview() {
        if (cur < 0) return;
        Tab t = tabs.get(cur);
        if (t.lang.equals(Lang.HTML) || t.lang.equals(Lang.XML)) {
            previewOn = !previewOn;
            applyPreviewVisibility();
            if (previewOn) updatePreview();
            return;
        }
        // CSS / JS: save and open the page that uses them
        saveAll(false);
        File page = findPageFor(t.file);
        if (page == null) {
            toast("No HTML file found in this project to preview");
            return;
        }
        Intent i = new Intent(this, HtmlPreviewActivity.class);
        i.putExtra(HtmlPreviewActivity.EXTRA_PATH, page.getAbsolutePath());
        startActivity(i);
    }

    private File findPageFor(File f) {
        File same = new File(f.getParentFile(), "index.html");
        if (same.isFile()) return same;
        File root = projectRoot();
        if (root != null) {
            File idx = new File(root, "index.html");
            if (idx.isFile()) return idx;
            List<File> pages = Launcher.findFiles(root, new String[]{"html", "htm"}, false);
            if (!pages.isEmpty()) return pages.get(0);
        }
        return null;
    }

    private void applyPreviewVisibility() {
        previewHost.setVisibility(previewOn ? View.VISIBLE : View.GONE);
        if (!previewOn || cur < 0) return;
        boolean html = tabs.get(cur).lang.equals(Lang.HTML);
        web.setVisibility(html ? View.VISIBLE : View.GONE);
        xmlScroll.setVisibility(html ? View.GONE : View.VISIBLE);
        prevErr.setVisibility(View.GONE);
        updatePreview();
    }

    private void updatePreview() {
        if (!previewOn || cur < 0) return;
        Tab t = tabs.get(cur);
        String text = editor.getText().toString();
        if (t.lang.equals(Lang.HTML)) {
            File dir = t.file.getParentFile();
            web.loadDataWithBaseURL("file://" + (dir == null ? "" : dir.getAbsolutePath()) + "/", text, "text/html", "UTF-8", null);
            prevErr.setVisibility(View.GONE);
        } else if (t.lang.equals(Lang.XML)) {
            if (xmlRes == null) xmlRes = XmlPreview.Res.load(projectRoot());
            xmlFrame.removeAllViews();
            try {
                View v = XmlPreview.build(this, text, xmlRes, attrColor(R.attr.abText));
                xmlFrame.addView(v);
                prevErr.setVisibility(View.GONE);
            } catch (Exception e) {
                String m = e.getMessage();
                prevErr.setText(m == null ? "Cannot render this XML" : m);
                prevErr.setVisibility(View.VISIBLE);
            }
        }
    }

    // ---------------------------------------------------------------- menu

    private void showMore(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, "Find & Replace");
        m.add(0, 11, 1, "Insert snippet…");
        m.add(0, 12, 1, "Find in project…");
        m.add(0, 13, 1, "Toggle comment");
        m.add(0, 14, 1, "Duplicate line");
        m.add(0, 2, 1, "Format code");
        m.add(0, 3, 2, "Check syntax");
        m.add(0, 4, 3, "Go to line…");
        m.add(0, 5, 4, "Select all");
        m.add(0, 6, 5, "Copy all");
        m.add(0, 7, 6, "Paste");
        m.add(0, 8, 7, "Save all");
        m.add(0, 9, 8, "Share file");
        if (cur >= 0 && tabs.get(cur).lang.equals(Lang.HTML)) m.add(0, 10, 9, "Open full-screen preview");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                switch (it.getItemId()) {
                    case 1:
                        showFind(true);
                        break;
                    case 2:
                        formatCode();
                        break;
                    case 3:
                        checkSyntax();
                        break;
                    case 4:
                        gotoLine();
                        break;
                    case 5:
                        editor.selectAll();
                        break;
                    case 6:
                        copyAll();
                        break;
                    case 7:
                        paste();
                        break;
                    case 8:
                        saveAll(true);
                        break;
                    case 11:
                        snippetDialog();
                        break;
                    case 12:
                        findInProject();
                        break;
                    case 13:
                        toggleComment();
                        break;
                    case 14:
                        duplicateLine();
                        break;
                    case 9:
                        saveAll(false);
                        Share.shareFile(EditorActivity.this, tabs.get(cur).file);
                        break;
                    default:
                        saveAll(false);
                        Intent i = new Intent(EditorActivity.this, HtmlPreviewActivity.class);
                        i.putExtra(HtmlPreviewActivity.EXTRA_PATH, tabs.get(cur).file.getAbsolutePath());
                        startActivity(i);
                }
                return true;
            }
        });
        pm.show();
    }

    private void formatCode() {
        if (cur < 0) return;
        Tab t = tabs.get(cur);
        String src = editor.getText().toString();
        String out = CodeFormatter.format(t.lang, src, Prefs.tabSize());
        if (out.equals(src)) {
            toast("Already formatted");
            return;
        }
        int sel = Math.min(editor.getSelectionStart(), out.length());
        editor.replaceRange(0, src.length(), out);
        editor.setSelection(Math.max(0, sel));
        afterEditSettled();
        toast("Formatted");
    }

    private void checkSyntax() {
        if (cur < 0) return;
        Tab t = tabs.get(cur);
        String p = Lint.check(t.lang, editor.getText().toString());
        String what = t.lang.equals(Lang.XML) ? "XML structure" : "brackets, quotes and comments";
        dlg().setTitle("Syntax check")
                .setMessage(p == null ? "No problems found in " + what + ".\n\nThis is a structural check, not a full compiler. "
                        + "Use Build APK / AIDE to compile." : p)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private void gotoLine() {
        promptText("Go to line", "Line number", "", new TextCb() {
            public void onText(String s) {
                int n;
                try {
                    n = Integer.parseInt(s.trim());
                } catch (NumberFormatException e) {
                    toast("Enter a number");
                    return;
                }
                gotoLineNumber(n);
            }
        });
    }

    private void gotoLineNumber(int n) {
        String text = editor.getText().toString();
        int off = 0, line = 1;
        while (line < n) {
            int nl = text.indexOf('\n', off);
            if (nl < 0) break;
            off = nl + 1;
            line++;
        }
        editor.requestFocus();
        editor.setSelection(off);
    }

    // ---------------------------------------------------------------- pro tools

    private void snippetDialog() {
        if (cur < 0) return;
        final String[][] list = Snippets.forLang(tabs.get(cur).lang);
        if (list.length == 0) {
            toast("No snippets for this file type");
            return;
        }
        String[] names = new String[list.length];
        for (int i = 0; i < list.length; i++) names[i] = list[i][0];
        dlg().setTitle("Insert snippet").setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                insertSnippet(list[which][1]);
            }
        }).show();
    }

    private void insertSnippet(String body) {
        int a = Math.min(editor.getSelectionStart(), editor.getSelectionEnd());
        String text = editor.getText().toString();
        int ls = a == 0 ? 0 : text.lastIndexOf('\n', a - 1) + 1;
        int k = ls;
        while (k < text.length() && (text.charAt(k) == ' ' || text.charAt(k) == '\t')) k++;
        String indent = text.substring(ls, Math.min(k, a));
        String s = body.replace("\n", "\n" + indent);
        int caret = s.indexOf("$0");
        s = s.replace("$0", "");
        editor.insertText(s);
        if (caret >= 0) editor.setSelection(Math.min(editor.getText().length(), a + caret));
        afterEditSettled();
    }

    private int[] selectedLines() {
        String text = editor.getText().toString();
        int a = Math.min(editor.getSelectionStart(), editor.getSelectionEnd());
        int b = Math.max(editor.getSelectionStart(), editor.getSelectionEnd());
        int s = text.lastIndexOf('\n', a - 1) + 1;
        if (a == 0) s = 0;
        int end = b;
        if (b > a && b > 0 && text.charAt(b - 1) == '\n') end = b - 1;
        int e = text.indexOf('\n', end);
        if (e < 0) e = text.length();
        return new int[]{s, e};
    }

    private void duplicateLine() {
        if (cur < 0) return;
        int[] r = selectedLines();
        String text = editor.getText().toString();
        String block = text.substring(r[0], r[1]);
        editor.replaceRange(r[1], r[1], "\n" + block);
        editor.setSelection(r[1] + 1 + block.length());
        afterEditSettled();
    }

    private void toggleComment() {
        if (cur < 0) return;
        String lang = tabs.get(cur).lang;
        String pre, post = "";
        if (lang.equals(Lang.HTML) || lang.equals(Lang.XML)) {
            pre = "<!-- ";
            post = " -->";
        } else if (lang.equals(Lang.CSS)) {
            pre = "/* ";
            post = " */";
        } else if (lang.equals(Lang.PLAIN) || lang.equals(Lang.JSON)) {
            toast("This file type has no comment syntax");
            return;
        } else if (lang.equals(Lang.PYTHON)) {
            pre = "# ";
        } else {
            pre = "// ";
        }
        int[] r = selectedLines();
        String text = editor.getText().toString();
        String[] lines = text.substring(r[0], r[1]).split("\n", -1);
        boolean allCommented = true;
        for (String l : lines) {
            String t = l.trim();
            if (t.length() > 0 && !t.startsWith(pre.trim())) allCommented = false;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i];
            String t = l.trim();
            if (i > 0) out.append('\n');
            if (t.length() == 0) {
                out.append(l);
                continue;
            }
            int ind = l.indexOf(t);
            if (allCommented) {
                String body = t.substring(pre.trim().length());
                if (body.startsWith(" ")) body = body.substring(1);
                if (post.length() > 0 && body.endsWith(post.trim())) {
                    body = body.substring(0, body.length() - post.trim().length());
                    if (body.endsWith(" ")) body = body.substring(0, body.length() - 1);
                }
                out.append(l.substring(0, ind)).append(body);
            } else {
                out.append(l.substring(0, ind)).append(pre).append(t).append(post);
            }
        }
        editor.replaceRange(r[0], r[1], out.toString());
        editor.setSelection(r[0], r[0] + out.length());
        afterEditSettled();
    }

    /** Case-insensitive text search across every text file of the project, then jump to the chosen hit. */
    private void findInProject() {
        final File root = projectRoot();
        if (root == null) return;
        String sel = "";
        int a = Math.min(editor.getSelectionStart(), editor.getSelectionEnd());
        int b = Math.max(editor.getSelectionStart(), editor.getSelectionEnd());
        if (b > a && b - a < 80) sel = editor.getText().toString().substring(a, b);
        promptText("Find in project", "Text to search", sel, new TextCb() {
            public void onText(String q) {
                final String query = q.trim();
                if (query.length() == 0) return;
                saveAll(false);
                execute("Searching…", new Job<List<String[]>>() {
                    public List<String[]> run() throws Exception {
                        List<String[]> hits = new ArrayList<String[]>();
                        List<File> all = new ArrayList<File>();
                        FileUtil.walk(root, all);
                        String needle = query.toLowerCase(java.util.Locale.US);
                        for (File f : all) {
                            if (hits.size() >= 300) break;
                            if (!Lang.isText(f) || f.length() > 1024 * 1024) continue;
                            String[] lines = FileUtil.readText(f).split("\n", -1);
                            for (int i = 0; i < lines.length && hits.size() < 300; i++) {
                                if (lines[i].toLowerCase(java.util.Locale.US).contains(needle)) {
                                    hits.add(new String[]{f.getAbsolutePath(), String.valueOf(i + 1),
                                            Launcher.relName(root, f) + ":" + (i + 1) + "   " + lines[i].trim()});
                                }
                            }
                        }
                        return hits;
                    }

                    public void done(final List<String[]> hits) {
                        if (hits.isEmpty()) {
                            toast("No matches for \"" + query + "\"");
                            return;
                        }
                        String[] names = new String[hits.size()];
                        for (int i = 0; i < names.length; i++) {
                            String s = hits.get(i)[2];
                            names[i] = s.length() > 120 ? s.substring(0, 120) + "…" : s;
                        }
                        dlg().setTitle(hits.size() + (hits.size() >= 300 ? "+" : "") + " matches")
                                .setItems(names, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int which) {
                                        String[] h = hits.get(which);
                                        if (openFile(new File(h[0]))) gotoLineNumber(Integer.parseInt(h[1]));
                                    }
                                }).setNegativeButton(android.R.string.cancel, null).show();
                    }
                });
            }
        });
    }

    private void copyAll() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("code", editor.getText().toString()));
        toast("Copied");
    }

    private void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (!cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) {
            toast("Clipboard is empty");
            return;
        }
        CharSequence s = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
        if (s != null) editor.insertText(s.toString());
    }

    // ---------------------------------------------------------------- find & replace

    private void buildFindBar() {
        final EditText q = (EditText) findViewById(R.id.ed_find_text);
        final EditText r = (EditText) findViewById(R.id.ed_repl_text);
        final CheckBox cs = (CheckBox) findViewById(R.id.ed_case);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable e) {
                updateMatchCount();
            }
        });
        cs.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean c) {
                updateMatchCount();
            }
        });
        findViewById(R.id.ed_find_next).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                findNext(true);
            }
        });
        findViewById(R.id.ed_find_prev).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                findNext(false);
            }
        });
        findViewById(R.id.ed_find_close).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showFind(false);
            }
        });
        findViewById(R.id.ed_repl_one).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                replaceOne();
            }
        });
        findViewById(R.id.ed_repl_all).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                replaceAll();
            }
        });
    }

    private String query() {
        return ((EditText) findViewById(R.id.ed_find_text)).getText().toString();
    }

    private boolean caseSensitive() {
        return ((CheckBox) findViewById(R.id.ed_case)).isChecked();
    }

    private void showFind(boolean show) {
        findBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            int a = editor.getSelectionStart(), b = editor.getSelectionEnd();
            EditText q = (EditText) findViewById(R.id.ed_find_text);
            if (a >= 0 && b > a && b - a < 100) q.setText(editor.getText().subSequence(a, b).toString());
            q.requestFocus();
            q.setSelection(q.getText().length());
            updateMatchCount();
        } else {
            editor.requestFocus();
        }
    }

    static int indexOf(String s, String q, int from, boolean cs) {
        int n = s.length(), m = q.length();
        for (int i = Math.max(0, from); i + m <= n; i++) if (s.regionMatches(!cs, i, q, 0, m)) return i;
        return -1;
    }

    static int lastIndexOf(String s, String q, int from, boolean cs) {
        int m = q.length();
        for (int i = Math.min(from, s.length() - m); i >= 0; i--) if (s.regionMatches(!cs, i, q, 0, m)) return i;
        return -1;
    }

    private void updateMatchCount() {
        String q = query();
        if (q.length() == 0) {
            count.setText("");
            return;
        }
        String s = editor.getText().toString();
        int n = 0, i = 0;
        boolean cs = caseSensitive();
        while ((i = indexOf(s, q, i, cs)) >= 0) {
            n++;
            i += q.length();
            if (n > 99999) break;
        }
        count.setText(n == 0 ? "0" : String.valueOf(n));
    }

    private void findNext(boolean forward) {
        String q = query();
        if (q.length() == 0) return;
        String s = editor.getText().toString();
        boolean cs = caseSensitive();
        int pos;
        if (forward) {
            pos = indexOf(s, q, editor.getSelectionEnd(), cs);
            if (pos < 0) pos = indexOf(s, q, 0, cs);
        } else {
            pos = lastIndexOf(s, q, editor.getSelectionStart() - 1, cs);
            if (pos < 0) pos = lastIndexOf(s, q, s.length(), cs);
        }
        if (pos < 0) {
            toast("Not found");
            return;
        }
        editor.requestFocus();
        editor.setSelection(pos, pos + q.length());
        findBar.requestFocus();
        ((EditText) findViewById(R.id.ed_find_text)).requestFocus();
    }

    private void replaceOne() {
        String q = query();
        if (q.length() == 0) return;
        String repl = ((EditText) findViewById(R.id.ed_repl_text)).getText().toString();
        int a = editor.getSelectionStart(), b = editor.getSelectionEnd();
        String s = editor.getText().toString();
        if (a >= 0 && b - a == q.length() && s.regionMatches(!caseSensitive(), a, q, 0, q.length())) {
            editor.replaceRange(a, b, repl);
            afterEditSettled();
            updateMatchCount();
        }
        findNext(true);
    }

    private void replaceAll() {
        String q = query();
        if (q.length() == 0) return;
        String repl = ((EditText) findViewById(R.id.ed_repl_text)).getText().toString();
        String s = editor.getText().toString();
        boolean cs = caseSensitive();
        int first = indexOf(s, q, 0, cs);
        if (first < 0) {
            toast("Not found");
            return;
        }
        StringBuilder seg = new StringBuilder();
        int i = first, last = first, n = 0;
        while (i >= 0) {
            seg.append(s, last, i).append(repl);
            last = i + q.length();
            n++;
            i = indexOf(s, q, last, cs);
        }
        editor.replaceRange(first, last, seg.toString());
        afterEditSettled();
        updateMatchCount();
        toast("Replaced " + n + (n == 1 ? " match" : " matches"));
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onBackPressed() {
        if (findBar.getVisibility() == View.VISIBLE) {
            showFind(false);
            return;
        }
        stashCurrent();
        if (!anyDirty()) {
            super.onBackPressed();
            return;
        }
        dlg().setTitle("Unsaved changes").setMessage("Save your changes before leaving?")
                .setPositiveButton("Save all", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (saveAll(false)) finish();
                    }
                })
                .setNeutralButton("Discard", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        finish();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (cur >= 0 && Prefs.autoSave() && anyDirtyNow()) saveAll(false);
    }

    private boolean anyDirtyNow() {
        stashCurrent();
        return anyDirty();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(highlightRun);
        ui.removeCallbacks(previewRun);
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        super.onDestroy();
    }
}
