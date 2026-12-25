package android.content.pm;

import java.util.ArrayList;
import java.util.List;

public class ShortcutManager {
    public final List<ShortcutInfo> pins = new ArrayList<>();

    public List<ShortcutInfo> getPinnedShortcuts() {
        return new ArrayList<>(pins);
    }
}
