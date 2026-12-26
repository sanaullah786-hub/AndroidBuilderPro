package %PKG%;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class MainActivity extends Activity {

    private static final String DIV = "÷";
    private static final String MUL = "×";
    private static final String SUB = "−";
    private static final String BACK = "⌫";
    private static final String SIGN = "±";

    private TextView display;
    private TextView expr;
    private String input = "0";
    private double acc;
    private String op;
    private boolean fresh = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        display = (TextView) findViewById(R.id.display);
        expr = (TextView) findViewById(R.id.expr);
    }

    /** Called by every button through android:onClick="onKey". */
    public void onKey(View v) {
        String k = ((Button) v).getText().toString();
        if (k.length() == 1 && Character.isDigit(k.charAt(0))) {
            digit(k);
        } else if (k.equals(".")) {
            if (fresh) {
                input = "0.";
                fresh = false;
            } else if (input.indexOf('.') < 0) {
                input += ".";
            }
        } else if (k.equals("C")) {
            input = "0";
            acc = 0;
            op = null;
            fresh = true;
            expr.setText("");
        } else if (k.equals(BACK)) {
            if (!fresh && input.length() > 1 && !input.equals("Error")) {
                input = input.substring(0, input.length() - 1);
                if (input.equals("-")) input = "0";
            } else {
                input = "0";
                fresh = true;
            }
        } else if (k.equals(SIGN)) {
            if (!input.equals("0") && !input.equals("Error")) {
                input = input.startsWith("-") ? input.substring(1) : "-" + input;
            }
        } else if (k.equals("%")) {
            input = format(parse(input) / 100.0);
            fresh = true;
        } else if (k.equals("=")) {
            if (op != null) {
                compute();
                op = null;
                expr.setText("");
            }
            fresh = true;
        } else {
            operator(k);
        }
        display.setText(input);
    }

    private void digit(String d) {
        if (fresh || input.equals("0") || input.equals("Error")) {
            input = d;
        } else if (input.length() < 15) {
            input += d;
        }
        fresh = false;
    }

    private void operator(String k) {
        if (input.equals("Error")) return;
        if (op != null && !fresh) {
            compute();
        } else {
            acc = parse(input);
        }
        op = k;
        fresh = true;
        expr.setText(format(acc) + " " + op);
    }

    private void compute() {
        double b = parse(input);
        double r = acc;
        if (op.equals("+")) r = acc + b;
        else if (op.equals(SUB)) r = acc - b;
        else if (op.equals(MUL)) r = acc * b;
        else if (op.equals(DIV)) {
            if (b == 0) {
                input = "Error";
                acc = 0;
                op = null;
                fresh = true;
                return;
            }
            r = acc / b;
        }
        acc = r;
        input = format(r);
    }

    private double parse(String s) {
        if (s.equals("Error")) return 0;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String format(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "Error";
        if (d == 0) return "0";
        BigDecimal bd = new BigDecimal(d).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros();
        String s = bd.toPlainString();
        return s.length() > 16 ? String.valueOf(d) : s;
    }
}
