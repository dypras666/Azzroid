package id.azzura.test.modern;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.*;
import com.google.android.material.chip.Chip;

/** A screen in the look of Material 3. */
public class DetailActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_detail);
        TextView note = findViewById(R.id.note);
        note.setText("Android " + Build.VERSION.SDK_INT);
        MaterialButton b = findViewById(R.id.greet);
        b.setText("Greet " + getIntent().getStringExtra("name"));
        b.setOnClickListener(v -> { setResult(RESULT_OK, new Intent().putExtra("answer", "hello")); finish(); });
        ((MaterialButtonToggleGroup) findViewById(R.id.toggle)).addOnButtonCheckedListener((g, id, on) -> { if (on) note.setText(id == R.id.week ? "Week" : "Day"); });
        ((Chip) findViewById(R.id.input)).setOnCloseIconClickListener(v -> note.setText("Closed"));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) { @Override public void handleOnBackPressed() { note.setText("Back was pressed"); setEnabled(false); } });
    }
}
