package dev.local.ramreturn;

import java.util.HashSet;
import java.util.Set;

/** Main looper only. Carry installation identities, never a stale bitmap or desired state. */
final class PinSync {
    private final Set<String> afterLaunch = new HashSet<>(), atHome = new HashSet<>();

    void thaw(String row, boolean trackHome) {
        afterLaunch.add(row);
        if (trackHome) atHome.add(row);
        else atHome.remove(row);
    }

    void frozen(String row) {
        afterLaunch.remove(row);
        atHome.remove(row);
    }

    private static Set<String> drain(Set<String> pending) {
        Set<String> batch = new HashSet<>(pending);
        pending.clear();
        return batch;
    }

    Set<String> delayed() {
        return drain(afterLaunch);
    }

    Set<String> home() {
        return drain(atHome);
    }

    static boolean repaint(
            boolean frozen,
            boolean hasState,
            boolean savedFrozen,
            boolean currentFormat,
            boolean forced) {
        return forced || !hasState || frozen != savedFrozen || (!frozen && !currentFormat);
    }
}
