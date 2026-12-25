package dev.local.ramreturn;

import android.app.Activity;
import android.content.Context;

import java.util.HashSet;
import java.util.Set;

final class GrayPin {
    static String id(String row) {
        return "pin-" + row;
    }

    static Set<String> ids(Context c) {
        if (Control.current.failRead) throw new IllegalStateException("Launcher unavailable");
        return new HashSet<>(Control.current.pins);
    }

    static boolean pinned(Context c, String row) {
        return ids(c).contains(id(row));
    }

    static boolean supported(Context c) {
        return Control.current.supported;
    }

    static void refresh(Context c) {}

    static boolean request(Activity activity, String row, String label) {
        if (!activity.hasWindowFocus() || activity.isDestroyed()) {
            throw new AssertionError("No foreground activity");
        }
        return record(activity, row, label);
    }

    static boolean request(Context c, String row, String label) {
        if (c instanceof Activity
                || !Control.running()
                || !Control.active(c)
                || !Freeze.selected(c).contains(row)
                || !c.power.interactive
                || c.lock.locked) {
            throw new AssertionError("Unsafe service request: " + row);
        }
        return record(c, row, label);
    }

    private static boolean record(Context c, String row, String label) {
        if (pinned(c, row)
                || !Freeze.allowedLink(c, row)
                || !IconCatalog.valid(c, row)
                || !Freeze.label(c, row).equals(label)) {
            throw new AssertionError("Unsafe request: " + row);
        }
        Control.current.requests.add(row);
        return !Control.current.reject.contains(row);
    }
}
