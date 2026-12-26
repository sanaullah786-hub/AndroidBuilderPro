package com.androidbuilderpro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Base64;

import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts small secrets (the AI API key).
 * API 23+: AES-256-GCM with a key that lives in the Android Keystore (never leaves secure hardware/TEE).
 * API 14-22: AES-256-CBC with a random key kept in app-private storage (best available without Keystore AES;
 * protects against backups/casual reads, not against a rooted device).
 */
public final class SecureStore {

    private static final String ALIAS = "abp_api_key";

    private SecureStore() {
    }

    public static String encrypt(Context c, String plain) throws Exception {
        return encrypt(c, plain, ALIAS);
    }

    public static String encrypt(Context c, String plain, String alias) throws Exception {
        if (plain == null || plain.length() == 0) return "";
        byte[] data = plain.getBytes("UTF-8");
        if (Build.VERSION.SDK_INT >= 23) {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, Ks23.key(alias));
            byte[] ct = ci.doFinal(data);
            return "v2:" + b64(ci.getIV()) + ":" + b64(ct);
        }
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        Cipher ci = Cipher.getInstance("AES/CBC/PKCS5Padding");
        ci.init(Cipher.ENCRYPT_MODE, legacyKey(c), new IvParameterSpec(iv));
        return "v1:" + b64(iv) + ":" + b64(ci.doFinal(data));
    }

    public static String decrypt(Context c, String blob) throws Exception {
        return decrypt(c, blob, ALIAS);
    }

    public static String decrypt(Context c, String blob, String alias) throws Exception {
        if (blob == null || blob.length() == 0) return "";
        String[] p = blob.split(":");
        if (p.length != 3) throw new IllegalArgumentException("Corrupt key blob");
        byte[] iv = Base64.decode(p[1], Base64.NO_WRAP);
        byte[] ct = Base64.decode(p[2], Base64.NO_WRAP);
        byte[] out;
        if ("v2".equals(p[0])) {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, Ks23.key(alias), new GCMParameterSpec(128, iv));
            out = ci.doFinal(ct);
        } else {
            Cipher ci = Cipher.getInstance("AES/CBC/PKCS5Padding");
            ci.init(Cipher.DECRYPT_MODE, legacyKey(c), new IvParameterSpec(iv));
            out = ci.doFinal(ct);
        }
        return new String(out, "UTF-8");
    }

    private static final String GH_ALIAS = "abp_github_token";

    public static void saveGithubToken(Context c, String token) throws Exception {
        Prefs.setGhTokenEncrypted(encrypt(c, token == null ? "" : token.trim(), GH_ALIAS));
    }

    /** Returns the decrypted GitHub token or "" if none/unreadable. Never log the result. */
    public static String loadGithubToken(Context c) {
        try {
            return decrypt(c, Prefs.ghTokenEncrypted(), GH_ALIAS);
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean hasGithubToken() {
        return Prefs.ghTokenEncrypted().length() > 0;
    }

    public static void clearGithubToken() {
        Prefs.setGhTokenEncrypted("");
    }

    public static void saveApiKey(Context c, String key) throws Exception {
        Prefs.setAiKeyEncrypted(encrypt(c, key == null ? "" : key.trim()));
    }

    /** Returns the decrypted key or "" if none/unreadable. Never log the result. */
    public static String loadApiKey(Context c) {
        try {
            return decrypt(c, Prefs.aiKeyEncrypted());
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean hasApiKey() {
        return Prefs.aiKeyEncrypted().length() > 0;
    }

    public static void clearApiKey() {
        Prefs.setAiKeyEncrypted("");
    }

    public static String mask(String key) {
        if (key == null || key.length() == 0) return "";
        if (key.length() <= 8) return "••••••••";
        return key.substring(0, 3) + "••••••••" + key.substring(key.length() - 3);
    }

    // ---------------------------------------------------------------- internals

    private static SecretKeySpec legacyKey(Context c) {
        SharedPreferences sp = c.getSharedPreferences("abp_sec", Context.MODE_PRIVATE);
        String k = sp.getString("k", null);
        byte[] raw;
        if (k == null) {
            raw = new byte[32];
            new SecureRandom().nextBytes(raw);
            sp.edit().putString("k", b64(raw)).apply();
        } else {
            raw = Base64.decode(k, Base64.NO_WRAP);
        }
        return new SecretKeySpec(raw, "AES");
    }

    private static String b64(byte[] b) {
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }
}
