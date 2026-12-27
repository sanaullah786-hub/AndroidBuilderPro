package com.androidbuilderpro.project;

import com.androidbuilderpro.security.SecretScanner;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Inspects a folder and works out what kind of project it is, where its real root is, which Gradle settings and
 * dependencies it declares and what is missing. It only reads files; it never executes anything it finds.
 */
public final class ProjectDetector {

    private static final Pattern COMPILE_SDK = Pattern.compile("compileSdk(?:Version)?\\s*[=(]?\\s*(\\d+)");
    private static final Pattern MIN_SDK = Pattern.compile("minSdk(?:Version)?\\s*[=(]?\\s*(\\d+)");
    private static final Pattern TARGET_SDK = Pattern.compile("targetSdk(?:Version)?\\s*[=(]?\\s*(\\d+)");
    private static final Pattern APP_ID = Pattern.compile("applicationId\\s*[=(]?\\s*[\"']([\\w.]+)[\"']");
    private static final Pattern AGP = Pattern.compile("com\\.android\\.tools\\.build:gradle:([\\w.\\-]+)");
    private static final Pattern AGP_PLUGIN = Pattern.compile("id\\s*[(]?\\s*[\"']com\\.android\\.(?:application|library)[\"']\\s*[)]?\\s*version\\s*[\"']([\\w.\\-]+)[\"']");
    private static final Pattern DEP = Pattern.compile(
            "^\\s*(?:implementation|api|compileOnly|runtimeOnly|compile|annotationProcessor|kapt|testImplementation|androidTestImplementation)\\s*[(]?\\s*[\"']([^\"']+)[\"']");
    private static final Pattern MANIFEST_PKG = Pattern.compile("<manifest[^>]*\\spackage\\s*=\\s*\"([\\w.]+)\"");
    private static final Pattern WEB_EXT = Pattern.compile("(?i)(?:src|href)\\s*=\\s*[\"'](https?://[^\"']+\\.(?:js|css)(?:\\?[^\"']*)?)[\"']");

    private static final long MAX_PARSE_BYTES = 512 * 1024;

    private ProjectDetector() {
    }

    /** Detects the project in {@code dir}. Never throws for odd content; problems become issues. */
    public static ProjectInfo detect(File dir) {
        ProjectInfo p = new ProjectInfo();
        p.root = findRoot(dir);
        scan(p);
        classify(p);
        readGradle(p);
        readManifest(p);
        findEntry(p);
        ProjectValidator.validate(p);
        return p;
    }

    // ------------------------------------------------------------------ root detection

    static boolean isJunk(String name) {
        return name.equals("__MACOSX") || name.equals(".DS_Store") || name.equals("Thumbs.db");
    }

    /** Descends through single wrapper folders (typical for ZIPs) and to a nested Gradle root. */
    static File findRoot(File dir) {
        File cur = dir;
        for (int depth = 0; depth < 4; depth++) {
            File[] kids = cur.listFiles();
            if (kids == null) return cur;
            List<File> real = new ArrayList<File>();
            for (File k : kids) if (!isJunk(k.getName())) real.add(k);
            if (real.size() == 1 && real.get(0).isDirectory() && !isProjectMarkerDir(real.get(0).getName())) {
                cur = real.get(0);
            } else {
                break;
            }
        }
        if (!hasGradleFile(cur)) {
            // a Gradle root one or two levels down (e.g. "repo/MyApp/settings.gradle")
            File found = null;
            int hits = 0;
            File[] kids = cur.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    if (k.isDirectory() && !isJunk(k.getName()) && hasSettings(k)) {
                        found = k;
                        hits++;
                    }
                }
            }
            if (hits == 1) cur = found;
        }
        return cur;
    }

    private static boolean isProjectMarkerDir(String n) {
        return n.equals("app") || n.equals("src") || n.equals("res") || n.equals("assets") || n.equals("gradle");
    }

    private static boolean hasSettings(File d) {
        return new File(d, "settings.gradle").isFile() || new File(d, "settings.gradle.kts").isFile();
    }

    private static boolean hasGradleFile(File d) {
        return hasSettings(d) || new File(d, "build.gradle").isFile() || new File(d, "build.gradle.kts").isFile();
    }

    // ------------------------------------------------------------------ scanning

    private static void scan(ProjectInfo p) {
        walk(p.root, p, 0);
    }

    private static void walk(File d, ProjectInfo p, int depth) {
        File[] kids = d.listFiles();
        if (kids == null || depth > 40) return;
        for (File k : kids) {
            String n = k.getName();
            if (isJunk(n)) continue;
            if (k.isDirectory()) {
                if (n.equals(".git") || n.equals(".gradle") || n.equals("build") || n.equals("node_modules")) continue;
                walk(k, p, depth + 1);
            } else {
                p.fileCount++;
                p.totalBytes += k.length();
                int dot = n.lastIndexOf('.');
                String ext = dot < 0 ? "(none)" : n.substring(dot + 1).toLowerCase(Locale.US);
                Integer c = p.extensions.get(ext);
                p.extensions.put(ext, c == null ? 1 : c + 1);
            }
        }
    }

    private static int ext(ProjectInfo p, String e) {
        Integer c = p.extensions.get(e);
        return c == null ? 0 : c;
    }

    private static void classify(ProjectInfo p) {
        File r = p.root;
        p.hasSettingsGradle = hasSettings(r);
        p.hasRootBuildGradle = new File(r, "build.gradle").isFile() || new File(r, "build.gradle.kts").isFile();
        p.hasWrapper = new File(r, "gradlew").isFile() && new File(r, "gradle/wrapper/gradle-wrapper.properties").isFile();
        p.moduleDir = findModule(r);
        boolean manifest = findManifest(r) != null;
        boolean androidGradle = p.moduleDir != null && (hasGradleFile(new File(r, p.moduleDir)) || hasGradleFile(r));
        if (androidGradle || (p.hasSettingsGradle && manifest)) {
            p.type = ProjectInfo.Type.ANDROID_GRADLE;
        } else if (manifest) {
            p.type = ProjectInfo.Type.ANDROID_SOURCES;
        } else if (new File(r, "res").isDirectory() && ext(p, "xml") > 0 && ext(p, "java") + ext(p, "kt") == 0) {
            p.type = ProjectInfo.Type.XML_RESOURCES;
        } else if (ext(p, "kt") > 0 && ext(p, "java") == 0) {
            p.type = ProjectInfo.Type.KOTLIN;
        } else if (ext(p, "java") > 0) {
            p.type = ProjectInfo.Type.JAVA;
        } else if (ext(p, "html") + ext(p, "htm") + ext(p, "css") + ext(p, "js") > 0) {
            p.type = ProjectInfo.Type.WEB;
        } else {
            p.type = ProjectInfo.Type.UNKNOWN;
        }
    }

    /** Module folder that contains src/main/AndroidManifest.xml (usually "app"), or null. */
    private static String findModule(File root) {
        if (new File(root, "src/main/AndroidManifest.xml").isFile()) return ".";
        File[] kids = root.listFiles();
        if (kids == null) return null;
        String best = null;
        for (File k : kids) {
            if (k.isDirectory() && new File(k, "src/main/AndroidManifest.xml").isFile()) {
                if (k.getName().equals("app")) return "app";
                if (best == null) best = k.getName();
            }
        }
        return best;
    }

    static File findManifest(File root) {
        File[] cands = {new File(root, "app/src/main/AndroidManifest.xml"), new File(root, "src/main/AndroidManifest.xml"),
                new File(root, "AndroidManifest.xml")};
        for (File c : cands) if (c.isFile()) return c;
        File[] kids = root.listFiles();
        if (kids != null) {
            for (File k : kids) {
                File m = new File(k, "src/main/AndroidManifest.xml");
                if (k.isDirectory() && m.isFile()) return m;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ gradle / manifest

    private static String readSmall(File f) {
        if (f == null || !f.isFile() || f.length() > MAX_PARSE_BYTES) return null;
        InputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, "UTF-8");
        } catch (IOException e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
        }
    }

    private static void readGradle(ProjectInfo p) {
        if (p.type != ProjectInfo.Type.ANDROID_GRADLE) return;
        File r = p.root;
        File mod = p.moduleDir == null || p.moduleDir.equals(".") ? r : new File(r, p.moduleDir);
        String app = firstNonNull(readSmall(new File(mod, "build.gradle")), readSmall(new File(mod, "build.gradle.kts")));
        String root = firstNonNull(readSmall(new File(r, "build.gradle")), readSmall(new File(r, "build.gradle.kts")));
        if (app != null) {
            p.compileSdk = firstInt(COMPILE_SDK, app);
            p.minSdk = firstInt(MIN_SDK, app);
            p.targetSdk = firstInt(TARGET_SDK, app);
            Matcher m = APP_ID.matcher(app);
            if (m.find()) p.applicationId = m.group(1);
            for (String line : app.split("\n")) {
                Matcher d = DEP.matcher(line);
                if (d.find() && !p.dependencies.contains(d.group(1))) p.dependencies.add(d.group(1));
            }
        }
        String both = (root == null ? "" : root) + "\n" + (app == null ? "" : app);
        Matcher a = AGP.matcher(both);
        if (a.find()) p.agpVersion = a.group(1);
        else {
            Matcher a2 = AGP_PLUGIN.matcher(both);
            if (a2.find()) p.agpVersion = a2.group(1);
        }
    }

    private static void readManifest(ProjectInfo p) {
        File m = findManifest(p.root);
        String s = readSmall(m);
        if (s != null) {
            Matcher x = MANIFEST_PKG.matcher(s);
            if (x.find()) p.manifestPackage = x.group(1);
        }
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }

    private static int firstInt(Pattern pat, String s) {
        Matcher m = pat.matcher(s);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ entry file / web dependencies

    private static void findEntry(ProjectInfo p) {
        File r = p.root;
        String[] cands;
        switch (p.type) {
            case WEB:
                cands = new String[]{"index.html", "public/index.html", "src/index.html", "www/index.html", "dist/index.html"};
                break;
            case ANDROID_GRADLE:
            case ANDROID_SOURCES:
                cands = new String[]{"README.md"};
                break;
            default:
                cands = new String[]{"README.md"};
        }
        for (String c : cands) {
            if (new File(r, c).isFile()) {
                p.entryFile = c;
                break;
            }
        }
        if (p.type == ProjectInfo.Type.ANDROID_GRADLE || p.type == ProjectInfo.Type.ANDROID_SOURCES) {
            File m = findManifest(r);
            if (m != null) p.entryFile = relative(r, m);
        }
        if (p.entryFile == null) {
            List<File> html = new ArrayList<File>();
            collect(r, new String[]{".html", ".htm", ".java", ".kt", ".md"}, html, 0);
            if (!html.isEmpty()) p.entryFile = relative(r, html.get(0));
        }
        if (p.type == ProjectInfo.Type.WEB) {
            List<File> pages = new ArrayList<File>();
            collect(r, new String[]{".html", ".htm"}, pages, 0);
            for (File h : pages) {
                String s = readSmall(h);
                if (s == null) continue;
                Matcher m = WEB_EXT.matcher(s);
                while (m.find()) {
                    if (!p.externalWebResources.contains(m.group(1))) p.externalWebResources.add(m.group(1));
                }
            }
        }
    }

    private static void collect(File d, String[] exts, List<File> out, int depth) {
        File[] kids = d.listFiles();
        if (kids == null || depth > 6 || out.size() > 200) return;
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            String n = k.getName().toLowerCase(Locale.US);
            if (isJunk(k.getName()) || n.equals("build") || n.startsWith(".") || n.equals("node_modules")) continue;
            if (k.isDirectory()) {
                collect(k, exts, out, depth + 1);
            } else {
                for (String e : exts) if (n.endsWith(e)) out.add(k);
            }
        }
    }

    static String relative(File root, File f) {
        String r = root.getAbsolutePath();
        String a = f.getAbsolutePath();
        return a.startsWith(r) ? a.substring(Math.min(a.length(), r.length() + 1)).replace(File.separatorChar, '/') : a;
    }

    /** Files that must not be uploaded or shared (keystores, .env, ...), relative to the project root. */
    public static List<String> credentialFiles(File root) {
        List<File> all = new ArrayList<File>();
        collectAll(root, all, 0);
        List<String> out = new ArrayList<String>();
        for (File f : all) {
            String rel = relative(root, f);
            if (SecretScanner.isSecretFile(rel)) out.add(rel);
        }
        return out;
    }

    private static void collectAll(File d, List<File> out, int depth) {
        File[] kids = d.listFiles();
        if (kids == null || depth > 40) return;
        for (File k : kids) {
            if (k.isDirectory()) {
                String n = k.getName();
                if (n.equals(".git") || n.equals("build") || n.equals(".gradle")) continue;
                collectAll(k, out, depth + 1);
            } else {
                out.add(k);
            }
        }
    }
}
