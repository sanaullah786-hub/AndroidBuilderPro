package com.androidbuilderpro.logging;

import com.androidbuilderpro.security.SecretScanner;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Date;

/** Writes a redacted crash report on an uncaught exception and lets the UI offer it on the next launch. */
public final class CrashReporter {

    private static File dir;

    private CrashReporter() {
    }

    public static void install(File crashDir, final String deviceInfo) {
        dir = crashDir;
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                write(t, e, deviceInfo);
                if (previous != null) previous.uncaughtException(t, e);
            }
        });
    }

    static void write(Thread t, Throwable e, String info) {
        try {
            Logger.e("crash", "Uncaught exception in " + t.getName(), e);
            if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) return;
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            FileWriter w = new FileWriter(new File(dir, "last_crash.txt"));
            try {
                w.write(SecretScanner.redact("Crash at " + new Date() + "\nThread: " + t.getName() + "\n" + info + "\n\n" + sw));
            } finally {
                w.close();
            }
        } catch (IOException ignored) {
            // best effort
        } catch (RuntimeException ignored) {
            // best effort
        }
    }

    /** The pending crash report, or null. */
    public static File pending() {
        if (dir == null) return null;
        File f = new File(dir, "last_crash.txt");
        return f.isFile() ? f : null;
    }

    public static void clear() {
        File f = pending();
        if (f != null) f.delete();
    }
}
