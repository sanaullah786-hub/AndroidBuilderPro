package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lint;
import com.androidbuilderpro.editor.Lang;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import com.androidbuilderpro.tasks.TaskRunner;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Build screen. Honest by design: Android has no javac / aapt2 / d8, so this app cannot turn source into an APK on
 * the phone. What it does for real: validate the project (manifest, Gradle config, XML, brackets), package it as a ZIP
 * for AIDE / Android Studio, add a cloud-build workflow, and install / share any APK you already have.
 */
public class BuildActivity extends BaseActivity {

    private static final int REQ_APK = 21;

    private TextView title, sub, project, banner, log;
    private ImageView icon;
    private LinearLayout checks;
    private ProgressBar progress;
    private View apkActions;
    private ScrollView logScroll;
    private File proj;
    private File apk;
    private boolean working;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_build);
        setupToolbar(getString(R.string.build_apk), R.drawable.ic_rocket, true);
        ((ImageView) findViewById(R.id.tb_icon)).setColorFilter(0xFF7FA6FF);
        title = (TextView) findViewById(R.id.bd_title);
        sub = (TextView) findViewById(R.id.bd_sub);
        project = (TextView) findViewById(R.id.bd_project);
        tintRightIcon(project, R.attr.abTextDim);
        banner = (TextView) findViewById(R.id.bd_banner);
        log = (TextView) findViewById(R.id.bd_log);
        icon = (ImageView) findViewById(R.id.bd_icon);
        checks = (LinearLayout) findViewById(R.id.bd_checks);
        progress = (ProgressBar) findViewById(R.id.bd_progress);
        apkActions = findViewById(R.id.bd_apk_actions);
        logScroll = (ScrollView) findViewById(R.id.bd_log_scroll);

        proj = Storage.currentProject(this);
        project.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.chooseProject(BuildActivity.this, new Launcher.ProjectCb() {
                    public void on(File p) {
                        proj = p;
                        resetUi();
                    }
                });
            }
        });
        findViewById(R.id.bd_validate).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                validate();
            }
        });
        findViewById(R.id.bd_package).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                packageZip();
            }
        });
        findViewById(R.id.bd_ci).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                addCi();
            }
        });
        findViewById(R.id.bd_cloud).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(BuildActivity.this, CloudBuildActivity.class));
            }
        });
        findViewById(R.id.bd_pick_apk).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                findApk();
            }
        });
        findViewById(R.id.bd_install).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (apk != null) Share.installApk(BuildActivity.this, apk);
            }
        });
        findViewById(R.id.bd_share).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (apk != null) Share.shareFile(BuildActivity.this, apk);
            }
        });
        findViewById(R.id.bd_folder).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (apk == null) return;
                Intent i = new Intent(BuildActivity.this, ProjectsActivity.class);
                File dir = apk.getParentFile();
                if (dir != null && Storage.isInside(BuildActivity.this, dir)) i.putExtra(ProjectsActivity.EXTRA_DIR, dir.getAbsolutePath());
                startActivity(i);
            }
        });
        resetUi();
        BuildEnv env = BuildEnv.detect(this);
        println("Toolchain on this device:\n" + env.summary());
        if (!env.canBuildLocally()) {
            println("\nNote: an APK cannot be compiled on this phone (no javac/aapt2/d8/Gradle). "
                    + "Validate here, then build with AIDE, Android Studio or the cloud workflow.");
        }
    }

    private void resetUi() {
        project.setText(proj == null ? "Tap to choose a project" : proj.getName());
        icon.setImageResource(R.drawable.ic_android);
        icon.setColorFilter(0xFF3DDC84);
        title.setText(proj == null ? "Choose a project" : "Ready to validate");
        sub.setText(proj == null ? "Pick the project you want to check" : "Your project is ready to be checked");
        checks.removeAllViews();
        banner.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
    }

    // ---------------------------------------------------------------- logging

    private final SimpleDateFormat ts = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private void println(String s) {
        log.append(s + "\n");
        logScroll.post(new Runnable() {
            public void run() {
                logScroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void line(String s) {
        println("[" + ts.format(new Date()) + "] " + s);
    }

    private void setCheck(String name, int state, String detail) {
        // state: 0 ok, 1 warn, 2 error
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        ImageView iv = new ImageView(this);
        iv.setImageResource(state == 2 ? R.drawable.ic_close : R.drawable.ic_check);
        iv.setColorFilter(state == 0 ? 0xFF2EDB5B : state == 1 ? 0xFFFFB74D : 0xFFFF5370);
        row.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = new TextView(this);
        t.setText(name + (detail == null ? "" : "  —  " + detail));
        t.setTextColor(attrColor(R.attr.abText));
        t.setTextSize(15);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(10);
        row.addView(t, lp);
        checks.addView(row);
    }

    private void banner(int kind, String msg) {
        banner.setVisibility(View.VISIBLE);
        banner.setBackgroundResource(kind == 0 ? R.drawable.bg_ok_banner : kind == 1 ? R.drawable.bg_warn_banner : R.drawable.bg_err_banner);
        banner.setText(msg);
    }

    private boolean needProject() {
        if (proj == null || !proj.isDirectory()) {
            toast("Choose a project first");
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- validation (real checks)

    private static final class Report {
        final List<String> errors = new ArrayList<String>();
        final List<String> warns = new ArrayList<String>();
        final StringBuilder log = new StringBuilder();
        int javaFiles, kotlinFiles, xmlFiles, resDirs;
        boolean manifestOk, gradleOk, isAndroid, isWeb;
        String pkg = "", minSdk = "", targetSdk = "", compileSdk = "";
    }

    private void validate() {
        if (!needProject() || working) return;
        working = true;
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        checks.removeAllViews();
        banner.setVisibility(View.GONE);
        icon.setImageResource(R.drawable.ic_android);
        icon.setColorFilter(0xFF9AA6D0);
        title.setText("Validating…");
        sub.setText(proj.getName());
        line("Validating " + proj.getName());
        final File p = proj;
        tasks.submit("validate", new TaskRunner.Task() {
            public void run(TaskRunner.Token tk) {
                final Report r = new Report();
                try {
                    runChecks(p, r);
                } catch (Exception e) {
                    r.errors.add("Validation stopped: " + e);
                }
                ui.post(new Runnable() {
                    public void run() {
                        working = false;
                        showReport(r);
                    }
                });
            }
        });
    }

    private void step(final int pct) {
        ui.post(new Runnable() {
            public void run() {
                progress.setProgress(pct);
            }
        });
    }

    private void runChecks(File p, Report r) throws Exception {
        List<File> files = new ArrayList<File>();
        FileUtil.walk(p, files);
        step(10);
        File manifest = null;
        List<File> sources = new ArrayList<File>();
        List<File> xmls = new ArrayList<File>();
        List<File> gradles = new ArrayList<File>();
        boolean hasIndex = false;
        for (File f : files) {
            String e = FileUtil.ext(f);
            if (e.equals("java")) {
                r.javaFiles++;
                sources.add(f);
            } else if (e.equals("kt")) {
                r.kotlinFiles++;
                sources.add(f);
            } else if (e.equals("xml")) {
                r.xmlFiles++;
                xmls.add(f);
                if (f.getName().equals("AndroidManifest.xml") && (manifest == null || f.getPath().contains("src/main"))) manifest = f;
            } else if (e.equals("gradle")) {
                gradles.add(f);
            } else if (f.getName().equalsIgnoreCase("index.html")) {
                hasIndex = true;
            }
        }
        r.isAndroid = manifest != null;
        r.isWeb = !r.isAndroid && hasIndex;
        step(25);

        // ---- resources
        for (File f : xmls) {
            File par = f.getParentFile();
            if (par != null && par.getParentFile() != null && par.getParentFile().getName().equals("res")) {
                r.resDirs++;
            }
        }
        if (r.isAndroid && r.resDirs == 0) r.warns.add("No resource files found in a res/ folder.");

        // ---- XML well-formedness
        int bad = 0;
        for (File f : xmls) {
            String err = Lint.xml(FileUtil.readText(f));
            if (err != null) {
                bad++;
                r.errors.add(Launcher.relName(p, f) + ": " + err);
            }
        }
        step(45);

        // ---- source bracket check
        int sbad = 0;
        for (File f : sources) {
            String t;
            try {
                t = FileUtil.readText(f);
            } catch (IOException e) {
                r.warns.add(f.getName() + ": " + e.getMessage());
                continue;
            }
            String err = Lint.check(FileUtil.ext(f).equals("kt") ? Lang.KOTLIN : Lang.JAVA, t);
            if (err != null) {
                sbad++;
                r.errors.add(Launcher.relName(p, f) + ": " + err);
            }
        }
        step(65);

        // ---- manifest
        if (r.isAndroid) {
            try {
                String mt = FileUtil.readText(manifest);
                XmlPullParser xp = Xml.newPullParser();
                xp.setInput(new StringReader(mt));
                boolean launcher = false;
                List<String> activities = new ArrayList<String>();
                int ev = xp.getEventType();
                String lastActivity = null;
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG) {
                        String n = xp.getName();
                        if (n.equals("manifest")) r.pkg = nz(xp.getAttributeValue(null, "package"));
                        if (n.equals("activity")) {
                            lastActivity = attr(xp, "name");
                            activities.add(lastActivity);
                        }
                        if (n.equals("category") && "android.intent.category.LAUNCHER".equals(attr(xp, "name"))) launcher = true;
                    }
                    ev = xp.next();
                }
                if (r.pkg.length() == 0) r.errors.add("AndroidManifest.xml: missing package attribute.");
                else if (!TemplateFactory.validPackage(r.pkg)) r.errors.add("AndroidManifest.xml: invalid package name \"" + r.pkg + "\".");
                if (activities.isEmpty()) r.errors.add("AndroidManifest.xml: no <activity> declared.");
                if (!launcher) r.errors.add("AndroidManifest.xml: no activity has the LAUNCHER category, the app would have no icon.");
                for (String a : activities) {
                    if (a == null) continue;
                    String simple = a.substring(a.lastIndexOf('.') + 1);
                    boolean found = false;
                    for (File s : sources) {
                        String n = s.getName();
                        if (n.equals(simple + ".java") || n.equals(simple + ".kt")) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) r.errors.add("Manifest declares activity \"" + a + "\" but no " + simple + ".java / .kt was found.");
                }
                r.manifestOk = r.pkg.length() > 0 && !activities.isEmpty() && launcher;
            } catch (Exception e) {
                r.errors.add("AndroidManifest.xml: " + e.getMessage());
            }
        }
        step(80);

        // ---- gradle
        if (r.isAndroid) {
            File appGradle = null;
            for (File g : gradles) {
                if (g.getName().equals("build.gradle") && FileUtil.readText(g).contains("com.android.application")) appGradle = g;
            }
            if (appGradle == null) {
                r.warns.add("No app-level build.gradle with the 'com.android.application' plugin (needed by AIDE / Android Studio).");
            } else {
                String g = FileUtil.readText(appGradle);
                r.compileSdk = find(g, "compileSdk(?:Version)?\\s*[= ]\\s*(\\d+)");
                r.minSdk = find(g, "minSdk(?:Version)?\\s*[= ]\\s*(\\d+)");
                r.targetSdk = find(g, "targetSdk(?:Version)?\\s*[= ]\\s*(\\d+)");
                if (r.compileSdk.length() == 0) r.errors.add(Launcher.relName(p, appGradle) + ": compileSdkVersion not set.");
                if (r.minSdk.length() == 0) r.warns.add("minSdkVersion not set (defaults to 1).");
                String br = Lint.check(Lang.GRADLE, g);
                if (br != null) r.errors.add(Launcher.relName(p, appGradle) + ": " + br);
                r.gradleOk = r.compileSdk.length() > 0 && br == null;
            }
            if (!new File(p, "settings.gradle").isFile() && !new File(p, "settings.gradle.kts").isFile()) {
                r.warns.add("settings.gradle not found at the project root.");
            }
        }
        if (r.isAndroid && r.javaFiles + r.kotlinFiles == 0) r.errors.add("No .java or .kt source files found.");
        if (!r.isAndroid && !r.isWeb) r.warns.add("This does not look like an Android project (no AndroidManifest.xml) or a website (no index.html).");
        r.log.append("Files scanned: ").append(files.size()).append("  (java ").append(r.javaFiles).append(", kotlin ")
                .append(r.kotlinFiles).append(", xml ").append(r.xmlFiles).append(")\n");
        if (bad > 0) r.log.append("XML files with errors: ").append(bad).append('\n');
        if (sbad > 0) r.log.append("Source files with bracket problems: ").append(sbad).append('\n');
        step(100);
    }

    private static String attr(XmlPullParser p, String name) {
        for (int i = 0; i < p.getAttributeCount(); i++) if (p.getAttributeName(i).equals(name)) return p.getAttributeValue(i);
        return null;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String find(String s, String re) {
        Matcher m = Pattern.compile(re).matcher(s);
        return m.find() ? m.group(1) : "";
    }

    private void showReport(Report r) {
        progress.setVisibility(View.GONE);
        println(r.log.toString().trim());
        boolean android = r.isAndroid;
        if (android) {
            setCheck("Code files", r.javaFiles + r.kotlinFiles > 0 ? 0 : 2, r.javaFiles + " Java, " + r.kotlinFiles + " Kotlin");
            setCheck("Resources", r.resDirs > 0 ? 0 : 1, r.resDirs + " XML resources");
            setCheck("Manifest", r.manifestOk ? 0 : 2, r.pkg.length() > 0 ? r.pkg : "problem found");
            setCheck("Gradle config", r.gradleOk ? 0 : 1, r.compileSdk.length() > 0
                    ? "compile " + r.compileSdk + ", min " + (r.minSdk.length() == 0 ? "?" : r.minSdk) + ", target " + (r.targetSdk.length() == 0 ? "?" : r.targetSdk)
                    : "check build.gradle");
        } else if (r.isWeb) {
            setCheck("Website", 0, "index.html found");
        } else {
            setCheck("Project type", 1, "not recognised");
        }
        int xmlProblems = 0;
        for (String e : r.errors) if (e.contains(".xml:")) xmlProblems++;
        setCheck("XML syntax", xmlProblems == 0 ? 0 : 2, xmlProblems == 0 ? r.xmlFiles + " files OK" : xmlProblems + " with errors");
        BuildEnv env = BuildEnv.detect(this);
        setCheck("On-device compiler", env.canBuildLocally() ? 0 : 1, env.canBuildLocally() ? "available" : "not available on Android");

        for (String w : r.warns) line("WARNING  " + w);
        for (String e : r.errors) line("ERROR    " + e);
        if (r.errors.isEmpty()) {
            icon.setImageResource(R.drawable.ic_check);
            icon.setColorFilter(0xFF2EDB5B);
            title.setText("Validation passed");
            sub.setText(r.warns.isEmpty() ? "No problems found" : r.warns.size() + " warning(s)");
            line("Validation passed. NO APK WAS BUILT — see next steps.");
            banner(1, "✔ Structure, manifest, XML and brackets look correct.\n\nNo APK has been created: this app cannot compile "
                    + "code on the phone. Next step: tap \"Package Project (ZIP)\" and open it in AIDE or Android Studio, "
                    + "or add the cloud-build workflow and push to GitHub to get a real APK.");
        } else {
            icon.setImageResource(R.drawable.ic_close);
            icon.setColorFilter(0xFFFF5370);
            title.setText(r.errors.size() + (r.errors.size() == 1 ? " problem found" : " problems found"));
            sub.setText("Fix these before building");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < r.errors.size() && i < 8; i++) sb.append("• ").append(r.errors.get(i)).append('\n');
            if (r.errors.size() > 8) sb.append("… and ").append(r.errors.size() - 8).append(" more (see log)");
            banner(2, sb.toString().trim());
        }
    }

    // ---------------------------------------------------------------- package / CI

    private void packageZip() {
        if (!needProject() || working) return;
        line("Packaging " + proj.getName() + "…");
        final File p = proj;
        working = true;
        execute("Creating ZIP…", new Job<File>() {
            public File run() throws Exception {
                return Storage.exportZip(BuildActivity.this, p);
            }

            public void done(final File zip) {
                working = false;
                line("Created " + Storage.relative(BuildActivity.this, zip) + " (" + FileUtil.humanSize(zip.length()) + ")");
                banner(0, "ZIP created:\n" + Storage.relative(BuildActivity.this, zip)
                        + "\n\nOpen it in AIDE (import project) or Android Studio to compile an APK.");
                dlg().setTitle("Project packaged").setMessage(Storage.relative(BuildActivity.this, zip))
                        .setPositiveButton("Share", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                Share.shareFile(BuildActivity.this, zip);
                            }
                        }).setNegativeButton("Close", null).show();
            }

            public void fail(BaseActivity a, Exception e) {
                working = false;
                line("ERROR  " + e.getMessage());
                super.fail(a, e);
            }
        });
    }

    static final String CI_YML = "# Cloud build for Android Builder Pro projects (generated). Builds a debug APK on GitHub.\n"
            + "# NOTE: generated template - run it once on GitHub and adjust versions if your project differs.\n"
            + "name: Build APK\n\non:\n  push:\n  workflow_dispatch:\n\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n"
            + "      - uses: actions/checkout@v4\n"
            + "      - uses: actions/setup-java@v4\n        with:\n          distribution: temurin\n          java-version: 11\n"
            + "      - name: Install SDK platform 29\n        run: |\n"
            + "          SDKM=\"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\"\n"
            + "          yes | JAVA_HOME=\"$JAVA_HOME_17_X64\" \"$SDKM\" --licenses > /dev/null || true\n"
            + "          JAVA_HOME=\"$JAVA_HOME_17_X64\" \"$SDKM\" \"platforms;android-29\" \"build-tools;29.0.3\"\n"
            + "      - uses: gradle/actions/setup-gradle@v4\n        with:\n          gradle-version: 5.6.4\n"
            + "      - name: Build debug APK\n        run: gradle assembleDebug\n"
            + "      - uses: actions/upload-artifact@v4\n        with:\n          name: app-debug\n          path: app/build/outputs/apk/debug/*.apk\n";

    private void addCi() {
        if (!needProject()) return;
        File wf = new File(proj, ".github/workflows/build.yml");
        try {
            FileUtil.writeText(wf, CI_YML);
        } catch (IOException e) {
            showError("Cannot write workflow", e);
            return;
        }
        line("Wrote " + Launcher.relName(proj, wf));
        banner(1, "Cloud build workflow added at\n.github/workflows/build.yml\n\nPush the project to a GitHub repository; "
                + "Actions will compile it and publish the APK as a downloadable artifact. (Template not tested against your project.)");
    }

    // ---------------------------------------------------------------- APK

    private void findApk() {
        final List<File> found = new ArrayList<File>();
        scanApks(proj != null ? proj : Storage.root(this), found, 0);
        File ex = new File(Storage.root(this), "exports");
        if (ex.isDirectory()) scanApks(ex, found, 0);
        if (found.isEmpty()) {
            pickApkFromDevice();
            return;
        }
        Launcher.pickFile(this, "Choose APK", found, Storage.root(this), new Launcher.FileCb() {
            public void on(File f) {
                setApk(f);
            }
        }, new Runnable() {
            public void run() {
                pickApkFromDevice();
            }
        });
    }

    private void scanApks(File dir, List<File> out, int depth) {
        File[] kids = dir.listFiles();
        if (kids == null || depth > 8) return;
        for (File k : kids) {
            if (k.isDirectory()) scanApks(k, out, depth + 1);
            else if (k.getName().toLowerCase(Locale.US).endsWith(".apk")) out.add(k);
        }
    }

    private void pickApkFromDevice() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("application/vnd.android.package-archive");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Choose an APK"), REQ_APK);
        } catch (android.content.ActivityNotFoundException e) {
            toast("No file picker found");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_APK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        execute("Reading APK…", new Job<File>() {
            public File run() throws Exception {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException("Cannot read the selected file");
                File dir = new File(getCacheDir(), "apk");
                dir.mkdirs();
                String n = uri.getLastPathSegment();
                n = n == null ? "app.apk" : n.substring(n.lastIndexOf('/') + 1);
                if (!n.toLowerCase(Locale.US).endsWith(".apk")) n = n + ".apk";
                File out = new File(dir, n.replaceAll("[^A-Za-z0-9._-]", "_"));
                java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
                try {
                    FileUtil.copyStream(in, fo);
                } finally {
                    FileUtil.close(in);
                    FileUtil.close(fo);
                }
                return out;
            }

            public void done(File f) {
                setApk(f);
            }
        });
    }

    private void setApk(File f) {
        apk = f;
        apkActions.setVisibility(View.VISIBLE);
        line("APK selected: " + f.getName() + " (" + FileUtil.humanSize(f.length()) + ")");
        banner(0, "APK ready:\n" + f.getAbsolutePath() + "\n(" + FileUtil.humanSize(f.length()) + ")\n\nThis file already existed — it was not built by this app.");
    }
}
