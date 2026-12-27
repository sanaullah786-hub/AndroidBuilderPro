package com.androidbuilderpro.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Re-indents source code. Brace languages by nesting depth; XML/HTML by element depth. */
public final class CodeFormatter {

    private static final Set<String> VOID = new HashSet<String>(Arrays.asList(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"));
    private static final Pattern TOKEN = Pattern.compile("<!--[\\s\\S]*?-->|<!\\[CDATA\\[[\\s\\S]*?\\]\\]>|<[^>]+>|[^<]+");

    private CodeFormatter() {
    }

    public static String format(String lang, String src, int tab) {
        if (tab < 1) tab = 4;
        String s = src.replace("\r\n", "\n").replace('\r', '\n');
        String out;
        if (lang.equals(Lang.XML) || lang.equals(Lang.HTML)) out = markup(s, tab, lang.equals(Lang.HTML));
        else if (lang.equals(Lang.JAVA) || lang.equals(Lang.KOTLIN) || lang.equals(Lang.JS) || lang.equals(Lang.CSS)
                || lang.equals(Lang.GRADLE)) out = braces(s, tab);
        else out = trimTrailing(s);
        out = out.replaceAll("\\s+$", "");
        return out + "\n";
    }

    private static String spaces(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(' ');
        return b.toString();
    }

    private static String trimTrailing(String s) {
        StringBuilder b = new StringBuilder();
        for (String line : s.split("\n", -1)) {
            int e = line.length();
            while (e > 0 && (line.charAt(e - 1) == ' ' || line.charAt(e - 1) == '\t')) e--;
            b.append(line, 0, e).append('\n');
        }
        return b.toString().replaceAll("\n+$", "\n");
    }

    // ---------------------------------------------------------------- braces

    private static String braces(String s, int tab) {
        String[] lines = s.split("\n", -1);
        StringBuilder out = new StringBuilder();
        int depth = 0;
        boolean inBlock = false;
        int blanks = 0;
        for (String raw : lines) {
            String t = raw.trim();
            if (t.length() == 0) {
                blanks++;
                if (blanks <= 1) out.append('\n');
                continue;
            }
            blanks = 0;
            int lead = 0;
            if (!inBlock) {
                while (lead < t.length() && (t.charAt(lead) == '}' || t.charAt(lead) == ')' || t.charAt(lead) == ']')) lead++;
            }
            int indent = Math.max(0, depth - lead);
            if (inBlock && t.startsWith("*")) out.append(spaces(indent * tab + 1)).append(t).append('\n');
            else out.append(spaces(indent * tab)).append(t).append('\n');
            // update depth by scanning the line (skip strings and comments)
            char quote = 0;
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                char n = i + 1 < t.length() ? t.charAt(i + 1) : 0;
                if (inBlock) {
                    if (c == '*' && n == '/') {
                        inBlock = false;
                        i++;
                    }
                    continue;
                }
                if (quote != 0) {
                    if (c == '\\') i++;
                    else if (c == quote) quote = 0;
                    continue;
                }
                if (c == '/' && n == '/') break;
                if (c == '/' && n == '*') {
                    inBlock = true;
                    i++;
                    continue;
                }
                if (c == '"' || c == '\'' || c == '`') {
                    quote = c;
                    continue;
                }
                if (c == '{' || c == '(' || c == '[') depth++;
                else if (c == '}' || c == ')' || c == ']') depth--;
            }
            if (depth < 0) depth = 0;
        }
        return out.toString().replaceAll("\n{3,}", "\n\n");
    }

    // ---------------------------------------------------------------- markup

    private static String tagName(String tok) {
        Matcher m = Pattern.compile("^</?\\s*([\\w:.-]+)").matcher(tok);
        return m.find() ? m.group(1) : "";
    }

    private static String markup(String s, int tab, boolean html) {
        List<String> toks = new ArrayList<String>();
        Matcher m = TOKEN.matcher(s);
        int rawFrom = -1;
        int pos = 0;
        // tokenise, keeping <script>/<style> bodies as one raw token
        while (pos < s.length() && m.find(pos)) {
            String tok = m.group();
            toks.add(tok);
            pos = m.end();
            if (html && tok.matches("(?i)<(script|style)(\\s[^>]*)?>")) {
                String name = tagName(tok).toLowerCase(Locale.US);
                int close = s.toLowerCase(Locale.US).indexOf("</" + name, pos);
                if (close >= 0) {
                    toks.add("\u0000RAW" + name + "\u0000" + s.substring(pos, close));
                    pos = close;
                }
            }
        }
        StringBuilder out = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < toks.size(); i++) {
            String tok = toks.get(i);
            if (tok.startsWith("\u0000RAW")) {
                int z = tok.indexOf('\u0000', 1);
                String kind = tok.substring(4, z);
                String body = tok.substring(z + 1).trim();
                if (body.length() > 0) {
                    String f = braces(body, tab);
                    for (String line : f.split("\n", -1)) {
                        if (line.length() == 0) continue;
                        out.append(spaces((depth) * tab)).append(line).append('\n');
                    }
                }
                continue;
            }
            if (!tok.startsWith("<")) {
                String txt = tok.trim().replaceAll("\\s+", " ");
                if (txt.length() > 0) out.append(spaces(depth * tab)).append(txt).append('\n');
                continue;
            }
            if (tok.startsWith("<!--") || tok.startsWith("<![CDATA[") || tok.startsWith("<?") || tok.startsWith("<!")) {
                out.append(spaces(depth * tab)).append(tok.trim()).append('\n');
                continue;
            }
            String name = tagName(tok);
            boolean closing = tok.startsWith("</");
            boolean selfClose = tok.endsWith("/>") || (html && VOID.contains(name.toLowerCase(Locale.US)));
            if (closing) {
                depth = Math.max(0, depth - 1);
                out.append(spaces(depth * tab)).append(tok.trim()).append('\n');
            } else if (selfClose) {
                out.append(spaces(depth * tab)).append(tok.trim()).append('\n');
            } else {
                // <a>text</a> on one line
                if (i + 2 < toks.size() && !toks.get(i + 1).startsWith("<") && !toks.get(i + 1).startsWith("\u0000")
                        && toks.get(i + 2).startsWith("</")
                        && tagName(toks.get(i + 2)).equals(name)) {
                    String inner = toks.get(i + 1).trim().replaceAll("\\s+", " ");
                    if (inner.length() < 90) {
                        out.append(spaces(depth * tab)).append(tok.trim()).append(inner).append(toks.get(i + 2).trim()).append('\n');
                        i += 2;
                        continue;
                    }
                }
                out.append(spaces(depth * tab)).append(tok.trim()).append('\n');
                depth++;
            }
        }
        return out.toString();
    }
}
