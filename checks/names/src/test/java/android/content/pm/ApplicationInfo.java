package android.content.pm;

import android.content.res.Resources;

public class ApplicationInfo {
    public String packageName;
    public int uid;
    public int labelRes;
    public CharSequence nonLocalizedLabel;
    public CharSequence fallback;

    public CharSequence loadLabel(PackageManager pm) {
        // Some devices return the package name even when other metadata is present.
        if (fallback != null) return fallback;
        if (nonLocalizedLabel != null) return nonLocalizedLabel;
        if (labelRes != 0) {
            try {
                return pm.getResourcesForApplication(this).getText(labelRes);
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException ignored) {
                // No readable resources.
            }
        }
        return packageName;
    }
}
