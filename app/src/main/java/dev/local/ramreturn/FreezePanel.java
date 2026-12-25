package dev.local.ramreturn;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class FreezePanel extends Activity {
    private FrostUi ui;
    private ListView list;
    private TextView dhizuku, recent, section, empty, caution, guide;
    private View arrow, guideLine;
    private boolean busy, granted, expanded, visible;
    private final List<String> frozen = new ArrayList<>();
    private final FrozenRows adapter = new FrozenRows();
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Runnable refresh = this::render;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes =
            (prefs, key) -> {
                if ("owned".equals(key) || "enabled".equals(key)) {
                    list.removeCallbacks(refresh);
                    list.post(refresh);
                }
            };

    private int dp(float n) {
        return ui.dp(n);
    }

    private LinearLayout line() {
        LinearLayout row = ui.group(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private View divider(LinearLayout column, int inset) {
        View rule = new View(this);
        rule.setBackgroundColor(ui.line);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(.5f)));
        p.leftMargin = dp(inset);
        column.addView(rule, p);
        return rule;
    }

    private TextView caption(String title) {
        TextView v = ui.text(title, 13, ui.sub, false);
        v.setPadding(dp(12), dp(19), 0, dp(8));
        return v;
    }

    private TextView body(String message) {
        TextView v = ui.text(message, 14, ui.sub, false);
        v.setLineSpacing(dp(3), 1f);
        return v;
    }

    private LinearLayout menuRow(String icon, String title, Runnable click) {
        LinearLayout row = line();
        row.setMinimumHeight(dp(58));
        row.setPadding(dp(16), dp(7), dp(14), dp(7));
        row.setBackground(ui.hit(0, 14));
        row.setOnClickListener(v -> click.run());
        row.addView(ui.icon(icon, ui.blue, 21), dp(21), dp(21));
        ui.flex(row, ui.text(title, 16, ui.ink, false), 12);
        return row;
    }

    private TextView permissionRow(LinearLayout parent, String icon, String title, Runnable click) {
        LinearLayout row = menuRow(icon, title, click);
        TextView state = ui.text("", 14, ui.sub, false);
        state.setPadding(dp(6), 0, dp(5), 0);
        row.addView(state);
        row.addView(ui.icon("next", ui.sub, 16), dp(16), dp(16));
        parent.addView(row, -1, -2);
        return state;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new FrostUi(this);
        ui.bars(ui.bg, ui.bg);
        LinearLayout page = ui.group(true);
        page.setBackgroundColor(ui.bg);
        LinearLayout top = line();
        top.setPadding(dp(4), 0, dp(16), 0);
        top.addView(ui.tool("back", "返回", this::finish), dp(48), dp(48));
        ui.flex(top, ui.text("设置", 21, ui.ink, true), 3);
        page.addView(top, -1, dp(56));

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout header = ui.group(true);
        header.addView(caption("权限"), -1, -2);
        LinearLayout permissions = ui.group(true);
        permissions.setBackground(ui.round(ui.paper, 16));
        dhizuku = permissionRow(permissions, "shield", "Dhizuku 应用管理", this::managementSheet);
        divider(permissions, 49);
        recent = permissionRow(permissions, "clock", "最近任务访问", this::recentSheet);
        header.addView(permissions, -1, -2);
        section = caption("已冻结应用");
        header.addView(section, -1, -2);
        empty = ui.text("暂无冻结应用", 15, ui.sub, false);
        empty.setGravity(Gravity.CENTER);
        empty.setMinHeight(dp(66));
        empty.setBackground(ui.round(ui.paper, 16));
        header.addView(empty, -1, -2);
        list.addHeaderView(header, null, false);

        LinearLayout footer = ui.group(true);
        caution = body("");
        caution.setTextSize(13);
        caution.setPadding(dp(12), dp(8), dp(12), 0);
        footer.addView(caution, -1, -2);
        LinearLayout help = ui.group(true);
        help.setBackground(ui.round(ui.paper, 16));
        LinearLayout toggle = menuRow("help", "使用说明", () -> showGuide(!expanded));
        arrow = ui.icon("next", ui.sub, 16);
        toggle.addView(arrow, dp(16), dp(16));
        help.addView(toggle, -1, -2);
        guideLine = divider(help, 49);
        guide =
                body(
                        "最近任务中没有卡片的应用才会被冻结。冻结期间，消息和来电可能中断。\n\n"
                            + "需要持续运行的应用，请在首页加入白名单。已冻结的应用会先解冻。\n\n"
                            + "点灰色桌面图标即可解冻并打开。图标丢失时，点首页的「修复图标」。\n\n"
                            + "关闭首页总开关会解冻全部应用并保留彩色图标。解除授权、清除数据或卸载前，请先确认这里没有冻结应用。");
        guide.setPadding(dp(16), dp(13), dp(16), dp(17));
        help.addView(guide, -1, -2);
        ui.put(footer, help, 20);
        TextView version = ui.text("冻结  Freeze · " + BuildConfig.VERSION_NAME, 13, ui.sub, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(25), 0, dp(32));
        footer.addView(version, -1, -2);
        list.addFooterView(footer, null, false);
        list.setAdapter(adapter);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        showGuide(state != null && state.getBoolean("guide"));
    }

    private void showGuide(boolean show) {
        expanded = show;
        arrow.setRotation(show ? 90 : 0);
        guideLine.setVisibility(show ? View.VISIBLE : View.GONE);
        guide.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show && visible)
            guide.post(
                    () ->
                            guide.requestRectangleOnScreen(
                                    new Rect(0, 0, guide.getWidth(), guide.getHeight()), false));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("guide", expanded);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        Control.get(this).registerOnSharedPreferenceChangeListener(changes);
        render();
    }

    @Override
    protected void onPause() {
        visible = false;
        Control.get(this).unregisterOnSharedPreferenceChangeListener(changes);
        list.removeCallbacks(refresh);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        loader.shutdownNow();
        super.onDestroy();
    }

    private boolean canRelease() {
        return !Control.enabled(this) && Freeze.owned(this).isEmpty();
    }

    private void render() {
        if (!visible || isFinishing() || isDestroyed()) return;
        granted = Delegate.granted(this);
        boolean read = Control.readable(this);
        dhizuku.setText(busy ? "处理中…" : granted ? "已授权" : "未授权");
        dhizuku.setTextColor(granted && !busy ? ui.blue : ui.sub);
        recent.setText(read ? "已授权" : "未授权");
        recent.setTextColor(read ? ui.blue : ui.sub);
        frozen.clear();
        frozen.addAll(new TreeSet<>(Freeze.owned(this)));
        section.setText(frozen.isEmpty() ? "已冻结应用" : "已冻结应用  " + frozen.size());
        empty.setVisibility(frozen.isEmpty() ? View.VISIBLE : View.GONE);
        boolean running = Control.enabled(this);
        caution.setVisibility(
                !frozen.isEmpty() && (!granted || running) ? View.VISIBLE : View.GONE);
        caution.setText(
                !granted ? "请先恢复 Dhizuku 应用管理授权，再解冻应用。" : "解冻后，若应用仍没有任务卡片，可能再次冻结。需要持续运行时，请加入白名单。");
        adapter.notifyDataSetChanged();
    }

    private LinearLayout sheetBody(String title) {
        LinearLayout box = ui.group(true);
        box.setPadding(dp(22), dp(25), dp(22), dp(20));
        box.addView(ui.text(title, 20, ui.ink, true), -1, -2);
        return box;
    }

    private void managementSheet() {
        if (busy) return;
        boolean active = Delegate.granted(this), locked = active && !canRelease();
        LinearLayout box = sheetBody("Dhizuku 应用管理");
        ui.put(
                box,
                body(
                        active
                                ? "已授权。冻结通过 Dhizuku 隐藏和恢复应用。解除委托后，需要重新授权才能冻结或解冻。"
                                : "请通过 Dhizuku 授予应用管理委托，用于冻结和恢复应用。授权不会打开自动冻结总开关。"),
                13);
        if (locked) ui.put(box, body("请先关闭首页总开关，确认所有应用已解冻，再解除委托。"), 12);
        Dialog d = ui.sheet(box);
        LinearLayout buttons = line();
        ui.flex(buttons, ui.button(active ? "知道了" : "取消", false, d::dismiss), 0);
        TextView action =
                ui.button(
                        active ? "解除委托" : "申请授权",
                        !active,
                        () -> {
                            d.dismiss();
                            if (!visible || busy || isFinishing()) return;
                            if (active) releaseDialog();
                            else authorize();
                        });
        if (active) action.setTextColor(ui.red);
        action.setEnabled(!locked);
        action.setAlpha(locked ? .45f : 1f);
        ui.flex(buttons, action, 12);
        ui.put(box, buttons, 22);
        d.show();
    }

    private void recentSheet() {
        boolean read = Control.readable(this);
        LinearLayout box = sheetBody("最近任务访问");
        ui.put(box, body((read ? "已授权。" : "") + "通过系统诊断和使用情况权限，在本机核对最近任务和前台应用，避免冻结正在使用的应用。"), 13);
        if (read) {
            ui.put(box, body("撤销后将无法判断哪些应用可以冻结。撤销前请先关闭首页总开关，并确认所有应用已解冻。"), 12);
        } else {
            ui.put(box, body("连接电脑后依次执行以下 ADB 命令，再返回本页查看授权状态。"), 12);
            String pkg = getPackageName();
            TextView commands =
                    ui.text(
                            "adb shell pm grant "
                                    + pkg
                                    + " android.permission.DUMP\n\nadb shell pm grant "
                                    + pkg
                                    + " android.permission.PACKAGE_USAGE_STATS\n\n"
                                    + "adb shell cmd appops set "
                                    + pkg
                                    + " GET_USAGE_STATS allow",
                            13,
                            ui.ink,
                            false);
            commands.setTypeface(Typeface.MONOSPACE);
            commands.setTextIsSelectable(true);
            commands.setBackground(ui.round(ui.soft, 12));
            commands.setLineSpacing(dp(2), 1f);
            commands.setPadding(dp(13), dp(13), dp(13), dp(13));
            ui.put(box, commands, 14);
        }
        Dialog d = ui.sheet(box);
        ui.put(
                box,
                ui.button(
                        read ? "知道了" : "重新检查",
                        true,
                        () -> {
                            d.dismiss();
                            render();
                        }),
                22);
        d.show();
    }

    private void authorize() {
        if (busy || Delegate.granted(this)) {
            render();
            return;
        }
        busy = true;
        render();
        Delegate.request(this, ok -> finishChange(ok ? "已授权" : "授权未完成，请检查 Dhizuku 设备所有者状态和授权"));
    }

    private void releaseDialog() {
        if (busy || !canRelease() || !Delegate.granted(this)) {
            render();
            return;
        }
        ui.confirm(
                "解除应用管理委托？",
                "只解除「冻结」的应用管理委托，其他应用不受影响。之后需要重新授权才能冻结应用。",
                "解除委托",
                true,
                () -> {
                    if (!visible || busy || !canRelease() || isFinishing()) {
                        render();
                        return;
                    }
                    busy = true;
                    render();
                    new Thread(
                                    () -> {
                                        boolean ok = canRelease() && Delegate.release(this);
                                        runOnUiThread(
                                                () ->
                                                        finishChange(
                                                                ok
                                                                        ? "委托已解除"
                                                                        : "未能解除委托，请检查总开关、冻结状态和"
                                                                              + " Dhizuku 授权"));
                                    },
                                    "Freeze-release")
                            .start();
                });
    }

    private void finishChange(String message) {
        busy = false;
        if (isFinishing() || isDestroyed()) return;
        render();
        Freeze.say(this, message);
    }

    private final class FrozenRows extends BaseAdapter {
        public int getCount() {
            return frozen.size();
        }

        public String getItem(int position) {
            return frozen.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View recycled, ViewGroup parent) {
            Row item = recycled instanceof Row ? (Row) recycled : new Row();
            item.bind(getItem(position), position == 0, position == getCount() - 1);
            return item;
        }
    }

    private final class Row extends LinearLayout {
        final ImageView icon;
        final TextView title, pkg, thaw, open;
        final View rule;
        String row;
        Future<?> content;

        Row() {
            super(FreezePanel.this);
            setOrientation(VERTICAL);
            LinearLayout main = line();
            main.setMinimumHeight(dp(68));
            main.setPadding(dp(14), dp(6), dp(6), dp(6));
            icon = new ImageView(FreezePanel.this);
            main.addView(icon, dp(34), dp(34));
            LinearLayout names = ui.group(true);
            names.setPadding(0, 0, dp(4), 0);
            title = ui.text("", 15, ui.ink, false);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            pkg = ui.text("", 11, ui.sub, false);
            pkg.setSingleLine();
            pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            names.addView(title, -1, -2);
            ui.put(names, pkg, 4);
            ui.flex(main, names, 10);
            thaw = action("只解冻", false);
            open = action("解冻并打开", true);
            main.addView(thaw);
            View hairline = new View(FreezePanel.this);
            hairline.setBackgroundColor(ui.line);
            main.addView(hairline, Math.max(1, dp(.5f)), dp(15));
            main.addView(open);
            addView(main, -1, -2);
            rule = divider(this, 58);
        }

        private TextView action(String label, boolean launch) {
            TextView b = ui.text(label, 13, ui.blue, false);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(8), 0, dp(8), 0);
            b.setMinimumHeight(dp(48));
            b.setMinimumWidth(dp(48));
            b.setBackground(ui.hit(0, 12));
            ui.press(b, () -> restore(row, launch));
            return b;
        }

        private void setLabel(String label) {
            title.setText(label);
            thaw.setContentDescription("只解冻 " + label);
            open.setContentDescription("解冻并打开 " + label);
        }

        void bind(String key, boolean first, boolean last) {
            if (!key.equals(row)) {
                if (content != null) content.cancel(false);
                row = key;
                setLabel(Freeze.pkg(key));
                pkg.setText(Freeze.pkg(key));
                icon.setImageDrawable(null);
                if (!loader.isShutdown())
                    content =
                            loader.submit(
                                    () -> {
                                        String label = Freeze.label(FreezePanel.this, key);
                                        Drawable image = IconCatalog.icon(FreezePanel.this, key);
                                        runOnUiThread(
                                                () -> {
                                                    if (isDestroyed() || !key.equals(row)) return;
                                                    setLabel(label);
                                                    if (image == null)
                                                        icon.setImageResource(
                                                                android.R.drawable
                                                                        .sym_def_app_icon);
                                                    else icon.setImageDrawable(image);
                                                });
                                    });
            }
            boolean enabled = granted && !busy;
            thaw.setEnabled(enabled);
            open.setEnabled(enabled);
            thaw.setAlpha(enabled ? 1f : .45f);
            open.setAlpha(enabled ? 1f : .45f);
            float t = first ? dp(16) : 0, b = last ? dp(16) : 0;
            GradientDrawable skin = ui.round(ui.paper, 0);
            skin.setCornerRadii(new float[] {t, t, t, t, b, b, b, b});
            setBackground(skin);
            rule.setVisibility(last ? GONE : VISIBLE);
        }
    }

    private void restore(String row, boolean open) {
        if (!visible || busy || !Freeze.owned(this).contains(row)) return;
        if (!Delegate.granted(this)) {
            render();
            managementSheet();
            return;
        }
        if (!Freeze.restore(this, row)) {
            Freeze.say(this, "解冻失败，请检查 Dhizuku 授权和应用安装状态");
            render();
            return;
        }
        Control.launching(row);
        if (open) launchRestored(row, 0);
        else Freeze.say(this, "已解冻 " + Freeze.label(this, row));
    }

    // Recovery must also work if the desktop shortcut has already been removed.
    private void launchRestored(String row, int attempt) {
        if (isFinishing() || isDestroyed() || !hasWindowFocus()) return;
        String pkg = Freeze.pkg(row);
        if (row.equals(Control.identity(getPackageManager(), pkg))) {
            try {
                Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
                if (intent != null) {
                    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                }
            } catch (RuntimeException unavailable) {
                /* Package visibility may still be changing. */
            }
        }
        if (attempt < 4) list.postDelayed(() -> launchRestored(row, attempt + 1), 200);
        else Freeze.say(this, "已解冻，暂时无法打开，请从应用列表启动");
    }
}
