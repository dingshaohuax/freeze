package android.content.pm;

public class ShortcutInfo {
    private final String id;
    private final CharSequence shortName;
    private final CharSequence longName;
    private final boolean enabled;

    public ShortcutInfo(String id, CharSequence shortName, CharSequence longName, boolean enabled) {
        this.id = id;
        this.shortName = shortName;
        this.longName = longName;
        this.enabled = enabled;
    }

    public String getId() {
        return id;
    }

    public CharSequence getShortLabel() {
        return shortName;
    }

    public CharSequence getLongLabel() {
        return longName;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
