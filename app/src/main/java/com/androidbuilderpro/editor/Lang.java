package com.androidbuilderpro.editor;

import com.androidbuilderpro.FileUtil;

import java.io.File;

/** Language ids and file-extension mapping. */
public final class Lang {

    public static final String JAVA = "java";
    public static final String KOTLIN = "kotlin";
    public static final String XML = "xml";
    public static final String HTML = "html";
    public static final String CSS = "css";
    public static final String JS = "js";
    public static final String GRADLE = "gradle";
    public static final String PLAIN = "plain";

    public static final String[] TEXT_EXTS = {"java", "kt", "kts", "xml", "html", "htm", "css", "js", "json", "txt", "md",
            "gradle", "properties", "pro", "gitignore", "svg", "csv", "yml", "yaml"};

    private Lang() {
    }

    public static String of(File f) {
        return ofExt(FileUtil.ext(f));
    }

    public static String ofExt(String e) {
        if (e.equals("java")) return JAVA;
        if (e.equals("kt") || e.equals("kts")) return KOTLIN;
        if (e.equals("xml") || e.equals("svg")) return XML;
        if (e.equals("html") || e.equals("htm")) return HTML;
        if (e.equals("css")) return CSS;
        if (e.equals("js") || e.equals("json")) return JS;
        if (e.equals("gradle")) return GRADLE;
        return PLAIN;
    }

    public static String[] exts(String lang) {
        if (lang.equals(JAVA)) return new String[]{"java"};
        if (lang.equals(KOTLIN)) return new String[]{"kt", "kts"};
        if (lang.equals(XML)) return new String[]{"xml"};
        if (lang.equals(HTML)) return new String[]{"html", "htm"};
        if (lang.equals(CSS)) return new String[]{"css"};
        if (lang.equals(JS)) return new String[]{"js"};
        return TEXT_EXTS;
    }

    public static String label(String lang) {
        if (lang.equals(JAVA)) return "Java";
        if (lang.equals(KOTLIN)) return "Kotlin";
        if (lang.equals(XML)) return "XML";
        if (lang.equals(HTML)) return "HTML";
        if (lang.equals(CSS)) return "CSS";
        if (lang.equals(JS)) return "JavaScript";
        if (lang.equals(GRADLE)) return "Gradle";
        return "Text";
    }

    public static boolean isText(File f) {
        String e = FileUtil.ext(f);
        for (String t : TEXT_EXTS) if (t.equals(e)) return true;
        return f.getName().equals("gradlew") || f.getName().startsWith(".git");
    }
}
