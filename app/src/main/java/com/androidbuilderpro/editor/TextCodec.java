package com.androidbuilderpro.editor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;

/**
 * Detects a text file's encoding (BOM, valid UTF-8, else Windows-1252) and line endings, so a file can be edited with
 * "\n" and written back exactly the way it came (same charset, BOM and CRLF/LF/CR). Pure Java.
 */
public final class TextCodec {

    public static final class Format {
        public final String charset; // "UTF-8", "UTF-16LE", "UTF-16BE", "windows-1252"
        public final boolean bom;
        public final String eol; // "\n", "\r\n" or "\r"
        public final boolean mixedEol;

        public Format(String charset, boolean bom, String eol, boolean mixedEol) {
            this.charset = charset;
            this.bom = bom;
            this.eol = eol;
            this.mixedEol = mixedEol;
        }

        public static Format defaults() {
            return new Format("UTF-8", false, "\n", false);
        }

        public String label() {
            String cs = charset.equals("windows-1252") ? "ANSI (Windows-1252)" : charset;
            String e = eol.equals("\r\n") ? "CRLF" : eol.equals("\r") ? "CR" : "LF";
            return cs + (bom ? " BOM" : "") + " · " + e + (mixedEol ? " (mixed)" : "");
        }
    }

    public static final class Decoded {
        /** Text with every line ending normalised to "\n". */
        public final String text;
        public final Format format;

        Decoded(String text, Format format) {
            this.text = text;
            this.format = format;
        }
    }

    private TextCodec() {
    }

    /** True if the bytes look like a binary (non-text) file. UTF-16 text is not binary. */
    public static boolean looksBinary(byte[] b) {
        if (hasUtf16Bom(b)) return false;
        int n = Math.min(b.length, 4096);
        for (int i = 0; i < n; i++) if (b[i] == 0) return true;
        return false;
    }

    private static boolean hasUtf16Bom(byte[] b) {
        return b.length >= 2 && ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE || (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF);
    }

    public static Decoded decode(byte[] b) throws IOException {
        if (looksBinary(b)) throw new IOException("This looks like a binary file and cannot be opened as text.");
        String cs;
        int skip = 0;
        boolean bom = false;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) {
            cs = "UTF-8";
            skip = 3;
            bom = true;
        } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
            cs = "UTF-16LE";
            skip = 2;
            bom = true;
        } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
            cs = "UTF-16BE";
            skip = 2;
            bom = true;
        } else if (isValidUtf8(b)) {
            cs = "UTF-8";
        } else {
            cs = "windows-1252";
        }
        String raw = new String(b, skip, b.length - skip, Charset.forName(cs));
        int crlf = 0, lf = 0, cr = 0;
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\r') {
                if (i + 1 < raw.length() && raw.charAt(i + 1) == '\n') {
                    crlf++;
                    i++;
                } else {
                    cr++;
                }
                sb.append('\n');
            } else {
                if (c == '\n') lf++;
                sb.append(c);
            }
        }
        String eol = "\n";
        int max = lf;
        if (crlf > max) {
            eol = "\r\n";
            max = crlf;
        }
        if (cr > max) eol = "\r";
        int kinds = (crlf > 0 ? 1 : 0) + (lf > 0 ? 1 : 0) + (cr > 0 ? 1 : 0);
        return new Decoded(sb.toString(), new Format(cs, bom, eol, kinds > 1));
    }

    public static byte[] encode(String text, Format f) {
        String t = f.eol.equals("\n") ? text : text.replace("\n", f.eol);
        byte[] body;
        try {
            body = t.getBytes(f.charset);
        } catch (java.io.UnsupportedEncodingException e) {
            body = t.getBytes(Charset.forName("UTF-8"));
        }
        if (!f.bom) return body;
        byte[] mark = f.charset.equals("UTF-8") ? new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}
                : f.charset.equals("UTF-16LE") ? new byte[]{(byte) 0xFF, (byte) 0xFE} : new byte[]{(byte) 0xFE, (byte) 0xFF};
        byte[] out = new byte[mark.length + body.length];
        System.arraycopy(mark, 0, out, 0, mark.length);
        System.arraycopy(body, 0, out, mark.length, body.length);
        return out;
    }

    /** True if every character of the text survives the round trip in the file's charset (windows-1252 cannot hold all of Unicode). */
    public static boolean canEncode(String text, Format f) {
        return Charset.forName(f.charset).newEncoder().canEncode(text);
    }

    static boolean isValidUtf8(byte[] b) {
        try {
            Charset.forName("UTF-8").newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }
}
