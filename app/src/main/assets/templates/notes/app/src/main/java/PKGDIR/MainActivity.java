package %PKG%;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Notes saved locally as JSON in SharedPreferences. Tap to edit, long-press to delete. */
public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private final List<JSONObject> notes = new ArrayList<JSONObject>();
    private ArrayAdapter<String> adapter;
    private final List<String> labels = new ArrayList<String>();
    private View empty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("notes", MODE_PRIVATE);
        empty = findViewById(R.id.empty);
        ListView list = (ListView) findViewById(R.id.list);
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels);
        list.setAdapter(adapter);
        load();
        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                edit(-1);
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                edit(pos);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, final int pos, long id) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Delete note?")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                notes.remove(pos);
                                save();
                            }
                        }).setNegativeButton("Cancel", null).show();
                return true;
            }
        });
    }

    private void load() {
        notes.clear();
        try {
            JSONArray a = new JSONArray(prefs.getString("data", "[]"));
            for (int i = 0; i < a.length(); i++) notes.add(a.getJSONObject(i));
        } catch (JSONException e) {
            // corrupt data: start empty
        }
        refresh();
    }

    private void save() {
        JSONArray a = new JSONArray();
        for (JSONObject o : notes) a.put(o);
        prefs.edit().putString("data", a.toString()).apply();
        refresh();
    }

    private void refresh() {
        labels.clear();
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (JSONObject o : notes) {
            String t = o.optString("title", "").trim();
            if (t.length() == 0) t = o.optString("body", "").trim();
            if (t.length() == 0) t = "(empty note)";
            if (t.length() > 60) t = t.substring(0, 60) + "…";
            labels.add(t + "\n" + df.format(new Date(o.optLong("time"))));
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(notes.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void edit(final int index) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 10, 40, 0);
        final EditText title = new EditText(this);
        title.setHint("Title");
        title.setSingleLine(true);
        final EditText body = new EditText(this);
        body.setHint("Write something…");
        body.setMinLines(5);
        body.setGravity(android.view.Gravity.TOP);
        box.addView(title);
        box.addView(body);
        if (index >= 0) {
            title.setText(notes.get(index).optString("title"));
            body.setText(notes.get(index).optString("body"));
        }
        new AlertDialog.Builder(this).setTitle(index >= 0 ? "Edit note" : "New note").setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            JSONObject o = new JSONObject();
                            o.put("title", title.getText().toString());
                            o.put("body", body.getText().toString());
                            o.put("time", System.currentTimeMillis());
                            if (index >= 0) notes.remove(index);
                            notes.add(0, o);
                            save();
                        } catch (JSONException e) {
                            // cannot happen with plain strings
                        }
                    }
                }).setNegativeButton("Cancel", null).show();
    }
}
