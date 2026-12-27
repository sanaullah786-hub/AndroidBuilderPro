package com.androidbuilderpro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Dialog to configure the AI endpoint, key and model. The key is stored encrypted (SecureStore). */
public final class AiSettings {

    private AiSettings() {
    }

    public static String summary() {
        String prov = Prefs.aiProvider().equals(AiClient.PROV_ANTHROPIC) ? "Anthropic" : "OpenAI-compatible";
        return prov + "  •  " + Prefs.aiModel() + "  •  " + (SecureStore.hasApiKey() ? "key saved" : "no key");
    }

    public static void show(final BaseActivity a, final Runnable onChanged) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(20), a.dp(6), a.dp(20), 0);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        box.addView(label(a, "Provider"));
        final Spinner prov = new Spinner(a);
        final String[] provNames = {"OpenAI-compatible (OpenAI, OpenRouter, Groq, Ollama…)", "Anthropic"};
        prov.setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_spinner_dropdown_item, provNames));
        prov.setSelection(Prefs.aiProvider().equals(AiClient.PROV_ANTHROPIC) ? 1 : 0);
        box.addView(prov, lp);

        box.addView(label(a, "API URL"));
        final EditText url = new EditText(a);
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(Prefs.aiUrl());
        box.addView(url, lp);

        box.addView(label(a, SecureStore.hasApiKey() ? "API key (saved — leave empty to keep it)" : "API key"));
        final EditText key = new EditText(a);
        key.setSingleLine(true);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (SecureStore.hasApiKey()) key.setHint(SecureStore.mask(SecureStore.loadApiKey(a)));
        box.addView(key, lp);

        box.addView(label(a, "Model"));
        final EditText model = new EditText(a);
        model.setSingleLine(true);
        model.setText(Prefs.aiModel());
        box.addView(model, lp);
        TextView hint = label(a, "Model names are examples — use the exact name from your provider's model list.");
        hint.setTextSize(11);
        box.addView(hint);

        final TextView result = new TextView(a);
        result.setPadding(0, a.dp(8), 0, 0);
        box.addView(result);

        prov.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            boolean first = true;

            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (first) {
                    first = false;
                    return;
                }
                String cur = url.getText().toString().trim();
                if (pos == 1 && (cur.equals(AiClient.URL_OPENAI) || cur.length() == 0)) {
                    url.setText(AiClient.URL_ANTHROPIC);
                    model.setText("claude-sonnet-5-5");
                } else if (pos == 0 && (cur.equals(AiClient.URL_ANTHROPIC) || cur.length() == 0)) {
                    url.setText(AiClient.URL_OPENAI);
                    model.setText("gpt-4o-mini");
                }
            }

            public void onNothingSelected(AdapterView<?> p) {
            }
        });

        final AlertDialog d = a.dlg().setTitle("AI API Settings").setView(wrap(a, box))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton("Test connection", null)
                .setNegativeButton(android.R.string.cancel, null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface di) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (save(a, prov, url, key, model, result)) {
                            d.dismiss();
                            if (onChanged != null) onChanged.run();
                        }
                    }
                });
                d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (!save(a, prov, url, key, model, result)) return;
                        result.setTextColor(0xFF9AA6D0);
                        result.setText("Testing…");
                        a.execute(null, new BaseActivity.Job<String>() {
                            public String run() throws Exception {
                                List<AiClient.Msg> m = new ArrayList<AiClient.Msg>();
                                m.add(new AiClient.Msg("user", "Reply with the single word OK."));
                                return AiClient.chat(a, m, "You are a connectivity test. Answer very briefly.");
                            }

                            public void done(String r) {
                                result.setTextColor(0xFF2EDB5B);
                                result.setText("Connected ✓  Model replied: " + r.trim().substring(0, Math.min(40, r.trim().length())));
                                if (onChanged != null) onChanged.run();
                            }

                            public void fail(BaseActivity act, Exception e) {
                                result.setTextColor(0xFFFF5370);
                                result.setText("Failed: " + e.getMessage());
                            }
                        });
                    }
                });
            }
        });
        d.show();
    }

    private static boolean save(BaseActivity a, Spinner prov, EditText url, EditText key, EditText model, TextView result) {
        String u = url.getText().toString().trim();
        if (!(u.startsWith("https://") || u.startsWith("http://"))) {
            url.setError("Must start with https://");
            return false;
        }
        if (u.startsWith("http://") && !AiClient.isLocalUrl(u)) {
            url.setError("http:// is only allowed for localhost, 127.0.0.1 and 10.0.2.2");
            return false;
        }
        String m = model.getText().toString().trim();
        if (m.length() == 0) {
            model.setError("Required");
            return false;
        }
        Prefs.setAiProvider(prov.getSelectedItemPosition() == 1 ? AiClient.PROV_ANTHROPIC : AiClient.PROV_OPENAI);
        Prefs.setAiUrl(u);
        Prefs.setAiModel(m);
        String k = key.getText().toString().trim();
        if (k.length() > 0) {
            try {
                SecureStore.saveApiKey(a, k);
                key.setText("");
                key.setHint(SecureStore.mask(k));
            } catch (Exception e) {
                result.setTextColor(0xFFFF5370);
                result.setText("Could not store the key securely: " + e.getMessage());
                return false;
            }
        }
        return true;
    }

    private static TextView label(BaseActivity a, String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(12);
        t.setPadding(0, a.dp(10), 0, 0);
        t.setTextColor(0xFF9AA6D0);
        return t;
    }

    private static View wrap(BaseActivity a, View v) {
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(v);
        return sv;
    }
}
