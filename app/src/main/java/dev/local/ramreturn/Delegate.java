package dev.local.ramreturn;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import com.rosan.dhizuku.api.Dhizuku;
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Request or remove just this application's Android package-access delegation. */
final class Delegate {
    private static final String OWNER = "com.rosan.dhizuku";
    private static final String ACCESS = DevicePolicyManager.DELEGATION_PACKAGE_ACCESS;

    private Delegate() {}

    private static Set<String> scopes(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return new LinkedHashSet<>(dpm.getDelegatedScopes(null, c.getPackageName()));
    }

    static boolean granted(Context c) {
        try {
            return scopes(c).contains(ACCESS);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean connect(Context app) {
        return app.getSystemService(DevicePolicyManager.class).isDeviceOwnerApp(OWNER)
                && Dhizuku.init(app)
                && OWNER.equals(Dhizuku.getOwnerPackageName());
    }

    private static synchronized boolean update(Context app, boolean enable) {
        try {
            if (scopes(app).contains(ACCESS) == enable) return true;
            if (!connect(app) || !Dhizuku.isPermissionGranted()) return false;
            // setDelegatedScopes replaces the entire list. Read it again after authorization.
            Set<String> current = scopes(app);
            boolean changed = enable ? current.add(ACCESS) : current.remove(ACCESS);
            if (changed) Dhizuku.setDelegatedScopes(current.toArray(new String[0]));
            return scopes(app).contains(ACCESS) == enable;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static void request(Activity a, Consumer<Boolean> callback) {
        Context app = a.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        AtomicBoolean answered = new AtomicBoolean();
        // The library may report a result on a Binder thread or a timeout on the main thread.
        // Leave the callback before making any further privileged calls.
        Consumer<Boolean> finish =
                approved -> {
                    if (!answered.compareAndSet(false, true)) return;
                    if (!approved) {
                        main.post(() -> callback.accept(false));
                        return;
                    }
                    new Thread(
                                    () -> {
                                        boolean ok = update(app, true);
                                        main.post(() -> callback.accept(ok));
                                    },
                                    "RamReturn-delegate")
                            .start();
                };
        new Thread(
                        () -> {
                            try {
                                if (granted(app)) {
                                    finish.accept(true);
                                } else if (!connect(app)) {
                                    finish.accept(false);
                                } else if (Dhizuku.isPermissionGranted()) {
                                    finish.accept(true);
                                } else {
                                    Dhizuku.requestPermission(
                                            new DhizukuRequestPermissionListener() {
                                                @Override
                                                public void onRequestPermission(int grantResult) {
                                                    finish.accept(
                                                            grantResult
                                                                    == PackageManager
                                                                            .PERMISSION_GRANTED);
                                                }
                                            });
                                }
                            } catch (RuntimeException | LinkageError unavailable) {
                                finish.accept(false);
                            }
                        },
                        "RamReturn-permission")
                .start();
    }

    // Call from a worker thread. Release does not open permission UI or revoke other scopes.
    static boolean release(Context c) {
        return update(c.getApplicationContext(), false);
    }
}
