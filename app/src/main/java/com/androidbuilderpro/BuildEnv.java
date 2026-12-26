package com.androidbuilderpro;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Detects which build tools really exist on this device. Never pretends something is installed. */
public final class BuildEnv {

    public File sdkDir;
    public boolean platform29;
    public boolean buildTools;
    public boolean gradleOnPath;
    public boolean javaCompiler;
    public boolean aideInstalled;
    public final List<String> notes = new ArrayList<String>();

    private BuildEnv() {
    }

    public static BuildEnv detect(Context c) {
        BuildEnv e = new BuildEnv();
        List<File> cands = new ArrayList<File>();
        String h = System.getenv("ANDROID_HOME");
        String r = System.getenv("ANDROID_SDK_ROOT");
        if (h != null) cands.add(new File(h));
        if (r != null) cands.add(new File(r));
        cands.add(new File("/sdcard/Android/sdk"));
        cands.add(new File("/storage/emulated/0/Android/sdk"));
        cands.add(new File("/sdcard/AppProjects/sdk"));
        for (File f : cands) {
            if (new File(f, "platforms").isDirectory() || new File(f, "build-tools").isDirectory()) {
                e.sdkDir = f;
                break;
            }
        }
        if (e.sdkDir != null) {
            e.platform29 = new File(e.sdkDir, "platforms/android-29/android.jar").isFile();
            File[] bt = new File(e.sdkDir, "build-tools").listFiles();
            e.buildTools = bt != null && bt.length > 0;
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String p : path.split(":")) {
                if (new File(p, "gradle").canExecute()) e.gradleOnPath = true;
            }
        }
        try {
            Class.forName("javax.tools.JavaCompiler");
            e.javaCompiler = true;
        } catch (Throwable t) {
            e.javaCompiler = false;
        }
        try {
            c.getPackageManager().getPackageInfo("com.aide.ui", 0);
            e.aideInstalled = true;
        } catch (PackageManager.NameNotFoundException ex) {
            e.aideInstalled = false;
        } catch (Throwable ex) {
            e.aideInstalled = false;
        }
        return e;
    }

    /** True only if every tool needed for a local Gradle build is present (never the case on a phone). */
    public boolean canBuildLocally() {
        return sdkDir != null && platform29 && buildTools && gradleOnPath && javaCompiler;
    }

    public String summary() {
        return "Android SDK: " + (sdkDir != null ? sdkDir.getAbsolutePath() : "not found")
                + "\nPlatform android-29: " + (platform29 ? "yes" : "no")
                + "\nBuild-tools: " + (buildTools ? "yes" : "no")
                + "\nGradle on PATH: " + (gradleOnPath ? "yes" : "no")
                + "\nJava compiler (javac): " + (javaCompiler ? "yes" : "no")
                + "\nAIDE installed: " + (aideInstalled ? "yes" : "no");
    }
}
