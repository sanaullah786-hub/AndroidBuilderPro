package com.androidbuilderpro.editor;

import com.androidbuilderpro.R;

/** Built-in code snippets. "$0" marks where the cursor ends up. */
public final class Snippets {

    private Snippets() {
    }

    public static String[][] forLang(String lang) {
        if (Lang.JAVA.equals(lang)) return new String[][]{
                {"main method", "public static void main(String[] args) {\n    $0\n}"},
                {"for loop", "for (int i = 0; i < $0; i++) {\n    \n}"},
                {"for-each", "for (Object o : $0) {\n    \n}"},
                {"if / else", "if ($0) {\n    \n} else {\n    \n}"},
                {"try / catch", "try {\n    $0\n} catch (Exception e) {\n    e.printStackTrace();\n}"},
                {"Activity onCreate", "@Override\nprotected void onCreate(Bundle savedInstanceState) {\n    super.onCreate(savedInstanceState);\n    setContentView(R.layout.$0);\n}"},
                {"Button click", "findViewById(R.id.$0).setOnClickListener(new View.OnClickListener() {\n    @Override\n    public void onClick(View v) {\n        \n    }\n});"},
                {"Toast", "Toast.makeText(this, \"$0\", Toast.LENGTH_SHORT).show();"},
                {"Log.d", "Log.d(\"TAG\", \"$0\");"},
                {"Start Activity", "startActivity(new Intent(this, $0.class));"},
                {"Background thread", "new Thread(new Runnable() {\n    @Override\n    public void run() {\n        $0\n    }\n}).start();"}};
        if (Lang.KOTLIN.equals(lang)) return new String[][]{
                {"main function", "fun main() {\n    $0\n}"},
                {"for loop", "for (i in 0 until $0) {\n    \n}"},
                {"when", "when ($0) {\n    else -> {}\n}"},
                {"class", "class $0 {\n    \n}"},
                {"data class", "data class $0(val id: Int)"}};
        if (Lang.XML.equals(lang)) return new String[][]{
                {"LinearLayout (vertical)", "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"match_parent\"\n    android:orientation=\"vertical\"\n    android:padding=\"16dp\">\n    $0\n</LinearLayout>"},
                {"TextView", "<TextView\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$0\" />"},
                {"EditText", "<EditText\n    android:id=\"@+id/$0\"\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"wrap_content\"\n    android:hint=\"Hint\" />"},
                {"Button", "<Button\n    android:id=\"@+id/$0\"\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"Button\" />"},
                {"ImageView", "<ImageView\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:src=\"@drawable/$0\" />"},
                {"ListView", "<ListView\n    android:id=\"@+id/$0\"\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"match_parent\" />"},
                {"Activity declaration", "<activity android:name=\".$0\" />"},
                {"Permission", "<uses-permission android:name=\"android.permission.$0\" />"}};
        if (Lang.HTML.equals(lang)) return new String[][]{
                {"HTML5 page", "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n    <meta charset=\"UTF-8\">\n    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n    <title>$0</title>\n    <link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n    \n    <script src=\"script.js\"></script>\n</body>\n</html>"},
                {"Link", "<a href=\"$0\"></a>"},
                {"Image", "<img src=\"$0\" alt=\"\">"},
                {"Form", "<form>\n    <input type=\"text\" name=\"$0\">\n    <button type=\"submit\">Send</button>\n</form>"},
                {"Unordered list", "<ul>\n    <li>$0</li>\n</ul>"},
                {"Button", "<button id=\"$0\">Click</button>"}};
        if (Lang.CSS.equals(lang)) return new String[][]{
                {"Center with flexbox", "display: flex;\njustify-content: center;\nalign-items: center;"},
                {"Media query", "@media (max-width: 600px) {\n    $0\n}"},
                {"Card", "background: #fff;\nborder-radius: 12px;\nbox-shadow: 0 2px 8px rgba(0,0,0,.15);\npadding: 16px;"},
                {"CSS variables", ":root {\n    --primary: #3d7bff;\n    $0\n}"}};
        if (Lang.JS.equals(lang)) return new String[][]{
                {"function", "function $0() {\n    \n}"},
                {"arrow function", "const $0 = () => {\n    \n};"},
                {"addEventListener", "document.getElementById('$0').addEventListener('click', function () {\n    \n});"},
                {"fetch JSON", "fetch('$0')\n    .then(function (r) { return r.json(); })\n    .then(function (data) { console.log(data); })\n    .catch(function (e) { console.error(e); });"},
                {"for loop", "for (let i = 0; i < $0; i++) {\n    \n}"},
                {"localStorage", "localStorage.setItem('$0', JSON.stringify(value));"}};
        if (Lang.PYTHON.equals(lang)) return new String[][]{
                {"main guard", "if __name__ == \"__main__\":\n    $0"},
                {"function", "def $0():\n    pass"},
                {"class", "class $0:\n    def __init__(self):\n        pass"},
                {"for loop", "for i in range($0):\n    pass"},
                {"try / except", "try:\n    $0\nexcept Exception as e:\n    print(e)"},
                {"read file", "with open(\"$0\", \"r\") as f:\n    data = f.read()"}};
        if (Lang.C.equals(lang)) return new String[][]{
                {"main function", "#include <stdio.h>\n\nint main(void) {\n    $0\n    return 0;\n}"},
                {"for loop", "for (int i = 0; i < $0; i++) {\n    \n}"},
                {"struct", "typedef struct {\n    $0\n} Name;"},
                {"include guard", "#ifndef $0_H\n#define $0_H\n\n#endif"},
                {"printf", "printf(\"$0\\n\");"}};
        if (Lang.CPP.equals(lang)) return new String[][]{
                {"main function", "#include <iostream>\n\nint main() {\n    $0\n    return 0;\n}"},
                {"for loop", "for (int i = 0; i < $0; ++i) {\n    \n}"},
                {"class", "class $0 {\npublic:\n    $0();\n    ~$0();\n};"},
                {"range for", "for (const auto& x : $0) {\n    \n}"},
                {"cout", "std::cout << $0 << std::endl;"}};
        if (Lang.JSON.equals(lang)) return new String[][]{
                {"object", "{\n    \"$0\": \"\"\n}"},
                {"array of objects", "[\n    {\n        \"$0\": \"\"\n    }\n]"}};
        if (Lang.GRADLE.equals(lang)) return new String[][]{
                {"android block", "android {\n    compileSdkVersion 29\n    defaultConfig {\n        minSdkVersion 14\n        targetSdkVersion 29\n    }\n}"},
                {"dependency", "implementation '$0'"}};
        return new String[0][];
    }
}
