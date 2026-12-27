package com.androidbuilderpro;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Animated splash: pulsing mascot, progress bar and a real start-up check (workspace + bundled templates). */
public class SplashActivity extends BaseActivity {

    private volatile boolean workDone;
    private boolean animDone;
    private boolean started;
    private String problem;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_splash);
        final View logo = findViewById(R.id.sp_logo);
        final ProgressBar bar = (ProgressBar) findViewById(R.id.sp_progress);
        final TextView status = (TextView) findViewById(R.id.sp_status);
        TextView title = (TextView) findViewById(R.id.sp_title);
        TextView ver = (TextView) findViewById(R.id.sp_version);

        SpannableStringBuilder sb = new SpannableStringBuilder("Android\nBuilder ");
        int s = sb.length();
        sb.append("Pro");
        sb.setSpan(new ForegroundColorSpan(getResources().getColor(R.color.gold)), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(sb);
        title.setGravity(android.view.Gravity.CENTER);

        String v = "1.0.0";
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        ver.setText("Version " + v);

        logo.startAnimation(AnimationUtils.loadAnimation(this, R.anim.pop_in));
        ObjectAnimator bob = ObjectAnimator.ofFloat(logo, "translationY", 0f, -dp(10));
        bob.setDuration(1100);
        bob.setRepeatCount(ValueAnimator.INFINITE);
        bob.setRepeatMode(ValueAnimator.REVERSE);
        bob.start();

        ValueAnimator va = ValueAnimator.ofInt(0, 100);
        va.setDuration(1900);
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                int p = (Integer) a.getAnimatedValue();
                bar.setProgress(p);
                status.setText(p < 40 ? "Preparing workspace…" : p < 80 ? "Loading templates…" : "Starting…");
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                animDone = true;
                proceed();
            }
        });
        va.start();

        tasks.submit("boot", new com.androidbuilderpro.tasks.TaskRunner.Task() {
            @Override
            public void run(com.androidbuilderpro.tasks.TaskRunner.Token tk) {
                try {
                    Storage.root(SplashActivity.this);
                    String[] t = getAssets().list("templates");
                    if (t == null || t.length == 0) problem = "Bundled templates are missing from this build.";
                } catch (Exception e) {
                    problem = "Workspace problem: " + e.getMessage();
                }
                workDone = true;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        proceed();
                    }
                });
            }
        });
    }

    private void proceed() {
        if (started || !workDone || !animDone || isFinishing()) return;
        started = true;
        if (problem != null) toast(problem);
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        finish();
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
