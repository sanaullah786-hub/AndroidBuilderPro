package com.androidbuilderpro;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** Common behaviour: theme, language, toolbar, bottom navigation, dialogs and background jobs. */
public abstract class BaseActivity extends Activity {

    public interface TextCb {
        void onText(String s);
    }

    /** A unit of background work with UI callbacks. */
    public abstract static class Job<T> {
        public abstract T run() throws Exception;

        public abstract void done(T result);

        public void fail(BaseActivity a, Exception e) {
            a.showError(a.getString(R.string.error), e);
        }
    }

    protected boolean darkAtCreate;
    private String langAtCreate;
    protected final Handler ui = new Handler(Looper.getMainLooper());
    /** Cancellable tasks started by this screen; cancelled in onDestroy. */
    protected final com.androidbuilderpro.tasks.TaskRunner.Scope tasks = new com.androidbuilderpro.tasks.TaskRunner.Scope();

    public static final int[] NAV_IDS = {R.id.nav_home, R.id.nav_projects, R.id.nav_templates, R.id.nav_ai, R.id.nav_settings};

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(wrapLocale(base));
    }

    public static Context wrapLocale(Context base) {
        String lang = Prefs.lang();
        Locale loc = new Locale(lang);
        Locale.setDefault(loc);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        if (Build.VERSION.SDK_INT >= 17) {
            cfg.setLocale(loc);
            return base.createConfigurationContext(cfg);
        }
        cfg.locale = loc;
        base.getResources().updateConfiguration(cfg, base.getResources().getDisplayMetrics());
        return base;
    }

    @Override
    protected void onCreate(Bundle b) {
        darkAtCreate = Prefs.dark();
        langAtCreate = Prefs.lang();
        setTheme(darkAtCreate ? R.style.AppThemeDark : R.style.AppThemeLight);
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF0F1638);
        }
    }

    @Override
    protected void onDestroy() {
        tasks.cancelAll();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Prefs.dark() != darkAtCreate || !Prefs.lang().equals(langAtCreate)) {
            recreate();
        }
    }

    // ---------------------------------------------------------------- helpers

    public int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    public int attrColor(int attr) {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    public void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    public void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    public void tint(ImageView v, int color) {
        v.setColorFilter(color, PorterDuff.Mode.SRC_IN);
    }

    public AlertDialog.Builder dlg() {
        return new AlertDialog.Builder(this, Prefs.dark() ? AlertDialog.THEME_HOLO_DARK : AlertDialog.THEME_HOLO_LIGHT);
    }

    public void setBg(View v, int drawableRes) {
        if (Build.VERSION.SDK_INT >= 16) v.setBackground(getResources().getDrawable(drawableRes));
        else v.setBackgroundDrawable(getResources().getDrawable(drawableRes));
    }

    // ---------------------------------------------------------------- toolbar

    protected void setupToolbar(CharSequence title, int iconRes, boolean back) {
        TextView t = (TextView) findViewById(R.id.tb_title);
        if (t != null) t.setText(title);
        ImageView icon = (ImageView) findViewById(R.id.tb_icon);
        if (icon != null) {
            if (iconRes != 0) {
                icon.setImageResource(iconRes);
                icon.setVisibility(View.VISIBLE);
            } else {
                icon.setVisibility(View.GONE);
            }
        }
        View b = findViewById(R.id.tb_back);
        if (b != null) {
            b.setVisibility(back ? View.VISIBLE : View.GONE);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onBackPressed();
                }
            });
        }
    }

    protected ImageButton addAction(int iconRes, int descRes, View.OnClickListener l) {
        LinearLayout host = (LinearLayout) findViewById(R.id.tb_actions);
        ImageButton ib = new ImageButton(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        ib.setLayoutParams(lp);
        ib.setImageResource(iconRes);
        ib.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ib.setPadding(dp(10), dp(10), dp(10), dp(10));
        ib.setBackgroundColor(Color.TRANSPARENT);
        ib.setContentDescription(getString(descRes));
        ib.setOnClickListener(l);
        host.addView(ib);
        return ib;
    }

    // ---------------------------------------------------------------- bottom navigation

    protected void bindNav(int selectedId) {
        final Class<?>[] targets = {MainActivity.class, ProjectsActivity.class, TemplatesActivity.class,
                AiActivity.class, SettingsActivity.class};
        for (int i = 0; i < NAV_IDS.length; i++) {
            View item = findViewById(NAV_IDS[i]);
            if (item == null) continue;
            boolean sel = NAV_IDS[i] == selectedId;
            ViewGroup g = (ViewGroup) item;
            ImageView iv = (ImageView) g.getChildAt(0);
            TextView tv = (TextView) g.getChildAt(1);
            int col = sel ? getResources().getColor(R.color.gold) : 0xFF9AA6D0;
            iv.setColorFilter(col, PorterDuff.Mode.SRC_IN);
            tv.setTextColor(col);
            final Class<?> target = targets[i];
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    navigate(target);
                }
            });
        }
    }

    protected void navigate(Class<?> target) {
        if (target == getClass()) return;
        Intent i = new Intent(this, target);
        if (target == MainActivity.class) {
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        } else {
            i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        }
        startActivity(i);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        if (!(this instanceof MainActivity) && target != MainActivity.class) finish();
    }

    // ---------------------------------------------------------------- dialogs

    public void promptText(String title, String hint, String initial, final TextCb cb) {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint(hint);
        et.setText(initial == null ? "" : initial);
        et.setSelection(et.getText().length());
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg().setTitle(title).setView(box)
                .setPositiveButton(android.R.string.ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        cb.onText(et.getText().toString());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public void confirm(String title, String msg, final Runnable yes) {
        dlg().setTitle(title).setMessage(msg)
                .setPositiveButton(android.R.string.ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        yes.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public void showError(String title, Throwable t) {
        if (isFinishing()) return;
        String m = t.getMessage();
        if (m == null || m.length() == 0) m = t.getClass().getSimpleName();
        dlg().setTitle(title).setMessage(m).setPositiveButton(android.R.string.ok, null).show();
    }

    // ---------------------------------------------------------------- background work

    @SuppressWarnings("deprecation")
    public <T> void execute(String loadingMsg, final Job<T> job) {
        final ProgressDialog pd;
        if (loadingMsg != null) {
            pd = new ProgressDialog(this);
            pd.setMessage(loadingMsg);
            pd.setCancelable(false);
            pd.show();
        } else {
            pd = null;
        }
        com.androidbuilderpro.tasks.TaskRunner.submit(null, new com.androidbuilderpro.tasks.TaskRunner.Task() {
            @Override
            public void run(com.androidbuilderpro.tasks.TaskRunner.Token token) {
                T result = null;
                Exception err = null;
                try {
                    result = job.run();
                } catch (Exception e) {
                    err = e;
                }
                final T fr = result;
                final Exception fe = err;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (pd != null && pd.isShowing()) {
                            try {
                                pd.dismiss();
                            } catch (Exception ignored) {
                            }
                        }
                        if (isFinishing()) return;
                        if (fe != null) job.fail(BaseActivity.this, fe);
                        else job.done(fr);
                    }
                });
            }
        });
    }

    /** Opens the editor for a file, choosing the language from its extension. */
    public void openInEditor(java.io.File f) {
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra(EditorActivity.EXTRA_PATH, f.getAbsolutePath());
        startActivity(i);
        overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out);
    }

    protected static void center(View v) {
        if (v.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) v.getLayoutParams()).gravity = Gravity.CENTER;
        }
    }

    /** Tints the right-hand compound drawable with a theme colour (the bundled chevron is white and vanishes in the light theme). */
    protected void tintRightIcon(TextView t, int attr) {
        android.graphics.drawable.Drawable[] d = t.getCompoundDrawables();
        if (d[2] != null) {
            d[2].mutate().setColorFilter(attrColor(attr), android.graphics.PorterDuff.Mode.SRC_IN);
            t.setCompoundDrawables(d[0], d[1], d[2], d[3]);
        }
    }
}
