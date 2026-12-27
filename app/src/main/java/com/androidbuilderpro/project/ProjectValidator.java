package com.androidbuilderpro.project;

import java.io.File;
import java.util.List;

/** Turns what the detector found into a list of concrete problems and hints. */
final class ProjectValidator {

    private ProjectValidator() {
    }

    static void validate(ProjectInfo p) {
        if (p.fileCount == 0) {
            p.add(ProjectInfo.Severity.ERROR, "The folder contains no files.");
            return;
        }
        if (p.fileCount > 20000) p.add(ProjectInfo.Severity.WARNING, p.fileCount + " files: the editor and cloud build may be slow.");
        if (p.totalBytes > 200L * 1024 * 1024) p.add(ProjectInfo.Severity.WARNING, "Project is very large (" + (p.totalBytes >> 20) + " MB).");
        switch (p.type) {
            case ANDROID_GRADLE:
                validateGradle(p);
                break;
            case ANDROID_SOURCES:
                p.addRepairable(ProjectInfo.Severity.WARNING,
                        "AndroidManifest.xml found but no Gradle build files. Cannot be built until Gradle files are added.");
                break;
            case WEB:
                validateWeb(p);
                break;
            case XML_RESOURCES:
                p.add(ProjectInfo.Severity.INFO, "Only resources were found (no code). You can edit and preview the XML files.");
                break;
            default:
                break;
        }
        List<String> secrets = ProjectDetector.credentialFiles(p.root);
        if (!secrets.isEmpty()) {
            p.add(ProjectInfo.Severity.WARNING, secrets.size() + " credential file(s) found (e.g. " + secrets.get(0)
                    + "). They stay on this device and are never uploaded by Cloud Build.");
        }
    }

    private static void validateGradle(ProjectInfo p) {
        File r = p.root;
        if (p.moduleDir == null) {
            p.add(ProjectInfo.Severity.ERROR, "No module with src/main/AndroidManifest.xml was found.");
        }
        if (!p.hasSettingsGradle) {
            p.addRepairable(ProjectInfo.Severity.WARNING, "settings.gradle is missing, so Gradle does not know which modules to build.");
        }
        if (!p.hasRootBuildGradle) {
            p.addRepairable(ProjectInfo.Severity.WARNING, "Top-level build.gradle is missing (the Android Gradle Plugin is not declared).");
        }
        if (p.moduleDir != null && !p.moduleDir.equals(".")
                && !new File(r, p.moduleDir + "/build.gradle").isFile() && !new File(r, p.moduleDir + "/build.gradle.kts").isFile()) {
            p.addRepairable(ProjectInfo.Severity.WARNING, p.moduleDir + "/build.gradle is missing.");
        }
        if (p.manifestPackage == null && p.applicationId == null) {
            p.add(ProjectInfo.Severity.WARNING, "No package name found in the manifest or build.gradle (applicationId).");
        }
        if (p.minSdk > 0 && p.minSdk < 14) {
            p.add(ProjectInfo.Severity.INFO, "minSdk " + p.minSdk + " is below Android 4.0 (API 14).");
        }
        boolean androidx = false, kotlin = false;
        for (String d : p.dependencies) {
            if (d.startsWith("androidx.") || d.startsWith("com.google.android.material")) androidx = true;
            if (d.startsWith("org.jetbrains.kotlin")) kotlin = true;
        }
        if (androidx || kotlin) {
            p.add(ProjectInfo.Severity.INFO, (androidx ? "Uses AndroidX/Material" : "Uses Kotlin")
                    + " libraries: they are downloaded by Gradle at build time, so Cloud Build needs a matching Gradle/JDK"
                    + (p.agpVersion != null ? " (Android Gradle Plugin " + p.agpVersion + ")." : "."));
        }
        if (!p.hasWrapper) {
            p.add(ProjectInfo.Severity.INFO, "No Gradle wrapper (gradlew). Cloud Build will use its default Gradle version.");
        }
        if (p.compileSdk > 0 && p.compileSdk < 29) {
            p.add(ProjectInfo.Severity.INFO, "compileSdk " + p.compileSdk + " is older than the 29 the app targets.");
        }
    }

    private static void validateWeb(ProjectInfo p) {
        if (p.entryFile == null || !p.entryFile.toLowerCase(java.util.Locale.US).endsWith(".html")) {
            p.add(ProjectInfo.Severity.WARNING, "No index.html found. HTML-to-APK needs an entry page.");
        } else if (!p.entryFile.equals("index.html")) {
            p.add(ProjectInfo.Severity.INFO, "Entry page is " + p.entryFile + " (not in the project root).");
        }
        if (!p.externalWebResources.isEmpty()) {
            p.add(ProjectInfo.Severity.INFO, p.externalWebResources.size()
                    + " script/stylesheet(s) are loaded from the internet (e.g. " + shorten(p.externalWebResources.get(0))
                    + "). The app will need a connection unless you bundle them.");
        }
    }

    private static String shorten(String s) {
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }
}
