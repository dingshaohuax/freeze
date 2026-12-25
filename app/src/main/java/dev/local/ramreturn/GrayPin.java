package dev.local.ramreturn;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class GrayPin {
    private GrayPin() {}

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();
    private static Runnable scheduled, delayed;
    private static final String STATE = "frozen";
    private static final String FORMAT = "colorSync";
    private static final PinSync pending = new PinSync();

    // Include the UID and install time. A reinstall must never inherit an old shortcut.
    static String id(String row) {
        return "thaw-"
                + UUID.nameUUIDFromBytes(row.getBytes(StandardCharsets.UTF_8))
                        .toString()
                        .replace("-", "");
    }

    static boolean supported(Context c) {
        try {
            ShortcutManager sm = c.getSystemService(ShortcutManager.class);
            return sm != null && sm.isRequestPinShortcutSupported();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean pinned(Context c, String row) {
        try {
            String key = id(row);
            ShortcutManager sm = c.getSystemService(ShortcutManager.class);
            if (sm == null) return false;
            for (ShortcutInfo s : sm.getPinnedShortcuts()) {
                if (key.equals(s.getId()) && s.isEnabled()) return true;
            }
        } catch (RuntimeException unavailable) {
            return false;
        }
        return false;
    }

    static java.util.Set<String> ids(Context c) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ShortcutInfo s : c.getSystemService(ShortcutManager.class).getPinnedShortcuts())
            if (s.isEnabled()) ids.add(s.getId());
        return ids;
    }

    // Coalesce a group of freezes or restores into one launcher transaction.
    static void refresh(Context context) {
        Context app = context.getApplicationContext();
        if (scheduled != null) MAIN.removeCallbacks(scheduled);
        scheduled = () -> publish(app, Collections.emptySet(), false);
        MAIN.postDelayed(scheduled, 120);
    }

    static void onFreeze(Context context, String row) {
        pending.frozen(row);
        refresh(context);
    }

    static void onThaw(Context context, String row) {
        Context app = context.getApplicationContext();
        refresh(app);
        pending.thaw(row, Control.enabled(app));
        if (delayed != null) MAIN.removeCallbacks(delayed);
        delayed =
                () -> {
                    Set<String> batch = pending.delayed();
                    if (!batch.isEmpty()) publish(app, batch, false);
                };
        MAIN.postDelayed(delayed, 1450);
    }

    static void desktopVisible(Context context) {
        Set<String> batch = pending.home();
        if (batch.isEmpty()) return;
        Context app = context.getApplicationContext();
        // Let the launcher finish binding the workspace before delivering its final update.
        MAIN.postDelayed(() -> publish(app, batch, false), 500);
    }

    static void repaintExisting(Context context) {
        publish(context.getApplicationContext(), Freeze.links(context), true);
    }

    private static void publish(Context app, Set<String> force, boolean manual) {
        QUEUE.execute(
                () -> {
                    if (updateLabels(app, force)) return;
                    // A concurrent transition or rate limit can reject the batch. Re-read live
                    // state once.
                    MAIN.postDelayed(
                            () ->
                                    QUEUE.execute(
                                            () -> {
                                                if (!updateLabels(app, force) && manual)
                                                    MAIN.post(
                                                            () ->
                                                                    Freeze.say(
                                                                            app, "部分图标未能刷新，请稍后重试"));
                                            }),
                            2300);
                });
    }

    private static AtomicFile art(Context c, String row) {
        return new AtomicFile(new File(c.getFilesDir(), id(row) + ".png"));
    }

    // The source drawable usually becomes unavailable immediately after hiding.
    static void cacheBeforeHide(Context c, String row) {
        AtomicFile file = art(c, row);
        FileOutputStream out = null;
        try {
            Drawable original = c.getPackageManager().getApplicationIcon(Freeze.pkg(row));
            int size = iconSize(c.getSystemService(ShortcutManager.class));
            Bitmap raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            original = original.mutate();
            original.setBounds(0, 0, size, size);
            original.draw(new Canvas(raw));
            out = file.startWrite();
            if (raw.compress(Bitmap.CompressFormat.PNG, 100, out)) file.finishWrite(out);
            else file.failWrite(out);
        } catch (Exception bad) {
            if (out != null) file.failWrite(out);
        }
    }

    static Drawable source(Context c, String row) {
        try {
            android.content.pm.ApplicationInfo ai =
                    c.getPackageManager()
                            .getApplicationInfo(
                                    Freeze.pkg(row), PackageManager.MATCH_UNINSTALLED_PACKAGES);
            String bound =
                    ai.packageName
                            + " "
                            + ai.uid
                            + " "
                            + c.getPackageManager()
                                    .getPackageInfo(
                                            ai.packageName,
                                            PackageManager.MATCH_UNINSTALLED_PACKAGES)
                                    .firstInstallTime;
            if (!row.equals(bound)) return null;
            if (!Freeze.owned(c).contains(row)) return ai.loadIcon(c.getPackageManager());
            Bitmap saved = BitmapFactory.decodeFile(art(c, row).getBaseFile().getAbsolutePath());
            if (saved != null) return new BitmapDrawable(c.getResources(), saved);
            return ai.loadIcon(c.getPackageManager());
        } catch (Exception unavailable) {
            return null;
        }
    }

    private static int iconSize(ShortcutManager sm) {
        int max = Math.min(sm.getIconMaxWidth(), sm.getIconMaxHeight());
        return max > 0 ? Math.min(228, max) : 192;
    }

    private static PersistableBundle state(boolean frozen) {
        PersistableBundle p = new PersistableBundle();
        p.putBoolean(STATE, frozen);
        p.putBoolean(FORMAT, true);
        return p;
    }

    // Update only our own pins. Keep the same shortcut ID, position, and explicit launch intent.
    private static boolean updateLabels(Context c, Set<String> force) {
        try {
            ShortcutManager sm = c.getSystemService(ShortcutManager.class);
            if (sm == null) return false;
            HashMap<String, String> byId = new HashMap<>();
            for (String row : Freeze.links(c)) byId.put(id(row), row);
            Set<String> held = Freeze.owned(c);
            boolean complete = true;
            ArrayList<ShortcutInfo> changes = new ArrayList<>();
            for (ShortcutInfo s : sm.getPinnedShortcuts()) {
                String row = byId.get(s.getId());
                if (row == null || s.isImmutable() || !s.isEnabled()) continue;
                String name = AppNames.forShortcut(c, row, s.getShortLabel(), s.getLongLabel());
                boolean frozen = held.contains(row);
                PersistableBundle prev = s.getExtras();
                boolean repaint =
                        PinSync.repaint(
                                frozen,
                                prev != null && prev.containsKey(STATE),
                                prev != null && prev.getBoolean(STATE),
                                prev != null && prev.getBoolean(FORMAT),
                                force.contains(row));
                boolean rename =
                        AppNames.good(Freeze.pkg(row), name) != null
                                && (!name.equals(String.valueOf(s.getShortLabel()))
                                        || !name.equals(String.valueOf(s.getLongLabel())));
                if ((!rename && !repaint) || !IconCatalog.valid(c, row)) continue;
                ShortcutInfo.Builder next = new ShortcutInfo.Builder(c, s.getId());
                if (rename || (repaint && AppNames.good(Freeze.pkg(row), name) != null))
                    next.setShortLabel(name).setLongLabel(name);
                if (repaint) {
                    Drawable original = source(c, row);
                    if (original != null)
                        next.setIcon(paintIcon(original, iconSize(sm), frozen))
                                .setExtras(state(frozen));
                    else {
                        complete = false;
                        if (!rename) continue;
                    }
                }
                changes.add(next.build());
                if (changes.size() >= 8) {
                    if (!held.equals(Freeze.owned(c)) || !sm.updateShortcuts(changes)) return false;
                    changes.clear();
                }
            }
            if (!changes.isEmpty()) {
                if (!held.equals(Freeze.owned(c)) || !sm.updateShortcuts(changes)) return false;
            }
            return complete;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    // Requesting a pin does not confirm that it was added. IconJobs checks the launcher again.
    static boolean request(Activity a, String row, String title) {
        return !a.isFinishing()
                && !a.isDestroyed()
                && a.hasWindowFocus()
                && request((Context) a, row, title);
    }

    // A foreground service can request a shortcut without opening a helper activity.
    static boolean request(Context a, String row, String title) {
        try {
            if (!(a instanceof Activity) && !Control.running()) return false;
            if (!supported(a) || !Freeze.allowedLink(a, row)) return false;
            ShortcutManager sm = a.getSystemService(ShortcutManager.class);
            String pkg = row.substring(0, row.indexOf(' '));
            String name = title == null || title.trim().isEmpty() ? pkg : title.trim();
            String key = id(row);
            Intent launch =
                    new Intent(a, ThawActivity.class)
                            .setAction(Intent.ACTION_VIEW)
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                                            | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                            .putExtra("row", row);
            Drawable original = source(a, row);
            if (original == null) return false;
            boolean frozen = Freeze.owned(a).contains(row);
            ShortcutInfo shortcut =
                    new ShortcutInfo.Builder(a, key)
                            .setShortLabel(name)
                            .setLongLabel(name)
                            .setIcon(paintIcon(original, iconSize(sm), frozen))
                            .setExtras(state(frozen))
                            .setIntent(launch)
                            .build();

            // PendingIntent identity ignores extras. A distinct action keeps concurrent rows
            // separate.
            Intent accepted =
                    new Intent(a, PinReceiver.class)
                            .setAction(a.getPackageName() + ".PINNED." + key)
                            .putExtra("row", row);
            PendingIntent callback =
                    PendingIntent.getBroadcast(
                            a,
                            0,
                            accepted,
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            // A late confirmation may have arrived while the icon was being rendered.
            if (ids(a).contains(key)) return true;
            return sm.requestPinShortcut(shortcut, callback.getIntentSender());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static Icon paintIcon(Drawable source, int size, boolean frozen) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix mono = new ColorMatrix();
        mono.setSaturation(frozen ? 0f : 1f);
        paint.setColorFilter(new ColorMatrixColorFilter(mono));
        int layer = canvas.saveLayer(0, 0, size, size, paint);
        int inset = Math.round(size * .04f);
        source = source.mutate();
        source.setBounds(inset, inset, size - inset, size - inset);
        source.draw(canvas);
        canvas.restoreToCount(layer);
        if (!frozen) return Icon.createWithBitmap(bitmap);

        // Upper left leaves room for the launcher's own lower-right publisher badge.
        canvas.scale(size / 100f, size / 100f);
        canvas.translate(19, 19);
        paint.setColorFilter(null);
        paint.setColor(0xffffffff);
        canvas.drawCircle(0, 0, 18, paint);
        paint.setColor(0xff292929);
        canvas.drawCircle(0, 0, 16, paint);
        paint.setColor(0xffffffff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int arm = 0; arm < 6; arm++) {
            canvas.drawLine(0, 0, 0, -11.5f, paint);
            canvas.drawLine(-3.3f, -8.8f, 0, -5.8f, paint);
            canvas.drawLine(3.3f, -8.8f, 0, -5.8f, paint);
            canvas.rotate(60);
        }
        return Icon.createWithBitmap(bitmap);
    }
}
