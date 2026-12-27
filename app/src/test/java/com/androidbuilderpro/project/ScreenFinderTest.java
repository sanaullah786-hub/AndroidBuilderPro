package com.androidbuilderpro.project;

import com.androidbuilderpro.FileUtil;

import static org.junit.Assert.*;

import java.io.File;
import java.util.List;

import org.junit.Test;

public class ScreenFinderTest {
    private static void w(File root, String rel) throws Exception {
        File f = new File(root, rel);
        f.getParentFile().mkdirs();
        FileUtil.writeText(f, "x");
    }

    @Test public void findsLayoutsAndHtmlButNotBuildOutput() throws Exception {
        File r = java.nio.file.Files.createTempDirectory("ph").toFile();
        w(r, "app/src/main/res/layout/activity_main.xml");
        w(r, "app/src/main/res/layout-land/activity_main.xml");
        w(r, "app/src/main/res/values/strings.xml");
        w(r, "app/src/main/res/drawable/a.xml");
        w(r, "app/build/intermediates/res/layout/junk.xml");
        w(r, "web/index.html");
        w(r, "node_modules/x/readme.html");
        w(r, "AndroidManifest.xml");
        List<File> s = ScreenFinder.findScreens(r);
        assertEquals(s.toString(), 3, s.size());
        int i = ScreenFinder.pickInitial(s, null, null, r);
        assertEquals("activity_main.xml", s.get(i).getName());
        assertTrue(s.get(i).getPath().contains("/layout/"));
        int j = ScreenFinder.pickInitial(s, new File(r, "web/index.html").getAbsolutePath(), null, r);
        assertEquals("index.html", s.get(j).getName());
        FileUtil.deleteRecursive(r);
    }

    @Test public void emptyProjectHasNoScreens() throws Exception {
        File r = java.nio.file.Files.createTempDirectory("ph").toFile();
        assertTrue(ScreenFinder.findScreens(r).isEmpty());
        assertEquals(-1, ScreenFinder.pickInitial(ScreenFinder.findScreens(r), null, null, r));
        FileUtil.deleteRecursive(r);
    }
}
