package dev.local.ramreturn;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.*;

import java.util.Objects;

/** Resolve a title for one installation. Never persist a package-name fallback as a title. */
final class AppNames {
    private AppNames() {}

    static String good(String pkg, CharSequence raw) {
        if (raw == null) return null;
        String text = raw.toString().trim();
        return text.isEmpty() || text.equals(pkg) ? null : text;
    }

    static String label(Context c, String row) {
        return resolve(c, row, null, null, true);
    }

    static String forShortcut(
            Context c, String row, CharSequence shortName, CharSequence longName) {
        return resolve(c, row, shortName, longName, false);
    }

    // Called while this app is still visible. The caller commits the result together with
    // ownership.
    static String beforeHide(Context c, String row) {
        return good(Freeze.pkg(row), resolve(c, row, null, null, true));
    }

    private static String resolve(
            Context c,
            String row,
            CharSequence shortName,
            CharSequence longName,
            boolean checkPin) {
        String pkg = Freeze.pkg(row), key = "label." + row;
        boolean held = Freeze.owned(c).contains(row);
        SharedPreferences prefs = Control.get(c);
        String saved = good(pkg, prefs.getString(key, null));
        if (held && saved != null) return saved;
        PackageManager pm = c.getPackageManager();
        String title = null;
        try {
            PackageInfo info =
                    pm.getPackageInfo(pkg, held ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0);
            if (!row.equals(IconCatalog.key(info))) return pkg;
            ApplicationInfo ai = info.applicationInfo;
            try {
                title = good(pkg, ai.loadLabel(pm));
            } catch (RuntimeException ignored) {
            }
            if (title == null) title = good(pkg, ai.nonLocalizedLabel);
            if (title == null && ai.labelRes != 0) {
                title = good(pkg, pm.getResourcesForApplication(ai).getText(ai.labelRes));
            }
        } catch (Exception unavailable) {
            /* Hidden packages may have no accessible resource table. */
        }
        if (title == null) title = saved;
        if (title == null) title = good(pkg, shortName);
        if (title == null) title = good(pkg, longName);
        boolean remember = held || Freeze.allowedLink(c, row);
        if (title == null && checkPin && remember) {
            String id = GrayPin.id(row);
            try {
                for (ShortcutInfo pin :
                        c.getSystemService(ShortcutManager.class).getPinnedShortcuts()) {
                    if (!id.equals(pin.getId()) || !pin.isEnabled()) continue;
                    title = good(pkg, pin.getShortLabel());
                    if (title == null) title = good(pkg, pin.getLongLabel());
                    break;
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (title == null) return pkg;
        if (remember && !Objects.equals(title, saved)) prefs.edit().putString(key, title).apply();
        return title;
    }
}
