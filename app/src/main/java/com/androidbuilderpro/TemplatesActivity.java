package com.androidbuilderpro;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Template gallery: every entry creates a real, editable project. */
public class TemplatesActivity extends BaseActivity {

    private final List<TemplateFactory.Template> shown = new ArrayList<TemplateFactory.Template>();
    private String category = "android";
    private int selected = -1;
    private GridView grid;
    private BaseAdapter adapter;
    private TextView[] tabs;
    private final String[] cats = {"android", "web", "games"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_templates);
        setupToolbar(getString(R.string.templates), R.drawable.ic_star, false);
        tint((ImageView) findViewById(R.id.tb_icon), 0xFFFFC400);
        bindNav(R.id.nav_templates);
        grid = (GridView) findViewById(R.id.tp_grid);

        addAction(R.drawable.ic_search, R.string.search_hint, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                promptText("Search templates", "Name", "", new TextCb() {
                    public void onText(String q) {
                        q = q.trim().toLowerCase();
                        for (int i = 0; i < cats.length; i++) {
                            for (TemplateFactory.Template t : TemplateFactory.all()) {
                                if (t.title.toLowerCase().contains(q) && q.length() > 0) {
                                    setCategory(t.cat());
                                    for (int k = 0; k < shown.size(); k++) if (shown.get(k) == t) selected = k;
                                    adapter.notifyDataSetChanged();
                                    return;
                                }
                            }
                        }
                        toast("No template matches \"" + q + "\"");
                    }
                });
            }
        });

        LinearLayout tabRow = (LinearLayout) findViewById(R.id.tp_tabs);
        int[] labels = {R.string.cat_android, R.string.cat_web, R.string.cat_games};
        tabs = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(15);
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.leftMargin = dp(3);
            lp.rightMargin = dp(3);
            tabRow.addView(t, lp);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    setCategory(cats[idx]);
                }
            });
            tabs[i] = t;
        }
        adapter = new BaseAdapter() {
            public int getCount() {
                return shown.size();
            }

            public Object getItem(int i) {
                return shown.get(i);
            }

            public long getItemId(int i) {
                return i;
            }

            public View getView(int i, View v, ViewGroup p) {
                if (v == null) v = LayoutInflater.from(TemplatesActivity.this).inflate(R.layout.item_template, p, false);
                TemplateFactory.Template t = shown.get(i);
                ((ImageView) v.findViewById(R.id.it_icon)).setImageResource(t.icon);
                ((TextView) v.findViewById(R.id.it_title)).setText(t.title);
                ((TextView) v.findViewById(R.id.it_desc)).setText(t.desc);
                if (i == selected) {
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(attrColor(R.attr.abSurface));
                    g.setCornerRadius(dp(16));
                    g.setStroke(dp(2), getResources().getColor(R.color.gold));
                    v.setBackgroundDrawable(g);
                } else {
                    setBg(v, Prefs.dark() ? R.drawable.bg_card_dark : R.drawable.bg_card_light);
                }
                return v;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                selected = pos;
                adapter.notifyDataSetChanged();
            }
        });
        findViewById(R.id.tp_use).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (selected < 0 || selected >= shown.size()) {
                    toast("Tap a template first");
                    return;
                }
                useTemplate(shown.get(selected));
            }
        });
        setCategory("android");
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNav(R.id.nav_templates);
    }

    private void setCategory(String c) {
        category = c;
        shown.clear();
        for (TemplateFactory.Template t : TemplateFactory.all()) if (t.cat().equals(c)) shown.add(t);
        selected = -1;
        for (int i = 0; i < 3; i++) {
            boolean sel = cats[i].equals(c);
            tabs[i].setBackgroundResource(sel ? R.drawable.tab_selected : R.drawable.tab_normal);
            tabs[i].setTextColor(sel ? 0xFFFFFFFF : attrColor(R.attr.abTextDim));
        }
        adapter.notifyDataSetChanged();
    }

    private void useTemplate(final TemplateFactory.Template t) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Project name");
        name.setText(t.title.replaceAll("[^A-Za-z0-9]", ""));
        box.addView(name);
        final EditText pkg = new EditText(this);
        pkg.setSingleLine(true);
        pkg.setHint("Package name");
        pkg.setText(TemplateFactory.defaultPackage(name.getText().toString()));
        if (t.android) box.addView(pkg);
        final android.app.AlertDialog d = dlg().setTitle(t.title).setView(box)
                .setPositiveButton("Create", null).setNeutralButton("Preview", null)
                .setNegativeButton(android.R.string.cancel, null).create();
        d.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            public void onShow(android.content.DialogInterface di) {
                d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        final String p = t.android ? pkg.getText().toString().trim() : "";
                        final String n = name.getText().toString().trim();
                        if (t.android && !TemplateFactory.validPackage(p)) {
                            pkg.setError("Use a name like com.example.myapp (lowercase)");
                            return;
                        }
                        if (FileUtil.validateName(n) != null) {
                            name.setError(FileUtil.validateName(n));
                            return;
                        }
                        // Nothing is added to your projects: the template is expanded into the cache and shown.
                        execute("Preparing preview…", new Job<File>() {
                            public File run() throws Exception {
                                File tmp = new File(getCacheDir(), "template_preview");
                                FileUtil.deleteRecursive(tmp);
                                tmp.mkdirs();
                                return TemplateFactory.create(TemplatesActivity.this, t, n, p, tmp);
                            }

                            public void done(File dir) {
                                Intent pv = new Intent(TemplatesActivity.this, PreviewHubActivity.class);
                                pv.putExtra(PreviewHubActivity.EXTRA_DIR, dir.getAbsolutePath());
                                pv.putExtra(PreviewHubActivity.EXTRA_TITLE, "Template: " + t.title);
                                startActivity(pv);
                            }
                        });
                    }
                });
                d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        final String n = name.getText().toString().trim();
                        String err = FileUtil.validateName(n);
                        if (err != null) {
                            name.setError(err);
                            return;
                        }
                        final String p = t.android ? pkg.getText().toString().trim() : "";
                        if (t.android && !TemplateFactory.validPackage(p)) {
                            pkg.setError("Use a name like com.example.myapp (lowercase)");
                            return;
                        }
                        d.dismiss();
                        execute("Creating " + n + "…", new Job<File>() {
                            public File run() throws Exception {
                                return TemplateFactory.create(TemplatesActivity.this, t, n, p);
                            }

                            public void done(File dir) {
                                Storage.setCurrent(dir);
                                Intent i = new Intent(TemplatesActivity.this, ProjectsActivity.class);
                                i.putExtra(ProjectsActivity.EXTRA_DIR, dir.getAbsolutePath());
                                startActivity(i);
                                toast("Project created: " + dir.getName());
                            }
                        });
                    }
                });
            }
        });
        d.show();
    }
}
