package com.androidbuilderpro;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/** Runtime-permission helper (storage). */
public final class Perm {

    public static final int REQ_STORAGE = 4101;

    private Perm() {
    }

    public static boolean hasStorage(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Asks for storage access if needed. Returns true if it is already granted. */
    public static boolean requestStorage(Activity a) {
        if (hasStorage(a)) return true;
        if (Build.VERSION.SDK_INT >= 23) {
            a.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
        }
        return false;
    }

    public static boolean granted(int[] results) {
        if (results == null || results.length == 0) return false;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }
}
