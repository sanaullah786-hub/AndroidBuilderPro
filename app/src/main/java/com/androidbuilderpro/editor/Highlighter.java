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

    private static final String JAVA_KW = "abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|"
            + "else|enum|extends|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|package|"
            + "private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|"
            + "volatile|while|true|false|null|var";
    private static final String KT_KW = "as|break|class|continue|do|else|false|for|fun|if|in|interface|is|null|object|package|return|"
            + "super|this|throw|true|try|typealias|val|var|when|while|by|catch|constructor|finally|get|import|init|set|where|abstract|"
            + "annotation|companion|const|crossinline|data|enum|external|final|infix|inline|inner|internal|lateinit|noinline|open|"
            + "operator|out|override|private|protected|public|reified|sealed|suspend|tailrec|vararg";
    private static final String JS_KW = "break|case|catch|class|const|continue|debugger|default|delete|do|else|export|extends|finally|"
            + "for|function|if|import|in|instanceof|let|new|return|super|switch|this|throw|try|typeof|var|void|while|with|yield|"
            + "async|await|of|static|true|false|null|undefined";
    private static final String GRADLE_KW = "apply|plugin|android|dependencies|repositories|buildscript|allprojects|defaultConfig|"
            + "buildTypes|release|debug|compileOptions|include|classpath|implementation|api|def|task|if|else|true|false|null|"
            + "new|return|import|package|class|ext|project";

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
        Grammar markup = new Grammar("(<!--[\\s\\S]*?(?:-->|$))|(\"[^\"]*\"?|(?<==)'[^'\\n]*'?)"
                + "|(</?[\\w:.-]+|/?>|<\\?[\\w-]+|\\?>|<![\\w-]+)|([\\w:.-]+(?==))|(&\\w+;)",
                new int[]{COMMENT, STRING, TAG, ATTR, NUMBER});
        GRAMMARS.put(Lang.XML, markup);
        GRAMMARS.put(Lang.HTML, markup);
    }

    private Highlighter() {
    }

    public static void apply(Editable e, String lang, boolean dark) {
        Span[] old = e.getSpans(0, e.length(), Span.class);
        for (Span s : old) e.removeSpan(s);
        Grammar g = GRAMMARS.get(lang);
        if (g == null || e.length() == 0) return;
        String s = e.length() > MAX_CHARS ? e.subSequence(0, MAX_CHARS).toString() : e.toString();
        int[] pal = dark ? DARK : LIGHT;
        Matcher m = g.pattern.matcher(s);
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
