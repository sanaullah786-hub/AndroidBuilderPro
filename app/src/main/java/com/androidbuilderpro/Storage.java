package com.androidbuilderpro;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Locates the workspace folder and implements project-level operations. */
public final class Storage {

    private Storage() {
    }

    public static File sharedRoot() {
        return new File(Environment.getExternalStorageDirectory(), "AndroidBuilder");
    }

    public static File appRoot(Context c) {
        File base = c.getExternalFilesDir(null);
        if (base == null) base = c.getFilesDir();
        return new File(base, "AndroidBuilder");
    }

    /** The folder that contains all projects. Falls back to internal storage if nothing else is writable. */
    public static File root(Context c) {
        File r = (Prefs.sharedWorkspace() && Perm.hasStorage(c)) ? sharedRoot() : appRoot(c);
        if (!r.exists()) r.mkdirs();
        if (!r.isDirectory() || !r.canWrite()) {
            r = new File(c.getFilesDir(), "AndroidBuilder");
            r.mkdirs();
        }
        return r;
    }

    public static boolean isRoot(Context c, File f) {
        try {
            return f.getCanonicalPath().equals(root(c).getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    /** True if f is root or below root. */
    public static boolean isInside(Context c, File f) {
        try {
            String r = root(c).getCanonicalPath();
            String p = f.getCanonicalPath();
            return p.equals(r) || p.startsWith(r + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    public static List<File> projects(Context c) {
        List<File> out = new ArrayList<File>();
        for (File f : FileUtil.listSorted(root(c))) {
            if (f.isDirectory() && !f.getName().startsWith(".")) out.add(f);
        }
        return out;
    }

    /** Top-level project directory that contains f (or null if f is outside the workspace). */
    public static File projectOf(Context c, File f) {
        File root = root(c);
        File cur = f;
        while (cur != null) {
            File parent = cur.getParentFile();
            if (parent != null && sameFile(parent, root)) return cur.isDirectory() ? cur : null;
            cur = parent;
        }
        return null;
    }

    private static boolean sameFile(File a, File b) {
        try {
            return a.getCanonicalPath().equals(b.getCanonicalPath());
        } catch (IOException e) {
            return a.equals(b);
        }
    }

    public static File currentProject(Context c) {
        String p = Prefs.currentProject();
        if (p.length() == 0) return null;
        File f = new File(p);
        if (f.isDirectory() && isInside(c, f)) return f;
        return null;
    }

    public static void setCurrent(File project) {
        Prefs.setCurrentProject(project == null ? "" : project.getAbsolutePath());
    }

    public static File createEmptyProject(Context c, String name) throws IOException {
        String err = FileUtil.validateName(name);
        if (err != null) throw new IOException(err);
        File dir = FileUtil.unique(root(c), name.trim());
        if (!dir.mkdirs()) throw new IOException("Cannot create project folder (is storage writable?)");
        FileUtil.writeText(new File(dir, "README.md"), "# " + name.trim() + "\n\nCreated with Android Builder Pro.\n");
        return dir;
    }

    /** Extracts a ZIP into a new project folder. If the archive has a single top folder, that folder is the project. */
    public static File importZip(Context c, InputStream in, String suggestedName) throws IOException {
        File root = root(c);
        File tmp = new File(root, ".import_tmp");
        if (tmp.exists()) FileUtil.deleteRecursive(tmp);
        try {
            int n = FileUtil.unzip(in, tmp);
            if (n == 0) throw new IOException("The ZIP file is empty.");
            File[] kids = tmp.listFiles();
            File src = tmp;
            String name = suggestedName;
            if (kids != null && kids.length == 1 && kids[0].isDirectory()) {
                src = kids[0];
                name = kids[0].getName();
            }
            if (name == null || name.trim().length() == 0) name = "ImportedProject";
            name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
            File dest = FileUtil.unique(root, name);
            if (!src.renameTo(dest)) {
                FileUtil.copy(src, dest);
            }
            return dest;
        } finally {
            FileUtil.deleteRecursive(tmp);
        }
    }

    public static File exportZip(Context c, File project) throws IOException {
        File out = new File(new File(root(c), "exports"), project.getName() + ".zip");
        if (out.exists()) out.delete();
        FileUtil.zipDir(project, out);
        return out;
    }

    /** Moves the workspace between app storage and /sdcard/AndroidBuilder (copies; the old copy is kept). */
    public static int switchWorkspace(Context c, boolean toShared) throws IOException {
        File from = root(c);
        if (toShared && !Perm.hasStorage(c)) throw new IOException("Storage permission is required.");
        Prefs.setSharedWorkspace(toShared);
        File to = root(c);
        if (sameFile(from, to)) return 0;
        int moved = 0;
        File[] kids = from.listFiles();
        if (kids != null) {
            for (File k : kids) {
                if (k.getName().startsWith(".")) continue;
                FileUtil.copy(k, FileUtil.unique(to, k.getName()));
                moved++;
            }
        }
        setCurrent(null);
        return moved;
    }

    public static String relative(Context c, File f) {
        try {
            String r = root(c).getCanonicalPath();
            String p = f.getCanonicalPath();
            if (p.equals(r)) return "/AndroidBuilder";
            if (p.startsWith(r + File.separator)) return "/AndroidBuilder/" + p.substring(r.length() + 1);
            return p;
        } catch (IOException e) {
            return f.getAbsolutePath();
        }
    }
}
