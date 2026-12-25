package dev.local.ramreturn;

import android.content.Context;
import android.content.SharedPreferences;

final class Control {
    static IconFixture current;

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().prefs;
    }

    static boolean running() {
        return current.online;
    }

    static boolean active(Context c) {
        return current.active;
    }
}
