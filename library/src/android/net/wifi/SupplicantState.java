package android.net.wifi;

import android.os.Parcel;
import android.os.Parcelable;

/** How far the computer has come with a network of Wi-Fi. */
public enum SupplicantState implements Parcelable {
    DISCONNECTED, INTERFACE_DISABLED, INACTIVE, SCANNING, AUTHENTICATING, ASSOCIATING, ASSOCIATED, FOUR_WAY_HANDSHAKE, GROUP_HANDSHAKE, COMPLETED, DORMANT, UNINITIALIZED, INVALID;
    public static boolean isValidState(SupplicantState s) { return s != UNINITIALIZED && s != INVALID; }
    @Override public int describeContents() { return 0; }
    @Override public void writeToParcel(Parcel to, int flags) { throw new UnsupportedOperationException("Parcel"); }
}
