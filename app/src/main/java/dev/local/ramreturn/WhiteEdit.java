package dev.local.ramreturn;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** A whitelist draft. Membership follows the package, but edits bind to one installation. */
final class WhiteEdit {
    private final Map<String, String> catalog = new LinkedHashMap<>();
    private final Set<String> original = new HashSet<>();
    private final Set<String> checked = new HashSet<>();
    private final Set<String> additions = new HashSet<>();
    private final Set<String> removals = new HashSet<>();

    WhiteEdit(Set<String> currentWhite, Collection<String> rows) {
        Set<String> exempt = new HashSet<>();
        for (String row : currentWhite) exempt.add(pkg(row));
        for (String row : rows) {
            String name = pkg(row);
            if (name == null || catalog.containsKey(name)) continue;
            catalog.put(name, row);
            if (exempt.contains(name)) original.add(row);
        }
        checked.addAll(original);
    }

    private static String pkg(String row) {
        if (row == null) return null;
        int first = row.indexOf(' '), last = row.lastIndexOf(' ');
        if (first <= 0 || last <= first + 1 || last == row.length() - 1) return null;
        for (int i = first + 1; i < row.length(); i++) {
            char c = row.charAt(i);
            if (i != last && (c < '0' || c > '9')) return null;
        }
        return row.substring(0, first);
    }

    boolean has(String row) {
        return checked.contains(row);
    }

    void set(String row, boolean on) {
        if (row == null || !row.equals(catalog.get(pkg(row)))) return;
        if (on) checked.add(row);
        else checked.remove(row);
        additions.remove(row);
        removals.remove(row);
        if (original.contains(row) != on) (on ? additions : removals).add(row);
    }

    void setAll(Collection<String> rows, boolean on) {
        for (String row : rows) set(row, on);
    }

    int added() {
        return additions.size();
    }

    int removed() {
        return removals.size();
    }

    Set<String> pending() {
        Set<String> result = new LinkedHashSet<>();
        for (String row : catalog.values()) if (checked.contains(row)) result.add(row);
        return result;
    }

    /** Return a fresh merged set, or null when a changed installation is no longer identifiable. */
    Set<String> commit(Set<String> latestWhite, Collection<String> latestCatalog) {
        if (latestWhite == null || latestCatalog == null) return null;
        Set<String> changed = new HashSet<>();
        for (String row : additions) changed.add(pkg(row));
        for (String row : removals) changed.add(pkg(row));
        Set<String> verified = new HashSet<>();
        Set<String> installed = new HashSet<>();
        for (String row : latestCatalog) {
            String name = pkg(row);
            if (name == null) continue;
            installed.add(row);
            if (!changed.contains(name)) continue;
            if (!row.equals(catalog.get(name))) return null;
            verified.add(name);
        }
        if (!verified.equals(changed)) return null;

        Map<String, String> keep = new LinkedHashMap<>();
        for (String row : latestWhite) {
            String name = pkg(row);
            if (name == null || changed.contains(name)) continue;
            // Keep absent packages. For duplicate history prefer a currently installed record.
            if (!keep.containsKey(name) || installed.contains(row)) keep.put(name, row);
        }
        for (String row : additions) keep.put(pkg(row), row);
        return new LinkedHashSet<>(keep.values());
    }
}
