package android.app;

import android.content.Context;

public class Activity extends Context {
    public boolean focus = true;
    public boolean destroyed;

    public boolean hasWindowFocus() {
        return focus;
    }

    public boolean isFinishing() {
        return false;
    }

    public boolean isDestroyed() {
        return destroyed;
    }
}
