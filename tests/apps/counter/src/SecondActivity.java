package id.azzura.test.counter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

/** A screen made in code, which gives a number back. */
public class SecondActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getActionBar().setDisplayHomeAsUpEnabled(true);
        int got = getIntent().getIntExtra("count", 0);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView t = new TextView(this);
        t.setText("Got " + got);
        t.setTextSize(24);
        t.setTextColor(Color.rgb(200, 60, 0));
        box.addView(t, new LinearLayout.LayoutParams(-2, -2));
        Button b = new Button(this);
        b.setText("Double it");
        b.setOnClickListener(v -> { setResult(RESULT_OK, new Intent().putExtra("count", got * 2)); finish(); });
        box.addView(b, new LinearLayout.LayoutParams(-2, -2));
        ProgressBar p = new ProgressBar(this);
        box.addView(p);
        setContentView(box);
    }
    @Override public boolean onNavigateUp() { finish(); return true; }
}
