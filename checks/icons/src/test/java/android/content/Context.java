package android.content;

import android.app.KeyguardManager;
import android.os.PowerManager;

public class Context {
    public final SharedPreferences prefs = new SharedPreferences();
    public final KeyguardManager lock = new KeyguardManager();
    public final PowerManager power = new PowerManager();

    public Context getApplicationContext() {
        return this;
    }

    public <T> T getSystemService(Class<T> type) {
        if (type == PowerManager.class) return type.cast(power);
        if (type == KeyguardManager.class) return type.cast(lock);
        throw new AssertionError("Unexpected service: " + type);
    }
}
