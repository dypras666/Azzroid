package id.azzura.test.http;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import org.json.JSONObject;

/** Checks everything that speaks HTTP against tests/server.py. tests/net.py starts both and writes the ports into the app's folder. */
public class MainActivity extends Activity {
    interface Part { void run() throws Exception; }
    private final Handler main = new Handler();
    private int ticks;
    private final Runnable tick = new Runnable() { public void run() { ticks++; main.postDelayed(this, 20); } };
    private final StringBuilder times = new StringBuilder();

    private void part(String name, Part p) {
        long t = Checks.now();
        try { p.run(); } catch (Throwable e) { synchronized (Checks.class) { Checks.wrong.append(name).append(" was stopped by ").append(e).append('\n'); } e.printStackTrace(); }
        times.append(name).append(' ').append(Checks.now() - t).append(" ms, ");
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView view = new TextView(this);
        setContentView(view);
        view.setText("Working");
        tick.run();
        new Thread(() -> {
            long t = Checks.now();
            part("ports", () -> { try (InputStream s = new FileInputStream(new File(getFilesDir(), "ports.json"))) { Checks.ports = new JSONObject(Checks.text(s)); } });
            part("sending", Requests::sending);
            part("bodies", Requests::bodies);
            part("answers", Requests::answers);
            part("redirects", Requests::redirects);
            part("failures", Trouble::failures);
            part("odd answers", Trouble::answers);
            part("attacks", Trouble::attacks);
            part("pool", Trouble::pool);
            part("threads", Trouble::threads);
            part("speed", Trouble::speed);
            part("passwords", Identity::passwords);
            part("proxies", Identity::proxies);
            part("cookies", Identity::cookies);
            part("https", Secure::https);
            long ms = Checks.now() - t;
            // While all this waits for the network, the screen goes on.
            main.post(() -> { Checks.yes("the screen stood still: " + ticks + " ticks in " + ms + " ms", ticks > ms / 60); String s = (Checks.wrong.length() == 0 ? "ALL " + Checks.count + " CHECKS PASS" : "WRONG\n" + Checks.wrong) + "\n" + times; view.setText(s); System.out.println(s); try (FileOutputStream f = openFileOutput("result.txt", MODE_PRIVATE)) { f.write(s.getBytes("UTF-8")); } catch (IOException e) { throw new RuntimeException(e); } });
        }).start();
    }
}
