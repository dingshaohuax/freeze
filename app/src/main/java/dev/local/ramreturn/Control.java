package dev.local.ramreturn;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;

import java.util.*;

final class Control {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static String message = "";
    private static long repairUntil;
    private static final Set<String> waitingForPin = new HashSet<>();
    private static int generation;
    private static final Map<String, Long> launching = new HashMap<>();

    static synchronized SharedPreferences get(Context c) {
        SharedPreferences s = c.getSharedPreferences("local", Context.MODE_PRIVATE);
        if (!s.getBoolean("freeze20", false)) {
            // Start the new policy OFF. A recovery reference must outlive a hidden installation.
            Set<String> frozen = new HashSet<>(s.getStringSet("owned", Collections.emptySet()));
            Set<String> links = new HashSet<>(s.getStringSet("links", Collections.emptySet()));
            SharedPreferences.Editor clean =
                    s.edit()
                            .clear()
                            .putBoolean("freeze20", true)
                            .putStringSet("owned", frozen)
                            .putStringSet("links", links);
            Set<String> named = new HashSet<>(frozen);
            named.addAll(links);
            for (String r : named) clean.putString("label." + r, s.getString("label." + r, null));
            clean.commit();
        }
        return s;
    }

    static boolean enabled(Context c) {
        return get(c).getBoolean("enabled", false);
    }

    static boolean running() {
        return MonitorService.online;
    }

    static boolean readable(Context c) {
        try {
            return RecentReader.granted(c)
                    && c.checkSelfPermission("android.permission.PACKAGE_USAGE_STATS")
                            == PackageManager.PERMISSION_GRANTED
                    && c.getSystemService(AppOpsManager.class)
                                    .unsafeCheckOpNoThrow(
                                            AppOpsManager.OPSTR_GET_USAGE_STATS,
                                            android.os.Process.myUid(),
                                            c.getPackageName())
                            == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    static boolean active(Context c) {
        return enabled(c) && readable(c) && Delegate.granted(c);
    }

    static Set<String> white(Context c) {
        return new HashSet<>(get(c).getStringSet("white", Collections.emptySet()));
    }

    static boolean exempt(Context c, String row) {
        for (String safe : white(c)) if (Freeze.pkg(safe).equals(Freeze.pkg(row))) return true;
        return false;
    }

    static Set<String> matchWhite(Context c, Collection<String> rows) {
        Set<String> pkgs = new HashSet<>(), out = new HashSet<>();
        for (String r : white(c)) pkgs.add(Freeze.pkg(r));
        for (String r : rows) if (pkgs.contains(Freeze.pkg(r))) out.add(r);
        return out;
    }

    static int generation() {
        return generation;
    }

    static void setWhite(Context c, Set<String> rows) {
        generation++;
        get(c).edit().putStringSet("white", new HashSet<>(rows)).commit();
        message = "";
        restoreOutside(c);
        if (enabled(c)) start(c);
    }

    static boolean catalog(Context c, Collection<String> rows) {
        SharedPreferences prefs = get(c);
        Set<String> scope = new HashSet<>(prefs.getStringSet("scope", Collections.emptySet()));
        long activated = prefs.getLong("activated", Long.MAX_VALUE);
        if (!Policy.admit(scope, rows, activated)) return false;
        if (!prefs.getStringSet("scope", Collections.emptySet()).equals(scope))
            prefs.edit().putStringSet("scope", scope).commit();
        Set<String> safe = matchWhite(c, rows), before = white(c);
        Set<String> approved = new HashSet<>(rows);
        approved.removeAll(safe);
        if (!enabled(c)) approved.clear();
        if (!approved.equals(Freeze.selected(c)))
            get(c).edit().putStringSet("apps", approved).apply();
        // Preserve whitelist membership even while the package is temporarily uninstalled.
        if (!before.containsAll(safe)) {
            Set<String> pkgs = new HashSet<>();
            for (String r : safe) pkgs.add(Freeze.pkg(r));
            before.removeIf(r -> pkgs.contains(Freeze.pkg(r)));
            before.addAll(safe);
            get(c).edit().putStringSet("white", before).apply();
        }
        return true;
    }

    static void enable(Activity a, Set<String> rows) {
        if (!readable(a) || !Delegate.granted(a)) {
            Freeze.say(a, "请先完成授权");
            return;
        }
        if (!GrayPin.supported(a)) {
            Freeze.say(a, "当前桌面不能创建快捷方式");
            return;
        }
        generation++;
        message = "正在核对最近任务…";
        repairUntil = 0;
        waitingForPin.clear();
        Set<String> targets = new LinkedHashSet<>(rows);
        targets.removeAll(matchWhite(a, targets));
        Set<String> scope = new HashSet<>(targets);
        scope.addAll(white(a));
        get(a).edit()
                .putBoolean("enabled", true)
                .putStringSet("apps", targets)
                .putStringSet("scope", scope)
                .putLong("activated", System.currentTimeMillis())
                .commit();
        start(a);
    }

    static void start(Context c) {
        if (!enabled(c)) return;
        try {
            c.startForegroundService(new Intent(c, MonitorService.class));
        } catch (RuntimeException unavailable) {
            message = "监测未运行，点「更新应用」重试";
        }
    }

    static void disable(Context c) {
        generation++;
        repairUntil = 0;
        launching.clear();
        waitingForPin.clear();
        get(c).edit()
                .putBoolean("enabled", false)
                .remove("apps")
                .remove("scope")
                .remove("activated")
                .commit();
        c.stopService(new Intent(c, MonitorService.class));
        if (IconJobs.busy()) IconJobs.stop();
        message = "";
        restoreOutside(c);
    }

    static void restoreOutside(Context context) {
        Context c = context.getApplicationContext();
        ArrayDeque<String> restore = new ArrayDeque<>(Freeze.owned(c));
        if (restore.isEmpty()) return;
        main.post(
                new Runnable() {
                    @Override
                    public void run() {
                        String row = restore.pollFirst();
                        if (row == null) return;
                        if (!enabled(c) || exempt(c, row)) Freeze.restore(c, row);
                        if (!restore.isEmpty()) main.postDelayed(this, 95);
                        else GrayPin.refresh(c);
                    }
                });
    }

    static void update(Context c) {
        repairUntil = 0;
        message = "应用列表已更新";
        GrayPin.refresh(c);
        if (enabled(c)) start(c);
        else restoreOutside(c);
        Freeze.say(c, "已重新扫描应用，新安装的第三方应用默认加入管理");
    }

    static void repair(Activity a) {
        Set<String> rows = Freeze.owned(a);
        if (enabled(a)) {
            Set<String> pending = Freeze.selected(a);
            pending.retainAll(waitingForPin);
            pending.removeAll(matchWhite(a, pending));
            rows.addAll(pending);
        }
        // Refresh only existing pins, even if every application is currently thawed.
        // Missing pins are still requested solely for the original eligible set.
        GrayPin.repaintExisting(a);
        if (rows.isEmpty()) {
            Freeze.say(a, "正在同步已有桌面图标");
            return;
        }
        repairUntil = SystemClock.elapsedRealtime() + 8000;
        IconJobs.repair(a, rows);
    }

    static String status(Context c) {
        if (SystemClock.elapsedRealtime() < repairUntil
                && !IconJobs.busy()
                && !IconJobs.status(c).isEmpty()) return IconJobs.status(c);
        return message;
    }

    static void waiting(String row, boolean wait) {
        if (wait) waitingForPin.add(row);
        else waitingForPin.remove(row);
    }

    static void report(String s) {
        message = s;
    }

    static void launching(String row) {
        launching.put(row, SystemClock.elapsedRealtime() + 5500);
        generation++;
        MonitorService.nudge();
    }

    static boolean inTransit(String row) {
        Long end = launching.get(row);
        if (end == null) return false;
        if (SystemClock.elapsedRealtime() < end) return true;
        launching.remove(row);
        return false;
    }

    static void seen(String row) {
        launching.remove(row);
        waitingForPin.remove(row);
    }

    static String identity(PackageManager pm, String p) {
        if (p == null || p.equals(BuildConfig.APPLICATION_ID) || p.equals("com.rosan.dhizuku"))
            return null;
        try {
            return IconCatalog.key(pm.getPackageInfo(p, 0));
        } catch (Exception unavailable) {
            return null;
        }
    }
}
