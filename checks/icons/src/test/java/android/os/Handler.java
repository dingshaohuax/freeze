package android.os;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Virtual main looper. Advance to scheduled callbacks without sleeping. */
public class Handler {
    private static final Map<Runnable, Long> tasks = new LinkedHashMap<>();

    public Handler(Looper ignored) {}

    public void removeCallbacks(Runnable task) {
        tasks.remove(task);
    }

    public boolean postDelayed(Runnable task, long delay) {
        if (tasks.put(task, SystemClock.elapsedRealtime() + delay) != null) {
            throw new AssertionError("Duplicate poll");
        }
        return true;
    }

    public static void tick() {
        if (tasks.isEmpty()) throw new AssertionError("Missing scheduled task");
        Runnable next = Collections.min(tasks.keySet(), Comparator.comparingLong(tasks::get));
        SystemClock.advance(Math.max(0, tasks.remove(next) - SystemClock.elapsedRealtime()));
        next.run();
    }

    public static void drain() {
        for (int i = 0; i < 150 && !tasks.isEmpty(); i++) tick();
        if (!tasks.isEmpty()) throw new AssertionError("Queue did not finish");
    }
}
