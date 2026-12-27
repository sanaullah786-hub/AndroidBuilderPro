package com.androidbuilderpro.editor;

import static org.junit.Assert.*;

import java.io.File;
import java.util.List;

import org.junit.Test;

public class EditorToolsTest {

    // ---- Lang
    @Test public void langMapping() {
        assertEquals(Lang.PYTHON, Lang.ofExt("py"));
        assertEquals(Lang.C, Lang.ofExt("c"));
        assertEquals(Lang.CPP, Lang.ofExt("h")); // headers are ambiguous; the C++ grammar is a superset
        assertEquals(Lang.CPP, Lang.ofExt("cpp"));
        assertEquals(Lang.CPP, Lang.ofExt("hpp"));
        assertEquals(Lang.JSON, Lang.ofExt("json"));
        assertEquals(Lang.JAVA, Lang.ofExt("java"));
        assertEquals(Lang.PLAIN, Lang.ofExt("zzz"));
    }

    // ---- JsonLint
    @Test public void jsonValid() {
        assertNull(JsonLint.validate("{\"a\": [1, 2.5, -3e2, true, false, null, \"x\\n\"], \"b\": {}}"));
        assertNull(JsonLint.validate("[]"));
    }

    @Test public void jsonErrorsHavePosition() {
        String e = JsonLint.validate("{\n  \"a\": 1,\n  \"b\": }\n");
        assertNotNull(e);
        assertTrue(e, e.startsWith("Line 3"));
        assertNotNull(JsonLint.validate("{\"a\": 1,}"));
        assertNotNull(JsonLint.validate("{\"a\": 1"));
        assertNotNull(JsonLint.validate("{'a': 1}"));
        assertNotNull(JsonLint.validate("[1 2]"));
        assertNotNull(JsonLint.validate("{\"a\": 1} x"));
    }

    // ---- BracketMatcher
    @Test public void bracketMatchBasic() {
        String s = "foo(a[1], {b})";
        int[] m = BracketMatcher.findMatch(s, 4, Lang.JAVA); // caret after '('
        assertNotNull(m);
        assertEquals(3, m[0]);
        assertEquals(13, m[1]);
        int[] back = BracketMatcher.findMatch(s, 14, Lang.JAVA); // caret after ')'
        assertNotNull(back);
        assertEquals(13, back[0]);
        assertEquals(3, back[1]);
    }

    @Test public void bracketIgnoresStringsAndComments() {
        String s = "f(\")\" /* ) */ // )\n)";
        int[] m = BracketMatcher.findMatch(s, 2, Lang.JAVA);
        assertNotNull(m);
        assertEquals(1, m[0]);
        assertEquals(s.length() - 1, m[1]);
    }

    @Test public void bracketPythonHashComment() {
        String s = "x = (1 # )\n)";
        int[] m = BracketMatcher.findMatch(s, 5, Lang.PYTHON);
        assertNotNull(m);
        assertEquals(s.length() - 1, m[1]);
    }

    @Test public void bracketUnmatchedIsNull() {
        assertNull(BracketMatcher.findMatch("(a", 1, Lang.JAVA));
        assertNull(BracketMatcher.findMatch("abc", 1, Lang.JAVA));
    }

    // ---- Completion
    @Test public void completionSuggestsFileWords() {
        String t = "int counterValue = 1;\nint counterTotal = 2;\ncou";
        assertEquals("cou", Completion.prefixAt(t, t.length()));
        List<String> r = Completion.suggest(t, t.length(), Lang.JAVA, 8);
        assertTrue(r.toString(), r.contains("counterValue"));
        assertTrue(r.contains("counterTotal"));
        assertFalse(r.contains("cou"));
    }

    @Test public void completionNeedsTwoChars() {
        assertTrue(Completion.suggest("hello h", 7, Lang.JAVA, 8).isEmpty());
    }

    // ---- TextCodec
    @Test public void codecPlainUtf8() throws Exception {
        TextCodec.Decoded d = TextCodec.decode("héllo\nworld\n".getBytes("UTF-8"));
        assertEquals("héllo\nworld\n", d.text);
        assertEquals("UTF-8", d.format.charset);
        assertFalse(d.format.bom);
        assertEquals("\n", d.format.eol);
    }

    @Test public void codecCrlfRoundTrip() throws Exception {
        byte[] src = "a\r\nb\r\n".getBytes("UTF-8");
        TextCodec.Decoded d = TextCodec.decode(src);
        assertEquals("a\nb\n", d.text);
        assertEquals("\r\n", d.format.eol);
        assertArrayEquals(src, TextCodec.encode(d.text, d.format));
    }

    @Test public void codecBomPreserved() throws Exception {
        byte[] src = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'h', 'i'};
        TextCodec.Decoded d = TextCodec.decode(src);
        assertEquals("hi", d.text);
        assertTrue(d.format.bom);
        assertArrayEquals(src, TextCodec.encode(d.text, d.format));
    }

    @Test public void codecUtf16() throws Exception {
        byte[] src = new byte[]{(byte) 0xFF, (byte) 0xFE, 'h', 0, 'i', 0};
        TextCodec.Decoded d = TextCodec.decode(src);
        assertEquals("hi", d.text);
        assertEquals("UTF-16LE", d.format.charset);
        assertArrayEquals(src, TextCodec.encode(d.text, d.format));
    }

    @Test public void codecLatinFallbackAndEncodeCheck() throws Exception {
        byte[] src = new byte[]{'c', 'a', 'f', (byte) 0xE9}; // invalid UTF-8, valid windows-1252
        TextCodec.Decoded d = TextCodec.decode(src);
        assertEquals("café", d.text);
        assertEquals("windows-1252", d.format.charset);
        assertArrayEquals(src, TextCodec.encode(d.text, d.format));
        assertTrue(TextCodec.canEncode("café", d.format));
        assertFalse(TextCodec.canEncode("日本", d.format));
    }

    @Test public void codecMixedEolFlagged() throws Exception {
        assertTrue(TextCodec.decode("a\r\nb\nc\n".getBytes("UTF-8")).format.mixedEol);
    }

    @Test public void codecBinaryDetected() {
        assertTrue(TextCodec.looksBinary(new byte[]{'a', 0, 'b', 0, 1, 2, 3}));
        assertFalse(TextCodec.looksBinary("plain text".getBytes()));
    }

    // ---- Highlighter windowing
    @Test public void windowSnapsToLines() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20000; i++) sb.append("line ").append(i).append('\n');
        String s = sb.toString();
        int[] w = Highlighter.windowFor(s, 100000, 101000);
        assertTrue(w[0] <= 100000 - 15000 + 0 || w[0] == 0 || s.charAt(w[0] - 1) == '\n');
        assertTrue(w[0] == 0 || s.charAt(w[0] - 1) == '\n');
        assertTrue(w[1] == s.length() || s.charAt(w[1]) == '\n');
        assertTrue(w[0] < 100000 && w[1] > 101000);
        int[] all = Highlighter.windowFor("abc", 0, 3);
        assertEquals(0, all[0]);
        assertEquals(3, all[1]);
    }
}
