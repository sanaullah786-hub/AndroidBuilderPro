package com.androidbuilderpro;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.androidbuilderpro.editor.XmlPreview;
import com.androidbuilderpro.project.ProjectDetector;
import com.androidbuilderpro.project.ProjectInfo;
import com.androidbuilderpro.project.ScreenFinder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Preview hub: shows what a project (or a template that has not been created yet) looks like.
 * Android layouts are drawn by the built-in XML previewer (approximation, not the real Android renderer);
 * HTML pages are loaded in a WebView. Nothing is built or executed except the page itself, and only
 * after "Scripts" is switched on.
 */
public class PreviewHubActivity extends BaseActivity {

    public static final String EXTRA_DIR = "dir";
    public static final String EXTRA_FILE = "file";
    public static final String EXTRA_TITLE = "title";

    /** Device sizes in dp: {width, height}. */
    static final String[] DEVICE_NAMES = {"Small phone 320x568", "Phone 360x640", "Large phone 411x731", "Tablet 768x1024"};
    static final int[][] DEVICE_DP = {{320, 568}, {360, 640}, {411, 731}, {768, 1024}};

    private File root;
    private ProjectInfo info;
    private final List<File> screens = new ArrayList<File>();
    private int screenIdx = -1;
    private int device = 1;
    private boolean landscape;
    private boolean darkScreen;
    private boolean scripts;

    private TextView summary, hint;
    private Button bScreen, bDevice, bRotate, bTheme, bScripts;
    private FrameLayout host;
    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String d = getIntent().getStringExtra(EXTRA_DIR);
        root = d == null ? null : new File(d);
        if (root == null || !root.isDirectory()) {
            toast("Project not found");
            finish();
            return;
        }
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        setContentView(R.layout.activity_preview_hub);
        setupToolbar(title == null ? "Preview" : title, R.drawable.ic_play, true);
        LinearLayout body = (LinearLayout) findViewById(R.id.ph_body);

        summary = text(attrColor(R.attr.abText), 13);
        body.addView(summary);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        bScreen = chip("Screen", new View.OnClickListener() {
            public void onClick(View v) {
                pickScreen();
            }
        });
        bDevice = chip("Device", new View.OnClickListener() {
            public void onClick(View v) {
                pickDevice();
            }
        });
        row1.addView(bScreen, new LinearLayout.LayoutParams(0, -2, 1f));
        row1.addView(bDevice, new LinearLayout.LayoutParams(0, -2, 1f));
        body.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        bRotate = chip("Portrait", new View.OnClickListener() {
            public void onClick(View v) {
                landscape = !landscape;
                render();
            }
        });
        bTheme = chip("Light", new View.OnClickListener() {
            public void onClick(View v) {
                darkScreen = !darkScreen;
                render();
            }
        });
        bScripts = chip("Scripts: off", new View.OnClickListener() {
            public void onClick(View v) {
                scripts = !scripts;
                render();
            }
        });
        row2.addView(bRotate, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(bTheme, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(bScripts, new LinearLayout.LayoutParams(0, -2, 1f));
        body.addView(row2);
        Button edit = chip("Open in editor", new View.OnClickListener() {
            public void onClick(View v) {
                if (screenIdx >= 0) openInEditor(screens.get(screenIdx));
            }
        });
        body.addView(edit);
        hint = text(attrColor(R.attr.abTextDim), 11);
        hint.setPadding(0, dp(6), 0, dp(6));
        body.addView(hint);
        host = new FrameLayout(this);
        body.addView(host, new LinearLayout.LayoutParams(-2, -2));

        load();
    }

    private TextView text(int color, int sp) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(sp);
        return t;
    }

    private Button chip(String s, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(s);
        x.setAllCaps(false);
        x.setTextSize(12);
        x.setOnClickListener(l);
        return x;
    }

    private void load() {
        info = ProjectDetector.detect(root);
        screens.clear();
        screens.addAll(ScreenFinder.findScreens(root));
        screenIdx = ScreenFinder.pickInitial(screens, getIntent().getStringExtra(EXTRA_FILE), info.entryFile, root);
        StringBuilder sb = new StringBuilder();
        sb.append(root.getName()).append("\nType: ").append(info.type.label);
        sb.append("   Files: ").append(info.fileCount);
        if (info.applicationId != null) sb.append("\nPackage: ").append(info.applicationId);
        if (info.compileSdk > 0) sb.append("   SDK: min ").append(info.minSdk).append(" / target ").append(info.targetSdk);
        if (info.entryFile != null) sb.append("\nEntry: ").append(info.entryFile);
        sb.append("\nPreviewable screens: ").append(screens.size());
        summary.setText(sb.toString());
        render();
    }

    private void pickScreen() {
        if (screens.isEmpty()) {
            toast("No layout XML or HTML page in this project");
            return;
        }
        final String[] names = new String[screens.size()];
        String base = root.getAbsolutePath();
        for (int i = 0; i < names.length; i++) names[i] = screens.get(i).getAbsolutePath().substring(base.length() + 1);
        dlg().setTitle("Screen").setItems(names, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                screenIdx = w;
                render();
            }
        }).show();
    }

    private void pickDevice() {
        dlg().setTitle("Device size").setItems(DEVICE_NAMES, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                device = w;
                render();
            }
        }).show();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void render() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
            web = null;
        }
        host.removeAllViews();
        bDevice.setText(DEVICE_NAMES[device]);
        bRotate.setText(landscape ? "Landscape" : "Portrait");
        bTheme.setText(darkScreen ? "Dark" : "Light");
        bScripts.setText(scripts ? "Scripts: on" : "Scripts: off");
        if (screenIdx < 0) {
            bScreen.setText("No screens");
            hint.setText("This project has no layout XML or HTML page to draw. Code-only parts (Java/Kotlin) cannot be previewed without building the app.");
            return;
        }
        File f = screens.get(screenIdx);
        bScreen.setText(f.getName());
        boolean html = !f.getName().toLowerCase(Locale.US).endsWith(".xml");
        bScripts.setVisibility(html ? View.VISIBLE : View.GONE);
        int w = DEVICE_DP[device][landscape ? 1 : 0];
        int h = DEVICE_DP[device][landscape ? 0 : 1];
        int avail = getResources().getDisplayMetrics().widthPixels - dp(28);
        float scale = Math.min(1f, avail / (float) dp(w + 16));
        final FrameLayout frame = new FrameLayout(this);
        GradientDrawable bezel = new GradientDrawable();
        bezel.setColor(0xFF1B1B1F);
        bezel.setCornerRadius(dp(22));
        frame.setBackgroundDrawable(bezel);
        frame.setPadding(dp(8), dp(8), dp(8), dp(8));
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(darkScreen ? 0xFF121212 : Color.WHITE);
        frame.addView(screen, new FrameLayout.LayoutParams(dp(w), dp(h)));
        frame.setPivotX(0);
        frame.setPivotY(0);
        frame.setScaleX(scale);
        frame.setScaleY(scale);
        host.addView(frame, new FrameLayout.LayoutParams(dp(w + 16), dp(h + 16)));
        ViewGroup.LayoutParams hl = host.getLayoutParams();
        hl.width = Math.round(dp(w + 16) * scale);
        hl.height = Math.round(dp(h + 16) * scale);
        host.setLayoutParams(hl);
        if (html) {
            hint.setText("HTML page in a WebView at " + w + "x" + h + " dp. Scripts are " + (scripts ? "ON (the page's own JavaScript runs)" : "off (switch on to run the page's JavaScript)") + ".");
            web = new WebView(this);
            WebSettings ws = web.getSettings();
            ws.setJavaScriptEnabled(scripts);
            ws.setAllowFileAccess(true);
            if (Build.VERSION.SDK_INT >= 16) {
                ws.setAllowUniversalAccessFromFileURLs(false);
                ws.setAllowFileAccessFromFileURLs(false);
            }
            web.setWebViewClient(new WebViewClient());
            web.setBackgroundColor(darkScreen ? 0xFF121212 : Color.WHITE);
            screen.addView(web, new FrameLayout.LayoutParams(-1, -1));
            web.loadUrl("file://" + f.getAbsolutePath());
        } else {
            hint.setText("Approximate preview drawn by the built-in XML renderer at " + w + "x" + h
                    + " dp; it is not the real Android layout engine. Views it cannot draw show as labelled placeholders.");
            try {
                XmlPreview.Res res = XmlPreview.Res.load(root);
                View v = XmlPreview.build(this, FileUtil.readText(f), res, darkScreen ? 0xFFEEEEEE : 0xFF111111);
                screen.addView(v, new FrameLayout.LayoutParams(-1, -2));
            } catch (Exception e) {
                TextView err = text(0xFFD32F2F, 12);
                err.setPadding(dp(12), dp(12), dp(12), dp(12));
                err.setText("Cannot draw this layout:\n" + e.getMessage());
                screen.addView(err);
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
