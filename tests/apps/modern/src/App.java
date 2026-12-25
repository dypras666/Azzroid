package id.azzura.test.modern;

public class App extends android.app.Application {
    static int started;
    @Override public void onCreate() { super.onCreate(); started++; }
}
