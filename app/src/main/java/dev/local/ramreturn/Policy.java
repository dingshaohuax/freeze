package dev.local.ramreturn;

import java.util.*;

/**
 * Pure policy. Authorisation, installation identity, pins and device state are checked again at
 * commit.
 */
final class Policy {
    // Only a genuinely new installation can expand a previously confirmed catalog.
    static boolean admit(Set<String> confirmed, Collection<String> current, long activated) {
        for (String row : current)
            if (!confirmed.contains(row)) {
                try {
                    int cut = row.lastIndexOf(' ');
                    if (cut <= 0 || Long.parseLong(row.substring(cut + 1)) <= activated)
                        return false;
                } catch (NumberFormatException invalid) {
                    return false;
                }
            }
        confirmed.addAll(current);
        return true;
    }

    private final Map<String, Long> missing = new HashMap<>();

    void reset() {
        missing.clear();
    }

    List<String> evaluate(
            Collection<String> rows,
            Set<String> white,
            Set<String> frozen,
            Set<String> cards,
            Set<String> foreground,
            long now) {
        List<String> todo = new ArrayList<>();
        Set<String> absent = new HashSet<>();
        if (cards == null || foreground == null || foreground.isEmpty()) {
            reset();
            return todo;
        }
        for (String row : rows) {
            int split = row.indexOf(' ');
            if (split < 1 || frozen.contains(row) || white.contains(row)) continue;
            String pkg = row.substring(0, split);
            if (cards.contains(pkg) || foreground.contains(pkg)) continue;
            absent.add(row);
            Long first = missing.get(row);
            if (first == null || first > now) missing.put(row, now);
            else if (now - first >= 390) todo.add(row);
        }
        missing.keySet().retainAll(absent);
        return todo;
    }

    boolean confirming() {
        return !missing.isEmpty();
    }
}
