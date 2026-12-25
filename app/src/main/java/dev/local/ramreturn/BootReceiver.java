package dev.local.ramreturn;

import android.content.*;

public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) GrayPin.refresh(c);
        if (Control.enabled(c)) Control.start(c);
        else if (!Freeze.owned(c).isEmpty()) Control.restoreOutside(c);
    }
}
