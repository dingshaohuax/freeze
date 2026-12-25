package dev.local.ramreturn;

import android.content.*;

public final class PinReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        IconJobs.confirm(c, i.getStringExtra("row"));
    }
}
