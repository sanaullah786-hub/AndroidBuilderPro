package com.androidbuilderpro.security;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds credentials before a project leaves the device (cloud build uploads) and redacts them from log text.
 * Pure Java so it can be unit tested on the JVM. Findings never contain the secret itself, only a kind and a place.
 */
public final class SecretScanner {

    public static final class Finding {
        public final String path;
        public final int line; // 1-based, 0 for whole-file findings
        public final String kind;

        Finding(String path, int line, String kind) {
            this.path = path;
            this.line = line;
            this.kind = kind;
        }

        @Override
        public String toString() {
            return path + (line > 0 ? ":" + line : "") + "  (" + kind + ")";
        }
    }

    private static final class Rule {
        final String kind;
        final Pattern p;

        Rule(String kind, String regex) {
            this.kind = kind;
            this.p = Pattern.compile(regex);
        }
    }

    /** Token formats with a distinctive prefix: safe to flag in any text file. */
    private static final Rule[] TOKEN_RULES = {
            new Rule("GitHub token", "\\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{30,}\\b"),
            new Rule("GitHub fine-grained token", "\\bgithub_pat_[A-Za-z0-9_]{20,}\\b"),
            new Rule("Anthropic API key", "\\bsk-ant-[A-Za-z0-9_-]{20,}"),
            new Rule("OpenAI-style API key", "\\bsk-(?:proj-)?[A-Za-z0-9_-]{32,}"),
            new Rule("Google API key", "\\bAIza[0-9A-Za-z_-]{35}\\b"),
            new Rule("AWS access key id", "\\bAKIA[0-9A-Z]{16}\\b"),
            new Rule("Slack token", "\\bxox[abprs]-[A-Za-z0-9-]{10,}"),
            new Rule("Private key block", "-----BEGIN (?:RSA |EC |DSA |OPENSSH |ENCRYPTED |PGP )?PRIVATE KEY"),
    };

    /** password=... style assignments, only checked in config-like files to limit false positives. */
    private static final Pattern ASSIGN = Pattern.compile(
            "(?i)\\b(storePassword|keyPassword|password|passwd|secret|api[_-]?key|access[_-]?token|auth[_-]?token)\\b"
                    + "\\s*[=:]\\s*[\"']?([^\\s\"',;]{6,})");

    private static final String[] CONFIG_EXT = {"properties", "gradle", "env", "json", "yml", "yaml", "xml", "cfg", "ini", "toml"};
    private static final String[] SECRET_FILE_EXT = {"jks", "keystore", "p12", "pfx", "pem", "key", "p8", "cer", "der", "crt"};
    private static final String[] SECRET_FILE_NAME = {".env", "local.properties", "keystore.properties", "signing.properties",
            "id_rsa", "id_dsa", "id_ecdsa", "id_ed25519", "credentials.json", "secrets.json", ".npmrc", ".netrc"};

    private static final long MAX_SCAN_BYTES = 1024 * 1024;

    private SecretScanner() {
    }

    /** True for files that are credentials by nature (keystores, private keys, env files). */
    public static boolean isSecretFile(String relPath) {
        String n = relPath.toLowerCase(Locale.US);
        int slash = n.lastIndexOf('/');
        String name = slash >= 0 ? n.substring(slash + 1) : n;
        for (String s : SECRET_FILE_NAME) if (name.equals(s)) return true;
        if (name.startsWith(".env.")) return true;
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String ext = name.substring(dot + 1);
            for (String s : SECRET_FILE_EXT) if (ext.equals(s)) return true;
        }
        return false;
    }

    private static boolean looksLikePlaceholder(String v) {
        String l = v.toLowerCase(Locale.US);
        return l.startsWith("${") || l.startsWith("$") || l.startsWith("<") || l.startsWith("@") || l.contains("your")
                || l.contains("xxxx") || l.contains("changeme") || l.contains("example") || l.contains("placeholder")
                || l.equals("password") || l.startsWith("system.getenv") || l.startsWith("getenv") || l.startsWith("project.")
                || l.startsWith("findproperty") || l.startsWith("keystoreproperties") || l.startsWith("props") || l.endsWith("(")
                || l.startsWith("string/") || l.startsWith("@string");
    }

    private static boolean isConfigFile(String relPath) {
        String n = relPath.toLowerCase(Locale.US);
        int dot = n.lastIndexOf('.');
        String ext = dot >= 0 ? n.substring(dot + 1) : n.substring(n.lastIndexOf('/') + 1);
        for (String c : CONFIG_EXT) if (c.equals(ext)) return true;
        return false;
    }

    /** Returns the kind of secret found in one line of text, or null. */
    public static String scanLine(String line, boolean configFile) {
        for (Rule r : TOKEN_RULES) if (r.p.matcher(line).find()) return r.kind;
        if (configFile) {
            Matcher m = ASSIGN.matcher(line);
            while (m.find()) {
                if (!looksLikePlaceholder(m.group(2))) return "hard-coded " + m.group(1).toLowerCase(Locale.US);
            }
        }
        return null;
    }

    /** Scans the given files (relative paths resolved against root). Binary and large files are skipped. */
    public static List<Finding> scan(File root, List<File> files) {
        List<Finding> out = new ArrayList<Finding>();
        String base = root.getAbsolutePath();
        for (File f : files) {
            String rel = f.getAbsolutePath().substring(base.length() + 1).replace(File.separatorChar, '/');
            if (isSecretFile(rel)) {
                out.add(new Finding(rel, 0, "credential file"));
                continue;
            }
            if (f.length() > MAX_SCAN_BYTES || f.length() == 0) continue;
            String text;
            try {
                text = read(f);
            } catch (IOException e) {
                continue;
            }
            if (text == null) continue; // binary
            boolean cfg = isConfigFile(rel);
            String[] lines = text.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String kind = scanLine(lines[i], cfg);
                if (kind != null) out.add(new Finding(rel, i + 1, kind));
            }
        }
        return out;
    }

    private static String read(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[(int) f.length()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            for (int i = 0; i < Math.min(n, 4096); i++) if (b[i] == 0) return null;
            return new String(b, 0, n, "UTF-8");
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }

    /** Replaces every recognisable credential in free text with a marker. Used by the logger. */
    public static String redact(String s) {
        if (s == null) return null;
        String r = s;
        for (Rule rule : TOKEN_RULES) r = rule.p.matcher(r).replaceAll("[REDACTED " + rule.kind + "]");
        r = Pattern.compile("(?i)(authorization\\s*[:=]\\s*(?:bearer|token|basic)\\s+)[^\\s\"']+").matcher(r).replaceAll("$1[REDACTED]");
        r = Pattern.compile("(?i)((?:x-api-key|api[_-]?key|access[_-]?token|auth[_-]?token|token|secret|passwd|password)\\s*[=:]\\s*[\"']?)[^\\s\"',;&]{6,}").matcher(r).replaceAll("$1[REDACTED]");
        return r;
    }
}
