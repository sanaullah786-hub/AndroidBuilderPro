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
    public static final String JSON = "json";
    public static final String PYTHON = "python";
    public static final String C = "c";
    public static final String CPP = "cpp";
    public static final String PLAIN = "plain";

    public static final String[] TEXT_EXTS = {"java", "kt", "kts", "xml", "html", "htm", "css", "js", "json", "txt", "md",
            "gradle", "properties", "pro", "gitignore", "svg", "csv", "yml", "yaml", "py", "c", "h", "cpp", "cc", "cxx", "hpp", "hh"};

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
        if (e.equals("js")) return JS;
        if (e.equals("json")) return JSON;
        if (e.equals("py")) return PYTHON;
        if (e.equals("c")) return C;
        if (e.equals("cpp") || e.equals("cc") || e.equals("cxx") || e.equals("hpp") || e.equals("hh") || e.equals("h")) return CPP;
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
        if (lang.equals(JSON)) return new String[]{"json"};
        if (lang.equals(PYTHON)) return new String[]{"py"};
        if (lang.equals(C)) return new String[]{"c", "h"};
        if (lang.equals(CPP)) return new String[]{"cpp", "cc", "cxx", "hpp", "hh", "h"};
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
        if (lang.equals(JSON)) return "JSON";
        if (lang.equals(PYTHON)) return "Python";
        if (lang.equals(C)) return "C";
        if (lang.equals(CPP)) return "C++";
        return "Text";
    }

    public static boolean isText(File f) {
        String e = FileUtil.ext(f);
        for (String t : TEXT_EXTS) if (t.equals(e)) return true;
        return f.getName().equals("gradlew") || f.getName().startsWith(".git");
    }
}
