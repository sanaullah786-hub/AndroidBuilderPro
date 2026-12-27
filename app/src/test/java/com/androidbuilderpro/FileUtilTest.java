package com.androidbuilderpro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class FileUtilTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static byte[] zip(String[] names, String[] contents) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bo);
        for (int i = 0; i < names.length; i++) {
            z.putNextEntry(new ZipEntry(names[i]));
            z.write(contents[i].getBytes("UTF-8"));
            z.closeEntry();
        }
        z.close();
        return bo.toByteArray();
    }

    @Test
    public void unzipExtractsNormalArchive() throws Exception {
        File dest = tmp.newFolder("out");
        int n = FileUtil.unzip(new ByteArrayInputStream(zip(new String[]{"a.txt", "dir/b.txt"}, new String[]{"A", "B"})), dest);
        assertEquals(2, n);
        assertEquals("B", FileUtil.readText(new File(dest, "dir/b.txt")));
    }

    @Test
    public void zipSlipIsBlocked() throws Exception {
        File dest = tmp.newFolder("safe");
        byte[] evil = zip(new String[]{"../evil.txt"}, new String[]{"x"});
        try {
            FileUtil.unzip(new ByteArrayInputStream(evil), dest);
            fail("expected zip-slip to be blocked");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("unsafe"));
        }
        assertFalse(new File(dest.getParentFile(), "evil.txt").exists());
    }

    @Test
    public void deepZipSlipIsBlocked() throws Exception {
        File dest = tmp.newFolder("safe2");
        try {
            FileUtil.unzip(new ByteArrayInputStream(zip(new String[]{"a/../../../etc/x"}, new String[]{"x"})), dest);
            fail("expected block");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void zipThenUnzipRoundTrips() throws Exception {
        File proj = tmp.newFolder("MyApp");
        FileUtil.writeText(new File(proj, "src/Main.java"), "class Main {}");
        FileUtil.writeText(new File(proj, "README.md"), "hi");
        File z = new File(tmp.getRoot(), "out/MyApp.zip");
        FileUtil.zipDir(proj, z);
        File dest = tmp.newFolder("restored");
        FileInputStream in = new FileInputStream(z);
        try {
            FileUtil.unzip(in, dest);
        } finally {
            in.close();
        }
        assertEquals("class Main {}", FileUtil.readText(new File(dest, "MyApp/src/Main.java")));
        assertEquals("hi", FileUtil.readText(new File(dest, "MyApp/README.md")));
    }

    @Test
    public void validateName() {
        assertNull(FileUtil.validateName("My App"));
        assertNotNull(FileUtil.validateName(""));
        assertNotNull(FileUtil.validateName(".."));
        assertNotNull(FileUtil.validateName("a/b"));
        assertNotNull(FileUtil.validateName("a:b"));
    }

    @Test
    public void atomicWriteReplacesContent() throws Exception {
        File f = new File(tmp.getRoot(), "x/y.txt");
        FileUtil.writeText(f, "one");
        FileUtil.writeText(f, "two");
        assertEquals("two", FileUtil.readText(f));
    }

    @Test
    public void uniqueAvoidsExisting() throws Exception {
        File d = tmp.newFolder("u");
        assertTrue(new File(d, "a").mkdir());
        File u = FileUtil.unique(d, "a");
        assertFalse(u.exists());
        assertFalse(u.getName().equals("a"));
    }
}
