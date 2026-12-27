package com.androidbuilderpro.editor;

/**
 * Finds the bracket that matches the one next to the caret. Brackets inside strings and comments are ignored
 * (heuristically, scanning at most {@link #WINDOW} characters around the caret). Pure Java.
 */
public final class BracketMatcher {

    public static final int WINDOW = 30000;
    private static final String OPEN = "([{";
    private static final String CLOSE = ")]}";

    private BracketMatcher() {
    }

    /** Returns {positionOfOneBracket, positionOfItsPartner} or null. Checks the char before the caret first, then after. */
    public static int[] findMatch(CharSequence s, int caret, String lang) {
        if (Lang.HTML.equals(lang) || Lang.XML.equals(lang) || Lang.PLAIN.equals(lang)) return null;
        int n = s.length();
        for (int p = caret - 1; p <= caret; p++) {
            if (p < 0 || p >= n) continue;
            char c = s.charAt(p);
            int o = OPEN.indexOf(c), cl = CLOSE.indexOf(c);
            if (o < 0 && cl < 0) continue;
            int from = Math.max(0, p - WINDOW);
            int to = Math.min(n, p + WINDOW);
            // start the scan at a line start so the string/comment state is as right as possible
            while (from > 0 && s.charAt(from - 1) != '\n') from--;
            boolean[] ignore = ignoreMask(s, from, to, lang);
            if (ignore[p - from]) continue;
            int match = o >= 0 ? forward(s, p, to, from, ignore, c, CLOSE.charAt(o)) : backward(s, p, from, ignore, c, OPEN.charAt(cl));
            if (match >= 0) return new int[]{p, match};
            return null;
        }
        return null;
    }

    private static int forward(CharSequence s, int p, int to, int from, boolean[] ignore, char open, char close) {
        int depth = 0;
        for (int i = p; i < to; i++) {
            if (ignore[i - from]) continue;
            char c = s.charAt(i);
            if (c == open) depth++;
            else if (c == close && --depth == 0) return i;
        }
        return -1;
    }

    private static int backward(CharSequence s, int p, int from, boolean[] ignore, char close, char open) {
        int depth = 0;
        for (int i = p; i >= from; i--) {
            if (ignore[i - from]) continue;
            char c = s.charAt(i);
            if (c == close) depth++;
            else if (c == open && --depth == 0) return i;
        }
        return -1;
    }

    /** true for every char that is inside a string, char literal or comment. */
    static boolean[] ignoreMask(CharSequence s, int from, int to, String lang) {
        boolean[] m = new boolean[to - from];
        boolean hash = Lang.PYTHON.equals(lang);
        boolean slashes = !hash;
        int i = from;
        while (i < to) {
            char c = s.charAt(i);
            char nx = i + 1 < to ? s.charAt(i + 1) : '\0';
            if (slashes && c == '/' && nx == '/' || hash && c == '#') {
                while (i < to && s.charAt(i) != '\n') m[i++ - from] = true;
            } else if (slashes && c == '/' && nx == '*') {
                m[i - from] = true;
                m[i + 1 - from] = true;
                i += 2;
                while (i < to && !(s.charAt(i) == '*' && i + 1 < to && s.charAt(i + 1) == '/')) m[i++ - from] = true;
                if (i < to) {
                    m[i - from] = true;
                    if (i + 1 < to) m[i + 1 - from] = true;
                    i += 2;
                }
            } else if (c == '"' || c == '\'' || (c == '`' && Lang.JS.equals(lang))) {
                char q = c;
                m[i++ - from] = true;
                while (i < to) {
                    char d = s.charAt(i);
                    m[i - from] = true;
                    if (d == '\\' && i + 1 < to) {
                        m[i + 1 - from] = true;
                        i += 2;
                        continue;
                    }
                    i++;
                    if (d == q || (d == '\n' && q != '`')) break;
                }
            } else {
                i++;
            }
        }
        return m;
    }
}
