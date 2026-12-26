package %PKG%;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.net.URLEncoder;

/** Minimal in-app browser: address bar, progress bar and back navigation. Needs INTERNET permission. */
public class MainActivity extends Activity {

    private static final String HOME = "https://www.wikipedia.org";

    private WebView web;
    private EditText url;
    private ProgressBar progress;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        web = (WebView) findViewById(R.id.web);
        url = (EditText) findViewById(R.id.url);
        progress = (ProgressBar) findViewById(R.id.progress);

        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String u) {
                return false; // keep navigation inside this WebView
            }

            @Override
            public void onPageStarted(WebView v, String u, Bitmap icon) {
                url.setText(u);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
        });
        findViewById(R.id.go).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go();
            }
        });
        url.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    go();
                    return true;
                }
                return false;
            }
        });
        web.loadUrl(HOME);
    }

    private void go() {
        String s = url.getText().toString().trim();
        if (s.length() == 0) return;
        if (s.startsWith("http://") || s.startsWith("https://")) {
            web.loadUrl(s);
        } else if (s.indexOf(' ') < 0 && s.indexOf('.') > 0) {
            web.loadUrl("https://" + s);
        } else {
            try {
                web.loadUrl("https://duckduckgo.com/?q=" + URLEncoder.encode(s, "UTF-8"));
            } catch (java.io.UnsupportedEncodingException e) {
                web.loadUrl(HOME);
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
