package com.androidbuilderpro;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Creates real project folders from the templates stored in assets/templates. */
public final class TemplateFactory {

    public static final class Template {
        public final String id;
        public final String title;
        public final String desc;
        public final boolean android;
        public final int icon;

        public String cat() {
            if (android) return "android";
            return id.startsWith("game_") ? "games" : "web";
        }

        Template(String id, String title, String desc, boolean android, int icon) {
            this.id = id;
            this.title = title;
            this.desc = desc;
            this.android = android;
            this.icon = icon;
        }
    }

    private static final List<Template> ALL = new ArrayList<Template>();

    static {
        ALL.add(new Template("calculator", "Calculator App", "Four-function calculator with decimal and percent", true, R.drawable.tpl_calc));
        ALL.add(new Template("login", "Login App", "Register / sign in with hashed password stored locally", true, R.drawable.tpl_login));
        ALL.add(new Template("youtube", "YouTube-style UI Demo", "Video feed with search bar, chips and cards", true, R.drawable.tpl_youtube));
        ALL.add(new Template("notes", "Notes App", "Create, edit and delete notes (saved locally)", true, R.drawable.tpl_notes));
        ALL.add(new Template("todo", "To-Do App", "Task list with check-off and clear completed", true, R.drawable.tpl_todo));
        ALL.add(new Template("weather", "Weather App", "Live weather by city (Open-Meteo, no API key)", true, R.drawable.tpl_weather));
        ALL.add(new Template("webview", "WebView App", "In-app browser with address bar and progress", true, R.drawable.tpl_webview));
        ALL.add(new Template("custom", "Custom Android App", "Clean starter Activity to build on", true, R.drawable.tpl_custom));
        ALL.add(new Template("web_starter", "HTML Starter", "index.html + style.css + script.js", false, R.drawable.tpl_html));
        ALL.add(new Template("game_snake", "Snake Game", "Playable HTML5 canvas game with touch + keyboard", false, R.drawable.tpl_game));
        ALL.add(new Template("web_landing", "Landing Page", "Responsive landing page with hero and cards", false, R.drawable.tpl_landing));
    }

    private TemplateFactory() {
    }

    public static List<Template> all() {
        return ALL;
    }

    public static Template find(String id) {
        for (Template t : ALL) if (t.id.equals(id)) return t;
        return null;
    }

    public static String defaultPackage(String name) {
        String s = name == null ? "" : name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
        if (s.length() == 0 || Character.isDigit(s.charAt(0))) s = "app" + s;
        return "com.example." + s;
    }

    public static boolean validPackage(String p) {
        return p != null && p.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+");
    }

    /** Builds the project. Throws IOException with a readable message on failure. */
    public static File create(Context c, Template t, String name, String pkg) throws IOException {
        return create(c, t, name, pkg, Storage.root(c));
    }

    /** Same, but into an explicit parent folder (used for throw-away previews in the cache). */
    public static File create(Context c, Template t, String name, String pkg, File root) throws IOException {
        File dest = FileUtil.unique(root, name.trim());
        Map<String, String> repl = new HashMap<String, String>();
        repl.put("%PKG%", pkg);
        repl.put("%NAME%", name.trim().replaceAll("[^A-Za-z0-9 _.-]", "").trim().length() == 0 ? "My App"
                : name.trim().replaceAll("[^A-Za-z0-9 _.-]", "").trim());
        repl.put("%PKGPATH%", pkg.replace('.', '/'));
        AssetManager am = c.getAssets();
        try {
            if (t.android) copyAsset(am, "templates/base_android", dest, repl, pkg);
            copyAsset(am, "templates/" + t.id, dest, repl, pkg);
        } catch (IOException e) {
            FileUtil.deleteRecursive(dest);
            throw e;
        }
        return dest;
    }

    private static void copyAsset(AssetManager am, String path, File dest, Map<String, String> repl, String pkg)
            throws IOException {
        String[] kids = am.list(path);
        if (kids != null && kids.length > 0) {
            if (!dest.exists() && !dest.mkdirs()) throw new IOException("Cannot create " + dest);
            for (String k : kids) {
                String outName = k;
                if (k.equals("PKGDIR")) outName = pkg.replace('.', '/');
                else if (k.equals("gitignore.txt")) outName = ".gitignore";
                copyAsset(am, path + "/" + k, new File(dest, outName), repl, pkg);
            }
            return;
        }
        InputStream in = am.open(path);
        byte[] data;
        try {
            data = FileUtil.readAll(in);
        } finally {
            FileUtil.close(in);
        }
        String ext = FileUtil.ext(new File(path));
        if (ext.matches("xml|java|gradle|properties|md|html|css|js|txt|pro|json")) {
            String text = new String(data, FileUtil.UTF8);
            for (Map.Entry<String, String> e : repl.entrySet()) text = text.replace(e.getKey(), e.getValue());
            data = text.getBytes(FileUtil.UTF8);
        }
        FileUtil.writeBytes(dest, data);
    }
}
