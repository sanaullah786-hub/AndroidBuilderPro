package com.androidbuilderpro;

import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;

/** All app settings: appearance, language, editor, AI API, storage, privacy, build tools, about. */
public class SettingsActivity extends BaseActivity {

    private LinearLayout list;
    private Switch darkSw, lightSw;
    private boolean syncing;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        setupToolbar(getString(R.string.settings), R.drawable.ic_gear, false);
        ((ImageView) findViewById(R.id.tb_icon)).setColorFilter(0xFF9FB4FF);
        bindNav(R.id.nav_settings);
        list = (LinearLayout) findViewById(R.id.st_list);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNav(R.id.nav_settings);
    }

    private void build() {
        list.removeAllViews();
        // ---- appearance
        header(R.string.set_appearance);
        darkSw = new Switch(this);
        lightSw = new Switch(this);
        darkSw.setChecked(Prefs.dark());
        lightSw.setChecked(!Prefs.dark());
        row(R.drawable.ic_moon, getString(R.string.set_dark), null, darkSw, null);
        row(R.drawable.ic_star, getString(R.string.set_light), null, lightSw, null);
        darkSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                if (!syncing) setTheme(on);
            }
        });
        lightSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                if (!syncing) setTheme(!on);
            }
        });

        // ---- language
        header(R.string.set_language);
        row(R.drawable.ic_globe, langName(Prefs.lang()), "Interface language (main screens)", null, new Runnable() {
            public void run() {
                pickLanguage();
            }
        });

        // ---- editor
        header(R.string.set_editor);
        row(R.drawable.ic_edit, "Font size", Prefs.fontSize() + " sp", null, new Runnable() {
            public void run() {
                final String[] opts = {"10", "12", "13", "14", "16", "18", "20", "24"};
                dlg().setTitle("Font size (sp)").setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Prefs.setFontSize(Integer.parseInt(opts[w]));
                        build();
                    }
                }).show();
            }
        });
        row(R.drawable.ic_format, "Tab size", Prefs.tabSize() + " spaces", null, new Runnable() {
            public void run() {
                final String[] opts = {"2", "4", "8"};
                dlg().setTitle("Tab size").setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Prefs.setTabSize(Integer.parseInt(opts[w]));
                        build();
                    }
                }).show();
            }
        });
        toggle(R.drawable.ic_format, "Word wrap", Prefs.wordWrap(), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setWordWrap(on);
            }
        });
        toggle(R.drawable.ic_file, "Line numbers", Prefs.lineNumbers(), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setLineNumbers(on);
            }
        });
        toggle(R.drawable.ic_format, "Auto indent", Prefs.autoIndent(), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setAutoIndent(on);
            }
        });
        toggle(R.drawable.ic_format, "Auto-close brackets & quotes", Prefs.autoClose(), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setAutoClose(on);
            }
        });
        toggle(R.drawable.ic_save, "Auto save", Prefs.autoSave(), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setAutoSave(on);
            }
        });

        // ---- AI
        header(R.string.set_ai);
        row(R.drawable.ic_key, "Provider, URL, API key, model", AiSettings.summary(), null, new Runnable() {
            public void run() {
                AiSettings.show(SettingsActivity.this, new Runnable() {
                    public void run() {
                        build();
                    }
                });
            }
        });

        // ---- storage
        header(R.string.set_storage);
        final File root = Storage.root(this);
        row(R.drawable.ic_folder, "Workspace folder", root.getAbsolutePath(), null, null);
        final Switch shared = new Switch(this);
        shared.setChecked(Prefs.sharedWorkspace() && Perm.hasStorage(this));
        row(R.drawable.ic_zip, "Use shared storage", "/sdcard/AndroidBuilder — visible to other apps (needs permission)", shared, null);
        shared.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                if (!syncing) switchStorage(on);
            }
        });

        // ---- privacy
        header(R.string.set_privacy);
        row(R.drawable.ic_lock, "Privacy & security", "How your data and API key are handled", null, new Runnable() {
            public void run() {
                showPrivacy();
            }
        });

        // ---- build tools
        header(R.string.set_build_tools);
        BuildEnv env = BuildEnv.detect(this);
        row(R.drawable.ic_android, "Android SDK", env.sdkDir != null ? "Found: " + env.sdkDir.getAbsolutePath() : "Not found on this device",
                null, new Runnable() {
                    public void run() {
                        dlg().setTitle("Build tools").setMessage(BuildEnv.detect(SettingsActivity.this).summary()
                                + "\n\nAndroid phones do not ship javac, aapt2, d8 or Gradle, so this app cannot compile an APK itself. "
                                + "Use AIDE, Android Studio or the cloud workflow from the Build APK screen.")
                                .setPositiveButton(android.R.string.ok, null).show();
                    }
                });
        row(R.drawable.ic_rocket, "AIDE", env.aideInstalled ? "Installed — import the exported ZIP project" : "Not installed",
                null, null);

        // ---- about
        row(R.drawable.ic_info, "Diagnostics", "View, share or clear the app log and crash report", null, new Runnable() {
            public void run() {
                Diagnostics.show(SettingsActivity.this);
            }
        });
        header(R.string.set_about);
        row(R.drawable.ic_info, "About Android Builder Pro", "Version, license, credits", null, new Runnable() {
            public void run() {
                showAbout(SettingsActivity.this);
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    private void setTheme(boolean dark) {
        if (Prefs.dark() == dark) return;
        Prefs.setDark(dark);
        recreate();
    }

    private static String langName(String l) {
        if (l.equals("es")) return "Español";
        if (l.equals("ur")) return "اردو (Urdu)";
        return "English";
    }

    private void pickLanguage() {
        final String[] codes = {"en", "es", "ur"};
        String[] names = {"English", "Español", "اردو (Urdu)"};
        int sel = 0;
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(Prefs.lang())) sel = i;
        dlg().setTitle(R.string.set_language).setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                d.dismiss();
                if (!codes[w].equals(Prefs.lang())) {
                    Prefs.setLang(codes[w]);
                    recreate();
                }
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void switchStorage(final boolean toShared) {
        if (toShared && !Perm.hasStorage(this)) {
            Perm.requestStorage(this);
            syncSwitch(false);
            return;
        }
        final Runnable go = new Runnable() {
            public void run() {
                execute("Copying projects…", new Job<Integer>() {
                    public Integer run() throws Exception {
                        return Storage.switchWorkspace(SettingsActivity.this, toShared);
                    }

                    public void done(Integer n) {
                        toast(n + " item(s) copied");
                        build();
                    }

                    public void fail(BaseActivity a, Exception e) {
                        Prefs.setSharedWorkspace(!toShared);
                        super.fail(a, e);
                        build();
                    }
                });
            }
        };
        dlg().setTitle(toShared ? "Use shared storage" : "Use app storage")
                .setMessage("Your projects will be copied to the new location. The old copies are kept so nothing is lost.")
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        go.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        syncSwitch(!toShared);
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    public void onCancel(DialogInterface d) {
                        syncSwitch(!toShared);
                    }
                })
                .show();
    }

    private void syncSwitch(boolean value) {
        syncing = true;
        build();
        syncing = false;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == Perm.REQ_STORAGE) {
            if (Perm.granted(results)) switchStorage(true);
            else toast("Storage permission denied — staying in app storage");
        }
    }

    private void showPrivacy() {
        String key = SecureStore.hasApiKey() ? "An API key is saved (encrypted)." : "No API key is saved.";
        dlg().setTitle("Privacy & security")
                .setMessage("• Your projects stay on this device in the workspace folder. Nothing is uploaded by the app.\n\n"
                        + "• The only network use: AI requests (to the URL you configure, containing your prompt and any file you attach), "
                        + "the HTML preview of your own pages, and templates such as Weather that call public APIs.\n\n"
                        + "• API key: encrypted with AES-256-GCM using the Android Keystore (Android 6+), never written to logs, "
                        + "and sent only to your configured API URL. On Android 4.x–5.x a software key is used instead.\n\n"
                        + "• Plain http:// is blocked for AI endpoints except local servers.\n\n" + key)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton("Delete API key", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        SecureStore.clearApiKey();
                        toast("API key deleted");
                        build();
                    }
                }).show();
    }

    public static void showAbout(BaseActivity a) {
        String v = "1.1.0";
        try {
            v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        a.dlg().setTitle("Android Builder Pro")
                .setMessage("Version " + v + "\nminSdk 14 · targetSdk 29 · Java\n\n"
                        + "A mobile IDE for Android and web projects: editors for Java, Kotlin, XML, HTML, CSS and JavaScript, "
                        + "project manager with ZIP import/export, templates, AI assistant, HTML/XML live preview and project validation.\n\n"
                        + "Honest limits: the app cannot compile an APK on the phone itself. Use AIDE, Android Studio or the cloud "
                        + "workflow (Build APK screen).")
                .setPositiveButton(android.R.string.ok, null).show();
    }

    // ---------------------------------------------------------------- row builders

    private void header(int res) {
        TextView t = new TextView(this);
        t.setText(res);
        t.setTextColor(attrColor(R.attr.abText));
        t.setTextSize(17);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(16), dp(18), dp(16), dp(8));
        list.addView(t);
    }

    private void toggle(int icon, String title, boolean checked, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setChecked(checked);
        s.setOnCheckedChangeListener(l);
        row(icon, title, null, s, null);
    }

    private void row(int icon, String title, String subtitle, View right, final Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(10), dp(16), dp(10));
        r.setBackgroundResource(Prefs.dark() ? R.drawable.bg_card_dark : R.drawable.bg_card_light);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(0xFFFFC400, PorterDuff.Mode.SRC_IN);
        r.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(attrColor(R.attr.abText));
        t.setTextSize(16);
        col.addView(t);
        if (subtitle != null) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextColor(attrColor(R.attr.abTextDim));
            s.setTextSize(12);
            col.addView(s);
        }
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = dp(14);
        r.addView(col, cp);
        if (right != null) r.addView(right);
        else if (click != null) {
            ImageView ch = new ImageView(this);
            ch.setImageResource(R.drawable.ic_chevron);
            ch.setColorFilter(attrColor(R.attr.abTextDim), PorterDuff.Mode.SRC_IN);
            r.addView(ch, new LinearLayout.LayoutParams(dp(18), dp(18)));
        }
        if (click != null) {
            r.setClickable(true);
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    click.run();
                }
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        lp.bottomMargin = dp(6);
        list.addView(r, lp);
    }
}
