package id.azzura.test.modern;

import android.content.Intent;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.*;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.*;
import com.google.android.material.textfield.*;
import java.util.List;

/** What most apps are made of today: AppCompat, Material, fragments, RecyclerView, ViewModel. */
public class MainActivity extends AppCompatActivity {
    private People people;
    private final ActivityResultLauncher<Intent> detail = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> { if (r.getResultCode() == RESULT_OK) say("Detail says " + r.getData().getStringExtra("answer")); });

    void say(String s) { Snackbar.make(findViewById(R.id.content), s, Snackbar.LENGTH_LONG).setAction("Undo", v -> people.clear()).show(); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        setSupportActionBar(findViewById(R.id.toolbar));
        people = new ViewModelProvider(this).get(People.class);
        if (state == null) for (String s : new String[] {"Ana", "Budi", "Citra"}) people.add(s);
        BottomNavigationView nav = findViewById(R.id.bottom);
        nav.setOnItemSelectedListener(i -> { show(i.getItemId()); return true; });
        if (state == null) nav.setSelectedItemId(R.id.nav_list);
        findViewById(R.id.fab).setOnClickListener(v -> { people.add("Person " + (people.all().getValue().size() + 1)); say("Added"); });
    }
    private void show(int id) {
        Fragment f = id == R.id.nav_list ? new ListPart() : id == R.id.nav_form ? new FormPart() : new PagesPart();
        getSupportFragmentManager().beginTransaction().replace(R.id.content, f).commit();
        getSupportActionBar().setSubtitle(f.getClass().getSimpleName());
    }
    @Override public boolean onCreateOptionsMenu(Menu m) {
        getMenuInflater().inflate(R.menu.top, m);
        ((SearchView) m.findItem(R.id.search).getActionView()).setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            public boolean onQueryTextSubmit(String q) { return true; }
            public boolean onQueryTextChange(String q) { getSupportActionBar().setSubtitle("search " + q); return true; }
        });
        return true;
    }
    @Override public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == R.id.about) { new MaterialAlertDialogBuilder(this).setTitle("About").setMessage("Started " + App.started + " time").setPositiveButton("OK", null).setSingleChoiceItems(new String[] {"One", "Two"}, 0, null).show(); return true; }
        return super.onOptionsItemSelected(i);
    }

    static class Row extends RecyclerView.ViewHolder {
        final TextView title, sub;
        Row(View v) { super(v); title = v.findViewById(R.id.title); sub = v.findViewById(R.id.sub); }
    }
    static class Names extends androidx.recyclerview.widget.ListAdapter<String, Row> {
        final java.util.function.Consumer<String> open;
        Names(java.util.function.Consumer<String> open) { super(new DiffUtil.ItemCallback<String>() { public boolean areItemsTheSame(String a, String b) { return a.equals(b); } public boolean areContentsTheSame(String a, String b) { return true; } }); this.open = open; }
        @Override public Row onCreateViewHolder(ViewGroup p, int type) { Row r = new Row(LayoutInflater.from(p.getContext()).inflate(R.layout.item, p, false)); r.itemView.setOnClickListener(v -> open.accept(getItem(r.getAdapterPosition()))); return r; }
        @Override public void onBindViewHolder(Row r, int at) { r.title.setText(getItem(at)); r.sub.setText("Number " + (at + 1)); }
    }
    public static class ListPart extends Fragment {
        public ListPart() { super(R.layout.fragment_list); }
        @Override public void onViewCreated(View v, Bundle state) {
            People people = new ViewModelProvider(requireActivity()).get(People.class);
            Names names = new Names(n -> ((MainActivity) requireActivity()).detail.launch(new Intent(requireContext(), DetailActivity.class).putExtra("name", n)));
            RecyclerView list = v.findViewById(R.id.recycler);
            list.setAdapter(names);
            people.all().observe(getViewLifecycleOwner(), names::submitList);
            people.summary.observe(getViewLifecycleOwner(), s -> ((TextView) v.findViewById(R.id.summary)).setText(s));
            v.findViewById(R.id.clear).setOnClickListener(b -> people.clear());
            new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) { public boolean onMove(RecyclerView r, RecyclerView.ViewHolder a, RecyclerView.ViewHolder b) { return false; } public void onSwiped(RecyclerView.ViewHolder h, int d) { } }).attachToRecyclerView(list);
        }
    }
    public static class FormPart extends Fragment {
        @Override public View onCreateView(LayoutInflater i, ViewGroup p, Bundle state) { return i.inflate(R.layout.fragment_form, p, false); }
        @Override public void onViewCreated(View v, Bundle state) {
            TextInputEditText name = v.findViewById(R.id.name);
            TextInputLayout box = v.findViewById(R.id.name_box);
            v.findViewById(R.id.save).setOnClickListener(b -> { if (name.getText().length() < 3) box.setError("Too short"); else { box.setError(null); ((MainActivity) requireActivity()).say("Saved " + name.getText()); } });
        }
    }
    public static class PagesPart extends Fragment {
        public PagesPart() { super(R.layout.fragment_pages); }
        @Override public void onViewCreated(View v, Bundle state) {
            ViewPager2 pager = v.findViewById(R.id.pager);
            pager.setAdapter(new FragmentStateAdapter(this) { public int getItemCount() { return 3; } public Fragment createFragment(int at) { Page p = new Page(); Bundle b = new Bundle(); b.putInt("at", at); p.setArguments(b); return p; } });
            new TabLayoutMediator(v.findViewById(R.id.tabs), pager, (t, at) -> t.setText("Tab " + (at + 1))).attach();
        }
    }
    public static class Page extends Fragment {
        @Override public View onCreateView(LayoutInflater i, ViewGroup p, Bundle state) { TextView t = new TextView(requireContext()); t.setText("Page " + (requireArguments().getInt("at") + 1)); t.setTextSize(32); t.setGravity(Gravity.CENTER); t.setLayoutParams(new ViewGroup.LayoutParams(-1, -1)); return t; }
    }
}
