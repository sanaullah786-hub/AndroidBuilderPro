package com.androidbuilderpro.logging;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;

public class LoggerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static String read(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        byte[] b = new byte[(int) f.length()];
        int n = 0;
        while (n < b.length) {
            int r = in.read(b, n, b.length - n);
            if (r < 0) break;
            n += r;
        }
        in.close();
        return new String(b, 0, n, "UTF-8");
    }

    @Test
    public void logLinesAreRedacted() throws Exception {
        Logger.init(new File(tmp.getRoot(), "logs"), false);
        StringBuilder tok = new StringBuilder("ghp_");
        for (int i = 0; i < 36; i++) tok.append('x');
        Logger.i("test", "calling with " + tok);
        Logger.e("test", "failed", new RuntimeException("Authorization: Bearer abc123456789"));
        String log = read(Logger.logFile());
        assertFalse(log.contains(tok.toString()));
        assertFalse(log.contains("abc123456789"));
        assertTrue(log.contains("REDACTED"));
        assertTrue(log.contains(" I test: calling with"));
        assertTrue(log.contains("RuntimeException"));
    }

    @Test
    public void rotatesWhenTooBig() throws Exception {
        File dir = new File(tmp.getRoot(), "logs2");
        Logger.init(dir, false);
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 1000; i++) big.append("0123456789");
        for (int i = 0; i < 40; i++) Logger.d("rot", big.toString());
        assertNotNull(Logger.logFile());
        assertTrue(new File(dir, "app.log.1").exists());
        assertTrue(new File(dir, "app.log").length() < 300 * 1024);
    }

    @Test
    public void crashReportIsWrittenAndRedacted() throws Exception {
        File dir = new File(tmp.getRoot(), "crash");
        Logger.init(new File(tmp.getRoot(), "logs3"), false);
        CrashReporter.install(dir, "device-info");
        CrashReporter.write(Thread.currentThread(), new IllegalStateException("token=supersecretvalue99"), "device-info");
        File f = CrashReporter.pending();
        assertNotNull(f);
        String s = read(f);
        assertTrue(s.contains("IllegalStateException"));
        assertTrue(s.contains("device-info"));
        assertFalse(s.contains("supersecretvalue99"));
        CrashReporter.clear();
        assertFalse(f.exists());
    }
}
