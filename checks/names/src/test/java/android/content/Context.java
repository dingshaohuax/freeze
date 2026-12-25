package android.content;

import android.content.pm.PackageManager;
import android.content.pm.ShortcutManager;

import java.util.HashSet;
import java.util.Set;

public class Context {
    public final SharedPreferences prefs = new SharedPreferences();
    public final PackageManager pm = new PackageManager();
    public final ShortcutManager manager = new ShortcutManager();
    public final Set<String> owned = new HashSet<>();
    public final Set<String> links = new HashSet<>();

    public PackageManager getPackageManager() {
        return pm;
    }

    public <T> T getSystemService(Class<T> type) {
        return type.cast(manager);
    }
}
