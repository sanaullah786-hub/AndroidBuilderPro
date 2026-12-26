package %PKG%;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** YouTube-style feed UI demo: search box, category chips and video cards (sample data only). */
public class MainActivity extends Activity {

    private static final class Video {
        final String title, channel, views, category, duration;
        final int color1, color2;

        Video(String t, String ch, String v, String c, String d, int c1, int c2) {
            title = t;
            channel = ch;
            views = v;
            category = c;
            duration = d;
            color1 = c1;
            color2 = c2;
        }
    }

    private final List<Video> all = new ArrayList<Video>();
    private final List<Video> shown = new ArrayList<Video>();
    private String category = "All";
    private String query = "";
    private BaseAdapter adapter;
    private TextView[] chipViews;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        all.add(new Video("Build your first Android app in 10 minutes", "Code Lab", "1.2M views • 2 weeks ago", "Coding", "10:04", 0xFF1E88E5, 0xFF3949AB));
        all.add(new Video("Lo-fi beats to study and relax", "Chill Station", "8.4M views • 1 month ago", "Music", "1:02:11", 0xFF8E24AA, 0xFFD81B60));
        all.add(new Video("Top 10 mobile games this year", "Game Hub", "640K views • 3 days ago", "Gaming", "14:37", 0xFF43A047, 0xFF00897B));
        all.add(new Video("Daily news briefing", "World Now", "310K views • 5 hours ago", "News", "6:20", 0xFFF4511E, 0xFFE53935));
        all.add(new Video("Kotlin vs Java in 2026", "Dev Talks", "220K views • 4 days ago", "Coding", "18:45", 0xFF5E35B1, 0xFF1E88E5));
        all.add(new Video("Acoustic guitar covers", "Strings & Co", "2.1M views • 6 months ago", "Music", "4:12", 0xFFFB8C00, 0xFFF4511E));
        all.add(new Video("Speedrun world record attempt", "Frame Perfect", "980K views • 1 week ago", "Gaming", "32:08", 0xFF00ACC1, 0xFF3949AB));
        all.add(new Video("Understanding REST APIs", "Code Lab", "450K views • 3 months ago", "Coding", "12:30", 0xFF3949AB, 0xFF8E24AA));
        shown.addAll(all);

        String[] cats = {"All", "Coding", "Music", "Gaming", "News"};
        LinearLayout chips = (LinearLayout) findViewById(R.id.chips);
        chipViews = new TextView[cats.length];
        for (int i = 0; i < cats.length; i++) {
            final String c = cats[i];
            TextView t = new TextView(this);
            t.setText(c);
            t.setTextSize(13);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), dp(7), dp(14), dp(7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chips.addView(t, lp);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    category = c;
                    applyFilter();
                }
            });
            chipViews[i] = t;
        }

        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public Object getItem(int i) {
                return shown.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                if (v == null) v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_video, parent, false);
                Video x = shown.get(i);
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{x.color1, x.color2});
                v.findViewById(R.id.thumb).setBackgroundDrawable(g);
                ((TextView) v.findViewById(R.id.duration)).setText(x.duration);
                ((TextView) v.findViewById(R.id.title)).setText(x.title);
                ((TextView) v.findViewById(R.id.meta)).setText(x.channel + " • " + x.views);
                return v;
            }
        };
        ListView list = (ListView) findViewById(R.id.list);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                Toast.makeText(MainActivity.this, "Demo: would play \"" + shown.get(pos).title + "\"", Toast.LENGTH_SHORT).show();
            }
        });
        ((EditText) findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                query = e.toString().trim().toLowerCase(Locale.US);
                applyFilter();
            }
        });
        applyFilter();
    }

    private void applyFilter() {
        shown.clear();
        for (Video v : all) {
            boolean catOk = category.equals("All") || v.category.equals(category);
            boolean qOk = query.length() == 0 || v.title.toLowerCase(Locale.US).contains(query)
                    || v.channel.toLowerCase(Locale.US).contains(query);
            if (catOk && qOk) shown.add(v);
        }
        for (TextView t : chipViews) {
            boolean sel = t.getText().toString().equals(category);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(16));
            g.setColor(sel ? 0xFF111111 : 0xFFEEEEEE);
            t.setBackgroundDrawable(g);
            t.setTextColor(sel ? 0xFFFFFFFF : 0xFF111111);
        }
        adapter.notifyDataSetChanged();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
