package com.androidbuilderpro.editor;

/** Strict JSON (RFC 8259) checker. Pure Java. Returns "Line L, column C: message" for the first error, or null. */
public final class JsonLint {

    private final String s;
    private int i;
    private int depth;

    private JsonLint(String s) {
        this.s = s;
    }

    public static String validate(String text) {
        if (text.trim().length() == 0) return null; // an empty file is not worth a warning while typing
        JsonLint p = new JsonLint(text);
        try {
            p.ws();
            p.value();
            p.ws();
            if (p.i < p.s.length()) throw p.err("Unexpected content after the JSON value");
            return null;
        } catch (JsonError e) {
            return e.getMessage();
        }
    }

    private static final class JsonError extends RuntimeException {
        JsonError(String m) {
            super(m);
        }
    }

    private JsonError err(String msg) {
        int line = 1, col = 1;
        for (int k = 0; k < Math.min(i, s.length()); k++) {
            if (s.charAt(k) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new JsonError("Line " + line + ", column " + col + ": " + msg);
    }

    private void ws() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\uFEFF') i++;
            else break;
        }
    }

    private char peek() {
        return i < s.length() ? s.charAt(i) : '\0';
    }

    private void value() {
        if (i >= s.length()) throw err("Unexpected end of file");
        if (++depth > 200) throw err("Nested too deeply");
        char c = s.charAt(i);
        if (c == '{') object();
        else if (c == '[') array();
        else if (c == '"') string();
        else if (c == '-' || (c >= '0' && c <= '9')) number();
        else if (s.startsWith("true", i)) i += 4;
        else if (s.startsWith("false", i)) i += 5;
        else if (s.startsWith("null", i)) i += 4;
        else throw err("Unexpected character '" + c + "'");
        depth--;
    }

    private void object() {
        i++;
        ws();
        if (peek() == '}') {
            i++;
            return;
        }
        while (true) {
            ws();
            if (peek() != '"') throw err("Expected a string key");
            string();
            ws();
            if (peek() != ':') throw err("Expected ':' after key");
            i++;
            ws();
            value();
            ws();
            char c = peek();
            if (c == ',') {
                i++;
                continue;
            }
            if (c == '}') {
                i++;
                return;
            }
            throw err(i >= s.length() ? "Unexpected end of file, '}' missing" : "Expected ',' or '}'");
        }
    }

    private void array() {
        i++;
        ws();
        if (peek() == ']') {
            i++;
            return;
        }
        while (true) {
            ws();
            value();
            ws();
            char c = peek();
            if (c == ',') {
                i++;
                continue;
            }
            if (c == ']') {
                i++;
                return;
            }
            throw err(i >= s.length() ? "Unexpected end of file, ']' missing" : "Expected ',' or ']'");
        }
    }

    private void string() {
        i++;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') {
                i++;
                return;
            }
            if (c < 0x20) throw err("Control character in string (use \\n)");
            if (c == '\\') {
                i++;
                char e = peek();
                if ("\"\\/bfnrt".indexOf(e) >= 0 && e != '\0') {
                    i++;
                } else if (e == 'u') {
                    for (int k = 1; k <= 4; k++) {
                        char h = i + k < s.length() ? s.charAt(i + k) : '\0';
                        if (Character.digit(h, 16) < 0) throw err("Invalid \\u escape");
                    }
                    i += 5;
                } else {
                    throw err("Invalid escape sequence");
                }
                continue;
            }
            i++;
        }
        throw err("String is never closed");
    }

    private void number() {
        if (peek() == '-') i++;
        if (peek() == '0') {
            i++;
        } else if (peek() >= '1' && peek() <= '9') {
            while (peek() >= '0' && peek() <= '9') i++;
        } else {
            throw err("Invalid number");
        }
        if (peek() == '.') {
            i++;
            if (!(peek() >= '0' && peek() <= '9')) throw err("Digits expected after '.'");
            while (peek() >= '0' && peek() <= '9') i++;
        }
        if (peek() == 'e' || peek() == 'E') {
            i++;
            if (peek() == '+' || peek() == '-') i++;
            if (!(peek() >= '0' && peek() <= '9')) throw err("Digits expected in exponent");
            while (peek() >= '0' && peek() <= '9') i++;
        }
    }
}
