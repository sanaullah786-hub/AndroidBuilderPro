package com.androidbuilderpro.editor;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/** Lightweight checks: XML well-formedness and bracket/quote balance for brace languages. */
public final class Lint {

    private Lint() {
    }

    /** Returns a human readable problem, or null when nothing was found. */
    public static String check(String lang, String src) {
        if (lang.equals(Lang.XML)) return xml(src);
        if (lang.equals(Lang.JSON)) return JsonLint.validate(src);
        if (lang.equals(Lang.C) || lang.equals(Lang.CPP)) return brackets(lang, src);
        if (lang.equals(Lang.JAVA) || lang.equals(Lang.KOTLIN) || lang.equals(Lang.JS) || lang.equals(Lang.CSS)
                || lang.equals(Lang.GRADLE)) return brackets(lang, src);
        return null;
    }

    public static String xml(String src) {
        try {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(new StringReader(src));
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                // just walk the document
            }
            return null;
        } catch (Exception e) {
            String m = e.getMessage();
            return m == null ? "Invalid XML" : m;
        }
    }

    private static String brackets(String lang, String s) {
        List<Character> stack = new ArrayList<Character>();
        List<Integer> lines = new ArrayList<Integer>();
        int line = 1;
        int n = s.length();
        boolean tripleOk = lang.equals(Lang.KOTLIN) || lang.equals(Lang.JAVA);
        boolean css = lang.equals(Lang.CSS);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            char nx = i + 1 < n ? s.charAt(i + 1) : 0;
            if (c == '\n') {
                line++;
                continue;
            }
            if (!css && c == '/' && nx == '/') {
                while (i < n && s.charAt(i) != '\n') i++;
                i--;
                continue;
            }
            if (c == '/' && nx == '*') {
                int start = line;
                i += 2;
                boolean closed = false;
                while (i < n) {
                    if (s.charAt(i) == '\n') line++;
                    if (s.charAt(i) == '*' && i + 1 < n && s.charAt(i + 1) == '/') {
                        closed = true;
                        i++;
                        break;
                    }
                    i++;
                }
                if (!closed) return "Line " + start + ": comment is never closed";
                continue;
            }
            if (tripleOk && c == '"' && nx == '"' && i + 2 < n && s.charAt(i + 2) == '"') {
                int start = line;
                i += 3;
                boolean closed = false;
                while (i < n) {
                    if (s.charAt(i) == '\n') line++;
                    if (s.charAt(i) == '"' && i + 2 < n && s.charAt(i + 1) == '"' && s.charAt(i + 2) == '"') {
                        closed = true;
                        i += 2;
                        break;
                    }
                    i++;
                }
                if (!closed) return "Line " + start + ": text block is never closed";
                continue;
            }
            if (c == '"' || c == '\'' || (c == '`' && lang.equals(Lang.JS))) {
                int start = line;
                char q = c;
                i++;
                boolean closed = false;
                while (i < n) {
                    char d = s.charAt(i);
                    if (d == '\\') {
                        i += 2;
                        continue;
                    }
                    if (d == '\n') {
                        if (q == '`') line++;
                        else break;
                    }
                    if (d == q) {
                        closed = true;
                        break;
                    }
                    i++;
                }
                if (!closed) return "Line " + start + ": string starting with " + q + " is never closed";
                continue;
            }
            if (c == '{' || c == '(' || c == '[') {
                stack.add(c);
                lines.add(line);
            } else if (c == '}' || c == ')' || c == ']') {
                char want = c == '}' ? '{' : c == ')' ? '(' : '[';
                if (stack.isEmpty()) return "Line " + line + ": unexpected '" + c + "'";
                char open = stack.remove(stack.size() - 1);
                int ol = lines.remove(lines.size() - 1);
                if (open != want) {
                    return "Line " + line + ": '" + c + "' does not match '" + open + "' opened on line " + ol;
                }
            }
        }
        if (!stack.isEmpty()) {
            return "Line " + lines.get(lines.size() - 1) + ": '" + stack.get(stack.size() - 1) + "' is never closed";
        }
        return null;
    }
}
