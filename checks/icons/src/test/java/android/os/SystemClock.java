package android.os;

public final class SystemClock {
    private static long now;

    public static void advance(long millis) {
        now += millis;
    }

    public static long elapsedRealtime() {
        return now;
    }
}
