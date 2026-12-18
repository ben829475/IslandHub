package dev.ben.island;
import android.content.*;
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) &&
            Hub.prefs(c).getBoolean("boot",false) && Hub.run(c)) Hub.sync(c);
    }
}
