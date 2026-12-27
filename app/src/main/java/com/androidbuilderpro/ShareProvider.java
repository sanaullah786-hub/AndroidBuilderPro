package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lang;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Minimal read-only content provider (replacement for androidx FileProvider so the project needs no dependencies).
 * Only files inside the workspace, the app's files folder or its cache can be served.
 */
public class ShareProvider extends ContentProvider {

    public static final String AUTH = "com.androidbuilderpro.share";

    public static Uri uriFor(File f) {
        return new Uri.Builder().scheme("content").authority(AUTH).path(f.getAbsolutePath()).build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        Context c = getContext();
        String path = uri.getPath();
        if (c == null || path == null) throw new FileNotFoundException("bad uri");
        try {
            File f = new File(path).getCanonicalFile();
            File[] roots = {Storage.appRoot(c), Storage.sharedRoot(), c.getFilesDir(), c.getCacheDir(), c.getExternalCacheDir()};
            for (File r : roots) {
                if (r == null) continue;
                String rp = r.getCanonicalPath();
                String fp = f.getPath();
                if (fp.startsWith(rp + File.separator)) {
                    if (!f.isFile()) throw new FileNotFoundException("not a file");
                    return f;
                }
            }
        } catch (IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }
        throw new FileNotFoundException("access denied");
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read-only provider");
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        try {
            File f = resolve(uri);
            String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor mc = new MatrixCursor(cols);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
                else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            }
            mc.addRow(row);
            return mc;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public String getType(Uri uri) {
        return mimeOf(new File(uri.getPath() == null ? "" : uri.getPath()));
    }

    public static String mimeOf(File f) {
        String e = FileUtil.ext(f);
        if (e.equals("apk")) return "application/vnd.android.package-archive";
        if (e.equals("zip")) return "application/zip";
        if (e.equals("html") || e.equals("htm")) return "text/html";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        if (m != null) return m;
        return Lang.isText(f) ? "text/plain" : "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only");
    }
}
