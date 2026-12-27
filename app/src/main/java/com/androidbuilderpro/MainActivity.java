package com.androidbuilderpro;

import com.androidbuilderpro.editor.Lang;

import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.io.File;

/** Home dashboard with the module tiles. */
public class MainActivity extends BaseActivity {

    private static final class Tile {
        final int title, icon, bg;
        final Runnable action;

        Tile(int title, int icon, int bg, Runnable action) {
            this.title = title;
            this.icon = icon;
            this.bg = bg;
            this.action = action;
        }
    }

    private long lastBack;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        bindNav(R.id.nav_home);
        Diagnostics.offerCrashReport(this);

        TextView title = (TextView) findViewById(R.id.main_title);
        SpannableStringBuilder sb = new SpannableStringBuilder("Android Builder ");
        int s = sb.length();
        sb.append("Pro");
        sb.setSpan(new ForegroundColorSpan(getResources().getColor(R.color.gold)), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(sb);

        findViewById(R.id.main_menu).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu(v);
            }
        });
        findViewById(R.id.main_pro).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg().setTitle("Android Builder Pro")
                        .setMessage("Every feature in this build is unlocked. The crown is just the Pro badge — there is no "
                                + "subscription or in-app purchase in this app.")
                        .setPositiveButton(android.R.string.ok, null).show();
            }
        });
        buildGrid();
    }

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, getString(R.string.projects));
        m.add(0, 2, 1, getString(R.string.templates));
        m.add(0, 3, 2, getString(R.string.settings));
        m.add(0, 4, 3, "About");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem it) {
                switch (it.getItemId()) {
                    case 1:
                        navigate(ProjectsActivity.class);
                        return true;
                    case 2:
                        navigate(TemplatesActivity.class);
                        return true;
                    case 3:
                        navigate(SettingsActivity.class);
                        return true;
                    default:
                        SettingsActivity.showAbout(MainActivity.this);
                        return true;
                }
            }
        });
        pm.show();
    }

    private void buildGrid() {
        final BaseActivity me = this;
        Tile[] tiles = {
                new Tile(R.string.tile_new, R.drawable.ic_folder_plus, R.drawable.tile_new, new Runnable() {
                    public void run() {
                        Launcher.newProjectDialog(me, new Launcher.ProjectCb() {
                            public void on(File p) {
                                Intent i = new Intent(me, ProjectsActivity.class);
                                i.putExtra(ProjectsActivity.EXTRA_DIR, p.getAbsolutePath());
                                startActivity(i);
                            }
                        });
                    }
                }),
                new Tile(R.string.tile_java, R.drawable.ic_java, R.drawable.tile_java, lang(Lang.JAVA, false)),
                new Tile(R.string.tile_kotlin, R.drawable.ic_kotlin, R.drawable.tile_kotlin, lang(Lang.KOTLIN, false)),
                new Tile(R.string.tile_xml, R.drawable.ic_xml, R.drawable.tile_xml, lang(Lang.XML, true)),
                new Tile(R.string.tile_html, R.drawable.ic_html, R.drawable.tile_html, lang(Lang.HTML, true)),
                new Tile(R.string.tile_css, R.drawable.ic_css, R.drawable.tile_css, lang(Lang.CSS, false)),
                new Tile(R.string.tile_js, R.drawable.ic_js, R.drawable.tile_js, lang(Lang.JS, false)),
                new Tile(R.string.tile_ai, R.drawable.ic_robot, R.drawable.tile_ai, new Runnable() {
                    public void run() {
                        navigate(AiActivity.class);
                    }
                }),
                new Tile(R.string.tile_build, R.drawable.ic_android, R.drawable.tile_build, new Runnable() {
                    public void run() {
                        startActivity(new Intent(me, BuildActivity.class));
                        overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out);
                    }
                }),
        };
        LinearLayout grid = (LinearLayout) findViewById(R.id.main_grid);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int gap = dp(10);
        int size = (screenW - dp(28) - gap * 2) / 3;
        LinearLayout row = null;
        for (int i = 0; i < tiles.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size);
                rp.bottomMargin = gap;
                grid.addView(row, rp);
            }
            final Tile t = tiles[i];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackgroundResource(t.bg);
            cell.setPadding(dp(4), dp(4), dp(4), dp(4));
            cell.setClickable(true);
            ImageView iv = new ImageView(this);
            iv.setImageResource(t.icon);
            iv.setColorFilter(0xFFFFFFFF);
            iv.setContentDescription(getString(t.title));
            cell.addView(iv, new LinearLayout.LayoutParams(size * 42 / 100, size * 42 / 100));
            TextView tv = new TextView(this);
            tv.setText(t.title);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(13);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.topMargin = dp(6);
            cell.addView(tv, tp);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    t.action.run();
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i % 3 != 2) cp.rightMargin = gap;
            row.addView(cell, cp);
        }
    }

    private Runnable lang(final String lang, final boolean designer) {
        return new Runnable() {
            public void run() {
                Launcher.openLanguage(MainActivity.this, lang, designer);
            }
        };
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNav(R.id.nav_home);
        View card = findViewById(R.id.main_continue);
        final File proj = Storage.currentProject(this);
        if (proj == null) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.main_cont_title)).setText(proj.getName());
        String last = Prefs.lastFile();
        final File lf = last.length() > 0 ? new File(last) : null;
        final boolean ok = lf != null && lf.isFile() && lf.getAbsolutePath().startsWith(proj.getAbsolutePath() + File.separator);
        ((TextView) findViewById(R.id.main_cont_sub)).setText(ok ? "Last file: " + Launcher.relName(proj, lf) : Storage.relative(this, proj));
        findViewById(R.id.main_cont_btn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ok) {
                    Launcher.openEditor(MainActivity.this, lf, false);
                } else {
                    Intent i = new Intent(MainActivity.this, ProjectsActivity.class);
                    i.putExtra(ProjectsActivity.EXTRA_DIR, proj.getAbsolutePath());
                    startActivity(i);
                }
            }
        });
    }

    @Override
    public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (now - lastBack < 2000) {
            finish();
        } else {
            lastBack = now;
            toast("Press back again to exit");
        }
    }
}
