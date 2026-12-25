package dev.local.ramreturn;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;

// Activity, service and receiver share the main looper and a single outstanding launcher request.
final class IconJobs {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Runnable poll = IconJobs::step;
    private static final LinkedHashSet<String> choices = new LinkedHashSet<>();
    private static final ArrayDeque<String> queue = new ArrayDeque<>();
    // Never record a prompting history on disk. Explicit repair can retry a declined request.
    private static final Set<String> offered = new LinkedHashSet<>();
    private static WeakReference<Activity> owner = new WeakReference<>(null);
    private static Context app;
    private static boolean running, automatic;
    private static int created;
    private static long until, quietUntil;
    private static String current, message = "";

    private IconJobs() {}

    static boolean busy() {
        return running;
    }

    static String status(Context c) {
        return message;
    }

    static void confirm(Context c, String row) {
        // A callback only triggers a recheck. Never freeze from a late launcher callback.
        if (running && row != null && row.equals(current)) later(180);
    }

    private static void later(int ms) {
        main.removeCallbacks(poll);
        main.postDelayed(poll, ms);
    }

    private static void start(Context c, Activity activity) {
        app = c.getApplicationContext();
        owner = new WeakReference<>(activity);
        automatic = activity == null;
        running = true;
        created = 0;
        until = SystemClock.elapsedRealtime() + 20000;
    }

    // Reconnect an existing pin by its install-bound ID. A link alone never proves a pin exists.
    private static boolean link(Context c, String row) {
        if (Freeze.allowedLink(c, row)) return true;
        Set<String> links = Freeze.links(c);
        links.add(row);
        // AppNames records only verified, non-placeholder names, including reused links.
        return Control.get(c).edit().putStringSet("links", links).commit();
    }

    private static boolean canOffer(Context c, String row) {
        if (!Control.running() || !Control.active(c) || !Freeze.selected(c).contains(row))
            return false;
        PowerManager power = c.getSystemService(PowerManager.class);
        KeyguardManager lock = c.getSystemService(KeyguardManager.class);
        return power != null && power.isInteractive() && lock != null && !lock.isKeyguardLocked();
    }

    // Called by the foreground monitor. Missing pins are never a reason to wait here or start UI.
    static boolean supply(Context c, String row) {
        try {
            if (!IconCatalog.valid(c, row)) return false;
            if (GrayPin.ids(c).contains(GrayPin.id(row))) {
                if (Freeze.allowedLink(c, row)) return true;
                if (!link(c, row)) return false;
                GrayPin.refresh(c);
                return true;
            }
            if ((running && !automatic)
                    || offered.contains(row)
                    || SystemClock.elapsedRealtime() < quietUntil
                    || !canOffer(c, row)
                    || !GrayPin.supported(c)) return false;
            if (!running) {
                start(c, null);
                message = "正在检查缺少的快捷方式";
                later(250);
            }
            if (choices.add(row)) queue.add(row);
        } catch (RuntimeException unavailable) {
            // A failed launcher query must not trigger another prompt or a freeze.
        }
        return false;
    }

    static void repair(Activity a, Set<String> rows) {
        if (running || a.isFinishing() || a.isDestroyed() || rows.isEmpty()) return;
        start(a, a);
        choices.addAll(rows);
        try {
            Set<String> pins = GrayPin.ids(app);
            for (String row : choices) {
                if (!pins.contains(GrayPin.id(row))) queue.add(row);
                else if (!Freeze.allowedLink(app, row)
                        && IconCatalog.valid(app, row)
                        && !link(app, row)) {
                    finish("无法保存图标信息，请重试");
                    return;
                }
            }
            if (queue.isEmpty()) {
                finish("图标已齐全");
                return;
            }
            if (!GrayPin.supported(a)) {
                finish("当前桌面不支持创建快捷方式");
                return;
            }
            message = "正在补全 " + queue.size() + " 个图标";
            later(250);
        } catch (RuntimeException ex) {
            finish("读取图标失败，请稍后重试");
        }
    }

    private static void step() {
        if (!running) return;
        try {
            long now = SystemClock.elapsedRealtime();
            if (current != null) {
                if (GrayPin.pinned(app, current)) {
                    if (!automatic) offered.remove(current);
                    created++;
                    current = null;
                    until = now + 20000;
                    later(automatic ? 1200 : 480);
                    return;
                }
                if (now < until) {
                    later(450);
                    return;
                }
                if (automatic) {
                    pauseOffers();
                    return;
                }
                current = null;
                until = now + 20000;
            }
            if (queue.isEmpty()) {
                summarize();
                return;
            }
            Activity a = owner.get();
            if (!automatic) {
                if (a == null || a.isFinishing() || a.isDestroyed()) {
                    finish("已停止，可继续补全");
                    return;
                }
                if (!a.hasWindowFocus()) {
                    if (now < until) later(450);
                    else finish("已暂停，请回到页面继续补全");
                    return;
                }
            }
            String row = queue.remove();
            if (!IconCatalog.valid(app, row) || (automatic && !canOffer(app, row))) {
                later(40);
                return;
            }
            boolean exists = GrayPin.ids(app).contains(GrayPin.id(row));
            if (!link(app, row)) {
                finish("无法保存图标信息，已停止");
                return;
            }
            if (exists) {
                later(40);
                return;
            }
            String label = Freeze.label(app, row);
            current = row;
            offered.add(row);
            until = now + 15000;
            message = "等待桌面确认 · " + label + " · 剩余 " + (queue.size() + 1) + " 个";
            boolean sent =
                    automatic ? GrayPin.request(app, row, label) : GrayPin.request(a, row, label);
            if (!sent) {
                if (automatic) {
                    pauseOffers();
                    return;
                }
                current = null;
            }
            later(450);
        } catch (RuntimeException ex) {
            finish("创建中断，可重新补全");
        }
    }

    private static void pauseOffers() {
        // No focus information is available from a service. Do not stack more confirmation dialogs.
        quietUntil = SystemClock.elapsedRealtime() + 30000;
        finish("桌面未确认，暂不冻结缺少图标的应用。可在首页补全");
    }

    private static void summarize() {
        Set<String> pins = GrayPin.ids(app);
        int left = 0;
        for (String row : choices)
            if (!pins.contains(GrayPin.id(row)) || !Freeze.allowedLink(app, row)) left++;
        finish("新建 " + created + " 个" + (left > 0 ? " · 还有 " + left + " 个未创建，可重新补全" : " · 已全部补齐"));
    }

    static void skip() {
        if (!running || current == null) return;
        current = null;
        until = SystemClock.elapsedRealtime() + 20000;
        later(220);
    }

    static void stop() {
        if (!running) return;
        offered.addAll(choices);
        finish("已停止创建");
    }

    private static void finish(String result) {
        running = false;
        current = null;
        choices.clear();
        queue.clear();
        owner.clear();
        main.removeCallbacks(poll);
        message = result;
        GrayPin.refresh(app);
        if (!automatic) Freeze.say(app, result);
    }
}
