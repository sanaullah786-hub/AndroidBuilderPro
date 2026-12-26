package com.androidbuilderpro;

import android.content.Context;
import android.content.SharedPreferences;

/** Typed access to all app settings (API key is NOT stored here, see SecureStore). */
public final class Prefs {

    private static SharedPreferences sp;

    private Prefs() {
    }

    public static void init(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("abp_settings", Context.MODE_PRIVATE);
    }

    private static SharedPreferences sp() {
        if (sp == null && App.get() != null) init(App.get());
        return sp;
    }

    public static boolean dark() { return sp().getBoolean("dark", true); }
    public static void setDark(boolean v) { sp().edit().putBoolean("dark", v).apply(); }

    public static String lang() { return sp().getString("lang", "en"); }
    public static void setLang(String v) { sp().edit().putString("lang", v).apply(); }

    public static int fontSize() { return sp().getInt("font_size", 14); }
    public static void setFontSize(int v) { sp().edit().putInt("font_size", v).apply(); }

    public static boolean wordWrap() { return sp().getBoolean("word_wrap", true); }
    public static void setWordWrap(boolean v) { sp().edit().putBoolean("word_wrap", v).apply(); }

    public static boolean lineNumbers() { return sp().getBoolean("line_numbers", true); }
    public static void setLineNumbers(boolean v) { sp().edit().putBoolean("line_numbers", v).apply(); }

    public static boolean autoIndent() { return sp().getBoolean("auto_indent", true); }
    public static void setAutoIndent(boolean v) { sp().edit().putBoolean("auto_indent", v).apply(); }

    public static boolean autoSave() { return sp().getBoolean("auto_save", true); }
    public static void setAutoSave(boolean v) { sp().edit().putBoolean("auto_save", v).apply(); }

    public static int tabSize() { return sp().getInt("tab_size", 4); }
    public static void setTabSize(int v) { sp().edit().putInt("tab_size", v).apply(); }

    public static String currentProject() { return sp().getString("current_project", ""); }
    public static void setCurrentProject(String v) { sp().edit().putString("current_project", v).apply(); }

    public static String lastFile() { return sp().getString("last_file", ""); }
    public static void setLastFile(String v) { sp().edit().putString("last_file", v).apply(); }

    /** "OpenAI-compatible" or "Anthropic". */
    public static String aiProvider() { return sp().getString("ai_provider", "openai"); }
    public static void setAiProvider(String v) { sp().edit().putString("ai_provider", v).apply(); }

    public static String aiUrl() { return sp().getString("ai_url", "https://api.openai.com/v1/chat/completions"); }
    public static void setAiUrl(String v) { sp().edit().putString("ai_url", v).apply(); }

    public static String aiModel() { return sp().getString("ai_model", "gpt-4o-mini"); }
    public static void setAiModel(String v) { sp().edit().putString("ai_model", v).apply(); }

    public static String aiKeyEncrypted() { return sp().getString("ai_key_enc", ""); }
    public static void setAiKeyEncrypted(String v) { sp().edit().putString("ai_key_enc", v).apply(); }

    /** true = /sdcard/AndroidBuilder, false = app-specific storage. */
    public static boolean sharedWorkspace() { return sp().getBoolean("shared_workspace", false); }
    public static void setSharedWorkspace(boolean v) { sp().edit().putBoolean("shared_workspace", v).apply(); }

    public static boolean storageAsked() { return sp().getBoolean("storage_asked", false); }
    public static void setStorageAsked(boolean v) { sp().edit().putBoolean("storage_asked", v).apply(); }

    /** GitHub "owner/repo" used by the in-app cloud build. */
    public static String ghRepo() { return sp().getString("gh_repo", ""); }
    public static void setGhRepo(String v) { sp().edit().putString("gh_repo", v).apply(); }

    public static String ghTokenEncrypted() { return sp().getString("gh_token_enc", ""); }
    public static void setGhTokenEncrypted(String v) { sp().edit().putString("gh_token_enc", v).apply(); }

    public static boolean autoClose() { return sp().getBoolean("auto_close", true); }
    public static void setAutoClose(boolean v) { sp().edit().putBoolean("auto_close", v).apply(); }
}
