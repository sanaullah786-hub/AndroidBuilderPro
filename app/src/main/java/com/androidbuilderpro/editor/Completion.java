package com.androidbuilderpro.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Basic WORD completion: suggests identifiers already used in the document plus the language's keywords.
 * This is NOT a language server: it knows nothing about types, imports or members.
 */
public final class Completion {

    private static final Pattern WORD = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]{2,}");
    private static final int MAX_SCAN = 400000;

    private Completion() {
    }

    public static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /** The identifier prefix that ends at caret ("" if none). */
    public static String prefixAt(CharSequence s, int caret) {
        int i = Math.min(caret, s.length());
        int start = i;
        while (start > 0 && isWordChar(s.charAt(start - 1))) start--;
        return s.subSequence(start, i).toString();
    }

    /** Up to {@code max} completions for the identifier prefix before the caret (needs at least 2 typed characters). */
    public static List<String> suggest(String text, int caret, String lang, int max) {
        final String prefix = prefixAt(text, caret);
        List<String> out = new ArrayList<String>();
        if (prefix.length() < 2 || Character.isDigit(prefix.charAt(0))) return out;
        final Map<String, Integer> freq = new HashMap<String, Integer>();
        String scan = text.length() > MAX_SCAN ? text.substring(0, MAX_SCAN) : text;
        int wordStart = caret - prefix.length();
        Matcher m = WORD.matcher(scan);
        while (m.find()) {
            if (m.start() == wordStart) continue; // the word being typed
            String w = m.group();
            Integer c = freq.get(w);
            freq.put(w, c == null ? 1 : c + 1);
        }
        for (String k : Keywords.of(lang)) {
            if (k.length() >= 2 && !freq.containsKey(k)) freq.put(k, 0);
        }
        final String lower = prefix.toLowerCase(Locale.US);
        List<String> cands = new ArrayList<String>();
        for (String w : freq.keySet()) {
            if (w.length() > prefix.length() && w.toLowerCase(Locale.US).startsWith(lower)) cands.add(w);
        }
        Collections.sort(cands, new Comparator<String>() {
            public int compare(String a, String b) {
                boolean ea = a.startsWith(prefix), eb = b.startsWith(prefix);
                if (ea != eb) return ea ? -1 : 1;
                int fa = freq.get(a), fb = freq.get(b);
                if (fa != fb) return fb - fa;
                if (a.length() != b.length()) return a.length() - b.length();
                return a.compareTo(b);
            }
        });
        for (String c : cands) {
            if (out.size() >= max) break;
            out.add(c);
        }
        return out;
    }
}
