package com.androidbuilderpro.project;

import com.androidbuilderpro.FileUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Finds the layouts and web pages of a project that the preview hub can draw. */
public final class ScreenFinder {
    private ScreenFinder() {
    }

    /** Layouts (res/layout*) and web pages, excluding build output and VCS folders. Pure helper, unit tested. */
    public static List<File> findScreens(File root) {
        List<File> all = new ArrayList<File>();
        List<File> out = new ArrayList<File>();
        if (root == null) return out;
        FileUtil.walk(root, all);
        for (File f : all) {
            String p = f.getPath().replace('\\', '/');
            if (p.contains("/build/") || p.contains("/.git/") || p.contains("/node_modules/") || p.contains("/.gradle/")) continue;
            String n = f.getName().toLowerCase(Locale.US);
            File par = f.getParentFile();
            boolean layout = n.endsWith(".xml") && par != null && par.getName().startsWith("layout")
                    && par.getParentFile() != null && par.getParentFile().getName().equals("res");
            if (layout || n.endsWith(".html") || n.endsWith(".htm")) out.add(f);
        }
        return out;
    }

    /** Index of the screen to show first: requested file, else the entry file, else activity_main, else 0. */
    public static int pickInitial(List<File> screens, String requested, String entryRel, File root) {
        for (int i = 0; i < screens.size(); i++) if (requested != null && screens.get(i).getAbsolutePath().equals(requested)) return i;
        if (entryRel != null) {
            File e = new File(root, entryRel);
            for (int i = 0; i < screens.size(); i++) if (screens.get(i).equals(e)) return i;
        }
        for (int i = 0; i < screens.size(); i++) if (screens.get(i).getName().equals("activity_main.xml")) return i;
        for (int i = 0; i < screens.size(); i++) if (screens.get(i).getName().equals("index.html")) return i;
        return screens.isEmpty() ? -1 : 0;
    }
}
