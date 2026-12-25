package dev.local.ramreturn;

import android.app.*;
import android.content.*;
import android.os.*;

import java.util.*;
import java.util.concurrent.*;

/** One serialized reader and at most one policy mutation per validated snapshot. */
public final class MonitorService extends Service {
    private static final String CHANNEL = "freeze2";
    static volatile boolean online;
    private static MonitorService instance;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Policy policy = new Policy();
    private final List<String> rows = new ArrayList<>();
    private final Map<String, Long> retry = new HashMap<>();
    private final Runnable tick = this::read;
    private boolean scanning, dirty = true;
    private int serial;
    private long nextList, fastUntil;
    private String previous = "";
    private PowerManager power;
    private KeyguardManager guard;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    private boolean awake() {
        return power.isInteractive() && !guard.isKeyguardLocked();
    }

    static void nudge() {
        if (instance != null) instance.invalidate(false);
    }

    private final BroadcastReceiver changes =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    String a = i.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                        serial++;
                        policy.reset();
                        main.removeCallbacks(tick);
                        return;
                    }
                    boolean packages = i.getData() != null;
                    if (packages && Intent.ACTION_PACKAGE_REMOVED.equals(a)) {
                        String p = i.getData().getSchemeSpecificPart();
                        for (String row : Freeze.owned(c)) if (Freeze.pkg(row).equals(p)) return;
                    }
                    invalidate(packages);
                }
            };

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        power = getSystemService(PowerManager.class);
        guard = getSystemService(KeyguardManager.class);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(changes, f);
        f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED);
        f.addDataScheme("package");
        registerReceiver(changes, f);
        getSystemService(NotificationManager.class)
                .createNotificationChannel(
                        new NotificationChannel(
                                CHANNEL, "冻结状态", NotificationManager.IMPORTANCE_LOW));
    }

    private Notification notification(String detail) {
        PendingIntent open =
                PendingIntent.getActivity(
                        this,
                        1,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_status)
                .setColor(0xff00766b)
                .setContentTitle("冻结  ·  " + Freeze.owned(this).size() + " 个已冻结")
                .setContentText(detail)
                .setContentIntent(open)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build();
    }

    private void report(String detail) {
        Control.report(detail);
        String stamp = Freeze.owned(this).size() + detail;
        if (!stamp.equals(previous)) {
            previous = stamp;
            getSystemService(NotificationManager.class).notify(1, notification(detail));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        startForeground(1, notification("正在核对最近任务…"));
        previous = "";
        if (!Control.enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        online = true;
        invalidate(true);
        return START_STICKY;
    }

    private void later(long delay) {
        main.removeCallbacks(tick);
        if (online && instance == this && Control.enabled(this) && power.isInteractive())
            main.postDelayed(tick, delay);
    }

    private void invalidate(boolean reload) {
        serial++;
        dirty |= reload;
        policy.reset();
        fastUntil = SystemClock.elapsedRealtime() + 5500;
        later(200);
    }

    private void read() {
        if (instance != this || !online || !Control.enabled(this) || !awake()) return;
        if (scanning) {
            later(250);
            return;
        }
        if (!Control.active(this)) {
            policy.reset();
            report("授权不完整，已暂停冻结");
            later(8500);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean reload = dirty || now >= nextList;
        int token = serial, g = Control.generation();
        scanning = true;
        worker.execute(
                () -> {
                    try {
                        List<String> updated = reload ? FreezeCatalog.rows(this) : null;
                        Set<String> held = Freeze.owned(this);
                        Collection<String> all = updated == null ? Freeze.selected(this) : updated;
                        Set<String> targets = new HashSet<>(all);
                        targets.removeAll(Control.matchWhite(this, all));
                        targets.removeAll(held);
                        RecentReader.Snapshot scan =
                                targets.isEmpty() ? null : RecentReader.read(this);
                        main.post(
                                () -> {
                                    scanning = false;
                                    if (instance != this || !online || !Control.enabled(this))
                                        return;
                                    if (token != serial || g != Control.generation() || !awake()) {
                                        later(260);
                                        return;
                                    }
                                    try {
                                        if (updated != null) {
                                            rows.clear();
                                            rows.addAll(updated);
                                            dirty = false;
                                            nextList = SystemClock.elapsedRealtime() + 90000;
                                            if (!Control.catalog(this, rows)) {
                                                policy.reset();
                                                dirty = true;
                                                report("原有应用名单发生变化，请重新开关并确认");
                                                later(6000);
                                                return;
                                            }
                                        }
                                        apply(scan);
                                    } catch (RuntimeException failure) {
                                        retryScan();
                                    }
                                });
                    } catch (RuntimeException failure) {
                        main.post(
                                () -> {
                                    scanning = false;
                                    if (instance == this && online) retryScan();
                                });
                    }
                });
    }

    private void retryScan() {
        policy.reset();
        dirty = true;
        report("暂时无法核对应用，已暂停冻结");
        later(3600);
    }

    private void apply(RecentReader.Snapshot scan) {
        if (!Control.active(this)) {
            policy.reset();
            later(2000);
            return;
        }
        if (scan == null) {
            policy.reset();
            report("已检查全部可管理应用");
            later(12000);
            return;
        }
        if (!scan.ok) {
            policy.reset();
            report(scan.error + "，已暂停冻结");
            later(2200);
            return;
        }
        if (scan.foreground.contains("com.bbk.launcher2")) GrayPin.desktopVisible(this);
        long now = SystemClock.elapsedRealtime();
        Set<String> held = Freeze.owned(this), white = Control.matchWhite(this, rows);
        Set<String> safe = new HashSet<>(white);
        for (String row : rows) {
            String pkg = Freeze.pkg(row);
            if (scan.foreground.contains(pkg) || scan.recent.contains(pkg)) Control.seen(row);
            if (Control.inTransit(row)) safe.add(row);
        }
        List<String> todo = policy.evaluate(rows, safe, held, scan.recent, scan.foreground, now);
        boolean needsPin = false, blocked = false, changed = false;
        for (String row : todo) {
            if (!awake() || SystemClock.elapsedRealtime() - now > 340) break;
            if (retry.getOrDefault(row, 0L) > now) {
                blocked = true;
                continue;
            }
            String status = Freeze.freeze(this, row);
            Control.waiting(row, "noPin".equals(status));
            if ("noPin".equals(status)) {
                needsPin = true;
                continue;
            }
            if ("frozen".equals(status)) {
                changed = true;
                break;
            }
            blocked = true;
            retry.put(row, now + 12000);
        }
        report(blocked ? "部分应用未冻结，稍后重试" : needsPin ? "缺图标的应用暂不冻结，可点「修复图标」" : "最近任务和白名单内的应用保留运行");
        boolean desktop =
                scan.foreground.contains("com.bbk.launcher2")
                        || scan.foreground.contains(getPackageName());
        later(
                changed
                        ? 350
                        : todo.isEmpty() && policy.confirming()
                                ? 450
                                : IconJobs.busy() ? 850 : desktop || now < fastUntil ? 1200 : 2600);
    }

    @Override
    public void onDestroy() {
        serial++;
        main.removeCallbacks(tick);
        worker.shutdownNow();
        unregisterReceiver(changes);
        if (instance == this) {
            instance = null;
            online = false;
        }
        super.onDestroy();
    }
}
