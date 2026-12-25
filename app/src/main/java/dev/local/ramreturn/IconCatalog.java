package dev.local.ramreturn;

import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.*;

final class IconCatalog {
    static String key(PackageInfo pi) {
        ApplicationInfo a = pi.applicationInfo;
        if (a == null
                || !a.enabled
                || a.uid < 10000
                || a.uid >= 100000
                || pi.firstInstallTime <= 0
                || (a.flags
                                & (ApplicationInfo.FLAG_SYSTEM
                                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
                        != 0) return null;
        return pi.packageName + " " + a.uid + " " + pi.firstInstallTime;
    }

    static boolean valid(Context c, String row) {
        if (row == null || row.indexOf(' ') < 1) return false;
        try {
            String p = Freeze.pkg(row);
            PackageManager pm = c.getPackageManager();
            boolean ours = Freeze.owned(c).contains(row);
            PackageInfo pi =
                    pm.getPackageInfo(p, ours ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0);
            return row.equals(key(pi));
        } catch (Exception unavailable) {
            return false;
        }
    }

    static List<String> rows(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, String> names = new HashMap<>();
        Set<String> recovering = Freeze.owned(c);
        for (PackageInfo pi : pm.getInstalledPackages(0)) {
            String row = key(pi);
            if (row != null) names.put(row, pi.applicationInfo.loadLabel(pm).toString());
        }
        recovering.addAll(Freeze.owned(c));
        for (String row : recovering) if (valid(c, row)) names.put(row, Freeze.label(c, row));
        List<String> rows = new ArrayList<>(names.keySet());
        Collator col = Collator.getInstance(Locale.CHINA);
        rows.sort(
                (a, b) -> {
                    int order = col.compare(names.get(a), names.get(b));
                    return order != 0 ? order : a.compareTo(b);
                });
        return rows;
    }

    static Drawable icon(Context c, String row) {
        return GrayPin.source(c, row);
    }
}
