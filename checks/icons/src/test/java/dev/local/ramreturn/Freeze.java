package dev.local.ramreturn;

import android.content.Context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class Freeze {
    static Set<String> selected(Context c) {
        return new HashSet<>(Control.current.selected);
    }

    static Set<String> owned(Context c) {
        return new HashSet<>(Control.current.frozen);
    }

    static Set<String> links(Context c) {
        return new HashSet<>(Control.get(c).getStringSet("links", Collections.emptySet()));
    }

    static boolean allowedLink(Context c, String row) {
        return links(c).contains(row);
    }

    static String label(Context c, String row) {
        return "name-" + row;
    }

    static void say(Context c, String message) {}
}
