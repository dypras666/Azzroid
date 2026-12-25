package id.azzura.test.retrofit;

import android.app.Activity;
import android.os.Bundle;
import android.os.Looper;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.*;
import retrofit2.*;

/** Retrofit with Gson and Kotlin's coroutines, as apps use them, but without a network. */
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
            Rest.run(c);
            c.part("on Android", () -> android(c));
            String text = c.text();
            System.out.println(text);
            runOnUiThread(() -> t.setText(text.startsWith("ALL") ? text : "NOT ALL CHECKS\n" + text));
        }).start();
    }

    /** Retrofit finds out that it is on Android, and gives answers on the main thread there. */
    static void android(Checks c) throws Exception {
        Rest.Server s = new Rest.Server(); Rest.Api a = Rest.retrofit(s).create(Rest.Api.class); BlockingQueue<Object> q = new LinkedBlockingQueue<>();
        a.post(new Rest.Repo()).enqueue(new Callback<Rest.Repo>() {
            public void onResponse(Call<Rest.Repo> k, Response<Rest.Repo> r) { q.add(Looper.myLooper()); }
            public void onFailure(Call<Rest.Repo> k, Throwable t) { q.add(t); }
        });
        c.eq("thread of the callback", Looper.getMainLooper(), q.poll(10, TimeUnit.SECONDS)); c.eq("thread of the server", "server", s.callback.getName()); c.eq("executor", "MainThreadExecutor", Rest.retrofit(s).callbackExecutor().getClass().getSimpleName());
    }
}
