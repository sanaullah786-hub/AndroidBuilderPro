package com.androidbuilderpro;

import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.androidbuilderpro.logging.Logger;
import com.androidbuilderpro.security.SecretScanner;
import com.androidbuilderpro.tasks.TaskRunner;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Real APK compilation, done on GitHub: uploads the project to a fresh branch of the user's repository, waits for the
 * GitHub Actions run and downloads the APK. Nothing here fakes success - every state shown comes from GitHub's API.
 */
public class CloudBuildActivity extends BaseActivity {

    private static final long POLL_MS = 8000;
    private static final long RUN_APPEAR_TIMEOUT_MS = 3 * 60 * 1000;
    private static final long BUILD_TIMEOUT_MS = 40 * 60 * 1000;

    private TextView projectV, tokenV, repoV, banner, log;
    private ProgressBar progress;
    private View actions, buildBtn;
    private ScrollView logScroll;
    private File proj;
    private File apk;
    private String runUrl = "";
    private volatile boolean running;
    private volatile boolean cancelled;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_cloud);
        setupToolbar(getString(R.string.cloud_title), R.drawable.ic_rocket, true);
        ((ImageView) findViewById(R.id.tb_icon)).setColorFilter(0xFF7FA6FF);
        projectV = (TextView) findViewById(R.id.cl_project);
        tokenV = (TextView) findViewById(R.id.cl_token);
        repoV = (TextView) findViewById(R.id.cl_repo);
        banner = (TextView) findViewById(R.id.cl_banner);
        log = (TextView) findViewById(R.id.cl_log);
        progress = (ProgressBar) findViewById(R.id.cl_progress);
        actions = findViewById(R.id.cl_actions);
        buildBtn = findViewById(R.id.cl_build);
        logScroll = (ScrollView) findViewById(R.id.cl_log_scroll);
        proj = Storage.currentProject(this);
        tintRightIcon(projectV, R.attr.abTextDim);
        tintRightIcon(tokenV, R.attr.abTextDim);
        tintRightIcon(repoV, R.attr.abTextDim);

        projectV.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (running) return;
                Launcher.chooseProject(CloudBuildActivity.this, new Launcher.ProjectCb() {
                    public void on(File p) {
                        proj = p;
                        refresh();
                    }
                });
            }
        });
        tokenV.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                editToken();
            }
        });
        repoV.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                promptText("Repository", "owner/name", Prefs.ghRepo(), new TextCb() {
                    public void onText(String t) {
                        Prefs.setGhRepo(t.trim());
                        refresh();
                    }
                });
            }
        });
        findViewById(R.id.cl_create).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                createRepo();
            }
        });
        findViewById(R.id.cl_test).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                testConnection();
            }
        });
        buildBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (running) {
                    cancelled = true;
                    tasks.cancelAll();
                    line("Cancelling…");
                } else {
                    startBuild();
                }
            }
        });
        findViewById(R.id.cl_install).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (apk != null) Share.installApk(CloudBuildActivity.this, apk);
            }
        });
        findViewById(R.id.cl_share).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (apk != null) Share.shareFile(CloudBuildActivity.this, apk);
            }
        });
        findViewById(R.id.cl_run).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (runUrl.length() > 0) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(runUrl)));
            }
        });
        refresh();
    }

    @Override
    protected void onDestroy() {
        cancelled = true;
        super.onDestroy();
    }

    private void refresh() {
        projectV.setText(proj == null ? "Tap to choose a project" : proj.getName());
        tokenV.setText(SecureStore.hasGithubToken() ? getString(R.string.cloud_token_saved) : getString(R.string.cloud_not_set));
        repoV.setText(Prefs.ghRepo().length() == 0 ? getString(R.string.cloud_not_set) : Prefs.ghRepo());
    }

    // ---------------------------------------------------------------- log / ui helpers

    private void line(final String s) {
        ui.post(new Runnable() {
            public void run() {
                log.append(s + "\n");
                logScroll.post(new Runnable() {
                    public void run() {
                        logScroll.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
        });
    }

    private void showBanner(final int kind, final String msg) {
        ui.post(new Runnable() {
            public void run() {
                banner.setVisibility(View.VISIBLE);
                banner.setBackgroundResource(kind == 0 ? R.drawable.bg_ok_banner : kind == 1 ? R.drawable.bg_warn_banner : R.drawable.bg_err_banner);
                banner.setText(msg);
            }
        });
    }

    private void setRunning(final boolean r) {
        running = r;
        ui.post(new Runnable() {
            public void run() {
                progress.setVisibility(r ? View.VISIBLE : View.GONE);
                ((TextView) buildBtn).setText(r ? "Cancel" : getString(R.string.cloud_build));
            }
        });
    }

    // ---------------------------------------------------------------- settings

    private void editToken() {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("ghp_… or github_pat_…");
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg().setTitle("GitHub token").setView(box)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            SecureStore.saveGithubToken(CloudBuildActivity.this, et.getText().toString());
                        } catch (Exception e) {
                            showError("Cannot store token", e);
                        }
                        refresh();
                    }
                })
                .setNeutralButton("Remove", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        SecureStore.clearGithubToken();
                        refresh();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private boolean haveCredentials() {
        if (!SecureStore.hasGithubToken()) {
            toast("Set your GitHub token first");
            return false;
        }
        return true;
    }

    private void testConnection() {
        if (!haveCredentials() || running) return;
        final String token = SecureStore.loadGithubToken(this);
        final String repo = Prefs.ghRepo();
        execute("Contacting GitHub…", new Job<String>() {
            public String run() throws Exception {
                GitHubClient g = new GitHubClient(token, repo.length() == 0 ? "x/x" : repo);
                String who = g.whoAmI();
                if (repo.length() == 0) return "Token OK. Signed in as " + who + ".\nNow set a repository (or create one).";
                String branch = g.checkRepo();
                return "Token OK (" + who + ").\nRepository " + repo + " is writable. Default branch: " + branch + ".";
            }

            public void done(String msg) {
                showBanner(0, msg);
                line(msg);
            }

            public void fail(BaseActivity a, Exception e) {
                showBanner(2, String.valueOf(e.getMessage()));
                line("ERROR  " + e.getMessage());
            }
        });
    }

    private void createRepo() {
        if (!haveCredentials() || running) return;
        promptText("New private repository", "name, e.g. my-android-apps", "android-builder-projects", new TextCb() {
            public void onText(String name) {
                final String n = name.trim();
                if (!n.matches("[A-Za-z0-9._-]{1,100}")) {
                    toast("Use letters, digits, . _ - only");
                    return;
                }
                final String token = SecureStore.loadGithubToken(CloudBuildActivity.this);
                execute("Creating repository…", new Job<String>() {
                    public String run() throws Exception {
                        return GitHubClient.createRepo(token, n);
                    }

                    public void done(String full) {
                        Prefs.setGhRepo(full);
                        refresh();
                        showBanner(0, "Created private repository " + full + ".");
                        line("Created " + full);
                    }

                    public void fail(BaseActivity a, Exception e) {
                        showBanner(2, String.valueOf(e.getMessage()));
                    }
                });
            }
        });
    }

    // ---------------------------------------------------------------- build

    private void startBuild() {
        if (proj == null || !proj.isDirectory()) {
            toast("Choose a project first");
            return;
        }
        if (!haveCredentials()) return;
        final String repo = Prefs.ghRepo();
        if (!repo.matches("[A-Za-z0-9._-]+/[A-Za-z0-9._-]+")) {
            toast("Set the repository as owner/name");
            return;
        }
        if (!new File(proj, "app/build.gradle").isFile() && !new File(proj, "build.gradle").isFile()) {
            showBanner(1, "This folder has no build.gradle, so Gradle cannot build it. Use a project from Templates > Android, or add Gradle files first.");
            return;
        }
        confirm("Upload project?", "All files of \"" + proj.getName() + "\" (except build/ and .git) will be uploaded to a new branch of "
                + repo + " on GitHub, and built there.", new Runnable() {
            public void run() {
                launch(repo);
            }
        });
    }

    private void launch(final String repo) {
        final String token = SecureStore.loadGithubToken(this);
        final File project = proj;
        cancelled = false;
        apk = null;
        runUrl = "";
        log.setText("");
        banner.setVisibility(View.GONE);
        actions.setVisibility(View.GONE);
        setRunning(true);
        tasks.submit("cloud-build", new TaskRunner.Task() {
            public void run(TaskRunner.Token cancelToken) {
                try {
                    doBuild(token, repo, project);
                } catch (Exception e) {
                    String m = cancelled || e instanceof InterruptedException ? "Cancelled"
                            : e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    Logger.w("cloud", "Build ended: " + m);
                    line("ERROR  " + m);
                    showBanner(cancelled ? 1 : 2, cancelled ? "Cancelled. The run, if already started, keeps going on GitHub." : "Cloud build did not finish.\n" + m);
                } finally {
                    setRunning(false);
                }
            }
        });
    }

    private void doBuild(String token, String repo, File project) throws Exception {
        final GitHubClient g = new GitHubClient(token, repo);
        GitHubClient.Log lg = new GitHubClient.Log() {
            public void line(String s) {
                CloudBuildActivity.this.line(s);
            }

            public boolean cancelled() {
                return cancelled;
            }
        };
        line("Scanning " + project.getName() + " for secrets before upload…");
        List<File> all = new ArrayList<File>();
        FileUtil.walk(project, all);
        List<SecretScanner.Finding> secrets = SecretScanner.scan(project, all);
        java.util.Set<String> exclude = new java.util.HashSet<String>();
        StringBuilder blocked = new StringBuilder();
        for (SecretScanner.Finding f : secrets) {
            if (f.line == 0) {
                exclude.add(f.path);
                line("Excluded from upload (credential file): " + f.path);
            } else {
                blocked.append("\n  ").append(f);
            }
        }
        if (blocked.length() > 0) {
            Logger.w("cloud", "Upload blocked: " + secrets.size() + " secret findings");
            line("Upload cancelled: possible secrets found in source files:" + blocked);
            showBanner(1, "Upload cancelled. Possible secrets were found in your files (values are not shown):" + blocked
                    + "\n\nMove them out of the project (for example into GitHub encrypted secrets) and try again.");
            return;
        }
        line("No secrets found." + (exclude.isEmpty() ? "" : " " + exclude.size() + " credential file(s) will not be uploaded."));
        line("Uploading " + project.getName() + " to " + repo + "…");
        String[] pushed = g.push(project, BuildActivity.CI_YML, exclude, lg);
        String sha = pushed[0];
        String branch = pushed[1];
        try {
            line("Waiting for GitHub Actions to start…");
            GitHubClient.Run run = null;
            long t0 = System.currentTimeMillis();
            while (run == null) {
                if (cancelled) throw new Exception("Cancelled");
                if (System.currentTimeMillis() - t0 > RUN_APPEAR_TIMEOUT_MS) {
                    throw new Exception("No workflow run started. Check that Actions are enabled for the repository and that the workflow file triggers on push.");
                }
                run = g.findRun(sha);
                if (run == null) Thread.sleep(4000);
            }
            runUrl = run.url;
            ui.post(new Runnable() {
                public void run() {
                    actions.setVisibility(View.VISIBLE);
                    findViewById(R.id.cl_install).setVisibility(View.GONE);
                    findViewById(R.id.cl_share).setVisibility(View.GONE);
                }
            });
            line("Run started: " + run.url);

            String last = "";
            t0 = System.currentTimeMillis();
            while (!"completed".equals(run.status)) {
                if (cancelled) throw new Exception("Cancelled (the run keeps going on GitHub)");
                if (System.currentTimeMillis() - t0 > BUILD_TIMEOUT_MS) throw new Exception("Timed out waiting for the build");
                Thread.sleep(POLL_MS);
                run = g.getRun(run.id);
                String st = run.status + " (" + (System.currentTimeMillis() - t0) / 1000 + "s)";
                if (!run.status.equals(last)) {
                    line("Status: " + st);
                    last = run.status;
                }
            }
            if (!"success".equals(run.conclusion)) {
                String step = g.failedStep(run.id);
                String msg = "GitHub finished the build with result: " + run.conclusion
                        + (step.length() > 0 ? "\nFailed step: " + step : "")
                        + "\n\nTap \"View run on GitHub\" to read the compiler output.";
                line(msg);
                showBanner(2, msg);
                return;
            }
            line("Build succeeded. Downloading APK…");
            File outDir = new File(project, "build/outputs/apk/debug");
            if (!outDir.isDirectory() && !outDir.mkdirs()) throw new Exception("Cannot create " + outDir);
            File zip = new File(outDir, "artifact.zip");
            g.downloadArtifact(run.id, zip);
            FileInputStream in = new FileInputStream(zip);
            try {
                FileUtil.unzip(in, outDir);
            } finally {
                FileUtil.close(in);
            }
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
            List<File> found = new ArrayList<File>();
            FileUtil.walk(outDir, found);
            File best = null;
            for (File f : found) {
                if (f.getName().toLowerCase(java.util.Locale.US).endsWith(".apk") && (best == null || f.lastModified() > best.lastModified())) best = f;
            }
            if (best == null) throw new Exception("The artifact did not contain an APK");
            apk = best;
            final File done = best;
            line("Saved " + Launcher.relName(project, done) + " (" + FileUtil.humanSize(done.length()) + ")");
            showBanner(0, "Real APK built by GitHub Actions:\n" + done.getName() + " (" + FileUtil.humanSize(done.length()) + ")");
            ui.post(new Runnable() {
                public void run() {
                    actions.setVisibility(View.VISIBLE);
                    findViewById(R.id.cl_install).setVisibility(View.VISIBLE);
                    findViewById(R.id.cl_share).setVisibility(View.VISIBLE);
                }
            });
        } finally {
            g.deleteBranch(branch);
        }
    }
}
