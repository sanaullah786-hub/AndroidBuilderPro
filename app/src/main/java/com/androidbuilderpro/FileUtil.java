package com.androidbuilderpro;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** File helpers: text IO, recursive copy/delete, ZIP import/export (with zip-slip protection). */
public final class FileUtil {

    public static final Charset UTF8 = Charset.forName("UTF-8");
    private static final long MAX_TEXT = 3L * 1024 * 1024;
    private static final long MAX_UNZIP = 600L * 1024 * 1024;

    private FileUtil() {
    }

    public static void close(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
            }
        }
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) o.write(buf, 0, n);
        return o.toByteArray();
    }

    public static byte[] readBytes(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            return readAll(in);
        } finally {
            close(in);
        }
    }

    /** Reads a text file; refuses huge or binary files. */
    public static String readText(File f) throws IOException {
        if (f.length() > MAX_TEXT) throw new IOException("File is larger than 3 MB and cannot be edited here.");
        byte[] b = readBytes(f);
        int n = Math.min(b.length, 4096);
        for (int i = 0; i < n; i++) {
            if (b[i] == 0) throw new IOException("This looks like a binary file and cannot be opened as text.");
        }
        return new String(b, UTF8);
    }

    /** Writes through a temp file so a crash cannot leave a half-written source file. */
    public static void writeText(File f, String text) throws IOException {
        writeBytes(f, text.getBytes(UTF8));
    }

    public static void writeBytes(File f, byte[] data) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create folder " + parent);
        }
        File tmp = new File(parent, f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data);
            out.getFD().sync();
        } finally {
            close(out);
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            if (!tmp.renameTo(f)) throw new IOException("Cannot write " + f.getName());
        }
    }

    public static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
    }

    public static void copy(File src, File dst) throws IOException {
        if (src.isDirectory()) {
            if (!dst.exists() && !dst.mkdirs()) throw new IOException("Cannot create " + dst);
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copy(k, new File(dst, k.getName()));
        } else {
            File p = dst.getParentFile();
            if (p != null) p.mkdirs();
            FileInputStream in = new FileInputStream(src);
            FileOutputStream out = new FileOutputStream(dst);
            try {
                copyStream(in, out);
            } finally {
                close(in);
                close(out);
            }
        }
    }

    public static boolean deleteRecursive(File f) {
        boolean ok = true;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) ok &= deleteRecursive(k);
        }
        return f.delete() && ok;
    }

    public static int countFiles(File dir) {
        if (!dir.isDirectory()) return 1;
        int n = 0;
        File[] kids = dir.listFiles();
        if (kids != null) for (File k : kids) n += k.isDirectory() ? countFiles(k) : 1;
        return n;
    }

    /** Folders first, then files, both alphabetical. */
    public static List<File> listSorted(File dir) {
        File[] kids = dir.listFiles();
        List<File> out = new ArrayList<File>();
        if (kids != null) out.addAll(Arrays.asList(kids));
        Collections.sort(out, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return out;
    }

    /** All regular files below dir (depth-first), skipping build output and hidden folders. */
    public static void walk(File dir, List<File> out) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) {
                String n = k.getName();
                if (n.equals(".gradle") || n.equals(".git") || n.equals("build")) continue;
                walk(k, out);
            } else {
                out.add(k);
            }
        }
    }

    public static String ext(File f) {
        String n = f.getName();
        int i = n.lastIndexOf('.');
        return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.US);
    }

    public static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name, ext = "";
        int i = name.lastIndexOf('.');
        if (i > 0) {
            base = name.substring(0, i);
            ext = name.substring(i);
        }
        int n = 2;
        while (true) {
            f = new File(dir, base + "_" + n + ext);
            if (!f.exists()) return f;
            n++;
        }
    }

    public static String humanSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        return String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0));
    }

    /** Validates a single path segment typed by the user. Returns an error text or null if fine. */
    public static String validateName(String name) {
        if (name == null || name.trim().length() == 0) return "Name cannot be empty";
        if (name.length() > 100) return "Name is too long";
        if (name.equals(".") || name.equals("..")) return "Invalid name";
        if (name.matches(".*[\\\\/:*?\"<>|\\u0000].*")) return "Name contains illegal characters  \\ / : * ? \" < > |";
        return null;
    }

    // ---------------------------------------------------------------- ZIP

    public static void zipDir(File dir, File out) throws IOException {
        File parent = out.getParentFile();
        if (parent != null) parent.mkdirs();
        ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)));
        try {
            addToZip(z, dir, dir.getName(), out);
        } finally {
            close(z);
        }
    }

    private static void addToZip(ZipOutputStream z, File f, String name, File skip) throws IOException {
        if (f.equals(skip)) return;
        if (f.isDirectory()) {
            if (f.getName().equals("build") && new File(f.getParentFile(), "build.gradle").exists()) return;
            if (f.getName().equals(".gradle")) return;
            z.putNextEntry(new ZipEntry(name + "/"));
            z.closeEntry();
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) addToZip(z, k, name + "/" + k.getName(), skip);
        } else {
            z.putNextEntry(new ZipEntry(name));
            FileInputStream in = new FileInputStream(f);
            try {
                copyStream(in, z);
            } finally {
                close(in);
            }
            z.closeEntry();
        }
    }

    /** Extracts a ZIP stream into destDir. Rejects entries that would escape destDir. */
    public static int unzip(InputStream in, File destDir) throws IOException {
        destDir.mkdirs();
        String base = destDir.getCanonicalPath();
        ZipInputStream z = new ZipInputStream(in);
        int files = 0;
        long total = 0;
        try {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = z.getNextEntry()) != null) {
                File out = new File(destDir, e.getName());
                String canon = out.getCanonicalPath();
                if (!canon.equals(base) && !canon.startsWith(base + File.separator)) {
                    throw new IOException("Blocked unsafe path in ZIP: " + e.getName());
                }
                if (e.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                File p = out.getParentFile();
                if (p != null) p.mkdirs();
                FileOutputStream fo = new FileOutputStream(out);
                try {
                    int n;
                    while ((n = z.read(buf)) != -1) {
                        total += n;
                        if (total > MAX_UNZIP) throw new IOException("ZIP is too large (limit 600 MB)");
                        fo.write(buf, 0, n);
                    }
                } finally {
                    close(fo);
                }
                files++;
                if (files > 50000) throw new IOException("ZIP contains too many files");
            }
        } finally {
            close(z);
        }
        return files;
    }
}
