package dev.local.ramreturn;

import android.content.Context;
import android.content.SharedPreferences;

final class Control {
    static SharedPreferences get(Context c) {
        return c.prefs;
    }
}
