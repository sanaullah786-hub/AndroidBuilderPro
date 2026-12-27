package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lang;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Shared flows used by several screens: choose project, choose file, create project, open language editor. */
public final class Launcher {

    public interface ProjectCb {
        void on(File project);
    }

    public interface FileCb {
        void on(File file);
    }

    private Launcher() {
    }

    // ---------------------------------------------------------------- starter content

    public static String starterName(String lang) {
        if (lang.equals(Lang.JAVA)) return "Main.java";
        if (lang.equals(Lang.KOTLIN)) return "Main.kt";
        if (lang.equals(Lang.XML)) return "activity_main.xml";
        if (lang.equals(Lang.HTML)) return "index.html";
        if (lang.equals(Lang.CSS)) return "style.css";
        if (lang.equals(Lang.JS)) return "script.js";
        return "notes.txt";
    }

    public static String starterContent(String fileName) {
        String base = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
        String ext = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.US) : "";
        String cls = base.replaceAll("[^A-Za-z0-9_]", "");
        if (cls.length() == 0 || Character.isDigit(cls.charAt(0))) cls = "Main" + cls;
        if (ext.equals("java")) {
            return "public class " + cls + " {\n\n    public static void main(String[] args) {\n"
                    + "        System.out.println(\"Hello from " + cls + "\");\n    }\n}\n";
        }
        if (ext.equals("kt")) return "fun main() {\n    println(\"Hello from " + cls + "\")\n}\n";
        if (ext.equals("xml")) {
            return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                    + "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                    + "    android:layout_width=\"match_parent\"\n    android:layout_height=\"match_parent\"\n"
                    + "    android:gravity=\"center\"\n    android:orientation=\"vertical\"\n    android:padding=\"16dp\">\n\n"
                    + "    <TextView\n        android:layout_width=\"wrap_content\"\n        android:layout_height=\"wrap_content\"\n"
                    + "        android:text=\"Hello World!\"\n        android:textSize=\"24sp\"\n        android:textStyle=\"bold\" />\n\n"
                    + "    <Button\n        android:layout_width=\"wrap_content\"\n        android:layout_height=\"wrap_content\"\n"
                    + "        android:layout_marginTop=\"12dp\"\n        android:text=\"Click me\" />\n</LinearLayout>\n";
        }
        if (ext.equals("html") || ext.equals("htm")) {
            return "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n    <meta charset=\"UTF-8\">\n"
                    + "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                    + "    <title>My Website</title>\n    <link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n"
                    + "    <h1>Hello World!</h1>\n    <p>Welcome to Android Builder Pro.</p>\n"
                    + "    <script src=\"script.js\"></script>\n</body>\n</html>\n";
        }
        if (ext.equals("css")) {
            return "body {\n    margin: 0;\n    padding: 24px;\n    font-family: sans-serif;\n"
                    + "    background: #0a0f24;\n    color: #ffffff;\n}\n\nh1 {\n    color: #ffc400;\n}\n";
        }
        if (ext.equals("js")) {
            return "document.addEventListener('DOMContentLoaded', function () {\n"
                    + "    console.log('Ready');\n});\n";
        }
        return "";
    }

    // ---------------------------------------------------------------- project / file selection

    public static void chooseProject(final BaseActivity a, final ProjectCb cb) {
        final List<File> list = Storage.projects(a);
        if (list.isEmpty()) {
            newProjectDialog(a, cb);
            return;
        }
        String[] names = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).getName();
        names[list.size()] = "+  New project…";
        a.dlg().setTitle("Choose project").setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                if (which == list.size()) {
                    newProjectDialog(a, cb);
                } else {
                    Storage.setCurrent(list.get(which));
                    cb.on(list.get(which));
                }
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Uses the current project if there is one, otherwise lets the user choose or create one. */
    public static void ensureProject(BaseActivity a, ProjectCb cb) {
        File cur = Storage.currentProject(a);
        if (cur != null) cb.on(cur);
        else chooseProject(a, cb);
    }

    public static List<File> findFiles(File project, String[] exts, boolean preferLayouts) {
        List<File> all = new ArrayList<File>();
        FileUtil.walk(project, all);
        List<File> out = new ArrayList<File>();
        for (File f : all) {
            String e = FileUtil.ext(f);
            for (String x : exts) {
                if (x.equals(e)) {
                    out.add(f);
                    break;
                }
            }
        }
        final boolean pl = preferLayouts;
        Collections.sort(out, new Comparator<File>() {
            @Override
            public int compare(File x, File y) {
                if (pl) {
                    boolean lx = x.getParentFile() != null && x.getParentFile().getName().startsWith("layout");
                    boolean ly = y.getParentFile() != null && y.getParentFile().getName().startsWith("layout");
                    if (lx != ly) return lx ? -1 : 1;
                }
                return x.getPath().compareToIgnoreCase(y.getPath());
            }
        });
        return out;
    }

    public static void pickFile(final BaseActivity a, String title, final List<File> files, final File base,
                                final FileCb cb, final Runnable onNew) {
        int extra = onNew != null ? 1 : 0;
        String[] names = new String[files.size() + extra];
        for (int i = 0; i < files.size(); i++) names[i] = relName(base, files.get(i));
        if (onNew != null) names[files.size()] = "+  New file…";
        a.dlg().setTitle(title).setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                if (which >= files.size()) onNew.run();
                else cb.on(files.get(which));
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    public static String relName(File base, File f) {
        String bp = base.getAbsolutePath();
        String fp = f.getAbsolutePath();
        if (fp.startsWith(bp + File.separator)) return fp.substring(bp.length() + 1);
        return f.getName();
    }

    // ---------------------------------------------------------------- open editor for a language

    public static void openEditor(BaseActivity a, File f, boolean preview) {
        Intent i = new Intent(a, EditorActivity.class);
        i.putExtra(EditorActivity.EXTRA_PATH, f.getAbsolutePath());
        i.putExtra(EditorActivity.EXTRA_PREVIEW, preview);
        a.startActivity(i);
        a.overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out);
    }

    public static void openLanguage(final BaseActivity a, final String lang, final boolean designer) {
        ensureProject(a, new ProjectCb() {
            @Override
            public void on(final File project) {
                final List<File> files = findFiles(project, Lang.exts(lang), designer);
                final Runnable create = new Runnable() {
                    @Override
                    public void run() {
                        createFileDialog(a, project, lang, designer);
                    }
                };
                if (files.isEmpty()) {
                    create.run();
                } else if (files.size() == 1) {
                    openEditor(a, files.get(0), designer);
                } else {
                    pickFile(a, "Open " + Lang.label(lang) + " file", files, project, new FileCb() {
                        @Override
                        public void on(File f) {
                            openEditor(a, f, designer);
                        }
                    }, create);
                }
            }
        });
    }

    private static File defaultDirFor(File project, String lang) {
        if (lang.equals(Lang.XML)) {
            File d = new File(project, "app/src/main/res/layout");
            if (d.isDirectory()) return d;
            d = new File(project, "res/layout");
            if (d.isDirectory()) return d;
        }
        if (lang.equals(Lang.JAVA) || lang.equals(Lang.KOTLIN)) {
            List<File> existing = findFiles(project, Lang.exts(lang), false);
            if (!existing.isEmpty()) return existing.get(0).getParentFile();
            existing = findFiles(project, new String[]{"java", "kt"}, false);
            if (!existing.isEmpty()) return existing.get(0).getParentFile();
        }
        return project;
    }

    public static void createFileDialog(final BaseActivity a, final File project, final String lang, final boolean designer) {
        final File dir = defaultDirFor(project, lang);
        a.promptText("New " + Lang.label(lang) + " file", "File name", starterName(lang), new BaseActivity.TextCb() {
            @Override
            public void onText(String name) {
                name = name.trim();
                String err = FileUtil.validateName(name);
                if (err != null) {
                    a.toast(err);
                    return;
                }
                if (!name.contains(".")) name = name + "." + Lang.exts(lang)[0];
                File f = new File(dir, name);
                if (f.exists()) {
                    a.toast("A file with this name already exists");
                    return;
                }
                try {
                    FileUtil.writeText(f, starterContent(name));
                    openEditor(a, f, designer);
                } catch (IOException e) {
                    a.showError("Cannot create file", e);
                }
            }
        });
    }

    // ---------------------------------------------------------------- new project

    public static void newProjectDialog(final BaseActivity a, final ProjectCb cb) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        final EditText name = new EditText(a);
        name.setSingleLine(true);
        name.setHint("Project name");
        name.setText("MyApp");
        final Spinner type = new Spinner(a);
        final String[] types = {"Android app (Java)", "HTML website", "Empty project"};
        type.setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_spinner_dropdown_item, types));
        final EditText pkg = new EditText(a);
        pkg.setSingleLine(true);
        pkg.setHint("Package name");
        pkg.setText(TemplateFactory.defaultPackage("MyApp"));
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(type, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(pkg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                pkg.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        final AlertDialog d = a.dlg().setTitle("New project").setView(box)
                .setPositiveButton("Create", null).setNegativeButton(android.R.string.cancel, null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String n = name.getText().toString().trim();
                        String err = FileUtil.validateName(n);
                        if (err != null) {
                            name.setError(err);
                            return;
                        }
                        final int kind = type.getSelectedItemPosition();
                        final String p = pkg.getText().toString().trim();
                        if (kind == 0 && !TemplateFactory.validPackage(p)) {
                            pkg.setError("Use a name like com.example.myapp (lowercase)");
                            return;
                        }
                        d.dismiss();
                        a.execute("Creating project…", new BaseActivity.Job<File>() {
                            @Override
                            public File run() throws Exception {
                                if (kind == 0) return TemplateFactory.create(a, TemplateFactory.find("custom"), n, p);
                                if (kind == 1) return TemplateFactory.create(a, TemplateFactory.find("web_starter"), n, "");
                                return Storage.createEmptyProject(a, n);
                            }

                            @Override
                            public void done(File project) {
                                Storage.setCurrent(project);
                                a.toast("Project created");
                                if (cb != null) cb.on(project);
                            }
                        });
                    }
                });
            }
        });
        d.show();
    }
}
