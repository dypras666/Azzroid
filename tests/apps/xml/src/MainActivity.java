package id.azzura.test.xml;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

/** Checks the readers and writers of XML and JSON that Android has besides those of Java. */
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        t.setText("running");
        ScrollView s = new ScrollView(this);
        s.addView(t);
        setContentView(s);
        new Thread(() -> {
            Checks c = new Checks();
            Pull.run(c);
            Write.run(c);
            Stream.run(c);
            String text = c.text();
            System.out.println(text);
            runOnUiThread(() -> t.setText(text.startsWith("ALL") ? text : "NOT ALL CHECKS\n" + text));
        }).start();
    }
}
