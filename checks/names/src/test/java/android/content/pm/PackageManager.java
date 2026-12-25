package android.content.pm;

import android.content.res.Resources;

public class PackageManager {
    public static final int MATCH_UNINSTALLED_PACKAGES = 0x2000;

    public static class NameNotFoundException extends Exception {}

    public final PackageInfo info = new PackageInfo();
    public final Resources resources = new Resources();
    public boolean hidden;
    public boolean missing;
    public boolean denied;

    public PackageInfo getPackageInfo(String pkg, int flags) throws NameNotFoundException {
        if (denied) throw new SecurityException();
        if (missing
                || !pkg.equals(info.packageName)
                || (hidden && (flags & MATCH_UNINSTALLED_PACKAGES) == 0)) {
            throw new NameNotFoundException();
        }
        return info;
    }

    public Resources getResourcesForApplication(ApplicationInfo app) throws NameNotFoundException {
        if (missing || app != info.applicationInfo) throw new NameNotFoundException();
        return resources;
    }
}
