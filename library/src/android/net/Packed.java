package android.net;

import android.os.Parcel;
import android.os.Parcelable;

/** What Android can send to other programs. Here there are none, and an Intent keeps the object itself. */
public abstract class Packed implements Parcelable {
    @Override public int describeContents() { return 0; }
    @Override public void writeToParcel(Parcel to, int flags) { throw new UnsupportedOperationException("Parcel"); }
}
