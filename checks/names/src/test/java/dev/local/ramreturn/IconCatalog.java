package dev.local.ramreturn;

import android.content.pm.PackageInfo;

final class IconCatalog {
    static String key(PackageInfo info) {
        if (info == null || info.applicationInfo == null || info.firstInstallTime <= 0) return null;
        return info.packageName + " " + info.applicationInfo.uid + " " + info.firstInstallTime;
    }
}
