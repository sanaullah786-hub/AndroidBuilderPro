package com.androidbuilderpro.project;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Copies a folder chosen with the system folder picker (Storage Access Framework, Android 5.0+) into a local folder,
 * with limits on depth, file count and bytes. File names from other apps are sanitised before use.
 */
public final class SafCopier {

    private static final int MAX_DEPTH = 30;
    private static final int MAX_FILES = ImportService.MAX_ENTRIES;

    private final ContentResolver cr;
    private final ImportService.Progress progress;
    private int files;
    private long bytes;

    public SafCopier(ContentResolver cr, ImportService.Progress progress) {
        this.cr = cr;
        this.progress = progress;
    }

    public static boolean supported() {
        return Build.VERSION.SDK_INT >= 21;
    }

    /** Returns the picked folder's display name. */
    public String copyTree(Uri treeUri, File dest) throws IOException {
        if (!supported()) throw new IOException("Folder import needs Android 5.0 or newer. Import a ZIP instead.");
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId);
        String name = displayName(rootDoc);
        if (!dest.isDirectory() && !dest.mkdirs()) throw new IOException("Cannot create " + dest);
        copyChildren(treeUri, rootId, dest, 0);
        return name == null ? "ImportedFolder" : name;
    }

    private String displayName(Uri doc) {
        Cursor c = cr.query(doc, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
        try {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private void copyChildren(Uri tree, String parentId, File dir, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("Folder is nested too deeply.");
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        Cursor c = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
        if (c == null) throw new IOException("Cannot list the selected folder.");
        try {
            while (c.moveToNext()) {
                if (progress.cancelled()) throw new IOException("Cancelled");
                String id = c.getString(0);
                String name = ImportService.safeName(c.getString(1));
                String mime = c.getString(2);
                File out = new File(dir, name);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    if (!out.isDirectory() && !out.mkdirs()) throw new IOException("Cannot create " + out.getName());
                    copyChildren(tree, id, out, depth + 1);
                } else {
                    if (++files > MAX_FILES) throw new IOException("Folder has too many files (limit " + MAX_FILES + ").");
                    copyFile(DocumentsContract.buildDocumentUriUsingTree(tree, id), out);
                    if (files % 10 == 0) progress.update("Copied " + files + " files", -1);
                }
            }
        } finally {
            c.close();
        }
    }

    private void copyFile(Uri doc, File out) throws IOException {
        InputStream in = cr.openInputStream(doc);
        if (in == null) throw new IOException("Cannot read " + out.getName());
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) != -1) {
                bytes += n;
                if (bytes > ImportService.MAX_UNZIPPED_BYTES) throw new IOException("Folder is too large (limit 600 MB).");
                os.write(b, 0, n);
            }
        } finally {
            os.close();
            in.close();
        }
    }
}
