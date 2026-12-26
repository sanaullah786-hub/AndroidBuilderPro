package %PKG%;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** To-do list saved locally. Check to complete, long-press to delete. */
public class MainActivity extends Activity {

    private static final class Task {
        String text;
        boolean done;

        Task(String t, boolean d) {
            text = t;
            done = d;
        }
    }

    private final List<Task> tasks = new ArrayList<Task>();
    private SharedPreferences prefs;
    private BaseAdapter adapter;
    private EditText input;
    private TextView summary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("todo", MODE_PRIVATE);
        input = (EditText) findViewById(R.id.input);
        summary = (TextView) findViewById(R.id.summary);
        load();

        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return tasks.size();
            }

            @Override
            public Object getItem(int i) {
                return tasks.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(final int i, View v, ViewGroup parent) {
                CheckBox cb = (v instanceof CheckBox) ? (CheckBox) v : new CheckBox(MainActivity.this);
                final Task t = tasks.get(i);
                cb.setOnCheckedChangeListener(null);
                cb.setText(t.text);
                cb.setChecked(t.done);
                cb.setTextSize(17);
                cb.setPadding(8, 18, 8, 18);
                if (t.done) cb.setPaintFlags(cb.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                else cb.setPaintFlags(cb.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
                cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        t.done = checked;
                        save();
                    }
                });
                return cb;
            }
        };
        ListView list = (ListView) findViewById(R.id.list);
        list.setAdapter(adapter);
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                tasks.remove(pos);
                save();
                return true;
            }
        });
        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTask();
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (action == EditorInfo.IME_ACTION_DONE) {
                    addTask();
                    return true;
                }
                return false;
            }
        });
        findViewById(R.id.clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Iterator<Task> it = tasks.iterator();
                while (it.hasNext()) if (it.next().done) it.remove();
                save();
            }
        });
        updateSummary();
    }

    private void addTask() {
        String s = input.getText().toString().trim();
        if (s.length() == 0) return;
        tasks.add(0, new Task(s, false));
        input.setText("");
        save();
    }

    private void load() {
        try {
            JSONArray a = new JSONArray(prefs.getString("data", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                tasks.add(new Task(o.optString("text"), o.optBoolean("done")));
            }
        } catch (JSONException e) {
            tasks.clear();
        }
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Task t : tasks) a.put(new JSONObject().put("text", t.text).put("done", t.done));
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("data", a.toString()).apply();
        if (adapter != null) adapter.notifyDataSetChanged();
        updateSummary();
    }

    private void updateSummary() {
        int open = 0;
        for (Task t : tasks) if (!t.done) open++;
        summary.setText(open + " open • " + (tasks.size() - open) + " done");
    }
}
