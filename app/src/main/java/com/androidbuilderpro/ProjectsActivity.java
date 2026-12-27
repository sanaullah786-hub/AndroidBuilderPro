package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lang;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** File and project manager: create, open, rename, delete, folders, files, ZIP import/export. */
public class ProjectsActivity extends BaseActivity {

    public static final String EXTRA_DIR = "dir";
    private static final int REQ_ZIP = 11;

    private File cur;
    private final List<File> all = new ArrayList<File>();
    private final List<File> shown = new ArrayList<File>();
    private ListView list;
    private TextView path, empty;
    private View searchRow;
    private EditText search;
    private Adapter adapter;
    private final DateFormat df = DateFormat.getDateInstance(DateFormat.MEDIUM);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_projects);
        setupToolbar(getString(R.string.projects), R.drawable.ic_folder, false);
        bindNav(R.id.nav_projects);
        tint((ImageView) findViewById(R.id.tb_icon), 0xFFFFC400);

        list = (ListView) findViewById(R.id.pj_list);
        path = (TextView) findViewById(R.id.pj_path);
        empty = (TextView) findViewById(R.id.pj_empty);
        searchRow = findViewById(R.id.pj_search_row);
        search = (EditText) findViewById(R.id.pj_search);
        adapter = new Adapter();
        list.setAdapter(adapter);

        String d = getIntent().getStringExtra(EXTRA_DIR);
        File start = d != null ? new File(d) : Storage.root(this);
        cur = start.isDirectory() && Storage.isInside(this, start) ? start : Storage.root(this);

        addAction(R.drawable.ic_search, R.string.search_hint, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = searchRow.getVisibility() != View.VISIBLE;
                searchRow.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) search.requestFocus();
                else search.setText("");
            }
        });
        addAction(R.drawable.ic_more, R.string.more, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddMenu(v);
            }
        });
        findViewById(R.id.pj_fab).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddMenu(v);
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable e) {
                applyFilter();
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                open(shown.get(pos));
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                showRowMenu(v, shown.get(pos));
                return true;
            }
        });
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNav(R.id.nav_projects);
        if (cur != null) refresh();
    }

    // ---------------------------------------------------------------- list

    private void refresh() {
        if (!cur.isDirectory()) cur = Storage.root(this);
        all.clear();
        for (File f : FileUtil.listSorted(cur)) {
            if (Storage.isRoot(this, cur) && f.getName().startsWith(".")) continue;
            all.add(f);
        }
        path.setText(Storage.relative(this, cur) + "/");
        findViewById(R.id.tb_back).setVisibility(Storage.isRoot(this, cur) ? View.GONE : View.VISIBLE);
        applyFilter();
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.US);
        shown.clear();
        for (File f : all) if (q.length() == 0 || f.getName().toLowerCase(Locale.US).contains(q)) shown.add(f);
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(all.isEmpty() ? getString(R.string.empty_folder) : "No matches");
    }

    private final class Adapter extends BaseAdapter {
        public int getCount() {
            return shown.size();
        }

        public Object getItem(int i) {
            return shown.get(i);
        }

        public long getItemId(int i) {
            return i;
        }

        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(ProjectsActivity.this).inflate(R.layout.item_file, parent, false);
            final File f = shown.get(i);
            ImageView ic = (ImageView) v.findViewById(R.id.if_icon);
            int[] spec = iconFor(f);
            ic.setImageResource(spec[0]);
            ic.setColorFilter(spec[1], PorterDuff.Mode.SRC_IN);
            ((TextView) v.findViewById(R.id.if_name)).setText(f.getName());
            String sub;
            if (f.isDirectory()) {
                int n = FileUtil.countFiles(f);
                sub = "(" + n + (n == 1 ? " file)" : " files)");
            } else {
                sub = FileUtil.humanSize(f.length()) + "  •  " + df.format(new Date(f.lastModified()));
            }
            ((TextView) v.findViewById(R.id.if_sub)).setText(sub);
            v.findViewById(R.id.if_more).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View b) {
                    showRowMenu(b, f);
                }
            });
            return v;
        }
    }

    static int[] iconFor(File f) {
        if (f.isDirectory()) return new int[]{R.drawable.ic_folder, 0xFF3D9BFF};
        String e = FileUtil.ext(f);
        if (e.equals("java")) return new int[]{R.drawable.ic_java, 0xFFFFA726};
        if (e.equals("kt") || e.equals("kts")) return new int[]{R.drawable.ic_kotlin, 0xFFB388FF};
        if (e.equals("xml")) return new int[]{R.drawable.ic_xml, 0xFF3DDC84};
        if (e.equals("html") || e.equals("htm")) return new int[]{R.drawable.ic_html, 0xFFFF7043};
        if (e.equals("css")) return new int[]{R.drawable.ic_css, 0xFF42A5F5};
        if (e.equals("js") || e.equals("json")) return new int[]{R.drawable.ic_js, 0xFFFFD740};
        if (e.equals("gradle")) return new int[]{R.drawable.ic_gradle, 0xFF3D7BFF};
        if (e.equals("apk")) return new int[]{R.drawable.ic_android, 0xFF3DDC84};
        if (e.equals("zip")) return new int[]{R.drawable.ic_zip, 0xFFFFC400};
        if (e.equals("properties")) return new int[]{R.drawable.ic_gear, 0xFF9AA6D0};
        return new int[]{R.drawable.ic_file, 0xFF9AA6D0};
    }

    // ---------------------------------------------------------------- actions

    private void open(final File f) {
        if (f.isDirectory()) {
            cur = f;
            if (Storage.isRoot(this, f.getParentFile())) Storage.setCurrent(f);
            search.setText("");
            refresh();
            return;
        }
        String e = FileUtil.ext(f);
        if (Lang.isText(f)) {
            openInEditor(f);
        } else if (e.equals("apk")) {
            apkDialog(f);
        } else if (e.equals("zip")) {
            importZipFile(f);
        } else if (e.equals("png") || e.equals("jpg") || e.equals("jpeg") || e.equals("gif") || e.equals("webp") || e.equals("pdf")) {
            Share.openExternal(this, f);
        } else {
            dlg().setTitle(f.getName()).setMessage("This file type cannot be edited here. Open it with another app?")
                    .setPositiveButton("Open with…", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            Share.openExternal(ProjectsActivity.this, f);
                        }
                    }).setNegativeButton(android.R.string.cancel, null).show();
        }
    }

    private void apkDialog(final File f) {
        dlg().setTitle(f.getName()).setMessage("Size: " + FileUtil.humanSize(f.length()))
                .setPositiveButton("Install", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Share.installApk(ProjectsActivity.this, f);
                    }
                })
                .setNeutralButton("Share", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Share.shareFile(ProjectsActivity.this, f);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void showAddMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, "New project");
        m.add(0, 2, 1, "New folder");
        m.add(0, 3, 2, "New file");
        m.add(0, 4, 3, "Import project (ZIP)");
        m.add(0, 5, 4, "Export this project (ZIP)");
        m.add(0, 6, 5, "Refresh");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                switch (it.getItemId()) {
                    case 1:
                        Launcher.newProjectDialog(ProjectsActivity.this, new Launcher.ProjectCb() {
                            public void on(File p) {
                                cur = p;
                                refresh();
                            }
                        });
                        break;
                    case 2:
                        newFolder();
                        break;
                    case 3:
                        newFile();
                        break;
                    case 4:
                        pickZip();
                        break;
                    case 5:
                        File p = Storage.projectOf(ProjectsActivity.this, cur);
                        if (p == null) toast("Open a project folder first");
                        else exportZip(p);
                        break;
                    default:
                        refresh();
                }
                return true;
            }
        });
        pm.show();
    }

    private void showRowMenu(View anchor, final File f) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, "Open");
        m.add(0, 2, 1, "Rename");
        m.add(0, 3, 2, "Duplicate");
        m.add(0, 4, 3, "Delete");
        if (f.isDirectory()) m.add(0, 5, 4, "Export as ZIP");
        else m.add(0, 6, 4, "Share");
        if (f.isDirectory() && Storage.isRoot(this, f.getParentFile())) m.add(0, 7, 5, "Set as current project");
        m.add(0, 8, 6, "Properties");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                switch (it.getItemId()) {
                    case 1:
                        open(f);
                        break;
                    case 2:
                        rename(f);
                        break;
                    case 3:
                        duplicate(f);
                        break;
                    case 4:
                        delete(f);
                        break;
                    case 5:
                        exportZip(f);
                        break;
                    case 6:
                        Share.shareFile(ProjectsActivity.this, f);
                        break;
                    case 7:
                        Storage.setCurrent(f);
                        toast(f.getName() + " is now the current project");
                        break;
                    default:
                        dlg().setTitle(f.getName()).setMessage(Storage.relative(ProjectsActivity.this, f) + "\n\n"
                                + (f.isDirectory() ? FileUtil.countFiles(f) + " files" : FileUtil.humanSize(f.length()))
                                + "\nModified: " + new Date(f.lastModified()))
                                .setPositiveButton(android.R.string.ok, null).show();
                }
                return true;
            }
        });
        pm.show();
    }

    private void newFolder() {
        promptText("New folder", "Folder name", "", new TextCb() {
            public void onText(String n) {
                n = n.trim();
                String err = FileUtil.validateName(n);
                if (err != null) {
                    toast(err);
                    return;
                }
                File d = new File(cur, n);
                if (d.exists()) toast("Already exists");
                else if (!d.mkdirs()) toast("Could not create folder");
                refresh();
            }
        });
    }

    private void newFile() {
        if (Storage.isRoot(this, cur)) {
            toast("Open a project first (files live inside projects)");
            return;
        }
        promptText("New file", "e.g. Main.java, index.html", "", new TextCb() {
            public void onText(String n) {
                n = n.trim();
                String err = FileUtil.validateName(n);
                if (err != null) {
                    toast(err);
                    return;
                }
                File f = new File(cur, n);
                if (f.exists()) {
                    toast("Already exists");
                    return;
                }
                try {
                    FileUtil.writeText(f, Launcher.starterContent(n));
                    refresh();
                    if (Lang.isText(f)) openInEditor(f);
                } catch (IOException e) {
                    showError("Cannot create file", e);
                }
            }
        });
    }

    private void rename(final File f) {
        promptText("Rename", "New name", f.getName(), new TextCb() {
            public void onText(String n) {
                n = n.trim();
                String err = FileUtil.validateName(n);
                if (err != null) {
                    toast(err);
                    return;
                }
                File t = new File(f.getParentFile(), n);
                if (t.exists()) {
                    toast("A file with that name exists");
                    return;
                }
                if (!f.renameTo(t)) toast("Rename failed");
                else if (f.getAbsolutePath().equals(Prefs.currentProject())) Storage.setCurrent(t);
                refresh();
            }
        });
    }

    private void duplicate(final File f) {
        execute("Copying…", new Job<File>() {
            public File run() throws Exception {
                File t = FileUtil.unique(f.getParentFile(), f.getName());
                FileUtil.copy(f, t);
                return t;
            }

            public void done(File t) {
                toast("Created " + t.getName());
                refresh();
            }
        });
    }

    private void delete(final File f) {
        String what = f.isDirectory() ? "folder \"" + f.getName() + "\" and everything in it" : "\"" + f.getName() + "\"";
        confirm("Delete", "Permanently delete " + what + "? This cannot be undone.", new Runnable() {
            public void run() {
                execute("Deleting…", new Job<Boolean>() {
                    public Boolean run() {
                        return FileUtil.deleteRecursive(f);
                    }

                    public void done(Boolean ok) {
                        if (!ok) toast("Some files could not be deleted");
                        if (f.getAbsolutePath().equals(Prefs.currentProject())) Storage.setCurrent(null);
                        refresh();
                    }
                });
            }
        });
    }

    // ---------------------------------------------------------------- ZIP

    private void exportZip(final File project) {
        execute("Creating ZIP…", new Job<File>() {
            public File run() throws Exception {
                return Storage.exportZip(ProjectsActivity.this, project);
            }

            public void done(final File zip) {
                dlg().setTitle("Export complete")
                        .setMessage("Saved to\n" + Storage.relative(ProjectsActivity.this, zip) + "\n(" + FileUtil.humanSize(zip.length()) + ")")
                        .setPositiveButton("Share", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                Share.shareFile(ProjectsActivity.this, zip);
                            }
                        }).setNegativeButton("Close", null).show();
                refresh();
            }
        });
    }

    private void pickZip() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("application/zip");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Choose a project ZIP"), REQ_ZIP);
        } catch (android.content.ActivityNotFoundException e) {
            toast("No file picker found on this device");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ZIP || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        execute("Importing…", new Job<File>() {
            public File run() throws Exception {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException("Cannot read the selected file");
                try {
                    String n = uri.getLastPathSegment();
                    if (n != null) {
                        n = n.substring(n.lastIndexOf('/') + 1);
                        if (n.toLowerCase(Locale.US).endsWith(".zip")) n = n.substring(0, n.length() - 4);
                    }
                    return Storage.importZip(ProjectsActivity.this, in, n);
                } finally {
                    FileUtil.close(in);
                }
            }

            public void done(File p) {
                Storage.setCurrent(p);
                cur = Storage.root(ProjectsActivity.this);
                refresh();
                toast("Imported " + p.getName());
            }
        });
    }

    private void importZipFile(final File zip) {
        confirm("Import ZIP", "Extract \"" + zip.getName() + "\" as a new project?", new Runnable() {
            public void run() {
                execute("Importing…", new Job<File>() {
                    public File run() throws Exception {
                        InputStream in = new java.io.FileInputStream(zip);
                        try {
                            String n = zip.getName();
                            if (n.toLowerCase(Locale.US).endsWith(".zip")) n = n.substring(0, n.length() - 4);
                            return Storage.importZip(ProjectsActivity.this, in, n);
                        } finally {
                            FileUtil.close(in);
                        }
                    }

                    public void done(File p) {
                        Storage.setCurrent(p);
                        cur = Storage.root(ProjectsActivity.this);
                        refresh();
                        toast("Imported " + p.getName());
                    }
                });
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (searchRow.getVisibility() == View.VISIBLE) {
            search.setText("");
            searchRow.setVisibility(View.GONE);
            return;
        }
        if (!Storage.isRoot(this, cur) && cur.getParentFile() != null && Storage.isInside(this, cur.getParentFile())) {
            cur = cur.getParentFile();
            refresh();
            return;
        }
        super.onBackPressed();
    }
}
