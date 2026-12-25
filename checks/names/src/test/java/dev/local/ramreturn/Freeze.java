package dev.local.ramreturn;

import android.content.Context;

import java.util.HashSet;
import java.util.Set;

final class Freeze {
    static String pkg(String row) {
        return row.substring(0, row.indexOf(' '));
    }

    static Set<String> owned(Context c) {
        return new HashSet<>(c.owned);
    }

    static boolean allowedLink(Context c, String row) {
        return c.links.contains(row);
    }
}
