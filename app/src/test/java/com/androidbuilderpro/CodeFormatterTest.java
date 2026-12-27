package com.androidbuilderpro;

import com.androidbuilderpro.editor.CodeFormatter;
import com.androidbuilderpro.editor.Lang;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodeFormatterTest {

    @Test
    public void formatsJavaBlocks() {
        String out = CodeFormatter.format(Lang.JAVA, "class A{\nvoid f(){\nint x=1;\n}\n}\n", 4);
        assertEquals("class A{\n    void f(){\n        int x=1;\n    }\n}\n", out);
    }

    @Test
    public void endsWithSingleNewline() {
        String out = CodeFormatter.format(Lang.JAVA, "class A {}\n\n\n", 4);
        assertTrue(out.endsWith("}\n") && !out.endsWith("\n\n"));
    }

    @Test
    public void langMapping() {
        assertEquals(Lang.KOTLIN, Lang.ofExt("kt"));
        assertEquals(Lang.HTML, Lang.ofExt("html"));
        assertEquals(Lang.XML, Lang.ofExt("xml"));
        assertEquals(Lang.JS, Lang.ofExt("js"));
    }
}
