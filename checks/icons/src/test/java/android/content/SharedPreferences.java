package android.content;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class SharedPreferences {
    public boolean writable = true;
    private final Map<String, Set<String>> data = new HashMap<>();

    public Set<String> getStringSet(String key, Set<String> fallback) {
        return data.getOrDefault(key, fallback);
    }

    public Editor edit() {
        return new Editor();
    }

    public final class Editor {
        private final Map<String, Set<String>> pending = new HashMap<>();

        public Editor putStringSet(String key, Set<String> values) {
            pending.put(key, new HashSet<>(values));
            return this;
        }

        public boolean commit() {
            if (!writable) return false;
            data.putAll(pending);
            return true;
        }
    }
}
