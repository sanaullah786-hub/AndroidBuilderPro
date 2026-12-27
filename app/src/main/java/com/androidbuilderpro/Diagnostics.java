package com.androidbuilderpro;

import android.content.DialogInterface;

import com.androidbuilderpro.logging.CrashReporter;
import com.androidbuilderpro.logging.Logger;

import java.io.File;

/** UI entry points for the redacted app log and the last crash report. */
public final class Diagnostics {

    private static final int TAIL_CHARS = 6000;

    private Diagnostics() {
    }

    public static void show(final BaseActivity a) {
        final File log = Logger.logFile();
        final File crash = CrashReporter.pending();
        String[] items = {"View recent log", "Share log file", "View last crash report", "Clear log and crash report"};
        a.dlg().setTitle("Diagnostics").setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) viewFile(a, log, "Recent log", false);
                else if (which == 1) share(a, log);
                else if (which == 2) viewFile(a, crash, "Last crash", true);
                else clear(a);
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void viewFile(BaseActivity a, File f, String title, boolean offerShare) {
        if (f == null || !f.isFile()) {
            a.toast("Nothing recorded yet");
            return;
        }
        String t;
        try {
            t = FileUtil.readText(f);
        } catch (Exception e) {
            a.toast("Cannot read file");
            return;
        }
        if (t.length() > TAIL_CHARS) t = "…\n" + t.substring(t.length() - TAIL_CHARS);
        final File file = f;
        android.app.AlertDialog.Builder b = a.dlg().setTitle(title).setMessage(t);
        b.setPositiveButton(android.R.string.ok, null);
        if (offerShare) b.setNeutralButton("Share", new ShareClick(a, file));
        b.show();
    }

    private static final class ShareClick implements DialogInterface.OnClickListener {
        private final BaseActivity a;
        private final File f;

        ShareClick(BaseActivity a, File f) {
            this.a = a;
            this.f = f;
        }

        public void onClick(DialogInterface d, int w) {
            share(a, f);
        }
    }

    private static void share(BaseActivity a, File f) {
        if (f == null || !f.isFile()) {
            a.toast("Nothing recorded yet");
            return;
        }
        Share.shareFile(a, f);
    }

    private static void clear(BaseActivity a) {
        File log = Logger.logFile();
        if (log != null) {
            //noinspection ResultOfMethodCallIgnored
            log.delete();
            //noinspection ResultOfMethodCallIgnored
            new File(log.getParentFile(), "app.log.1").delete();
        }
        CrashReporter.clear();
        a.toast("Cleared");
    }

    /** Offers the pending crash report once after a crash. */
    public static void offerCrashReport(final BaseActivity a) {
        final File crash = CrashReporter.pending();
        if (crash == null) return;
        a.dlg().setTitle("The app closed unexpectedly last time")
                .setMessage("A crash report was saved on this device. It contains the error and device model, with any secrets "
                        + "removed. You can share it to help fix the problem.")
                .setPositiveButton("View / share", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        viewFile(a, crash, "Last crash", true);
                    }
                })
                .setNegativeButton("Dismiss", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        CrashReporter.clear();
                    }
                })
                .show();
    }
}
