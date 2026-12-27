package com.androidbuilderpro.editor;

/** Keyword lists (pipe separated) shared by the highlighter and word completion. */
public final class Keywords {

    public static final String JAVA = "abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|"
            + "else|enum|extends|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|package|"
            + "private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|"
            + "volatile|while|true|false|null|var";
    public static final String KOTLIN = "as|break|class|continue|do|else|false|for|fun|if|in|interface|is|null|object|package|return|"
            + "super|this|throw|true|try|typealias|val|var|when|while|by|catch|constructor|finally|get|import|init|set|where|abstract|"
            + "annotation|companion|const|crossinline|data|enum|external|final|infix|inline|inner|internal|lateinit|noinline|open|"
            + "operator|out|override|private|protected|public|reified|sealed|suspend|tailrec|vararg";
    public static final String JS = "break|case|catch|class|const|continue|debugger|default|delete|do|else|export|extends|finally|"
            + "for|function|if|import|in|instanceof|let|new|return|super|switch|this|throw|try|typeof|var|void|while|with|yield|"
            + "async|await|of|static|true|false|null|undefined";
    public static final String GRADLE = "apply|plugin|android|dependencies|repositories|buildscript|allprojects|defaultConfig|"
            + "buildTypes|release|debug|compileOptions|include|classpath|implementation|api|def|task|if|else|true|false|null|"
            + "new|return|import|package|class|ext|project";
    public static final String PYTHON = "and|as|assert|async|await|break|class|continue|def|del|elif|else|except|finally|for|from|global|if|import|"
            + "in|is|lambda|nonlocal|not|or|pass|raise|return|try|while|with|yield|True|False|None|self|print|len|range|str|int|float|list|dict|set|tuple";
    public static final String C = "auto|break|case|char|const|continue|default|do|double|else|enum|extern|float|for|goto|if|inline|int|long|register|"
            + "restrict|return|short|signed|sizeof|static|struct|switch|typedef|union|unsigned|void|volatile|while|NULL|bool|true|false|"
            + "include|define|ifdef|ifndef|endif|pragma|uint8_t|uint16_t|uint32_t|uint64_t|int8_t|int16_t|int32_t|int64_t|size_t";
    public static final String CPP = C + "|alignas|alignof|and|catch|class|constexpr|decltype|delete|dynamic_cast|explicit|export|final|friend|mutable|"
            + "namespace|new|noexcept|nullptr|operator|override|private|protected|public|reinterpret_cast|static_cast|template|this|throw|try|"
            + "typeid|typename|using|virtual|std|string|vector|map|cout|cin|endl|unique_ptr|shared_ptr";
    public static final String JSON = "true|false|null";

    private Keywords() {
    }

    public static String[] of(String lang) {
        String s = null;
        if (Lang.JAVA.equals(lang)) s = JAVA;
        else if (Lang.KOTLIN.equals(lang)) s = KOTLIN;
        else if (Lang.JS.equals(lang)) s = JS;
        else if (Lang.GRADLE.equals(lang)) s = GRADLE;
        else if (Lang.PYTHON.equals(lang)) s = PYTHON;
        else if (Lang.C.equals(lang)) s = C;
        else if (Lang.CPP.equals(lang)) s = CPP;
        else if (Lang.JSON.equals(lang)) s = JSON;
        return s == null ? new String[0] : s.split("\\|");
    }
}
