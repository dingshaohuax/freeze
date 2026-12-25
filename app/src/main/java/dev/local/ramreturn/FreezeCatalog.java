package dev.local.ramreturn;

import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;

import java.util.*;

final class FreezeCatalog {
    private FreezeCatalog() {}

    static List<String> rows(Context c) {
        Set<String> safe = essential(c);
        List<String> result = IconCatalog.rows(c);
        result.removeIf(row -> safe.contains(Freeze.pkg(row)));
        return result;
    }

    static Set<String> essential(Context c) {
        Set<String> safe = new HashSet<>();
        safe.add(c.getPackageName());
        safe.add("com.rosan.dhizuku");
        DevicePolicyManager d = c.getSystemService(DevicePolicyManager.class);
        List<ComponentName> admins = d.getActiveAdmins();
        if (admins != null) for (ComponentName admin : admins) safe.add(admin.getPackageName());
        String ime =
                Settings.Secure.getString(
                        c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName input = ime == null ? null : ComponentName.unflattenFromString(ime);
        if (input != null) safe.add(input.getPackageName());
        ResolveInfo home =
                c.getPackageManager()
                        .resolveActivity(
                                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                                PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null && home.activityInfo != null) safe.add(home.activityInfo.packageName);
        return safe;
    }
}
