package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lang;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chat with an AI model: generate, explain, fix and improve code; build HTML sites; save/preview results. */
public class AiActivity extends BaseActivity {

    private static final String SYS_BASE = "You are an expert Android (Java + XML, plain framework APIs, minSdk 14, targetSdk 29, "
            + "Gradle Groovy), Kotlin, HTML, CSS and JavaScript engineer working inside a mobile IDE. "
            + "Answer concisely. Put every file in its own fenced code block with the language tag, and write the file name on "
            + "the line right before the block as `File: path/Name.ext`. Never invent APIs.";

    private static final String[] MODE_NAMES = {"Generate", "Explain", "Fix", "Improve", "HTML site"};
    private static final String[] MODE_SYS = {
            SYS_BASE + " Task: write complete, working code for the request. Include every file needed.",
            SYS_BASE + " Task: explain the given code clearly, step by step, for a learner. Do not rewrite it unless asked.",
            SYS_BASE + " Task: find and fix the errors in the given code or error message. Show the full corrected code, "
                    + "then list briefly what was wrong.",
            SYS_BASE + " Task: improve the given code (readability, safety, performance) without changing behaviour. "
                    + "Show the full improved code and a short summary of changes.",
            SYS_BASE + " Task: generate a complete, responsive, mobile-first website as ONE self-contained index.html "
                    + "(inline CSS and JS, no external dependencies). Output exactly one ```html block."
    };

    private final List<AiClient.Msg> history = new ArrayList<AiClient.Msg>();
    private LinearLayout chat;
    private ScrollView scroll;
    private EditText input;
    private View send;
    private View thinking;
    private View examples;
    private TextView banner;
    private int mode;
    private TextView[] chips;
    private File attachFile;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_ai);
        setupToolbar(getString(R.string.ai_title), R.drawable.ic_robot, false);
        ((ImageView) findViewById(R.id.tb_icon)).setColorFilter(0xFFE86BFF);
        bindNav(R.id.nav_ai);
        chat = (LinearLayout) findViewById(R.id.ai_chat);
        scroll = (ScrollView) findViewById(R.id.ai_scroll);
        input = (EditText) findViewById(R.id.ai_input);
        send = findViewById(R.id.ai_send);

        addAction(R.drawable.ic_trash, R.string.clear_chat, new View.OnClickListener() {
            public void onClick(View v) {
                confirm("Clear chat", "Delete this conversation?", new Runnable() {
                    public void run() {
                        history.clear();
                        resetChat();
                    }
                });
            }
        });
        addAction(R.drawable.ic_gear, R.string.settings, new View.OnClickListener() {
            public void onClick(View v) {
                AiSettings.show(AiActivity.this, new Runnable() {
                    public void run() {
                        updateBanner();
                    }
                });
            }
        });

        buildModes();
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                submit(input.getText().toString());
            }
        });
        findViewById(R.id.ai_attach).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                attach();
            }
        });
        resetChat();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNav(R.id.nav_ai);
        updateBanner();
    }

    // ---------------------------------------------------------------- UI building

    private void buildModes() {
        LinearLayout row = (LinearLayout) findViewById(R.id.ai_modes);
        chips = new TextView[MODE_NAMES.length];
        for (int i = 0; i < MODE_NAMES.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(MODE_NAMES[i]);
            t.setTextSize(13);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), 0, dp(14), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lp.rightMargin = dp(6);
            row.addView(t, lp);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    mode = idx;
                    styleChips();
                }
            });
            chips[i] = t;
        }
        styleChips();
    }

    private void styleChips() {
        for (int i = 0; i < chips.length; i++) {
            boolean sel = i == mode;
            chips[i].setBackgroundResource(sel ? R.drawable.tab_selected : R.drawable.bg_sel_row);
            chips[i].setTextColor(sel ? 0xFFFFFFFF : attrColor(R.attr.abTextDim));
        }
    }

    private void updateBanner() {
        String p = AiClient.configProblem(this);
        if (p == null) {
            if (banner != null) {
                chat.removeView(banner);
                banner = null;
            }
            return;
        }
        if (banner == null) {
            banner = new TextView(this);
            banner.setBackgroundResource(R.drawable.bg_warn_banner);
            banner.setPadding(dp(12), dp(10), dp(12), dp(10));
            banner.setTextColor(attrColor(R.attr.abText));
            banner.setTextSize(13);
            banner.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    AiSettings.show(AiActivity.this, new Runnable() {
                        public void run() {
                            updateBanner();
                        }
                    });
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            chat.addView(banner, 0, lp);
        }
        banner.setText("⚠ " + p + " Tap here to set up your AI provider.");
    }

    private void resetChat() {
        chat.removeAllViews();
        banner = null;
        addAiText("Hello! I am your AI Coding Assistant 😊\nAsk me anything — pick a mode above, then describe what you need. "
                + "Use the paperclip to attach a file from your project.");
        TextView t = new TextView(this);
        t.setText("Try these examples:");
        t.setTextColor(attrColor(R.attr.abText));
        t.setTextSize(16);
        t.setTypeface(null, Typeface.BOLD);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(t);
        String[][] ex = {
                {"Create a Calculator App", "0"}, {"Make a Login Screen", "0"}, {"Generate HTML Website", "4"},
                {"Fix My Java Error", "2"}, {"Create an Android App", "0"}};
        for (final String[] e : ex) {
            Button bt = new Button(this);
            bt.setText("›  " + e[0]);
            bt.setAllCaps(false);
            bt.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            bt.setTextColor(0xFFFFFFFF);
            bt.setBackgroundResource(R.drawable.btn_chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
            lp.topMargin = dp(8);
            box.addView(bt, lp);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    mode = Integer.parseInt(e[1]);
                    styleChips();
                    if (e[0].startsWith("Fix")) {
                        input.setText("Fix this Java error:\n");
                        input.setSelection(input.getText().length());
                        input.requestFocus();
                    } else {
                        submit(e[0]);
                    }
                }
            });
        }
        examples = box;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        chat.addView(box, lp);
        updateBanner();
    }

    private TextView bubble(String text, boolean user) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        t.setTextIsSelectable(true);
        t.setTextColor(user ? 0xFFFFFFFF : attrColor(R.attr.abText));
        t.setBackgroundResource(user ? R.drawable.bg_bubble_user : R.drawable.bg_bubble_ai);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setMovementMethod(LinkMovementMethod.getInstance());
        int max = getResources().getDisplayMetrics().widthPixels * 85 / 100;
        t.setMaxWidth(max);
        return t;
    }

    private void addUserText(String s) {
        TextView t = bubble(s, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.RIGHT;
        lp.topMargin = dp(10);
        chat.addView(t, lp);
    }

    private void addAiText(String s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        ImageView av = new ImageView(this);
        av.setImageResource(R.drawable.ic_robot);
        av.setColorFilter(0xFFE86BFF);
        row.addView(av, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView t = bubble(s, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(8);
        row.addView(t, tp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        chat.addView(row, lp);
    }

    private void addError(String msg) {
        TextView t = new TextView(this);
        t.setText("⚠ " + msg);
        t.setTextColor(attrColor(R.attr.abText));
        t.setTextSize(13);
        t.setBackgroundResource(R.drawable.bg_err_banner);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        t.setTextIsSelectable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        chat.addView(t, lp);
    }

    private void scrollDown() {
        scroll.post(new Runnable() {
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    // ---------------------------------------------------------------- response rendering

    private static final Pattern BLOCK = Pattern.compile("```([\\w+#.-]*)[ \\t]*\\n([\\s\\S]*?)```");
    private static final Pattern FILEHINT = Pattern.compile("(?im)^\\W*file:\\s*`?([\\w./\\\\ -]+?)`?\\W*$");

    private void renderAnswer(String ans) {
        Matcher m = BLOCK.matcher(ans);
        int pos = 0;
        boolean any = false;
        while (m.find()) {
            any = true;
            String before = ans.substring(pos, m.start()).trim();
            String hint = null;
            Matcher fm = FILEHINT.matcher(before);
            while (fm.find()) hint = fm.group(1).trim();
            String shown = before;
            if (hint != null) shown = before.replaceAll("(?im)^\\W*file:.*$", "").trim();
            if (shown.length() > 0) addAiText(shown);
            addCodeBlock(m.group(1), m.group(2), hint);
            pos = m.end();
        }
        String rest = ans.substring(pos).trim();
        if (rest.length() > 0) addAiText(rest);
        if (!any && rest.length() == 0) addAiText(ans);
    }

    private void addCodeBlock(final String lang, final String code, final String hint) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_code_block);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText((hint != null ? hint : "code") + (lang.length() > 0 ? "  ·  " + lang : ""));
        name.setTextColor(0xFF9AA6D0);
        name.setTextSize(12);
        name.setSingleLine(true);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        TextView body = new TextView(this);
        body.setText(code.replaceAll("\\s+$", ""));
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(12);
        body.setTextColor(0xFFE6EBFF);
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(6), 0, dp(6));
        hs.addView(body);
        box.addView(hs);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallBtn("Copy", new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("code", code));
                toast("Copied");
            }
        }));
        actions.addView(smallBtn("Save to project", new View.OnClickListener() {
            public void onClick(View v) {
                saveBlock(lang, code, hint);
            }
        }));
        String l = lang.toLowerCase();
        if (l.equals("html") || l.equals("htm") || l.equals("svg")) {
            actions.addView(smallBtn("Preview", new View.OnClickListener() {
                public void onClick(View v) {
                    previewHtml(code);
                }
            }));
        }
        HorizontalScrollView as = new HorizontalScrollView(this);
        as.setHorizontalScrollBarEnabled(false);
        as.addView(actions);
        box.addView(as);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        chat.addView(box, lp);
    }

    private Button smallBtn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundResource(R.drawable.btn_primary);
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.rightMargin = dp(6);
        lp.topMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }

    private static String extFor(String lang) {
        String l = lang.toLowerCase();
        if (l.equals("java")) return "java";
        if (l.equals("kotlin") || l.equals("kt")) return "kt";
        if (l.equals("xml")) return "xml";
        if (l.equals("html") || l.equals("htm")) return "html";
        if (l.equals("css")) return "css";
        if (l.equals("js") || l.equals("javascript")) return "js";
        if (l.equals("json")) return "json";
        if (l.equals("groovy") || l.equals("gradle")) return "gradle";
        if (l.equals("svg")) return "svg";
        return "txt";
    }

    private void saveBlock(final String lang, final String code, String hint) {
        String def = hint != null ? hint.substring(hint.replace('\\', '/').lastIndexOf('/') + 1) : "generated." + extFor(lang);
        if (def.length() == 0 || def.indexOf('.') < 0) def = "generated." + extFor(lang);
        final String fdef = def;
        Launcher.ensureProject(this, new Launcher.ProjectCb() {
            public void on(final File project) {
                promptText("Save in " + project.getName(), "File name", fdef, new TextCb() {
                    public void onText(String n) {
                        n = n.trim();
                        String err = FileUtil.validateName(n);
                        if (err != null) {
                            toast(err);
                            return;
                        }
                        File f = new File(project, n);
                        if (f.exists()) f = FileUtil.unique(project, n);
                        try {
                            FileUtil.writeText(f, code);
                            toast("Saved " + f.getName());
                            Launcher.openEditor(AiActivity.this, f, false);
                        } catch (IOException e) {
                            showError("Cannot save", e);
                        }
                    }
                });
            }
        });
    }

    private void previewHtml(String html) {
        try {
            File dir = new File(getCacheDir(), "preview");
            dir.mkdirs();
            File f = new File(dir, "index.html");
            FileUtil.writeText(f, html);
            Intent i = new Intent(this, HtmlPreviewActivity.class);
            i.putExtra(HtmlPreviewActivity.EXTRA_PATH, f.getAbsolutePath());
            startActivity(i);
        } catch (IOException e) {
            showError("Cannot preview", e);
        }
    }

    // ---------------------------------------------------------------- sending

    private void attach() {
        File proj = Storage.currentProject(this);
        if (proj == null) {
            toast("Open a project first (Projects tab)");
            return;
        }
        List<File> all = new ArrayList<File>();
        FileUtil.walk(proj, all);
        final List<File> texts = new ArrayList<File>();
        for (File f : all) if (Lang.isText(f) && f.length() < 200000) texts.add(f);
        if (texts.isEmpty()) {
            toast("No text files in " + proj.getName());
            return;
        }
        Launcher.pickFile(this, "Attach file", texts, proj, new Launcher.FileCb() {
            public void on(File f) {
                attachFile = f;
                input.setHint("📎 " + f.getName() + " — add your question");
            }
        }, null);
    }

    private void submit(String text) {
        if (busy) return;
        text = text.trim();
        if (text.length() == 0 && attachFile == null) return;
        if (text.length() == 0) text = "Review this file.";
        String prob = AiClient.configProblem(this);
        if (prob != null) {
            updateBanner();
            addError(prob + " Open Settings → AI API Settings (or tap the gear above).");
            scrollDown();
            return;
        }
        String shown = text;
        String content = text;
        if (attachFile != null) {
            try {
                String code = FileUtil.readText(attachFile);
                boolean cut = code.length() > 24000;
                if (cut) code = code.substring(0, 24000);
                content = text + "\n\nFile: " + attachFile.getName() + "\n```" + extFor(Lang.of(attachFile)) + "\n" + code
                        + (cut ? "\n… (truncated)" : "") + "\n```";
                shown = "📎 " + attachFile.getName() + "\n" + text;
            } catch (IOException e) {
                toast("Could not read attachment: " + e.getMessage());
            }
            attachFile = null;
            input.setHint(R.string.ask_something);
        }
        if (examples != null) {
            chat.removeView(examples);
            examples = null;
        }
        input.setText("");
        hideKeyboard();
        addUserText(shown);
        history.add(new AiClient.Msg("user", content));
        while (history.size() > 14) history.remove(0);
        if (history.get(0).role.equals("assistant")) history.remove(0);

        thinking = makeThinking();
        chat.addView(thinking);
        scrollDown();
        setBusy(true);
        final List<AiClient.Msg> snapshot = new ArrayList<AiClient.Msg>(history);
        final String sys = MODE_SYS[mode];
        execute(null, new Job<String>() {
            public String run() throws Exception {
                return AiClient.chat(AiActivity.this, snapshot, sys);
            }

            public void done(String ans) {
                chat.removeView(thinking);
                history.add(new AiClient.Msg("assistant", ans));
                renderAnswer(ans);
                setBusy(false);
                scrollDown();
            }

            public void fail(BaseActivity a, Exception e) {
                chat.removeView(thinking);
                if (!history.isEmpty() && history.get(history.size() - 1).role.equals("user")) history.remove(history.size() - 1);
                String m = e.getMessage();
                if (e instanceof java.net.UnknownHostException) m = "Cannot reach the server. Check your internet connection and the API URL.";
                else if (e instanceof java.net.SocketTimeoutException) m = "The request timed out. Try again.";
                addError(m == null ? e.toString() : m);
                setBusy(false);
                scrollDown();
            }
        });
    }

    private View makeThinking() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, 0);
        ProgressBar pb = new ProgressBar(this);
        row.addView(pb, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView t = new TextView(this);
        t.setText("  Thinking…");
        t.setTextColor(attrColor(R.attr.abTextDim));
        row.addView(t);
        return row;
    }

    private void setBusy(boolean b) {
        busy = b;
        send.setEnabled(!b);
        send.setAlpha(b ? 0.4f : 1f);
    }

    private void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }
}
