package com.androidbuilderpro.editor;

import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regex based syntax highlighting using colour spans on an Editable. */
public final class Highlighter {

    static final int COMMENT = 0, STRING = 1, KEYWORD = 2, NUMBER = 3, SPECIAL = 4, TYPE = 5, ATTR = 6, TAG = 7;
    private static final int MAX_CHARS = 200000;

    /** Marker subclass so we only remove our own spans. */
    public static final class Span extends ForegroundColorSpan {
        Span(int c) {
            super(c);
        }
    }

    private static final class Grammar {
        final Pattern pattern;
        final int[] kinds;

        Grammar(String regex, int[] kinds) {
            this.pattern = Pattern.compile(regex);
            this.kinds = kinds;
        }
    }

    private static final int[] DARK = {0xFF6B7BA8, 0xFFC3E88D, 0xFFFFCB6B, 0xFFF78C6C, 0xFFC792EA, 0xFF82AAFF, 0xFFC792EA, 0xFFF07178};
    private static final int[] LIGHT = {0xFF7B86A8, 0xFF2E7D32, 0xFFB45309, 0xFFC2410C, 0xFF7C3AED, 0xFF1D4ED8, 0xFF6D28D9, 0xFFC62828};

    private static final Map<String, Grammar> GRAMMARS = new HashMap<String, Grammar>();

    private static final String JAVA_KW = Keywords.JAVA;
    private static final String KT_KW = Keywords.KOTLIN;
    private static final String JS_KW = Keywords.JS;
    private static final String GRADLE_KW = Keywords.GRADLE;

    static {
        String cmt = "(//[^\\n]*|/\\*[\\s\\S]*?(?:\\*/|$))";
        String str = "(\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?)";
        String num = "(\\b(?:0[xX][0-9a-fA-F]+|\\d+(?:\\.\\d+)?)[fFlLdD]?\\b)";
        String type = "(\\b[A-Z][A-Za-z0-9_]*\\b)";
        int[] c = {COMMENT, STRING, SPECIAL, KEYWORD, NUMBER, TYPE};
        GRAMMARS.put(Lang.JAVA, new Grammar(cmt + "|" + str + "|(@\\w+)|(\\b(?:" + JAVA_KW + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.KOTLIN, new Grammar(cmt + "|(\"\"\"[\\s\\S]*?(?:\"\"\"|$)|\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?)"
                + "|(@\\w+)|(\\b(?:" + KT_KW + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.GRADLE, new Grammar(cmt + "|" + str + "|(@\\w+)|(\\b(?:" + GRADLE_KW + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.JS, new Grammar(cmt + "|(\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?|`(?:\\\\[\\s\\S]|[^`\\\\])*`?)"
                + "|(\\b(?:document|window|console|Math|JSON|Object|Array|Promise)\\b)|(\\b(?:" + JS_KW + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.CSS, new Grammar("(/\\*[\\s\\S]*?(?:\\*/|$))|" + str + "|(@[\\w-]+)"
                + "|(#[0-9a-fA-F]{3,8}\\b|\\b\\d+(?:\\.\\d+)?(?:px|em|rem|%|vh|vw|s|ms|deg|pt)?)"
                + "|([a-zA-Z-]+(?=\\s*:))|([.#][a-zA-Z_][\\w-]*)",
                new int[]{COMMENT, STRING, SPECIAL, NUMBER, ATTR, TYPE}));
        String cStr = "(\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?)";
        GRAMMARS.put(Lang.C, new Grammar(cmt + "|" + cStr + "|((?m:^)[ \\t]*#\\s*\\w+)|(\\b(?:" + Keywords.C + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.CPP, new Grammar(cmt + "|" + cStr + "|((?m:^)[ \\t]*#\\s*\\w+)|(\\b(?:" + Keywords.CPP + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.PYTHON, new Grammar("(#[^\\n]*)|(\"\"\"[\\s\\S]*?(?:\"\"\"|$)|'''[\\s\\S]*?(?:'''|$)|\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?)"
                + "|(@\\w+)|(\\b(?:" + Keywords.PYTHON + ")\\b)|" + num + "|" + type, c));
        GRAMMARS.put(Lang.JSON, new Grammar("(\"(?:\\\\.|[^\"\\\\\\n])*\"(?=\\s*:))|(\"(?:\\\\.|[^\"\\\\\\n])*\"?)"
                + "|(\\b(?:true|false|null)\\b)|(-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b)",
                new int[]{ATTR, STRING, KEYWORD, NUMBER}));
        Grammar markup = new Grammar("(<!--[\\s\\S]*?(?:-->|$))|(\"[^\"]*\"?|(?<==)'[^'\\n]*'?)"
                + "|(</?[\\w:.-]+|/?>|<\\?[\\w-]+|\\?>|<![\\w-]+)|([\\w:.-]+(?==))|(&\\w+;)",
                new int[]{COMMENT, STRING, TAG, ATTR, NUMBER});
        GRAMMARS.put(Lang.XML, markup);
        GRAMMARS.put(Lang.HTML, markup);
    }

    private Highlighter() {
    }

    /** Documents up to this many characters are highlighted completely; bigger ones only around the visible part. */
    public static final int FULL_LIMIT = 80000;
    private static final int MARGIN = 15000;

    /** Window [from,to) around the visible characters, snapped to line boundaries. Pure, so it is unit tested. */
    public static int[] windowFor(CharSequence s, int firstVisible, int lastVisible) {
        int n = s.length();
        int from = Math.max(0, Math.min(firstVisible, n) - MARGIN);
        int to = Math.min(n, Math.max(lastVisible, firstVisible) + MARGIN);
        while (from > 0 && s.charAt(from - 1) != '\n') from--;
        while (to < n && s.charAt(to) != '\n') to++;
        return new int[]{from, to};
    }

    /** Full highlight for small documents; for large ones only the start of the document. */
    public static void apply(Editable e, String lang, boolean dark) {
        if (e.length() <= FULL_LIMIT) applyRange(e, lang, dark, 0, e.length());
        else applyVisible(e, lang, dark, 0, 0);
    }

    /**
     * Highlights only the window around the visible characters (incremental highlighting for large files).
     * A block comment or string that starts before the window may be coloured wrongly until you scroll to its start.
     */
    public static void applyVisible(Editable e, String lang, boolean dark, int firstVisible, int lastVisible) {
        if (e.length() <= FULL_LIMIT) {
            applyRange(e, lang, dark, 0, e.length());
            return;
        }
        int[] w = windowFor(e, firstVisible, lastVisible);
        clearOutside(e, w[0], w[1]);
        applyRange(e, lang, dark, w[0], w[1]);
    }

    private static void clearOutside(Editable e, int from, int to) {
        for (Span s : e.getSpans(0, e.length(), Span.class)) {
            if (e.getSpanEnd(s) <= from || e.getSpanStart(s) >= to) e.removeSpan(s);
        }
    }

    static void applyRange(Editable e, String lang, boolean dark, int from, int to) {
        for (Span s : e.getSpans(from, to, Span.class)) e.removeSpan(s);
        Grammar g = GRAMMARS.get(lang);
        if (g == null || e.length() == 0 || from >= to) return;
        String s = e.toString();
        int[] pal = dark ? DARK : LIGHT;
        Matcher m = g.pattern.matcher(s);
        m.region(from, to);
        m.useTransparentBounds(true);
        m.useAnchoringBounds(false);
        while (m.find()) {
            for (int i = 1; i <= m.groupCount() && i <= g.kinds.length; i++) {
                if (m.start(i) >= 0) {
                    if (m.end(i) > m.start(i)) {
                        e.setSpan(new Span(pal[g.kinds[i - 1]]), m.start(i), m.end(i), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    break;
                }
            }
        }
    }
}
