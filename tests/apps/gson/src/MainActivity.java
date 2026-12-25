package id.azzura.test.gson;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

/** Checks the reflection that Azzroid offers, by the library that apps read JSON with. */
public class MainActivity extends Activity {
    static MainActivity last;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        last = this;
        TextView t = new TextView(this);
        t.setText("running");
        ScrollView s = new ScrollView(this);
        s.addView(t);
        setContentView(s);
        new Thread(() -> {
            Checks c = new Checks();
            Json.run(c);
            Android.run(c);
            String text = c.text();
            System.out.println(text);
            runOnUiThread(() -> t.setText(text.startsWith("ALL") ? text : "NOT ALL CHECKS\n" + text));
        }).start();
    }
}
