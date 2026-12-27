package com.androidbuilderpro;

import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import com.androidbuilderpro.logging.Logger;
import com.androidbuilderpro.project.ImportService;
import com.androidbuilderpro.project.ProjectInfo;
import com.androidbuilderpro.project.SafCopier;
import com.androidbuilderpro.tasks.TaskRunner;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The import workflow: pick, stage, detect, validate, show a report, then (after the user agrees) import into the
 * workspace and open the project. Heavy work runs on {@link TaskRunner}; nothing is executed from imported content.
 */
public final class ImportFlow {

    public static final int REQ_ZIP = 11;
    public static final int REQ_FILES = 12;
    public static final int REQ_TREE = 13;

    public interface Done {
        void imported(File projectOrFolder);
    }

    private final BaseActivity a;
    private final Done done;
    private ProgressDialog pd;
    private volatile boolean cancelled;

    public ImportFlow(BaseActivity a, Done done) {
        this.a = a;
        this.done = done;
    }

    // ---------------------------------------------------------------- pickers

    public void pickZip() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("application/zip");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        launch(Intent.createChooser(i, "Choose a project ZIP"), REQ_ZIP);
    }

    public void pickFiles() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (Build.VERSION.SDK_INT >= 18) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        launch(Intent.createChooser(i, "Choose files to import"), REQ_FILES);
    }

    public void pickFolder() {
        if (!SafCopier.supported()) {
            a.toast("Folder import needs Android 5.0+. Import a ZIP instead.");
            return;
        }
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_TREE);
    }

    private void launch(Intent i, int req) {
        try {
            a.startActivityForResult(i, req);
        } catch (android.content.ActivityNotFoundException e) {
            a.toast("No file picker found on this device");
        }
    }

    /** Call from the activity's onActivityResult. Returns true if the request code belonged to the import flow. */
    public boolean onResult(int req, int res, Intent data, File targetDirForFiles) {
        if (req != REQ_ZIP && req != REQ_FILES && req != REQ_TREE) return false;
        if (res != BaseActivity.RESULT_OK || data == null) return true;
        if (req == REQ_ZIP && data.getData() != null) {
            importZipUri(data.getData());
        } else if (req == REQ_TREE && data.getData() != null) {
            importTree(data.getData());
        } else if (req == REQ_FILES) {
            List<Uri> uris = new ArrayList<Uri>();
            if (Build.VERSION.SDK_INT >= 16 && data.getClipData() != null) {
                ClipData cd = data.getClipData();
                for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            importFiles(uris, targetDirForFiles);
        }
        return true;
    }

    // ---------------------------------------------------------------- progress UI

    @SuppressWarnings("deprecation")
    private void showProgress(String title) {
        cancelled = false;
        pd = new ProgressDialog(a);
        pd.setTitle(title);
        pd.setMessage("Starting…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setIndeterminate(true);
        pd.setCancelable(false);
        pd.setButton(DialogInterface.BUTTON_NEGATIVE, a.getString(android.R.string.cancel), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                cancelled = true;
                a.tasks.cancelAll();
            }
        });
        pd.show();
    }

    private void hideProgress() {
        a.ui.post(new Runnable() {
            public void run() {
                if (pd != null && pd.isShowing()) {
                    try {
                        pd.dismiss();
                    } catch (RuntimeException ignored) {
                        // activity already gone
                    }
                }
            }
        });
    }

    private final ImportService.Progress progress = new ImportService.Progress() {
        public void update(final String message, final int percent) {
            a.ui.post(new Runnable() {
                public void run() {
                    if (pd == null || !pd.isShowing()) return;
                    pd.setMessage(message);
                    if (percent >= 0) {
                        pd.setIndeterminate(false);
                        pd.setMax(100);
                        pd.setProgress(percent);
                    } else {
                        pd.setIndeterminate(true);
                    }
                }
            });
        }

        public boolean cancelled() {
            return cancelled || Thread.currentThread().isInterrupted();
        }
    };

    private void failed(final String what, final Exception e) {
        hideProgress();
        Logger.w("import", what + " failed: " + e.getMessage());
        a.ui.post(new Runnable() {
            public void run() {
                if (a.isFinishing()) return;
                if ("Cancelled".equals(e.getMessage())) a.toast("Import cancelled");
                else a.showError(what + " failed", e);
            }
        });
    }

    // ---------------------------------------------------------------- ZIP

    private File stagingParent() {
        File p = new File(Storage.root(a), ".import_staging");
        ImportService.cleanStale(p, 60L * 60 * 1000);
        return p;
    }

    public void importZipUri(final Uri uri) {
        showProgress("Importing ZIP");
        final String hint = baseName(displayName(a.getContentResolver(), uri));
        a.tasks.submit("import", new TaskRunner.Task() {
            public void run(TaskRunner.Token token) {
                File cache = new File(a.getCacheDir(), "import.zip");
                try {
                    progress.update("Reading file…", -1);
                    InputStream in = a.getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("Cannot read the selected file");
                    OutputStream out = new FileOutputStream(cache);
                    try {
                        byte[] b = new byte[16384];
                        int n;
                        long total = 0;
                        while ((n = in.read(b)) != -1) {
                            if (progress.cancelled()) throw new IOException("Cancelled");
                            total += n;
                            if (total > 1024L * 1024 * 1024) throw new IOException("File is larger than 1 GB");
                            out.write(b, 0, n);
                        }
                    } finally {
                        FileUtil.close(in);
                        FileUtil.close(out);
                    }
                    stageZipFile(cache, hint, true);
                } catch (Exception e) {
                    //noinspection ResultOfMethodCallIgnored
                    cache.delete();
                    failed("Import", e);
                }
            }
        });
    }

    /** Import a ZIP that is already in the workspace (tapped in the file list). */
    public void importZipFile(final File zip) {
        showProgress("Importing ZIP");
        a.tasks.submit("import", new TaskRunner.Task() {
            public void run(TaskRunner.Token token) {
                try {
                    stageZipFile(zip, baseName(zip.getName()), false);
                } catch (Exception e) {
                    failed("Import", e);
                }
            }
        });
    }

    private void stageZipFile(File zip, String name, boolean deleteZip) throws IOException {
        try {
            final ImportService.Staged s = ImportService.stageZip(zip, stagingParent(), name, progress);
            hideProgress();
            a.ui.post(new Runnable() {
                public void run() {
                    report(s);
                }
            });
        } finally {
            if (deleteZip) {
                //noinspection ResultOfMethodCallIgnored
                zip.delete();
            }
        }
    }

    // ---------------------------------------------------------------- folder (SAF)

    public void importTree(final Uri tree) {
        showProgress("Importing folder");
        a.tasks.submit("import", new TaskRunner.Task() {
            public void run(TaskRunner.Token token) {
                File stage = new File(stagingParent(), "folder-" + System.currentTimeMillis());
                boolean ok = false;
                try {
                    String name = new SafCopier(a.getContentResolver(), progress).copyTree(tree, stage);
                    final ImportService.Staged s = ImportService.stageFolder(stage, name, progress);
                    ok = true;
                    hideProgress();
                    a.ui.post(new Runnable() {
                        public void run() {
                            report(s);
                        }
                    });
                } catch (Exception e) {
                    failed("Import", e);
                } finally {
                    if (!ok) ImportService.deleteRecursive(stage);
                }
            }
        });
    }

    // ---------------------------------------------------------------- report

    private static String describe(ProjectInfo p) {
        StringBuilder sb = new StringBuilder();
        sb.append("Type: ").append(p.type.label).append('\n');
        sb.append("Files: ").append(p.fileCount).append("  (").append(FileUtil.humanSize(p.totalBytes)).append(")\n");
        if (p.applicationId != null || p.manifestPackage != null) {
            sb.append("Package: ").append(p.applicationId != null ? p.applicationId : p.manifestPackage).append('\n');
        }
        if (p.compileSdk > 0 || p.minSdk > 0) {
            sb.append("SDK: compile ").append(p.compileSdk > 0 ? p.compileSdk : "?").append(", min ").append(p.minSdk > 0 ? p.minSdk : "?")
                    .append(", target ").append(p.targetSdk > 0 ? p.targetSdk : "?").append('\n');
        }
        if (p.agpVersion != null) sb.append("Android Gradle Plugin: ").append(p.agpVersion).append('\n');
        if (p.type == ProjectInfo.Type.ANDROID_GRADLE) sb.append("Gradle wrapper: ").append(p.hasWrapper ? "yes" : "no").append('\n');
        if (!p.dependencies.isEmpty()) {
            sb.append("\nDependencies (").append(p.dependencies.size()).append("):\n");
            for (int i = 0; i < Math.min(8, p.dependencies.size()); i++) sb.append("  • ").append(p.dependencies.get(i)).append('\n');
            if (p.dependencies.size() > 8) sb.append("  … and ").append(p.dependencies.size() - 8).append(" more\n");
        }
        if (!p.issues.isEmpty()) {
            sb.append("\nChecks:\n");
            for (ProjectInfo.Issue i : p.issues) {
                String icon = i.severity == ProjectInfo.Severity.ERROR ? "✖ " : i.severity == ProjectInfo.Severity.WARNING ? "⚠ " : "ℹ ";
                sb.append(icon).append(i.message).append('\n');
            }
        } else {
            sb.append("\n✔ No problems found.\n");
        }
        return sb.toString();
    }

    private void report(final ImportService.Staged s) {
        if (a.isFinishing()) {
            ImportService.discard(s);
            return;
        }
        final ProjectInfo p = s.info;
        StringBuilder msg = new StringBuilder(describe(p));
        for (String n : s.notes.subList(0, Math.min(5, s.notes.size()))) msg.append("ℹ ").append(n).append('\n');
        msg.append("\nNothing in the project is run. The files are only copied into your workspace as \"").append(s.suggestedName).append("\".");
        android.app.AlertDialog.Builder b = a.dlg().setTitle("Import report").setMessage(msg.toString());
        b.setCancelable(false);
        b.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                ImportService.discard(s);
            }
        });
        if (p.hasErrors()) {
            b.setMessage(msg + "\n\nThis folder has errors and cannot be imported as a project.");
            b.show();
            return;
        }
        if (p.hasRepairable()) {
            b.setNeutralButton("Import as is", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    commit(s);
                }
            });
            b.setPositiveButton("Fix & import", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    fixAndCommit(s);
                }
            });
        } else {
            b.setPositiveButton("Import", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    commit(s);
                }
            });
        }
        b.show();
    }

    private void fixAndCommit(final ImportService.Staged s) {
        a.execute("Adding missing Gradle files…", new BaseActivity.Job<List<String>>() {
            public List<String> run() throws Exception {
                return ImportService.repair(s);
            }

            public void done(List<String> actions) {
                StringBuilder sb = new StringBuilder();
                for (String x : actions) sb.append("• ").append(x).append('\n');
                commit(s);
                if (sb.length() > 0) {
                    a.dlg().setTitle("Repairs applied").setMessage(sb.toString()).setPositiveButton(android.R.string.ok, null).show();
                }
            }

            public void fail(BaseActivity act, Exception e) {
                ImportService.discard(s);
                super.fail(act, e);
            }
        });
    }

    private void commit(final ImportService.Staged s) {
        a.execute("Importing…", new BaseActivity.Job<File>() {
            public File run() throws Exception {
                return ImportService.commit(s, Storage.root(a), null);
            }

            public void done(File dest) {
                Storage.setCurrent(dest);
                Logger.i("import", "Imported " + dest.getName() + " as " + s.info.type);
                a.toast("Imported " + dest.getName());
                if (done != null) done.imported(dest);
                if (s.info.entryFile != null) {
                    File entry = new File(dest, s.info.entryFile);
                    if (entry.isFile() && com.androidbuilderpro.editor.Lang.isText(entry)) a.openInEditor(entry);
                }
            }

            public void fail(BaseActivity act, Exception e) {
                ImportService.discard(s);
                super.fail(act, e);
            }
        });
    }

    // ---------------------------------------------------------------- individual files

    private static final class UriSource implements ImportService.Source {
        private final ContentResolver cr;
        private final Uri uri;
        private final String name;

        UriSource(ContentResolver cr, Uri uri, String name) {
            this.cr = cr;
            this.uri = uri;
            this.name = name;
        }

        public String name() {
            return name;
        }

        public InputStream open() throws IOException {
            InputStream in = cr.openInputStream(uri);
            if (in == null) throw new IOException("Cannot read " + name);
            return in;
        }
    }

    /** Imports individual files into {@code target}. If target is the workspace root a new folder is created. */
    public void importFiles(final List<Uri> uris, final File target) {
        if (uris.isEmpty()) return;
        final List<ImportService.Source> sources = new ArrayList<ImportService.Source>();
        for (Uri u : uris) sources.add(new UriSource(a.getContentResolver(), u, displayName(a.getContentResolver(), u)));
        if (Storage.isRoot(a, target)) {
            a.promptText("Import into a new folder", "Folder name", "Imported files", new BaseActivity.TextCb() {
                public void onText(String name) {
                    String err = FileUtil.validateName(name.trim());
                    if (err != null) {
                        a.toast(err);
                        return;
                    }
                    runFileImport(sources, FileUtil.unique(Storage.root(a), name.trim()), ImportService.Policy.KEEP_BOTH, true);
                }
            });
            return;
        }
        a.execute(null, new BaseActivity.Job<List<String>>() {
            public List<String> run() throws Exception {
                return ImportService.findConflicts(sources, target);
            }

            public void done(final List<String> conflicts) {
                if (conflicts.isEmpty()) {
                    runFileImport(sources, target, ImportService.Policy.KEEP_BOTH, false);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(8, conflicts.size()); i++) sb.append("• ").append(conflicts.get(i)).append('\n');
                if (conflicts.size() > 8) sb.append("… and ").append(conflicts.size() - 8).append(" more\n");
                a.dlg().setTitle(conflicts.size() + " file(s) already exist")
                        .setMessage(sb + "\nThese names exist with different content. What should happen?")
                        .setPositiveButton("Keep both", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                runFileImport(sources, target, ImportService.Policy.KEEP_BOTH, false);
                            }
                        })
                        .setNeutralButton("Skip those", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                runFileImport(sources, target, ImportService.Policy.SKIP, false);
                            }
                        })
                        .setNegativeButton("Replace", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                a.confirm("Replace files?", "The existing files will be overwritten and cannot be restored.", new Runnable() {
                                    public void run() {
                                        runFileImport(sources, target, ImportService.Policy.OVERWRITE, false);
                                    }
                                });
                            }
                        }).show();
            }
        });
    }

    private void runFileImport(final List<ImportService.Source> sources, final File target, final ImportService.Policy policy, final boolean newProject) {
        showProgress("Importing files");
        a.tasks.submit("import", new TaskRunner.Task() {
            public void run(TaskRunner.Token token) {
                try {
                    final List<ImportService.FileResult> res = ImportService.importFiles(sources, target, policy, progress);
                    hideProgress();
                    a.ui.post(new Runnable() {
                        public void run() {
                            if (a.isFinishing()) return;
                            if (newProject) Storage.setCurrent(target);
                            summary(res);
                            if (done != null) done.imported(target);
                        }
                    });
                } catch (Exception e) {
                    failed("Import", e);
                }
            }
        });
    }

    private void summary(List<ImportService.FileResult> res) {
        int[] n = new int[ImportService.Outcome.values().length];
        for (ImportService.FileResult r : res) n[r.outcome.ordinal()]++;
        StringBuilder sb = new StringBuilder();
        for (ImportService.Outcome o : ImportService.Outcome.values()) {
            if (n[o.ordinal()] > 0) sb.append(n[o.ordinal()]).append(" ").append(o.name().toLowerCase(Locale.US)).append('\n');
        }
        a.dlg().setTitle("Import finished").setMessage(sb.toString().trim()).setPositiveButton(android.R.string.ok, null).show();
    }

    // ---------------------------------------------------------------- helpers

    private static String displayName(ContentResolver cr, Uri uri) {
        String name = null;
        Cursor c = null;
        try {
            c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (RuntimeException ignored) {
            // some providers do not support the query
        } finally {
            if (c != null) c.close();
        }
        if (name == null) {
            name = uri.getLastPathSegment();
            if (name != null) name = name.substring(name.lastIndexOf('/') + 1);
        }
        return name == null ? "file" : name;
    }

    private static String baseName(String n) {
        if (n == null) return null;
        if (n.toLowerCase(Locale.US).endsWith(".zip")) n = n.substring(0, n.length() - 4);
        return n;
    }
}
