package com.androidbuilderpro.project;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Safe project import. Everything is extracted into a staging folder first, inspected, and only moved into the
 * workspace when the caller commits. Existing projects are never overwritten and imported code is never executed.
 */
public final class ImportService {

    public static final long MAX_UNZIPPED_BYTES = 600L * 1024 * 1024;
    public static final int MAX_ENTRIES = 50000;

    public interface Progress {
        /** @param percent 0-100, or -1 when unknown */
        void update(String message, int percent);

        boolean cancelled();
    }

    public static final Progress NO_PROGRESS = new Progress() {
        public void update(String message, int percent) {
        }

        public boolean cancelled() {
            return false;
        }
    };

    /** A staged (not yet imported) project. */
    public static final class Staged {
        public final File stagingDir;
        public final ProjectInfo info;
        public final String suggestedName;
        /** Entries skipped on purpose (junk) or repeated inside the archive. */
        public final List<String> notes = new ArrayList<String>();

        Staged(File stagingDir, ProjectInfo info, String suggestedName) {
            this.stagingDir = stagingDir;
            this.info = info;
            this.suggestedName = suggestedName;
        }
    }

    private ImportService() {
    }

    // ------------------------------------------------------------------ ZIP

    /**
     * Extracts a ZIP file into a new staging folder under {@code stagingParent} and inspects it.
     * Rejects path-traversal entries (zip-slip), absolute paths and archives over the size/entry limits.
     */
    public static Staged stageZip(File zipFile, File stagingParent, String name, Progress progress) throws IOException {
        File stage = newStagingDir(stagingParent);
        boolean ok = false;
        List<String> notes = new ArrayList<String>();
        ZipFile zf = null;
        try {
            zf = new ZipFile(zipFile);
            int total = zf.size();
            if (total == 0) throw new IOException("The ZIP file is empty.");
            if (total > MAX_ENTRIES) throw new IOException("ZIP contains too many files (" + total + ", limit " + MAX_ENTRIES + ").");
            String base = stage.getCanonicalPath();
            Set<String> seen = new HashSet<String>();
            long written = 0;
            int done = 0;
            byte[] buf = new byte[16384];
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                if (progress.cancelled()) throw new IOException("Cancelled");
                ZipEntry e = en.nextElement();
                done++;
                String entryName = e.getName().replace('\\', '/');
                if (entryName.startsWith("/") || entryName.matches("^[A-Za-z]:.*")) {
                    throw new IOException("Blocked unsafe absolute path in ZIP: " + e.getName());
                }
                String top = entryName.split("/", 2)[0];
                if (ProjectDetector.isJunk(top) || ProjectDetector.isJunk(lastSegment(entryName))) continue;
                File out = new File(stage, entryName);
                String canon = out.getCanonicalPath();
                if (!canon.equals(base) && !canon.startsWith(base + File.separator)) {
                    throw new IOException("Blocked unsafe path in ZIP: " + e.getName());
                }
                if (e.isDirectory()) {
                    out.mkdirs();
                } else {
                    if (!seen.add(entryName)) notes.add("Duplicate entry in archive (last one wins): " + entryName);
                    File parent = out.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent);
                    InputStream in = zf.getInputStream(e);
                    OutputStream os = new FileOutputStream(out);
                    try {
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            written += n;
                            if (written > MAX_UNZIPPED_BYTES) throw new IOException("ZIP is too large when extracted (limit 600 MB).");
                            os.write(buf, 0, n);
                        }
                    } finally {
                        os.close();
                        in.close();
                    }
                }
                if (done % 25 == 0 || done == total) progress.update("Extracting " + done + " / " + total, done * 80 / total);
            }
            Staged s = inspect(stage, name, progress);
            s.notes.addAll(notes);
            ok = true;
            return s;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
            if (!ok) deleteRecursive(stage);
        }
    }

    /** Inspects a folder that is already on disk (copied from a picker). The folder is moved, not copied, on commit. */
    public static Staged stageFolder(File folder, String name, Progress progress) {
        return inspect(folder, name, progress);
    }

    private static Staged inspect(File stage, String name, Progress progress) {
        progress.update("Inspecting project…", 85);
        ProjectInfo info = ProjectDetector.detect(stage);
        progress.update("Done", 100);
        String n = name;
        if (n == null || n.trim().length() == 0 || n.equals("import")) n = info.root.equals(stage) ? "ImportedProject" : info.root.getName();
        if (!info.root.equals(stage) && (name == null || name.trim().length() == 0)) n = info.root.getName();
        return new Staged(stage, info, sanitize(n));
    }

    /** Applies repairs and re-inspects. Returns the descriptions of the changes. */
    public static List<String> repair(Staged s) throws IOException {
        List<String> actions = ProjectRepair.repair(s.info);
        ProjectInfo fresh = ProjectDetector.detect(s.stagingDir);
        s.info.issues.clear();
        s.info.issues.addAll(fresh.issues);
        s.info.hasSettingsGradle = fresh.hasSettingsGradle;
        s.info.hasRootBuildGradle = fresh.hasRootBuildGradle;
        return actions;
    }

    /**
     * Moves the project root of a staged import into {@code workspaceRoot} under a name that does not exist yet.
     * Returns the new project folder.
     */
    public static File commit(Staged s, File workspaceRoot, String desiredName) throws IOException {
        String name = sanitize(desiredName == null || desiredName.trim().length() == 0 ? s.suggestedName : desiredName);
        if (!workspaceRoot.isDirectory() && !workspaceRoot.mkdirs()) throw new IOException("Cannot create " + workspaceRoot);
        File dest = unique(workspaceRoot, name);
        File src = s.info.root;
        if (!src.renameTo(dest)) {
            copyTree(src, dest);
            deleteRecursive(src);
        }
        if (!s.stagingDir.equals(src)) deleteRecursive(s.stagingDir);
        return dest;
    }

    public static void discard(Staged s) {
        deleteRecursive(s.stagingDir);
    }

    // ------------------------------------------------------------------ individual files

    public interface Source {
        String name();

        InputStream open() throws IOException;
    }

    public enum Policy {KEEP_BOTH, OVERWRITE, SKIP}

    public enum Outcome {CREATED, IDENTICAL, RENAMED, OVERWRITTEN, SKIPPED}

    public static final class FileResult {
        public final String name;
        public final Outcome outcome;
        public final File file;

        FileResult(String name, Outcome outcome, File file) {
            this.name = name;
            this.outcome = outcome;
            this.file = file;
        }
    }

    /** Names that already exist in {@code target} with different content (identical files are not conflicts). */
    public static List<String> findConflicts(List<Source> sources, File target) throws IOException {
        List<String> out = new ArrayList<String>();
        for (Source s : sources) {
            File f = new File(target, safeName(s.name()));
            if (f.isFile() && !sameContent(f, s)) out.add(f.getName());
        }
        return out;
    }

    /** Copies files into the target folder. Identical files are detected by SHA-256 and skipped. */
    public static List<FileResult> importFiles(List<Source> sources, File target, Policy policy, Progress progress) throws IOException {
        if (!target.isDirectory() && !target.mkdirs()) throw new IOException("Cannot create " + target);
        List<FileResult> res = new ArrayList<FileResult>();
        int i = 0;
        for (Source s : sources) {
            if (progress.cancelled()) throw new IOException("Cancelled");
            String name = safeName(s.name());
            File dest = new File(target, name);
            Outcome o;
            if (dest.exists()) {
                if (dest.isFile() && sameContent(dest, s)) {
                    res.add(new FileResult(name, Outcome.IDENTICAL, dest));
                    progress.update(name, ++i * 100 / sources.size());
                    continue;
                }
                if (policy == Policy.SKIP) {
                    res.add(new FileResult(name, Outcome.SKIPPED, dest));
                    progress.update(name, ++i * 100 / sources.size());
                    continue;
                }
                if (policy == Policy.KEEP_BOTH) {
                    dest = unique(target, name);
                    o = Outcome.RENAMED;
                } else {
                    o = Outcome.OVERWRITTEN;
                }
            } else {
                o = Outcome.CREATED;
            }
            copyTo(s, dest);
            res.add(new FileResult(name, o, dest));
            progress.update(name, ++i * 100 / sources.size());
        }
        return res;
    }

    private static void copyTo(Source s, File dest) throws IOException {
        File tmp = new File(dest.getPath() + ".part");
        InputStream in = s.open();
        OutputStream out = new FileOutputStream(tmp);
        try {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
        } finally {
            out.close();
            in.close();
        }
        if (dest.exists() && !dest.delete()) throw new IOException("Cannot replace " + dest.getName());
        if (!tmp.renameTo(dest)) throw new IOException("Cannot save " + dest.getName());
    }

    private static boolean sameContent(File f, Source s) throws IOException {
        return sha256(new FileInputStream(f)).equals(sha256(s.open()));
    }

    static String sha256(InputStream in) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) != -1) md.update(b, 0, n);
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest()) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            in.close();
        }
    }

    /** Removes staging folders left behind by a crash or kill (older than maxAgeMs). */
    public static void cleanStale(File stagingParent, long maxAgeMs) {
        File[] kids = stagingParent.listFiles();
        if (kids == null) return;
        long now = System.currentTimeMillis();
        for (File k : kids) if (now - k.lastModified() > maxAgeMs) deleteRecursive(k);
    }

    // ------------------------------------------------------------------ helpers

    private static String lastSegment(String path) {
        int i = path.lastIndexOf('/');
        return i < 0 ? path : path.substring(i + 1);
    }

    /** A single safe file name (no directories, no reserved characters). */
    public static String safeName(String name) {
        String n = name == null ? "" : name.replace('\\', '/');
        n = lastSegment(n).replaceAll("[\\\\/:*?\"<>|\\u0000]", "_").trim();
        if (n.length() == 0 || n.equals(".") || n.equals("..")) n = "file";
        return n.length() > 100 ? n.substring(0, 100) : n;
    }

    static String sanitize(String name) {
        String n = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\u0000]", "_").trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.length() == 0) n = "ImportedProject";
        return n.length() > 100 ? n.substring(0, 100) : n;
    }

    private static File newStagingDir(File parent) throws IOException {
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent);
        for (int i = 0; i < 100; i++) {
            File d = new File(parent, ".import-" + System.currentTimeMillis() + "-" + i);
            if (d.mkdir()) return d;
        }
        throw new IOException("Cannot create a staging folder");
    }

    static File unique(File dir, String name) {
        File f = new File(dir, name);
        int i = 2;
        while (f.exists()) f = new File(dir, name + " (" + i++ + ")");
        return f;
    }

    private static void copyTree(File src, File dst) throws IOException {
        if (src.isDirectory()) {
            if (!dst.isDirectory() && !dst.mkdirs()) throw new IOException("Cannot create " + dst);
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copyTree(k, new File(dst, k.getName()));
        } else {
            InputStream in = new FileInputStream(src);
            OutputStream out = new FileOutputStream(dst);
            try {
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) != -1) out.write(b, 0, n);
            } finally {
                out.close();
                in.close();
            }
        }
    }

    public static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        f.delete();
    }
}
