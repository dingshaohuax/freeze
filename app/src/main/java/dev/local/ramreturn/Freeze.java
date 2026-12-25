package dev.local.ramreturn;

import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.*;
import android.widget.Toast;

import java.util.*;

// All changes are serialized on the main looper. Keep a durable restore record BEFORE hiding.
// "armed" and "owned" are deliberately separate. Only packages hidden by us can be restored.
final class Freeze {
    private static final String OWNED = "owned", LINKS = "links";

    private static Set<String> set(Context c, String name) {
        return new HashSet<>(Control.get(c).getStringSet(name, Collections.emptySet()));
    }

    private static boolean change(Context c, String name, String row, boolean on) {
        Set<String> next = set(c, name);
        if (on) next.add(row);
        else next.remove(row);
        return Control.get(c).edit().putStringSet(name, next).commit();
    }

    static Set<String> selected(Context c) {
        return set(c, "apps");
    }

    static Set<String> armed(Context c) {
        return Control.get(c).getBoolean("enabled", false) ? selected(c) : new HashSet<>();
    }

    static Set<String> owned(Context c) {
        return set(c, OWNED);
    }

    static Set<String> links(Context c) {
        return set(c, LINKS);
    }

    static boolean allowedLink(Context c, String row) {
        return row != null && set(c, LINKS).contains(row);
    }

    static String pkg(String row) {
        return row.substring(0, row.indexOf(' '));
    }

    static String label(Context c, String row) {
        return AppNames.label(c, row);
    }

    private static boolean rememberBeforeHide(Context c, String row) {
        String name = AppNames.beforeHide(c, row);
        Set<String> rows = owned(c);
        rows.add(row);
        SharedPreferences.Editor save = Control.get(c).edit().putStringSet(OWNED, rows);
        if (name != null) save.putString("label." + row, name);
        return save.commit();
    }

    static void say(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    // Never inherit ownership for an app already hidden by the user or another DPC.
    static String freeze(Context c, String row) {
        if (!selected(c).contains(row)
                || !Control.active(c)
                || Control.exempt(c, row)
                || Control.inTransit(row)
                || owned(c).contains(row)) return "noGrant";
        if (!IconJobs.supply(c, row) || !allowedLink(c, row) || !GrayPin.pinned(c, row))
            return "noPin";
        String p = pkg(row);
        if (!row.equals(Control.identity(c.getPackageManager(), p))) return "skipped";
        DevicePolicyManager d = c.getSystemService(DevicePolicyManager.class);
        try {
            if (FreezeCatalog.essential(c).contains(p) || d.isApplicationHidden(null, p))
                return "skipped";
            GrayPin.cacheBeforeHide(c, row);
            if (!rememberBeforeHide(c, row)) return "blocked";
            d.setApplicationHidden(null, p, true);
            if (d.isApplicationHidden(null, p)) {
                GrayPin.onFreeze(c, row);
                return "frozen";
            }
            change(c, OWNED, row, false);
        } catch (RuntimeException uncertain) {
            // Keep the restore record on an indeterminate transaction.
        }
        return "blocked";
    }

    // A hidden app may be absent from normal package queries. Refuse a different install.
    private static boolean matches(Context c, String row) {
        try {
            PackageInfo info =
                    c.getPackageManager()
                            .getPackageInfo(pkg(row), PackageManager.MATCH_UNINSTALLED_PACKAGES);
            return info.applicationInfo != null
                    && row.equals(
                            info.packageName
                                    + " "
                                    + info.applicationInfo.uid
                                    + " "
                                    + info.firstInstallTime);
        } catch (Exception missing) {
            return false;
        }
    }

    static boolean restore(Context c, String row) {
        if (!owned(c).contains(row)) return true;
        String p = pkg(row);
        if (row.equals(Control.identity(c.getPackageManager(), p))) return restored(c, row);
        if (!Delegate.granted(c) || !matches(c, row)) return false;
        try {
            DevicePolicyManager d = c.getSystemService(DevicePolicyManager.class);
            if (d.isApplicationHidden(null, p)) d.setApplicationHidden(null, p, false);
            if (d.isApplicationHidden(null, p)) return false;
            return restored(c, row);
        } catch (RuntimeException failure) {
            return false;
        }
    }

    private static boolean restored(Context c, String row) {
        boolean ok = change(c, OWNED, row, false);
        if (ok) GrayPin.onThaw(c, row);
        else GrayPin.refresh(c);
        return ok;
    }

    static void open(Activity a, String row) {
        if (!allowedLink(a, row)) {
            say(a, "快捷方式已失效");
            return;
        }
        if (!restore(a, row)) {
            say(a, "暂时无法解冻，请在「设置」中检查授权");
            a.startActivity(new Intent(a, FreezePanel.class));
            return;
        }
        Control.launching(row);
        launch(a, row, 0);
    }

    private static void launch(Activity a, String row, int attempt) {
        if (a.isFinishing() || a.isDestroyed()) return;
        try {
            PackageManager pm = a.getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(pkg(row));
            if (launch != null && IconCatalog.valid(a, row)) {
                a.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                if (a instanceof ThawActivity) a.finish();
                return;
            }
        } catch (RuntimeException ignored) {
        }
        if (attempt >= 4 && IconCatalog.valid(a, row)) {
            try {
                a.startActivity(
                        new Intent(
                                        android.provider.Settings
                                                .ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:" + pkg(row)))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                say(a, "该组件没有独立启动页，如需持续运行请加入白名单");
                if (a instanceof ThawActivity) a.finish();
                return;
            } catch (RuntimeException unavailable) {
            }
        }
        if (attempt < 4)
            a.getWindow().getDecorView().postDelayed(() -> launch(a, row, attempt + 1), 200);
        else {
            say(a, "找不到原安装，请检查应用是否已重装");
            if (a instanceof ThawActivity) a.finish();
        }
    }
}
