package com.androidbuilderpro.project;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Best-effort repair of missing Gradle configuration. It only ever creates files that do not exist; nothing is
 * overwritten. It returns a description of every file it created so the UI can show exactly what changed.
 */
public final class ProjectRepair {

    public static final String DEFAULT_AGP = "3.5.4";

    private ProjectRepair() {
    }

    public static List<String> repair(ProjectInfo p) throws IOException {
        List<String> done = new ArrayList<String>();
        if (p.type != ProjectInfo.Type.ANDROID_GRADLE && p.type != ProjectInfo.Type.ANDROID_SOURCES) return done;
        if (p.moduleDir == null) {
            done.add("Not repaired: no module with src/main/AndroidManifest.xml (the Eclipse-style layout is not supported).");
            return done;
        }
        File r = p.root;
        boolean rootModule = p.moduleDir.equals(".");
        String module = rootModule ? null : p.moduleDir;

        if (!p.hasSettingsGradle && !new File(r, "settings.gradle").exists()) {
            String name = r.getName().replaceAll("[^A-Za-z0-9_.\\- ]", "_");
            String s = "rootProject.name = '" + name + "'\n" + (module != null ? "include ':" + module + "'\n" : "");
            write(new File(r, "settings.gradle"), s);
            done.add("Created settings.gradle" + (module != null ? " (includes :" + module + ")" : ""));
        }
        if (!p.hasRootBuildGradle && !new File(r, "build.gradle").exists()) {
            String agp = p.agpVersion != null ? p.agpVersion : DEFAULT_AGP;
            write(new File(r, "build.gradle"),
                    "// Top-level build file. Created by Android Builder Pro import repair.\n"
                            + "buildscript {\n    repositories {\n        google()\n        mavenCentral()\n        jcenter()\n    }\n"
                            + "    dependencies {\n        classpath 'com.android.tools.build:gradle:" + agp + "'\n    }\n}\n\n"
                            + "allprojects {\n    repositories {\n        google()\n        mavenCentral()\n        jcenter()\n    }\n}\n");
            done.add("Created top-level build.gradle (Android Gradle Plugin " + agp + ")");
        }
        File modDir = rootModule ? r : new File(r, module);
        if (!new File(modDir, "build.gradle").exists() && !new File(modDir, "build.gradle.kts").exists()) {
            String id = p.applicationId != null ? p.applicationId : p.manifestPackage != null ? p.manifestPackage : "com.example.imported";
            write(new File(modDir, "build.gradle"),
                    "apply plugin: 'com.android.application'\n\nandroid {\n    compileSdkVersion 29\n    buildToolsVersion \"29.0.3\"\n"
                            + "    defaultConfig {\n        applicationId \"" + id + "\"\n        minSdkVersion 14\n        targetSdkVersion 29\n"
                            + "        versionCode 1\n        versionName \"1.0\"\n    }\n    compileOptions {\n"
                            + "        sourceCompatibility JavaVersion.VERSION_1_7\n        targetCompatibility JavaVersion.VERSION_1_7\n    }\n}\n\n"
                            + "dependencies {\n}\n");
            done.add("Created " + (rootModule ? "" : module + "/") + "build.gradle (applicationId " + id + ", compileSdk 29, minSdk 14)."
                    + " Add any libraries your code needs under dependencies.");
        }
        if (!new File(r, "gradle.properties").exists()) {
            boolean androidx = false;
            for (String d : p.dependencies) if (d.startsWith("androidx.") || d.startsWith("com.google.android.material")) androidx = true;
            write(new File(r, "gradle.properties"), "org.gradle.jvmargs=-Xmx1536m\n" + (androidx ? "android.useAndroidX=true\n" : ""));
            done.add("Created gradle.properties");
        }
        return done;
    }

    private static void write(File f, String text) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent);
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(text.getBytes("UTF-8"));
        } finally {
            o.close();
        }
    }
}
