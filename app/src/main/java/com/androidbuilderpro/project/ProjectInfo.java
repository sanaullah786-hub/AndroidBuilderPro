package com.androidbuilderpro.project;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the importer learned about a folder: type, size, Gradle facts, dependencies and problems. Plain data. */
public final class ProjectInfo {

    public enum Type {
        ANDROID_GRADLE("Android Gradle project"),
        ANDROID_SOURCES("Android sources (no Gradle build files)"),
        WEB("HTML / CSS / JavaScript project"),
        KOTLIN("Kotlin source project"),
        JAVA("Java source project"),
        XML_RESOURCES("Android XML resources"),
        UNKNOWN("Generic files");

        public final String label;

        Type(String label) {
            this.label = label;
        }
    }

    public enum Severity {ERROR, WARNING, INFO}

    public static final class Issue {
        public final Severity severity;
        public final String message;
        /** True when {@link ProjectRepair} can fix it automatically. */
        public final boolean repairable;

        public Issue(Severity severity, String message, boolean repairable) {
            this.severity = severity;
            this.message = message;
            this.repairable = repairable;
        }

        @Override
        public String toString() {
            return severity + ": " + message;
        }
    }

    public Type type = Type.UNKNOWN;
    /** Directory that is the real project root (may be nested inside the staged folder). */
    public File root;
    public int fileCount;
    public long totalBytes;
    public final Map<String, Integer> extensions = new LinkedHashMap<String, Integer>();

    // Gradle / Android facts (null or 0 when unknown)
    public String agpVersion;
    public int compileSdk;
    public int minSdk;
    public int targetSdk;
    public String applicationId;
    public String manifestPackage;
    public boolean hasWrapper;
    public boolean hasSettingsGradle;
    public boolean hasRootBuildGradle;
    public String moduleDir; // e.g. "app"
    public final List<String> dependencies = new ArrayList<String>();
    public final List<String> externalWebResources = new ArrayList<String>();

    /** Best file to open first (index.html, main activity, README, ...), relative to root, or null. */
    public String entryFile;

    public final List<Issue> issues = new ArrayList<Issue>();

    public boolean hasErrors() {
        for (Issue i : issues) if (i.severity == Severity.ERROR) return true;
        return false;
    }

    public boolean hasRepairable() {
        for (Issue i : issues) if (i.repairable) return true;
        return false;
    }

    public int count(Severity s) {
        int n = 0;
        for (Issue i : issues) if (i.severity == s) n++;
        return n;
    }

    void add(Severity s, String msg) {
        issues.add(new Issue(s, msg, false));
    }

    void addRepairable(Severity s, String msg) {
        issues.add(new Issue(s, msg, true));
    }
}
