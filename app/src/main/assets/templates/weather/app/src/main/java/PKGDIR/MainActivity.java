package %PKG%;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Current weather for any city using the free Open-Meteo APIs (no key needed). Needs INTERNET permission. */
public class MainActivity extends Activity {

    private EditText city;
    private TextView place, temp, cond, details;
    private View progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        city = (EditText) findViewById(R.id.city);
        place = (TextView) findViewById(R.id.place);
        temp = (TextView) findViewById(R.id.temp);
        cond = (TextView) findViewById(R.id.cond);
        details = (TextView) findViewById(R.id.details);
        progress = findViewById(R.id.progress);

        findViewById(R.id.go).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                search();
            }
        });
        city.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    search();
                    return true;
                }
                return false;
            }
        });
        search();
    }

    private void search() {
        final String name = city.getText().toString().trim();
        if (name.length() == 0) {
            city.setError("Enter a city");
            return;
        }
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(city.getWindowToken(), 0);
        progress.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String g = get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + URLEncoder.encode(name, "UTF-8"));
                    JSONObject gj = new JSONObject(g);
                    JSONArray res = gj.optJSONArray("results");
                    if (res == null || res.length() == 0) {
                        fail("City not found: " + name);
                        return;
                    }
                    JSONObject r = res.getJSONObject(0);
                    double lat = r.getDouble("latitude");
                    double lon = r.getDouble("longitude");
                    final String title = r.optString("name") + (r.has("country") ? ", " + r.optString("country") : "");
                    String w = get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                            + "&current_weather=true&daily=temperature_2m_max,temperature_2m_min&timezone=auto");
                    JSONObject wj = new JSONObject(w);
                    JSONObject cur = wj.getJSONObject("current_weather");
                    final String t = Math.round(cur.getDouble("temperature")) + "°C";
                    final String c = describe(cur.getInt("weathercode"));
                    JSONObject daily = wj.getJSONObject("daily");
                    final String d = "High " + Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)) + "°   Low "
                            + Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)) + "°\nWind "
                            + Math.round(cur.getDouble("windspeed")) + " km/h";
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            progress.setVisibility(View.GONE);
                            place.setText(title);
                            temp.setText(t);
                            cond.setText(c);
                            details.setText(d);
                        }
                    });
                } catch (Exception e) {
                    fail("Could not load weather: " + e.getMessage());
                }
            }
        }).start();
    }

    private void fail(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                progress.setVisibility(View.GONE);
                place.setText("");
                temp.setText("");
                cond.setText(msg);
                details.setText("");
            }
        });
    }

    private String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static String describe(int code) {
        if (code == 0) return "Clear sky";
        if (code <= 3) return "Partly cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Rain showers";
        if (code >= 85 && code <= 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "Weather code " + code;
    }
}
