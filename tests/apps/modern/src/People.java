package id.azzura.test.modern;

import androidx.lifecycle.*;
import java.util.ArrayList;
import java.util.List;

/** The list outlives the screens that show it. */
public class People extends ViewModel {
    private final MutableLiveData<List<String>> people = new MutableLiveData<>(new ArrayList<>());
    final LiveData<String> summary = Transformations.map(people, l -> l.size() + " people");
    LiveData<List<String>> all() { return people; }
    void add(String name) { List<String> l = new ArrayList<>(people.getValue()); l.add(name); people.setValue(l); }
    void clear() { people.setValue(new ArrayList<>()); }
}
