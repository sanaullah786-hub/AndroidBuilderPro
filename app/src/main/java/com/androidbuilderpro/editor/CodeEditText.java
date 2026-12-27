package com.androidbuilderpro.editor;

import com.androidbuilderpro.Prefs;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.TextWatcher;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Arrays;

/** EditText with a line-number gutter, current-line highlight, undo/redo history and auto-indent. */
public class CodeEditText extends EditText {

    /** One reversible text change. */
    static final class Edit {
        int start;
        String before;
        String after;
        long time;

        Edit(int s, String b, String a) {
            start = s;
            before = b;
            after = a;
            time = System.currentTimeMillis();
        }
    }

    /** Per-file history so every tab keeps its own undo stack. */
    public static final class History {
        final ArrayList<Edit> undo = new ArrayList<Edit>();
        final ArrayList<Edit> redo = new ArrayList<Edit>();
    }

    public interface SelectionListener {
        void onSelection(int line, int col);
    }

    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gutterPaint = new Paint();
    private final Paint linePaint = new Paint();
    private final Paint dividerPaint = new Paint();
    private boolean lineNumbers = true;
    private boolean autoIndent = true;
    private int tabSize = 4;
    private int gutterW;
    private int[] newlines = new int[0];
    private History history = new History();
    private boolean applying;
    private boolean inserting;
    private boolean autoClose = true;
    private int closeAt = -1;
    private char closeTyped;
    private int pendStart, pendCount;
    private String pendBefore = "";
    private int indentAt = -1;
    private SelectionListener selListener;
    private Runnable scrollListener;
    private String lang = Lang.PLAIN;
    private final BackgroundColorSpan[] matchSpans = {new BackgroundColorSpan(0x663F6BFF), new BackgroundColorSpan(0x663F6BFF)};

    public CodeEditText(Context c) {
        super(c);
        init();
    }

    public CodeEditText(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        setTypeface(Typeface.MONOSPACE);
        setGravity(Gravity.TOP | Gravity.LEFT);
        setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        setBackgroundColor(0);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.fontSize());
        numPaint.setTypeface(Typeface.MONOSPACE);
        numPaint.setTextAlign(Paint.Align.RIGHT);
        dividerPaint.setStrokeWidth(1f);
        addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (applying) return;
                pendStart = start;
                pendCount = count;
                pendBefore = s.subSequence(start, start + count).toString();
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (applying) return;
                String added = s.subSequence(start, start + count).toString();
                record(new Edit(pendStart, pendBefore, added));
                if (autoIndent && !inserting && count == 1 && before == 0 && added.equals("\n")) indentAt = start + 1;
                if (autoClose && !inserting && count == 1 && before == 0) {
                    closeAt = start;
                    closeTyped = added.charAt(0);
                }
            }

            @Override
            public void afterTextChanged(Editable e) {
                rebuildNewlines(e);
                if (closeAt >= 0) {
                    int at = closeAt;
                    closeAt = -1;
                    applyAutoClose(e, at, closeTyped);
                }
                if (indentAt >= 0) {
                    int at = indentAt;
                    indentAt = -1;
                    applyAutoIndent(e, at);
                }
                updateGutter();
            }
        });
        applyColors(0xFF0A0F26, 0xFF6B7BA8, 0x22FFFFFF, 0xFF1F2A5A);
        updateGutter();
    }

    // ---------------------------------------------------------------- configuration

    public void applyColors(int gutter, int number, int curLine, int divider) {
        gutterPaint.setColor(gutter);
        numPaint.setColor(number);
        linePaint.setColor(curLine);
        dividerPaint.setColor(divider);
        invalidate();
    }

    public void setLineNumbers(boolean on) {
        lineNumbers = on;
        updateGutter();
    }

    public void setAutoIndent(boolean on) {
        autoIndent = on;
    }

    public void setAutoClose(boolean on) {
        autoClose = on;
    }

    /** Types a closing char over an identical one, or inserts the matching closer after an opener. */
    private void applyAutoClose(Editable e, int at, char typed) {
        if (at < 0 || at >= e.length() || e.charAt(at) != typed) return;
        char next = at + 1 < e.length() ? e.charAt(at + 1) : '\0';
        char prev = at > 0 ? e.charAt(at - 1) : '\0';
        char close = 0;
        switch (typed) {
            case '(': close = ')'; break;
            case '[': close = ']'; break;
            case '{': close = '}'; break;
            case '"':
            case '\'':
                if (next == typed) { // overtype the existing quote
                    inserting = true;
                    try { e.delete(at + 1, at + 2); } finally { inserting = false; }
                    return;
                }
                if (!Character.isLetterOrDigit(prev) && !Character.isLetterOrDigit(next)) close = typed;
                break;
            case ')':
            case ']':
            case '}':
                if (next == typed) {
                    inserting = true;
                    try { e.delete(at + 1, at + 2); } finally { inserting = false; }
                }
                return;
            default:
                return;
        }
        if (close != 0 && !Character.isLetterOrDigit(next)) {
            inserting = true;
            try {
                e.insert(at + 1, String.valueOf(close));
                setSelection(at + 1);
            } finally {
                inserting = false;
            }
        }
    }

    public void setTabSize(int n) {
        tabSize = n;
    }

    public void setFontSp(int sp) {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        updateGutter();
    }

    public void setSelectionListener(SelectionListener l) {
        selListener = l;
    }

    public void setScrollListener(Runnable r) {
        scrollListener = r;
    }

    public void setLang(String l) {
        lang = l == null ? Lang.PLAIN : l;
        updateBracketMatch();
    }

    /** Character offsets {first, last} of the part of the text currently on screen. */
    public int[] visibleRange() {
        Layout l = getLayout();
        if (l == null || l.getLineCount() == 0) return new int[]{0, 0};
        int top = getExtendedPaddingTop();
        int first = l.getLineForVertical(Math.max(0, getScrollY() - top));
        int last = Math.min(l.getLineCount() - 1, l.getLineForVertical(getScrollY() + getHeight()));
        return new int[]{l.getLineStart(first), l.getLineEnd(last)};
    }

    @Override
    protected void onScrollChanged(int l, int t, int ol, int ot) {
        super.onScrollChanged(l, t, ol, ot);
        if (scrollListener != null) scrollListener.run();
    }

    /** Marks the bracket next to the caret and its partner. Skipped for very large documents. */
    private void updateBracketMatch() {
        Editable e = getText();
        if (e == null) return;
        for (BackgroundColorSpan sp : matchSpans) e.removeSpan(sp);
        if (e.length() > 200000 || Lang.PLAIN.equals(lang)) return;
        int sel = getSelectionStart();
        if (sel < 0 || sel != getSelectionEnd()) return;
        int[] m = BracketMatcher.findMatch(e, sel, lang);
        if (m == null) return;
        e.setSpan(matchSpans[0], m[0], m[0] + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        e.setSpan(matchSpans[1], m[1], m[1] + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    // ---------------------------------------------------------------- history

    public History getHistory() {
        return history;
    }

    public void setHistory(History h) {
        history = h == null ? new History() : h;
    }

    public boolean canUndo() {
        return !history.undo.isEmpty();
    }

    public boolean canRedo() {
        return !history.redo.isEmpty();
    }

    private void record(Edit e) {
        history.redo.clear();
        ArrayList<Edit> u = history.undo;
        if (!u.isEmpty()) {
            Edit last = u.get(u.size() - 1);
            boolean recent = e.time - last.time < 1500;
            // consecutive typing
            if (recent && last.before.length() == 0 && e.before.length() == 0 && e.after.length() == 1
                    && e.after.charAt(0) != '\n' && e.start == last.start + last.after.length() && last.after.indexOf('\n') < 0) {
                last.after = last.after + e.after;
                last.time = e.time;
                return;
            }
            // consecutive backspace
            if (recent && last.after.length() == 0 && e.after.length() == 0 && e.before.length() == 1
                    && e.start + 1 == last.start) {
                last.start = e.start;
                last.before = e.before + last.before;
                last.time = e.time;
                return;
            }
        }
        u.add(e);
        if (u.size() > 800) u.remove(0);
    }

    public boolean undo() {
        if (history.undo.isEmpty()) return false;
        Edit e = history.undo.remove(history.undo.size() - 1);
        applying = true;
        try {
            int end = Math.min(getText().length(), e.start + e.after.length());
            getText().replace(Math.min(e.start, end), end, e.before);
            setSelection(Math.min(getText().length(), e.start + e.before.length()));
        } finally {
            applying = false;
        }
        history.redo.add(e);
        return true;
    }

    public boolean redo() {
        if (history.redo.isEmpty()) return false;
        Edit e = history.redo.remove(history.redo.size() - 1);
        applying = true;
        try {
            int end = Math.min(getText().length(), e.start + e.before.length());
            getText().replace(Math.min(e.start, end), end, e.after);
            setSelection(Math.min(getText().length(), e.start + e.after.length()));
        } finally {
            applying = false;
        }
        history.undo.add(e);
        return true;
    }

    /** Replaces the whole content without touching the history (used when loading a tab). */
    public void loadText(String text, int selection) {
        applying = true;
        try {
            setText(text);
            setSelection(Math.max(0, Math.min(selection, text.length())));
        } finally {
            applying = false;
        }
        rebuildNewlines(getText());
        updateGutter();
    }

    /** Replace a range as one undoable step. */
    public void replaceRange(int start, int end, String s) {
        getText().replace(start, end, s);
    }

    public void insertText(String s) {
        int a = Math.max(0, getSelectionStart());
        int b = Math.max(0, getSelectionEnd());
        getText().replace(Math.min(a, b), Math.max(a, b), s);
    }

    // ---------------------------------------------------------------- auto indent

    private void applyAutoIndent(Editable e, int at) {
        int prevStart = at - 2;
        while (prevStart >= 0 && e.charAt(prevStart) != '\n') prevStart--;
        prevStart++;
        StringBuilder ind = new StringBuilder();
        int i = prevStart;
        while (i < at - 1 && (e.charAt(i) == ' ' || e.charAt(i) == '\t')) {
            ind.append(e.charAt(i));
            i++;
        }
        int last = at - 2;
        while (last >= prevStart && (e.charAt(last) == ' ' || e.charAt(last) == '\t')) last--;
        if (last >= prevStart) {
            char c = e.charAt(last);
            if (c == '{' || c == '(' || c == '[' || c == ':') {
                char[] sp = new char[tabSize];
                Arrays.fill(sp, ' ');
                ind.append(sp);
            }
        }
        if (ind.length() > 0) {
            inserting = true;
            try {
                e.insert(at, ind.toString());
            } finally {
                inserting = false;
            }
        }
    }

    // ---------------------------------------------------------------- gutter

    private void rebuildNewlines(CharSequence t) {
        int n = 0;
        int len = t.length();
        for (int i = 0; i < len; i++) if (t.charAt(i) == '\n') n++;
        int[] a = new int[n];
        int k = 0;
        for (int i = 0; i < len; i++) if (t.charAt(i) == '\n') a[k++] = i;
        newlines = a;
    }

    private void updateGutter() {
        float density = getResources().getDisplayMetrics().density;
        if (lineNumbers) {
            numPaint.setTextSize(getTextSize() * 0.85f);
            int digits = Math.max(2, String.valueOf(newlines.length + 1).length());
            gutterW = (int) (numPaint.measureText("0") * digits + 14 * density);
        } else {
            gutterW = 0;
        }
        int padL = gutterW + (int) (6 * density);
        int pad = (int) (8 * density);
        if (getPaddingLeft() != padL || getPaddingTop() != pad) setPadding(padL, pad, pad, pad);
    }

    /** Number of '\n' strictly before offset. */
    private int newlinesBefore(int off) {
        int lo = 0, hi = newlines.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (newlines[mid] < off) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    public int lineOf(int offset) {
        return newlinesBefore(offset) + 1;
    }

    public int colOf(int offset) {
        int ln = newlinesBefore(offset);
        int start = ln == 0 ? 0 : newlines[ln - 1] + 1;
        return offset - start + 1;
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (!applying) updateBracketMatch();
        if (selListener != null && newlines != null) selListener.onSelection(lineOf(selStart), colOf(selStart));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout l = getLayout();
        int sx = getScrollX();
        int sy = getScrollY();
        if (l != null) {
            int top = getExtendedPaddingTop();
            // current line highlight
            int sel = Math.max(0, getSelectionStart());
            int curLine = l.getLineForOffset(Math.min(sel, getText().length()));
            canvas.drawRect(sx + gutterW, top + l.getLineTop(curLine), sx + getWidth(), top + l.getLineBottom(curLine), linePaint);
        }
        if (lineNumbers) {
            canvas.drawRect(sx, sy, sx + gutterW, sy + getHeight(), gutterPaint);
            canvas.drawLine(sx + gutterW, sy, sx + gutterW, sy + getHeight(), dividerPaint);
        }
        super.onDraw(canvas);
        if (lineNumbers && l != null) {
            int top = getExtendedPaddingTop();
            int first = l.getLineForVertical(Math.max(0, sy - top));
            int last = Math.min(l.getLineCount() - 1, l.getLineForVertical(sy + getHeight()));
            CharSequence t = getText();
            float x = sx + gutterW - 8 * getResources().getDisplayMetrics().density;
            for (int i = first; i <= last; i++) {
                int start = l.getLineStart(i);
                if (start == 0 || t.charAt(start - 1) == '\n') {
                    canvas.drawText(String.valueOf(newlinesBefore(start) + 1), x, top + l.getLineBaseline(i), numPaint);
                }
            }
        }
    }
}
