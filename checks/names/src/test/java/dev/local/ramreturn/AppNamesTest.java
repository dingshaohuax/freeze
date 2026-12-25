package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.ShortcutInfo;

import org.junit.Test;

public final class AppNamesTest {
    private static final String PKG = "org.sample";
    private static final String ROW = PKG + " 10222 200";
    private static final String NEW = PKG + " 10222 500";

    private static Context app(boolean held) {
        Context c = new Context();
        PackageInfo info = c.pm.info;
        info.packageName = PKG;
        info.applicationInfo.packageName = PKG;
        info.applicationInfo.uid = 10222;
        info.firstInstallTime = 200;
        c.pm.hidden = held;
        c.links.add(ROW);
        if (held) c.owned.add(ROW);
        return c;
    }

    private static String saved(Context c, String row) {
        return c.prefs.getString("label." + row, null);
    }

    private static void save(Context c, String value) {
        c.prefs.edit().putString("label." + ROW, value).apply();
    }

    @Test
    public void titlesRejectBlankAndPackagePlaceholders() {
        assertNull(AppNames.good(PKG, null));
        assertNull(AppNames.good(PKG, "   "));
        assertNull(AppNames.good(PKG, "  " + PKG + " "));
        assertEquals("笔记", AppNames.good(PKG, new StringBuilder("  笔记  ")));
    }

    @Test
    public void frozenAppKeepsKnownNameWhenAccessIsDenied() {
        Context c = app(true);
        save(c, "已知名称");
        c.pm.denied = true;
        assertEquals("已知名称", AppNames.label(c, ROW));
        assertEquals("已知名称", AppNames.forShortcut(c, ROW, PKG, PKG));
        assertEquals("已知名称", saved(c, ROW));
    }

    @Test
    public void frozenAppCachesResourceNameWhenVendorReturnsPackage() {
        Context c = app(true);
        c.pm.info.applicationInfo.labelRes = 37;
        c.pm.info.applicationInfo.fallback = PKG;
        c.pm.resources.label = "  旅行手账  ";
        assertEquals("旅行手账", AppNames.label(c, ROW));
        assertEquals("旅行手账", saved(c, ROW));
        c.pm.resources.label = null;
        assertEquals("旅行手账", AppNames.forShortcut(c, ROW, PKG, null));
    }

    @Test
    public void nonLocalizedLabelRepairsDamagedMetadata() {
        Context c = app(true);
        save(c, PKG);
        c.pm.info.applicationInfo.fallback = PKG;
        c.pm.info.applicationInfo.nonLocalizedLabel = "本地名称";
        assertEquals("本地名称", AppNames.forShortcut(c, ROW, PKG, PKG));
        assertEquals("本地名称", saved(c, ROW));
    }

    @Test
    public void existingShortNameWinsWhenResourceIsMissing() {
        Context c = app(true);
        c.pm.info.applicationInfo.labelRes = 8;
        assertEquals("旧短名称", AppNames.forShortcut(c, ROW, "旧短名称", "旧长名称"));
        assertEquals("旧短名称", saved(c, ROW));
        assertEquals("旧短名称", AppNames.forShortcut(c, ROW, PKG, PKG));
    }

    @Test
    public void existingLongNameRecoversInvalidShortName() {
        Context c = app(true);
        c.pm.denied = true;
        assertEquals("旧长名称", AppNames.forShortcut(c, ROW, PKG, new StringBuilder("  旧长名称 ")));
        assertEquals("旧长名称", saved(c, ROW));
    }

    @Test
    public void pinMustBeEnabledAndBelongToThisInstall() {
        Context c = app(true);
        c.manager.pins.add(new ShortcutInfo(GrayPin.id(NEW), "其他安装", null, true));
        c.manager.pins.add(new ShortcutInfo(GrayPin.id(ROW), "停用名称", null, false));
        c.manager.pins.add(new ShortcutInfo(GrayPin.id(ROW), PKG, "已固定名称", true));
        assertEquals("已固定名称", AppNames.label(c, ROW));
        assertEquals("已固定名称", saved(c, ROW));
    }

    @Test
    public void missingPackageDoesNotPersistFallback() {
        Context c = app(true);
        c.pm.missing = true;
        assertEquals(PKG, AppNames.forShortcut(c, ROW, PKG, "  "));
        assertEquals(PKG, AppNames.label(c, ROW));
        assertNull(AppNames.beforeHide(c, ROW));
        assertNull(saved(c, ROW));
    }

    @Test
    public void visibleAppKeepsLatestKnownNameAcrossRenames() {
        Context c = app(false);
        save(c, "旧版");
        c.pm.info.applicationInfo.nonLocalizedLabel = "新版";
        assertEquals("新版", AppNames.beforeHide(c, ROW));
        assertEquals("新版", saved(c, ROW));
        c.pm.info.applicationInfo.nonLocalizedLabel = "再次更新";
        assertEquals("再次更新", AppNames.forShortcut(c, ROW, "旧版", "旧版"));
        assertEquals("再次更新", saved(c, ROW));
        c.pm.info.applicationInfo.nonLocalizedLabel = null;
        assertEquals("再次更新", AppNames.beforeHide(c, ROW));
        assertEquals("再次更新", saved(c, ROW));
    }

    @Test
    public void unrelatedAppDoesNotUsePinsOrPersistName() {
        Context c = app(false);
        c.links.clear();
        c.manager.pins.add(new ShortcutInfo(GrayPin.id(ROW), "无关图标", null, true));
        assertNull(AppNames.beforeHide(c, ROW));
        c.pm.info.applicationInfo.nonLocalizedLabel = "未关联应用";
        assertEquals("未关联应用", AppNames.label(c, ROW));
        assertNull(saved(c, ROW));
    }

    @Test
    public void reinstallCannotOverwriteOldInstallName() {
        Context c = app(false);
        save(c, "旧安装");
        c.pm.info.firstInstallTime = 500;
        c.pm.info.applicationInfo.nonLocalizedLabel = "新安装";
        assertEquals(PKG, AppNames.forShortcut(c, ROW, "旧图标", null));
        assertNull(AppNames.beforeHide(c, ROW));
        assertEquals("旧安装", saved(c, ROW));
        c.links.add(NEW);
        assertEquals("新安装", AppNames.label(c, NEW));
        assertEquals("新安装", saved(c, NEW));
        assertEquals("旧安装", saved(c, ROW));
    }

    @Test
    public void reinstallIgnoresPinsForOldInstall() {
        Context c = app(false);
        c.pm.info.firstInstallTime = 500;
        c.links.add(NEW);
        c.manager.pins.add(new ShortcutInfo(GrayPin.id(ROW), "旧安装的图标", null, true));
        assertEquals(PKG, AppNames.label(c, NEW));
        assertNull(saved(c, NEW));
    }
}
