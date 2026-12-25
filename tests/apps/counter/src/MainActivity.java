package id.azzura.test.counter;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;

/** Ordinary screens: views from XML, resources in two languages, settings, menus, dialogs, a second screen. */
public class MainActivity extends Activity {
    private int count, taps;
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        prefs = getSharedPreferences("counter", MODE_PRIVATE);
        count = prefs.getInt("count", 0);
        show();
        findViewById(R.id.add).setOnClickListener(v -> { count++; taps++; show(); });
        findViewById(R.id.add).setOnLongClickListener(v -> { count += 10; show(); return true; });
        TextView hello = findViewById(R.id.hello);
        this.<EditText>findViewById(R.id.name).addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { hello.setText(e.length() == 0 ? "" : "Halo, " + e + "!"); }
        });
        this.<CheckBox>findViewById(R.id.check).setOnCheckedChangeListener((b, on) -> hello.setText("check " + on));
        this.<Switch>findViewById(R.id.sw).setOnCheckedChangeListener((b, on) -> hello.setText("switch " + on));
        this.<SeekBar>findViewById(R.id.seek).setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { hello.setText("seek " + v); }
            public void onStartTrackingTouch(SeekBar b) { }
            public void onStopTrackingTouch(SeekBar b) { }
        });
        ListView list = findViewById(R.id.list);
        String[] fruit = getResources().getStringArray(R.array.fruit);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, fruit));
        list.setOnItemClickListener((p, v, at, id) -> Toast.makeText(this, fruit[at], Toast.LENGTH_SHORT).show());
        this.<Spinner>findViewById(R.id.spinner).setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int at, long id) { if (at > 0) hello.setText("picked " + p.getItemAtPosition(at)); }
            public void onNothingSelected(AdapterView<?> p) { }
        });
    }
    private void show() {
        this.<TextView>findViewById(R.id.count).setText(getString(R.string.count, count));
        this.<TextView>findViewById(R.id.taps).setText(getResources().getQuantityString(R.plurals.taps, taps, taps));
        prefs.edit().putInt("count", count).apply();
    }
    public void open(View v) { startActivityForResult(new Intent(this, SecondActivity.class).putExtra("count", count), 7); }
    @Override protected void onActivityResult(int code, int result, Intent data) { if (code == 7 && result == RESULT_OK) { count = data.getIntExtra("count", -1); show(); } }
    @Override public boolean onCreateOptionsMenu(Menu m) { getMenuInflater().inflate(R.menu.main, m); return true; }
    @Override public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == R.id.reset) {
            new AlertDialog.Builder(this).setTitle(R.string.reset).setMessage(R.string.sure).setNegativeButton(android.R.string.cancel, null).setPositiveButton(android.R.string.ok, (d, w) -> { count = 0; show(); }).show();
            return true;
        }
        if (i.getItemId() == R.id.dark) { i.setChecked(!i.isChecked()); return true; }
        if (i.getItemId() == R.id.fav) { Toast.makeText(this, "love", Toast.LENGTH_LONG).show(); return true; }
        return super.onOptionsItemSelected(i);
    }
}
