package com.androidbuilderpro.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class SecretScannerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    // Fake values assembled at runtime so this file itself contains no scannable secret.
    private static String fake(String prefix, int n) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < n; i++) sb.append((char) ('a' + i % 26));
        return sb.toString();
    }

    @Test
    public void detectsTokenFormats() {
        assertEquals("GitHub token", SecretScanner.scanLine("x = \"" + fake("ghp_", 36) + "\"", false));
        assertEquals("GitHub fine-grained token", SecretScanner.scanLine(fake("github_pat_", 30), false));
        assertEquals("Anthropic API key", SecretScanner.scanLine(fake("sk-ant-", 30), false));
        assertEquals("OpenAI-style API key", SecretScanner.scanLine(fake("sk-", 40), false));
        assertEquals("AWS access key id", SecretScanner.scanLine("AKIA" + "ABCDEFGHIJKLMNOP", false));
        assertEquals("Private key block", SecretScanner.scanLine("-----BEGIN RSA PRIVATE KEY-----", false));
    }

    @Test
    public void ordinaryCodeIsNotFlagged() {
        assertNull(SecretScanner.scanLine("String s = \"sk-short\";", false));
        assertNull(SecretScanner.scanLine("int password = 5;", true));
        assertNull(SecretScanner.scanLine("storePassword = System.getenv('STORE_PASS')", true));
        assertNull(SecretScanner.scanLine("password=${PASSWORD}", true));
        assertNull(SecretScanner.scanLine("api_key = YOUR_API_KEY_HERE", true));
    }

    @Test
    public void hardCodedPasswordInConfigIsFlaggedOnlyInConfigFiles() {
        assertEquals("hard-coded storepassword", SecretScanner.scanLine("storePassword=Sup3rSecret!", true));
        assertNull(SecretScanner.scanLine("storePassword=Sup3rSecret!", false));
    }

    @Test
    public void secretFileNames() {
        assertTrue(SecretScanner.isSecretFile("app/release.jks"));
        assertTrue(SecretScanner.isSecretFile("my.keystore"));
        assertTrue(SecretScanner.isSecretFile("local.properties"));
        assertTrue(SecretScanner.isSecretFile(".env"));
        assertTrue(SecretScanner.isSecretFile("config/.env.production"));
        assertTrue(SecretScanner.isSecretFile("id_rsa"));
        assertFalse(SecretScanner.isSecretFile("app/src/Main.java"));
        assertFalse(SecretScanner.isSecretFile("gradle.properties"));
        assertFalse(SecretScanner.isSecretFile("README.md"));
    }

    private File write(String rel, String text) throws Exception {
        File f = new File(tmp.getRoot(), rel);
        f.getParentFile().mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        o.write(text.getBytes("UTF-8"));
        o.close();
        return f;
    }

    @Test
    public void scanReportsLocationButNeverTheSecret() throws Exception {
        String secret = fake("ghp_", 36);
        List<File> files = new ArrayList<File>();
        files.add(write("src/A.java", "class A {\n  String t = \"" + secret + "\";\n}\n"));
        files.add(write("keys/release.jks", "binary"));
        files.add(write("src/Clean.java", "class Clean {}"));
        List<SecretScanner.Finding> f = SecretScanner.scan(tmp.getRoot(), files);
        assertEquals(2, f.size());
        StringBuilder all = new StringBuilder();
        for (SecretScanner.Finding x : f) all.append(x.toString());
        assertTrue(all.toString().contains("src/A.java:2"));
        assertTrue(all.toString().contains("keys/release.jks"));
        assertFalse(all.toString().contains(secret));
    }

    @Test
    public void binaryFilesAreSkipped() throws Exception {
        File f = tmp.newFile("blob.bin");
        FileOutputStream o = new FileOutputStream(f);
        o.write(new byte[]{0, 1, 2, 3});
        o.write(fake("ghp_", 36).getBytes("UTF-8"));
        o.close();
        List<File> files = new ArrayList<File>();
        files.add(f);
        assertTrue(SecretScanner.scan(tmp.getRoot(), files).isEmpty());
    }

    @Test
    public void redactRemovesCredentials() {
        String t = fake("ghp_", 36);
        String out = SecretScanner.redact("push with " + t + " done");
        assertFalse(out.contains(t));
        assertTrue(out.contains("REDACTED"));
        String h = SecretScanner.redact("Authorization: Bearer abcdef123456789");
        assertFalse(h.contains("abcdef123456789"));
        String k = SecretScanner.redact("api_key=topsecretvalue123");
        assertFalse(k.contains("topsecretvalue123"));
        assertEquals("plain text", SecretScanner.redact("plain text"));
    }
}
