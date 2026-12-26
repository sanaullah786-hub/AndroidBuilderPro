package com.androidbuilderpro;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.PopupMenu;
import android.widget.ProgressBar;

import java.io.File;

/** Stand-alone HTML/CSS/JS preview with refresh, full-screen and desktop-mode toggle. */
public class HtmlPreviewActivity extends BaseActivity {

    public static final String EXTRA_PATH = "path";

    private WebView web;
    private ProgressBar progress;
    private File file;
    private boolean fullscreen;
    private boolean desktop;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_html_preview);
        setupToolbar(getString(R.string.html_preview), R.drawable.ic_globe, true);
        web = (WebView) findViewById(R.id.hp_web);
        progress = (ProgressBar) findViewById(R.id.hp_progress);

        String p = getIntent().getStringExtra(EXTRA_PATH);
        file = p == null ? null : new File(p);
        if (file == null || !file.isFile()) {
            toast("File not found");
            finish();
            return;
        }
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        web.setBackgroundColor(Color.WHITE);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView v, int code, String desc, String url) {
                toast("Load error: " + desc);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
        });
        addAction(R.drawable.ic_edit, R.string.preview, new View.OnClickListener() {
            public void onClick(View v) {
                openInEditor(file);
            }
        });
        findViewById(R.id.hp_refresh).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                load();
            }
        });
        findViewById(R.id.hp_full).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setFullscreen(!fullscreen);
            }
        });
        findViewById(R.id.hp_more).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMore(v);
            }
        });
        load();
    }

    private void load() {
        web.loadUrl("file://" + file.getAbsolutePath());
    }

    private void showMore(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, desktop ? "Mobile site" : "Desktop site");
        m.add(0, 2, 1, "Open in another app");
        m.add(0, 3, 2, "Share file");
        m.add(0, 4, 3, "Edit source");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                switch (it.getItemId()) {
                    case 1:
                        desktop = !desktop;
                        String ua = desktop
                                ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100 Safari/537.36"
                                : null;
                        web.getSettings().setUserAgentString(ua);
                        web.getSettings().setUseWideViewPort(true);
                        load();
                        break;
                    case 2:
                        Share.openExternal(HtmlPreviewActivity.this, file);
                        break;
                    case 3:
                        Share.shareFile(HtmlPreviewActivity.this, file);
                        break;
                    default:
                        openInEditor(file);
                }
                return true;
            }
        });
        pm.show();
    }

    @SuppressWarnings("deprecation")
    private void setFullscreen(boolean on) {
        fullscreen = on;
        findViewById(R.id.hp_toolbar).setVisibility(on ? View.GONE : View.VISIBLE);
        findViewById(R.id.hp_bar).setVisibility(on ? View.GONE : View.VISIBLE);
        if (Build.VERSION.SDK_INT >= 16) {
            int flags = on ? (View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | (Build.VERSION.SDK_INT >= 19 ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0)) : 0;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
        if (on) toast("Press back to exit full screen");
    }

    @Override
    public void onBackPressed() {
        if (fullscreen) {
            setFullscreen(false);
            return;
        }
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        super.onDestroy();
    }
}
