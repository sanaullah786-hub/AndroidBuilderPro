package com.androidbuilderpro.editor;

import com.androidbuilderpro.FileUtil;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders an Android layout XML into live Views (the "XML Designer" preview). Supports the common attributes of
 * LinearLayout/RelativeLayout/FrameLayout/ScrollView and basic widgets. Unknown or custom views become labelled boxes.
 * It also acts as a well-formedness check: parse errors are thrown with line and column.
 */
public final class XmlPreview {

    /** String/color/dimen resources of the project (for @string/ etc.). */
    public static final class Res {
        final Map<String, String> strings = new HashMap<String, String>();
        final Map<String, String> colors = new HashMap<String, String>();
        final Map<String, String> dimens = new HashMap<String, String>();

        public static Res load(File project) {
            Res r = new Res();
            List<File> files = new ArrayList<File>();
            if (project != null) FileUtil.walk(project, files);
            for (File f : files) {
                if (!f.getName().endsWith(".xml") || f.getParentFile() == null || !f.getParentFile().getName().startsWith("values")) continue;
                try {
                    XmlPullParser p = Xml.newPullParser();
                    p.setInput(new StringReader(FileUtil.readText(f)));
                    int ev = p.getEventType();
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG) {
                            String tag = p.getName();
                            String name = p.getAttributeValue(null, "name");
                            if (name != null && (tag.equals("string") || tag.equals("color") || tag.equals("dimen"))) {
                                String v = p.nextText();
                                if (tag.equals("string")) r.strings.put(name, v);
                                else if (tag.equals("color")) r.colors.put(name, v);
                                else r.dimens.put(name, v);
                            }
                        }
                        ev = p.next();
                    }
                } catch (Exception ignored) {
                }
            }
            return r;
        }
    }

    private final Context ctx;
    private final Res res;
    private final float density;
    private final Map<String, Integer> ids = new HashMap<String, Integer>();
    private int nextId = 0x7f0e0000;
    private final int baseTextColor;

    private XmlPreview(Context c, Res r, int textColor) {
        ctx = c;
        res = r;
        density = c.getResources().getDisplayMetrics().density;
        baseTextColor = textColor;
    }

    /** Builds the preview. Throws Exception (message includes line/column) when the XML is invalid. */
    public static View build(Context c, String xml, Res res, int textColor) throws Exception {
        XmlPreview b = new XmlPreview(c, res == null ? new Res() : res, textColor);
        return b.parse(xml);
    }

    private int idFor(String name) {
        Integer i = ids.get(name);
        if (i == null) {
            i = nextId++;
            ids.put(name, i);
        }
        return i;
    }

    private View parse(String xml) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new StringReader(xml));
        List<ViewGroup> stack = new ArrayList<ViewGroup>();
        View root = null;
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                View v = create(p, stack.isEmpty() ? null : stack.get(stack.size() - 1));
                if (root == null) root = v;
                if (v instanceof ViewGroup && !(v instanceof PlaceholderView)) stack.add((ViewGroup) v);
                else stack.add(null);
            } else if (ev == XmlPullParser.END_TAG) {
                if (!stack.isEmpty()) stack.remove(stack.size() - 1);
            }
            ev = p.next();
        }
        if (root == null) throw new Exception("Empty layout file");
        return root;
    }

    private static final class PlaceholderView extends TextView {
        PlaceholderView(Context c) {
            super(c);
        }
    }

    private View create(XmlPullParser p, ViewGroup parent) {
        String tag = p.getName();
        View v = null;
        String[] prefixes = {"", "android.widget.", "android.view.", "android.webkit."};
        if (tag.equals("GridLayout")) tag = "LinearLayout";
        try {
            if (tag.indexOf('.') >= 0) {
                if (tag.startsWith("android.")) v = (View) Class.forName(tag).getConstructor(Context.class).newInstance(ctx);
            } else {
                for (String pre : prefixes) {
                    try {
                        Class<?> k = Class.forName(pre + tag);
                        if (View.class.isAssignableFrom(k)) {
                            v = (View) k.getConstructor(Context.class).newInstance(ctx);
                            break;
                        }
                    } catch (ClassNotFoundException ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
            v = null;
        }
        if (v == null) {
            PlaceholderView ph = new PlaceholderView(ctx);
            ph.setText("<" + p.getName() + ">");
            ph.setTextColor(0xFF9AA6D0);
            ph.setBackgroundColor(0x33888888);
            ph.setGravity(Gravity.CENTER);
            ph.setMinHeight(dp(48));
            v = ph;
        }
        int w = ViewGroup.LayoutParams.WRAP_CONTENT, h = ViewGroup.LayoutParams.WRAP_CONTENT;
        float weight = 0;
        int lg = -1;
        int[] margin = new int[4];
        List<String[]> rules = new ArrayList<String[]>();
        if (v instanceof TextView && !(v instanceof PlaceholderView)) ((TextView) v).setTextColor(baseTextColor);
        for (int i = 0; i < p.getAttributeCount(); i++) {
            String name = p.getAttributeName(i);
            String val = p.getAttributeValue(i);
            try {
                if (name.equals("layout_width")) w = size(val);
                else if (name.equals("layout_height")) h = size(val);
                else if (name.equals("layout_weight")) weight = Float.parseFloat(val);
                else if (name.equals("layout_gravity")) lg = gravity(val);
                else if (name.equals("layout_margin")) margin[0] = margin[1] = margin[2] = margin[3] = px(val);
                else if (name.equals("layout_marginLeft") || name.equals("layout_marginStart")) margin[0] = px(val);
                else if (name.equals("layout_marginTop")) margin[1] = px(val);
                else if (name.equals("layout_marginRight") || name.equals("layout_marginEnd")) margin[2] = px(val);
                else if (name.equals("layout_marginBottom")) margin[3] = px(val);
                else if (name.startsWith("layout_") && parent instanceof RelativeLayout) rules.add(new String[]{name, val});
                else apply(v, name, val);
            } catch (Throwable ignored) {
            }
        }
        ViewGroup.MarginLayoutParams lp = null;
        if (parent instanceof LinearLayout) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h, weight);
            if (lg >= 0) l.gravity = lg;
            lp = l;
        } else if (parent instanceof RelativeLayout) {
            RelativeLayout.LayoutParams l = new RelativeLayout.LayoutParams(w, h);
            for (String[] r : rules) rule(l, r[0], r[1]);
            lp = l;
        } else if (parent instanceof FrameLayout) {
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(w, h);
            if (lg >= 0) l.gravity = lg;
            lp = l;
        } else if (parent != null) {
            lp = new ViewGroup.MarginLayoutParams(w, h);
        }
        if (lp != null) {
            lp.setMargins(margin[0], margin[1], margin[2], margin[3]);
            v.setLayoutParams(lp);
            try {
                parent.addView(v);
            } catch (Throwable t) {
                // unsupported parent type: ignore this child in the preview
            }
        } else {
            v.setLayoutParams(new ViewGroup.LayoutParams(w == ViewGroup.LayoutParams.WRAP_CONTENT ? w : ViewGroup.LayoutParams.MATCH_PARENT, h));
        }
        return v;
    }

    private void rule(RelativeLayout.LayoutParams l, String name, String val) {
        boolean b = "true".equals(val);
        if (name.equals("layout_centerInParent") && b) l.addRule(RelativeLayout.CENTER_IN_PARENT);
        else if (name.equals("layout_centerHorizontal") && b) l.addRule(RelativeLayout.CENTER_HORIZONTAL);
        else if (name.equals("layout_centerVertical") && b) l.addRule(RelativeLayout.CENTER_VERTICAL);
        else if (name.equals("layout_alignParentTop") && b) l.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        else if (name.equals("layout_alignParentBottom") && b) l.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        else if ((name.equals("layout_alignParentLeft") || name.equals("layout_alignParentStart")) && b) l.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        else if ((name.equals("layout_alignParentRight") || name.equals("layout_alignParentEnd")) && b) l.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        else if (name.equals("layout_below")) l.addRule(RelativeLayout.BELOW, idFor(idName(val)));
        else if (name.equals("layout_above")) l.addRule(RelativeLayout.ABOVE, idFor(idName(val)));
        else if (name.equals("layout_toRightOf") || name.equals("layout_toEndOf")) l.addRule(RelativeLayout.RIGHT_OF, idFor(idName(val)));
        else if (name.equals("layout_toLeftOf") || name.equals("layout_toStartOf")) l.addRule(RelativeLayout.LEFT_OF, idFor(idName(val)));
    }

    private String idName(String v) {
        int i = v.indexOf('/');
        return i >= 0 ? v.substring(i + 1) : v;
    }

    private void apply(View v, String name, String val) {
        if (name.equals("id")) {
            v.setId(idFor(idName(val)));
        } else if (name.equals("padding")) {
            int q = px(val);
            v.setPadding(q, q, q, q);
        } else if (name.equals("paddingLeft") || name.equals("paddingStart")) {
            v.setPadding(px(val), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom());
        } else if (name.equals("paddingTop")) {
            v.setPadding(v.getPaddingLeft(), px(val), v.getPaddingRight(), v.getPaddingBottom());
        } else if (name.equals("paddingRight") || name.equals("paddingEnd")) {
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), px(val), v.getPaddingBottom());
        } else if (name.equals("paddingBottom")) {
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), px(val));
        } else if (name.equals("background")) {
            Integer c = color(val);
            if (c != null) v.setBackgroundColor(c);
            else v.setBackgroundColor(0x33888888);
        } else if (name.equals("visibility")) {
            v.setVisibility(val.equals("gone") ? View.GONE : val.equals("invisible") ? View.INVISIBLE : View.VISIBLE);
        } else if (name.equals("minHeight")) {
            v.setMinimumHeight(px(val));
        } else if (name.equals("minWidth")) {
            v.setMinimumWidth(px(val));
        } else if (name.equals("alpha")) {
            v.setAlpha(Float.parseFloat(val));
        } else if (v instanceof LinearLayout && name.equals("orientation")) {
            ((LinearLayout) v).setOrientation(val.equals("vertical") ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        } else if (v instanceof LinearLayout && name.equals("gravity")) {
            ((LinearLayout) v).setGravity(gravity(val));
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (name.equals("text")) t.setText(text(val));
            else if (name.equals("hint")) t.setHint(text(val));
            else if (name.equals("textSize")) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(val));
            else if (name.equals("textColor")) {
                Integer c = color(val);
                if (c != null) t.setTextColor(c);
            } else if (name.equals("textStyle")) {
                int st = Typeface.NORMAL;
                if (val.contains("bold")) st |= Typeface.BOLD;
                if (val.contains("italic")) st |= Typeface.ITALIC;
                t.setTypeface(t.getTypeface(), st);
            } else if (name.equals("gravity")) t.setGravity(gravity(val));
            else if (name.equals("lines")) t.setLines(Integer.parseInt(val));
            else if (name.equals("maxLines")) t.setMaxLines(Integer.parseInt(val));
            else if (name.equals("singleLine")) t.setSingleLine("true".equals(val));
        } else if (v instanceof android.widget.ProgressBar) {
            android.widget.ProgressBar pb = (android.widget.ProgressBar) v;
            if (name.equals("max")) pb.setMax(Integer.parseInt(val));
            else if (name.equals("progress")) pb.setProgress(Integer.parseInt(val));
        } else if (v instanceof android.widget.CompoundButton && name.equals("checked")) {
            ((android.widget.CompoundButton) v).setChecked("true".equals(val));
        }
    }

    private String text(String v) {
        if (v.startsWith("@string/")) {
            String s = res.strings.get(v.substring(8));
            return s == null ? v : s;
        }
        if (v.startsWith("@")) return v;
        return v;
    }

    private Integer color(String v) {
        try {
            if (v.startsWith("@color/")) {
                String c = res.colors.get(v.substring(7));
                return c == null ? null : color(c);
            }
            if (v.startsWith("@android:color/")) {
                String n = v.substring(15);
                if (n.equals("white")) return Color.WHITE;
                if (n.equals("black")) return Color.BLACK;
                if (n.equals("transparent")) return Color.TRANSPARENT;
                return null;
            }
            if (v.startsWith("#")) {
                if (v.length() == 4 || v.length() == 5) {
                    StringBuilder b = new StringBuilder("#");
                    for (int i = 1; i < v.length(); i++) b.append(v.charAt(i)).append(v.charAt(i));
                    return Color.parseColor(b.toString());
                }
                return Color.parseColor(v);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private int size(String v) {
        if (v.equals("match_parent") || v.equals("fill_parent")) return ViewGroup.LayoutParams.MATCH_PARENT;
        if (v.equals("wrap_content")) return ViewGroup.LayoutParams.WRAP_CONTENT;
        return px(v);
    }

    private int px(String v) {
        if (v.startsWith("@dimen/")) {
            String d = res.dimens.get(v.substring(7));
            return d == null ? 0 : px(d);
        }
        float num = 0;
        String s = v.trim();
        int i = 0;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.' || s.charAt(i) == '-')) i++;
        try {
            num = Float.parseFloat(s.substring(0, i));
        } catch (Exception e) {
            return 0;
        }
        String unit = s.substring(i);
        if (unit.equals("px")) return (int) num;
        if (unit.equals("sp")) return (int) (num * density * ctx.getResources().getConfiguration().fontScale);
        return (int) (num * density);
    }

    private int dp(float v) {
        return (int) (v * density);
    }

    private int gravity(String v) {
        int g = 0;
        for (String s : v.split("\\|")) {
            s = s.trim();
            if (s.equals("center")) g |= Gravity.CENTER;
            else if (s.equals("center_horizontal")) g |= Gravity.CENTER_HORIZONTAL;
            else if (s.equals("center_vertical")) g |= Gravity.CENTER_VERTICAL;
            else if (s.equals("left") || s.equals("start")) g |= Gravity.LEFT;
            else if (s.equals("right") || s.equals("end")) g |= Gravity.RIGHT;
            else if (s.equals("top")) g |= Gravity.TOP;
            else if (s.equals("bottom")) g |= Gravity.BOTTOM;
            else if (s.equals("fill")) g |= Gravity.FILL;
        }
        return g;
    }
}
