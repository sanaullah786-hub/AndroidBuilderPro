package com.androidbuilderpro;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;

/** Sharing, opening and installing files through the ShareProvider. */
public final class Share {

    private Share() {
    }

    public static void shareFile(Activity a, File f) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(ShareProvider.mimeOf(f));
        i.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(f));
        i.putExtra(Intent.EXTRA_SUBJECT, f.getName());
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(i, "Share " + f.getName()));
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(a, "No app available to share this file", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    public static void openExternal(Activity a, File f) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ShareProvider.uriFor(f), ShareProvider.mimeOf(f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(i, "Open with"));
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(a, "No app can open this file", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Starts the system package installer. Returns false when the user first has to allow installs. */
    public static boolean installApk(final Activity a, File apk) {
        if (!apk.isFile() || apk.length() == 0) {
            android.widget.Toast.makeText(a, "APK file not found", android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            new android.app.AlertDialog.Builder(a)
                    .setTitle("Allow installing apps")
                    .setMessage("Android needs your permission before Android Builder Pro can start an installation. "
                            + "Enable \"Allow from this source\" on the next screen, then tap Install again.")
                    .setPositiveButton(android.R.string.ok, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()));
                            try {
                                a.startActivity(s);
                            } catch (ActivityNotFoundException ignored) {
                            }
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return false;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        Uri u = Build.VERSION.SDK_INT >= 24 ? ShareProvider.uriFor(apk) : Uri.fromFile(apk);
        i.setDataAndType(u, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            a.startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(a, "No package installer found on this device", android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
