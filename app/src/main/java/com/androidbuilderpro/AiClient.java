package com.androidbuilderpro;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Talks to OpenAI-compatible chat endpoints or the Anthropic Messages API. The API key never leaves SecureStore. */
public final class AiClient {

    public static final String PROV_OPENAI = "openai";
    public static final String PROV_ANTHROPIC = "anthropic";

    public static final String URL_OPENAI = "https://api.openai.com/v1/chat/completions";
    public static final String URL_ANTHROPIC = "https://api.anthropic.com/v1/messages";

    public static final class Msg {
        public final String role;
        public final String content;

        public Msg(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    private AiClient() {
    }

    /** Hosts for which plain http:// is allowed. Must match res/xml/network_security_config.xml. */
    public static boolean isLocalUrl(String url) {
        String u = url.toLowerCase(java.util.Locale.US);
        return u.startsWith("http://localhost") || u.startsWith("http://127.0.0.1") || u.startsWith("http://10.0.2.2");
    }

    /** Returns null when configuration is usable, otherwise what the user has to fix. */
    public static String configProblem(Context c) {
        String url = Prefs.aiUrl().trim();
        if (!(url.startsWith("https://") || url.startsWith("http://"))) return "API URL must start with https://";
        boolean local = isLocalUrl(url);
        if (url.startsWith("http://") && !local) return "Plain http:// is only allowed for localhost, 127.0.0.1 and 10.0.2.2. Use https:// for other servers";
        if (Prefs.aiModel().trim().length() == 0) return "No model name set.";
        if (!local && !SecureStore.hasApiKey()) return "No API key set.";
        return null;
    }

    public static String chat(Context c, List<Msg> history, String system) throws Exception {
        String problem = configProblem(c);
        if (problem != null) throw new IOException(problem + " Open Settings → AI API Settings.");
        String url = Prefs.aiUrl().trim();
        String model = Prefs.aiModel().trim();
        String key = SecureStore.loadApiKey(c);
        boolean anthropic = Prefs.aiProvider().equals(PROV_ANTHROPIC);
        Map<String, String> h = new HashMap<String, String>();
        h.put("Content-Type", "application/json");
        JSONObject body = new JSONObject();
        JSONArray msgs = new JSONArray();
        body.put("model", model);
        if (anthropic) {
            h.put("x-api-key", key);
            h.put("anthropic-version", "2023-06-01");
            body.put("max_tokens", 4096);
            body.put("system", system);
        } else {
            if (key.length() > 0) h.put("Authorization", "Bearer " + key);
            msgs.put(new JSONObject().put("role", "system").put("content", system));
        }
        for (Msg m : history) msgs.put(new JSONObject().put("role", m.role).put("content", m.content));
        body.put("messages", msgs);

        Net.Response r = Net.request("POST", url, h, body.toString(), 90000);
        if (r.code >= 400) throw new IOException("HTTP " + r.code + ": " + errorText(r.body));
        try {
            JSONObject j = new JSONObject(r.body);
            String out = anthropic ? parseAnthropic(j) : parseOpenAi(j);
            if (out.trim().length() == 0) throw new IOException("The model returned an empty answer.");
            return out;
        } catch (JSONException e) {
            throw new IOException("Unexpected response from server: " + snippet(r.body));
        }
    }

    private static String parseOpenAi(JSONObject j) throws JSONException {
        JSONArray ch = j.getJSONArray("choices");
        Object content = ch.getJSONObject(0).getJSONObject("message").opt("content");
        if (content instanceof JSONArray) {
            StringBuilder b = new StringBuilder();
            JSONArray a = (JSONArray) content;
            for (int i = 0; i < a.length(); i++) b.append(a.getJSONObject(i).optString("text", ""));
            return b.toString();
        }
        return content == null ? "" : String.valueOf(content);
    }

    private static String parseAnthropic(JSONObject j) throws JSONException {
        JSONArray a = j.getJSONArray("content");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if ("text".equals(o.optString("type"))) b.append(o.optString("text", ""));
        }
        return b.toString();
    }

    private static String errorText(String body) {
        try {
            JSONObject j = new JSONObject(body);
            Object e = j.opt("error");
            if (e instanceof JSONObject) return ((JSONObject) e).optString("message", snippet(body));
            if (e != null) return String.valueOf(e);
        } catch (JSONException ignored) {
        }
        return snippet(body);
    }

    private static String snippet(String s) {
        s = s == null ? "" : s.trim();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
