package com.androidbuilderpro.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ProjectImportTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File write(File root, String rel, String text) throws IOException {
        File f = new File(root, rel);
        f.getParentFile().mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        o.write(text.getBytes("UTF-8"));
        o.close();
        return f;
    }

    private File zip(String name, String[] names, String[] contents) throws IOException {
        File z = new File(tmp.getRoot(), name);
        ZipOutputStream o = new ZipOutputStream(new FileOutputStream(z));
        for (int i = 0; i < names.length; i++) {
            o.putNextEntry(new ZipEntry(names[i]));
            o.write(contents[i].getBytes("UTF-8"));
            o.closeEntry();
        }
        o.close();
        return z;
    }

    private static final String MANIFEST = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"com.demo.app\">"
            + "<application/></manifest>";

    private File androidProject(String dirName, boolean withSettings, boolean withRoot) throws IOException {
        File r = tmp.newFolder(dirName);
        write(r, "app/src/main/AndroidManifest.xml", MANIFEST);
        write(r, "app/src/main/java/com/demo/app/Main.java", "package com.demo.app; class Main {}");
        write(r, "app/build.gradle", "android {\n compileSdkVersion 28\n defaultConfig {\n applicationId \"com.demo.app\"\n minSdkVersion 16\n targetSdkVersion 28\n }\n}\n"
                + "dependencies {\n implementation 'androidx.appcompat:appcompat:1.1.0'\n testImplementation 'junit:junit:4.12'\n}\n");
        if (withSettings) write(r, "settings.gradle", "include ':app'");
        if (withRoot) write(r, "build.gradle", "buildscript { dependencies { classpath 'com.android.tools.build:gradle:3.5.4' } }");
        return r;
    }

    // ------------------------------------------------------------------ detection

    @Test
    public void detectsCompleteAndroidGradleProject() throws Exception {
        ProjectInfo p = ProjectDetector.detect(androidProject("full", true, true));
        assertEquals(ProjectInfo.Type.ANDROID_GRADLE, p.type);
        assertEquals("app", p.moduleDir);
        assertEquals(28, p.compileSdk);
        assertEquals(16, p.minSdk);
        assertEquals("com.demo.app", p.applicationId);
        assertEquals("com.demo.app", p.manifestPackage);
        assertEquals("3.5.4", p.agpVersion);
        assertTrue(p.dependencies.contains("androidx.appcompat:appcompat:1.1.0"));
        assertFalse(p.hasErrors());
        assertEquals("app/src/main/AndroidManifest.xml", p.entryFile);
    }

    @Test
    public void reportsMissingGradleFilesAsRepairable() throws Exception {
        ProjectInfo p = ProjectDetector.detect(androidProject("partial", false, false));
        assertEquals(ProjectInfo.Type.ANDROID_GRADLE, p.type);
        assertTrue(p.hasRepairable());
        StringBuilder all = new StringBuilder();
        for (ProjectInfo.Issue i : p.issues) all.append(i.message).append('\n');
        assertTrue(all.toString().contains("settings.gradle is missing"));
        assertTrue(all.toString().contains("Top-level build.gradle is missing"));
        assertTrue(all.toString().contains("AndroidX"));
    }

    @Test
    public void detectsWebProjectAndExternalResources() throws Exception {
        File r = tmp.newFolder("site");
        write(r, "index.html", "<html><script src=\"https://cdn.example.com/lib.js\"></script><link href=\"style.css\"></html>");
        write(r, "style.css", "body{}");
        ProjectInfo p = ProjectDetector.detect(r);
        assertEquals(ProjectInfo.Type.WEB, p.type);
        assertEquals("index.html", p.entryFile);
        assertEquals(1, p.externalWebResources.size());
    }

    @Test
    public void webWithoutIndexIsWarned() throws Exception {
        File r = tmp.newFolder("noindex");
        write(r, "pages/about.html", "<html></html>");
        ProjectInfo p = ProjectDetector.detect(r);
        assertEquals(ProjectInfo.Type.WEB, p.type);
        assertTrue(p.count(ProjectInfo.Severity.WARNING) > 0 || p.count(ProjectInfo.Severity.INFO) > 0);
    }

    @Test
    public void detectsKotlinJavaAndResources() throws Exception {
        File k = tmp.newFolder("kt");
        write(k, "src/A.kt", "class A");
        assertEquals(ProjectInfo.Type.KOTLIN, ProjectDetector.detect(k).type);
        File j = tmp.newFolder("jv");
        write(j, "src/A.java", "class A {}");
        assertEquals(ProjectInfo.Type.JAVA, ProjectDetector.detect(j).type);
        File x = tmp.newFolder("rs");
        write(x, "res/layout/main.xml", "<LinearLayout/>");
        assertEquals(ProjectInfo.Type.XML_RESOURCES, ProjectDetector.detect(x).type);
    }

    @Test
    public void emptyFolderIsAnError() throws Exception {
        ProjectInfo p = ProjectDetector.detect(tmp.newFolder("empty"));
        assertTrue(p.hasErrors());
    }

    @Test
    public void singleWrapperFolderIsUnwrapped() throws Exception {
        File outer = tmp.newFolder("wrap");
        File inner = new File(outer, "MyProject");
        write(inner, "index.html", "<html></html>");
        ProjectInfo p = ProjectDetector.detect(outer);
        assertEquals(inner.getCanonicalPath(), p.root.getCanonicalPath());
    }

    @Test
    public void nestedGradleRootIsFound() throws Exception {
        File outer = tmp.newFolder("repo");
        write(outer, "README.md", "x");
        write(outer, "MyApp/settings.gradle", "include ':app'");
        write(outer, "MyApp/app/src/main/AndroidManifest.xml", MANIFEST);
        ProjectInfo p = ProjectDetector.detect(outer);
        assertEquals(new File(outer, "MyApp").getCanonicalPath(), p.root.getCanonicalPath());
        assertEquals(ProjectInfo.Type.ANDROID_GRADLE, p.type);
    }

    @Test
    public void credentialFilesAreReported() throws Exception {
        File r = androidProject("keys", true, true);
        write(r, "app/release.jks", "bin");
        ProjectInfo p = ProjectDetector.detect(r);
        boolean found = false;
        for (ProjectInfo.Issue i : p.issues) if (i.message.contains("credential file")) found = true;
        assertTrue(found);
    }

    // ------------------------------------------------------------------ ZIP staging

    @Test
    public void stageZipExtractsInspectsAndCommits() throws Exception {
        File z = zip("p.zip", new String[]{"Site/index.html", "Site/css/a.css", "__MACOSX/._x", "Site/.DS_Store"},
                new String[]{"<html></html>", "a{}", "junk", "junk"});
        final List<Integer> pct = new ArrayList<Integer>();
        ImportService.Staged s = ImportService.stageZip(z, new File(tmp.getRoot(), "ws"), null, new ImportService.Progress() {
            public void update(String m, int p) {
                pct.add(p);
            }

            public boolean cancelled() {
                return false;
            }
        });
        assertEquals(ProjectInfo.Type.WEB, s.info.type);
        assertEquals("Site", s.suggestedName);
        assertFalse(new File(s.stagingDir, "__MACOSX").exists());
        assertTrue(pct.contains(100));
        File ws = new File(tmp.getRoot(), "ws");
        File dest = ImportService.commit(s, ws, null);
        assertEquals("Site", dest.getName());
        assertTrue(new File(dest, "index.html").isFile());
        assertFalse(s.stagingDir.exists());
    }

    @Test
    public void commitNeverOverwritesExistingProject() throws Exception {
        File ws = new File(tmp.getRoot(), "ws2");
        File existing = new File(ws, "Site");
        write(existing, "keep.txt", "mine");
        File z = zip("q.zip", new String[]{"Site/index.html"}, new String[]{"<html></html>"});
        ImportService.Staged s = ImportService.stageZip(z, ws, null, ImportService.NO_PROGRESS);
        File dest = ImportService.commit(s, ws, null);
        assertFalse(dest.equals(existing));
        assertEquals("Site (2)", dest.getName());
        assertEquals("mine", new String(java.nio.file.Files.readAllBytes(new File(existing, "keep.txt").toPath()), "UTF-8"));
    }

    @Test
    public void zipSlipIsBlockedAndStagingCleaned() throws Exception {
        File ws = new File(tmp.getRoot(), "ws3");
        File z = zip("evil.zip", new String[]{"ok.txt", "../../evil.txt"}, new String[]{"a", "b"});
        try {
            ImportService.stageZip(z, ws, "x", ImportService.NO_PROGRESS);
            fail("expected zip-slip block");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("unsafe"));
        }
        assertFalse(new File(tmp.getRoot(), "evil.txt").exists());
        File[] left = ws.listFiles();
        assertTrue(left == null || left.length == 0);
    }

    @Test
    public void absolutePathEntryIsBlocked() throws Exception {
        File z = zip("abs.zip", new String[]{"/etc/passwd"}, new String[]{"x"});
        try {
            ImportService.stageZip(z, new File(tmp.getRoot(), "ws4"), "x", ImportService.NO_PROGRESS);
            fail("expected block");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("unsafe"));
        }
    }

    @Test
    public void backslashPathsAreNormalisedAndSlipBlocked() throws Exception {
        File z = zip("win.zip", new String[]{"proj\\src\\A.java"}, new String[]{"class A {}"});
        ImportService.Staged s = ImportService.stageZip(z, new File(tmp.getRoot(), "ws5"), "proj", ImportService.NO_PROGRESS);
        assertEquals(ProjectInfo.Type.JAVA, s.info.type);
        File evil = zip("win2.zip", new String[]{"..\\..\\evil.txt"}, new String[]{"x"});
        try {
            ImportService.stageZip(evil, new File(tmp.getRoot(), "ws6"), "x", ImportService.NO_PROGRESS);
            fail("expected block");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void cancelStopsAndCleansUp() throws Exception {
        File z = zip("c.zip", new String[]{"a.txt", "b.txt"}, new String[]{"a", "b"});
        File ws = new File(tmp.getRoot(), "ws7");
        try {
            ImportService.stageZip(z, ws, "x", new ImportService.Progress() {
                public void update(String m, int p) {
                }

                public boolean cancelled() {
                    return true;
                }
            });
            fail("expected cancel");
        } catch (IOException e) {
            assertEquals("Cancelled", e.getMessage());
        }
        File[] left = ws.listFiles();
        assertTrue(left == null || left.length == 0);
    }

    @Test
    public void emptyZipIsRejected() throws Exception {
        File z = zip("none.zip", new String[0], new String[0]);
        try {
            ImportService.stageZip(z, new File(tmp.getRoot(), "ws8"), "x", ImportService.NO_PROGRESS);
            fail("expected error");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("empty"));
        }
    }

    // ------------------------------------------------------------------ repair

    @Test
    public void repairCreatesMissingGradleFilesWithoutOverwriting() throws Exception {
        File ws = new File(tmp.getRoot(), "ws9");
        File z = zip("gen.zip", new String[]{"Gen/app/src/main/AndroidManifest.xml", "Gen/app/src/main/java/com/demo/app/Main.java"},
                new String[]{MANIFEST, "package com.demo.app; class Main {}"});
        ImportService.Staged s = ImportService.stageZip(z, ws, null, ImportService.NO_PROGRESS);
        assertTrue(s.info.hasRepairable());
        List<String> actions = ImportService.repair(s);
        assertEquals(4, actions.size());
        File root = s.info.root;
        assertEquals("rootProject.name = 'Gen'\ninclude ':app'\n", new String(java.nio.file.Files.readAllBytes(new File(root, "settings.gradle").toPath()), "UTF-8"));
        String mod = new String(java.nio.file.Files.readAllBytes(new File(root, "app/build.gradle").toPath()), "UTF-8");
        assertTrue(mod.contains("applicationId \"com.demo.app\""));
        assertFalse(s.info.hasRepairable());
        // second run changes nothing
        assertEquals(0, ImportService.repair(s).size());
    }

    // ------------------------------------------------------------------ individual files

    private static ImportService.Source src(final String name, final String content) {
        return new ImportService.Source() {
            public String name() {
                return name;
            }

            public InputStream open() {
                try {
                    return new ByteArrayInputStream(content.getBytes("UTF-8"));
                } catch (java.io.UnsupportedEncodingException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    @Test
    public void importFilesDetectsIdenticalAndConflicting() throws Exception {
        File target = tmp.newFolder("tgt");
        write(target, "same.txt", "one");
        write(target, "diff.txt", "old");
        List<ImportService.Source> in = new ArrayList<ImportService.Source>();
        in.add(src("same.txt", "one"));
        in.add(src("diff.txt", "new"));
        in.add(src("fresh.txt", "x"));
        List<String> conflicts = ImportService.findConflicts(in, target);
        assertEquals(1, conflicts.size());
        assertEquals("diff.txt", conflicts.get(0));

        List<ImportService.FileResult> r = ImportService.importFiles(in, target, ImportService.Policy.KEEP_BOTH, ImportService.NO_PROGRESS);
        assertEquals(ImportService.Outcome.IDENTICAL, r.get(0).outcome);
        assertEquals(ImportService.Outcome.RENAMED, r.get(1).outcome);
        assertEquals(ImportService.Outcome.CREATED, r.get(2).outcome);
        assertEquals("old", new String(java.nio.file.Files.readAllBytes(new File(target, "diff.txt").toPath()), "UTF-8"));
        assertTrue(new File(target, "diff.txt (2)").isFile());
    }

    @Test
    public void overwriteAndSkipPolicies() throws Exception {
        File target = tmp.newFolder("tgt2");
        write(target, "a.txt", "old");
        List<ImportService.Source> in = new ArrayList<ImportService.Source>();
        in.add(src("a.txt", "new"));
        assertEquals(ImportService.Outcome.SKIPPED, ImportService.importFiles(in, target, ImportService.Policy.SKIP, ImportService.NO_PROGRESS).get(0).outcome);
        assertEquals("old", new String(java.nio.file.Files.readAllBytes(new File(target, "a.txt").toPath()), "UTF-8"));
        assertEquals(ImportService.Outcome.OVERWRITTEN, ImportService.importFiles(in, target, ImportService.Policy.OVERWRITE, ImportService.NO_PROGRESS).get(0).outcome);
        assertEquals("new", new String(java.nio.file.Files.readAllBytes(new File(target, "a.txt").toPath()), "UTF-8"));
    }

    @Test
    public void unsafeNamesCannotEscapeTargetFolder() throws Exception {
        File target = tmp.newFolder("tgt3");
        List<ImportService.Source> in = new ArrayList<ImportService.Source>();
        in.add(src("../../evil.txt", "x"));
        in.add(src("..\\evil2.txt", "x"));
        List<ImportService.FileResult> r = ImportService.importFiles(in, target, ImportService.Policy.KEEP_BOTH, ImportService.NO_PROGRESS);
        for (ImportService.FileResult x : r) assertEquals(target.getCanonicalPath(), x.file.getParentFile().getCanonicalPath());
        assertFalse(new File(tmp.getRoot(), "evil.txt").exists());
        assertNotNull(ImportService.safeName(null));
        assertEquals("file", ImportService.safeName(".."));
    }
}
