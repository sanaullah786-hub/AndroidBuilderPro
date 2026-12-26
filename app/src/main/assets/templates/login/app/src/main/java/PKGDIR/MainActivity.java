package %PKG%;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Local register / sign-in demo. Passwords are never stored: only a random salt and a PBKDF2 hash.
 * Accounts live on this device only (SharedPreferences) - replace with a real server for production.
 */
public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private boolean registerMode;
    private View form, welcome;
    private EditText user, pass;
    private TextView heading, msg, toggle, hello;
    private Button action;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("accounts", MODE_PRIVATE);
        form = findViewById(R.id.form);
        welcome = findViewById(R.id.welcome);
        user = (EditText) findViewById(R.id.user);
        pass = (EditText) findViewById(R.id.pass);
        heading = (TextView) findViewById(R.id.heading);
        msg = (TextView) findViewById(R.id.msg);
        toggle = (TextView) findViewById(R.id.toggle);
        hello = (TextView) findViewById(R.id.hello);
        action = (Button) findViewById(R.id.action);

        action.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                registerMode = !registerMode;
                heading.setText(registerMode ? "Create account" : "Sign in");
                action.setText(registerMode ? "Register" : "Sign in");
                toggle.setText(registerMode ? "Have an account? Sign in" : "No account? Create one");
                msg.setText("");
            }
        });
        findViewById(R.id.logout).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().remove("current").apply();
                showForm();
            }
        });
        String cur = prefs.getString("current", null);
        if (cur != null) showWelcome(cur);
    }

    private void submit() {
        String name = user.getText().toString().trim().toLowerCase();
        String pw = pass.getText().toString();
        if (!name.matches("[a-z0-9_.]{3,20}")) {
            msg.setText("Username: 3-20 letters, digits, . or _");
            return;
        }
        if (pw.length() < 6) {
            msg.setText("Password must have at least 6 characters");
            return;
        }
        try {
            if (registerMode) {
                if (prefs.contains("hash_" + name)) {
                    msg.setText("That username is already taken");
                    return;
                }
                byte[] salt = new byte[16];
                new SecureRandom().nextBytes(salt);
                prefs.edit().putString("salt_" + name, Base64.encodeToString(salt, Base64.NO_WRAP))
                        .putString("hash_" + name, Base64.encodeToString(hash(pw, salt), Base64.NO_WRAP))
                        .putString("current", name).apply();
                showWelcome(name);
            } else {
                String s = prefs.getString("salt_" + name, null);
                String h = prefs.getString("hash_" + name, null);
                if (s == null || h == null) {
                    msg.setText("Wrong username or password");
                    return;
                }
                byte[] calc = hash(pw, Base64.decode(s, Base64.NO_WRAP));
                if (MessageDigest.isEqual(calc, Base64.decode(h, Base64.NO_WRAP))) {
                    prefs.edit().putString("current", name).apply();
                    showWelcome(name);
                } else {
                    msg.setText("Wrong username or password");
                }
            }
        } catch (Exception e) {
            msg.setText("Error: " + e.getMessage());
        }
    }

    private byte[] hash(String pw, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, 10000, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
    }

    private void showWelcome(String name) {
        form.setVisibility(View.GONE);
        welcome.setVisibility(View.VISIBLE);
        hello.setText("Welcome, " + name + "!");
        pass.setText("");
        msg.setText("");
    }

    private void showForm() {
        welcome.setVisibility(View.GONE);
        form.setVisibility(View.VISIBLE);
    }
}
