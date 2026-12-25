package dev.local.ramreturn;

import android.content.Context;

final class IconCatalog {
    static boolean valid(Context c, String row) {
        return row != null && !Control.current.invalid.contains(row);
    }
}
