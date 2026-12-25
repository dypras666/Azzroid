package id.azzura.test.same;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.io.File;

/** Writes what the checks find to a file, for tests/same.sh to compare. */
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView v = new TextView(this);
        setContentView(v);
        new Thread(() -> {
            String s = "DONE";
            try { same.Main.run(new File(getFilesDir(), "out.txt")); } catch (Throwable t) { t.printStackTrace(); s = "DONE " + t; }
            String said = s;
            runOnUiThread(() -> v.setText(said));
        }).start();
    }
}
