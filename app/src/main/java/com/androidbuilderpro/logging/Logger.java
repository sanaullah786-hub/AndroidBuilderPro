package com.androidbuilderpro.logging;

import com.androidbuilderpro.security.SecretScanner;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Structured, size-bounded file logger. Every message is passed through {@link SecretScanner#redact} first, so tokens
 * and API keys cannot reach the log even by accident. Format: "time LEVEL tag: message".
 */
public final class Logger {

    public static final int D = 0, I = 1, W = 2, E = 3;
    private static final String[] NAMES = {"D", "I", "W", "E"};
    private static final long MAX_BYTES = 256 * 1024;

    private static File dir;
    private static boolean mirrorToLogcat;
    private static int minLevel = D;

    private Logger() {
    }

    /** Call once at startup. The directory is created on demand. */
    public static synchronized void init(File logDir, boolean logcat) {
        dir = logDir;
        mirrorToLogcat = logcat;
    }

    public static synchronized void setMinLevel(int level) {
        minLevel = level;
    }

    public static File logFile() {
        return dir == null ? null : new File(dir, "app.log");
    }

    public static void d(String tag, String msg) { log(D, tag, msg, null); }
    public static void i(String tag, String msg) { log(I, tag, msg, null); }
    public static void w(String tag, String msg) { log(W, tag, msg, null); }
    public static void e(String tag, String msg, Throwable t) { log(E, tag, msg, t); }

    public static synchronized void log(int level, String tag, String msg, Throwable t) {
        if (level < minLevel) return;
        StringBuilder sb = new StringBuilder();
        sb.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()))
                .append(' ').append(NAMES[level]).append(' ').append(tag).append(": ").append(msg);
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            sb.append('\n').append(sw.toString().trim());
        }
        String line = SecretScanner.redact(sb.toString());
        if (mirrorToLogcat) {
            try {
                android.util.Log.println(new int[]{3, 4, 5, 6}[level], tag, line);
            } catch (Throwable ignored) {
                // not running on Android (unit tests)
            }
        }
        write(line);
    }

    private static void write(String line) {
        if (dir == null) return;
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            File f = new File(dir, "app.log");
            if (f.length() > MAX_BYTES) {
                File old = new File(dir, "app.log.1");
                if (old.exists()) old.delete();
                f.renameTo(old);
            }
            FileWriter w = new FileWriter(f, true);
            try {
                w.write(line);
                w.write('\n');
            } finally {
                w.close();
            }
        } catch (IOException ignored) {
            // logging must never crash the app
        }
    }
}
