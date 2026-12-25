package dev.local.ramreturn;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(),
            art = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> images =
            new LruCache<String, Bitmap>(1536 * 1024) {
                protected int sizeOf(String key, Bitmap b) {
                    return b.getByteCount();
                }
            };
    private final List<String> apps = new ArrayList<>(), shown = new ArrayList<>();
    private final Map<String, String> labels = new HashMap<>();
    private final Set<String> duplicate = new HashSet<>();
    private Set<String> white = Collections.emptySet(),
            frozen = Collections.emptySet(),
            pins = Collections.emptySet();
    private final Rows adapter = new Rows();
    private final Runnable poll = this::tick;
    private FrostUi ui;
    private FrostSwitch master;
    private EditText search;
    private ListView list;
    private LinearLayout hero, find, body, footer, editBar, batchTop, notice;
    private View mountain, reset, repair, update, skip, stop;
    private TextView subtitle, hint, empty, emptyNote, command, save, editTitle, chooseApps;
    private final TextView[] tabs = new TextView[3];
    private final View[] underline = new View[3];
    private final String[] tabNames = {"全部", "白名单", "已冻结"};
    private WhiteEdit edit;
    private Set<String> editScope, original;

    private void beginEdit(Collection<String> rows, Set<String> initial) {
        editScope = new LinkedHashSet<>(rows);
        original = new HashSet<>(initial);
        edit = new WhiteEdit(original, editScope);
    }

    private void finishEdit() {
        if (edit == null) return;
        if (filter == 1) filter = 0;
        edit = null;
        editScope = null;
        original = null;
        mode();
    }

    private boolean visible, loading, ready, access, wasBusy, searching, compact, checking;
    private int revision, missing, filter;
    private Dialog dialog;

    private int dp(float n) {
        return ui.dp(n);
    }

    private void show(Dialog d) {
        if (isFinishing() || isDestroyed()) return;
        if (dialog != null) dialog.dismiss();
        dialog = d;
        d.setOnDismissListener(
                x -> {
                    if (dialog == d) dialog = null;
                });
        d.show();
    }

    private void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : .42f);
    }

    private void display(View v, boolean yes) {
        v.setVisibility(yes ? View.VISIBLE : View.GONE);
    }

    private TextView action(String text, Runnable click) {
        TextView v = ui.text(text, 14, ui.blue, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(9), 0, dp(9), 0);
        v.setMinHeight(dp(48));
        v.setMinWidth(dp(48));
        v.setBackground(ui.hit(0, 18));
        ui.press(v, click);
        return v;
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(ui.line);
        return v;
    }

    private LinearLayout tool(String glyph, String title, Runnable click) {
        LinearLayout v = ui.group(false);
        v.setGravity(Gravity.CENTER);
        v.setMinimumHeight(dp(56));
        v.setBackground(ui.hit(0, 14));
        ui.press(v, click);
        int color = glyph.equals("close") ? ui.red : ui.ink;
        v.addView(ui.icon(glyph, color, 20));
        TextView t = ui.text(title, 15, color, false);
        t.setPadding(dp(9), 0, 0, 0);
        v.addView(t);
        return v;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new FrostUi(this);
        compact = getResources().getConfiguration().screenHeightDp < 560;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ui.sky);
        mountain = new GlacierView(ui);
        root.addView(mountain, -1, dp(225));
        LinearLayout page = ui.group(true);
        page.setGravity(Gravity.TOP);
        page.setFocusableInTouchMode(true);
        root.addView(page, -1, -1);
        buildHeader(page);
        body = ui.group(true);
        body.setGravity(Gravity.TOP);
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        buildFilters();
        buildList();
        buildFooter();
        setContentView(root);
        page.requestFocus();
        if (state != null) {
            filter = state.getInt("filter", 0);
            searching = state.getBoolean("searching");
            if (searching) search.setText(state.getString("query", ""));
            ArrayList<String> scope = state.getStringArrayList("scope");
            if (scope != null) {
                beginEdit(scope, new HashSet<>(state.getStringArrayList("original")));
                edit.setAll(scope, false);
                edit.setAll(state.getStringArrayList("pending"), true);
            }
        }
        mode();
        filterRows(false);
    }

    private void buildHeader(LinearLayout page) {
        hero = ui.group(true);
        hero.setGravity(Gravity.TOP);
        hero.setMinimumHeight(dp(compact ? 106 : 198));
        LinearLayout top = ui.group(false);
        top.setPadding(dp(19), 0, dp(8), 0);
        top.addView(ui.icon("snow", ui.blue, 25));
        ui.flex(top, ui.text(getString(R.string.name), 21, ui.ink, true), 7);
        top.addView(ui.tool("search", "搜索应用", this::startSearch), dp(48), dp(48));
        top.addView(ui.tool("settings", "设置", this::permissions), dp(48), dp(48));
        hero.addView(top, -1, dp(compact ? 48 : 54));
        LinearLayout row = ui.group(false), explain = ui.group(true);
        row.setPadding(dp(20), 0, dp(16), 0);
        explain.addView(ui.text("自动冻结", compact ? 19 : 24, ui.ink, true));
        subtitle = ui.text("", 13, ui.dark ? 0xffc1d9f4 : 0xff475f7e, false);
        ui.put(explain, subtitle, 5);
        ui.flex(row, explain, 0);
        master = new FrostSwitch(ui, true, this::changePower);
        master.setContentDescription("自动冻结总开关");
        row.addView(master, dp(60), dp(48));
        ui.put(hero, row, compact ? 1 : 12);
        page.addView(hero, -1, -2);

        batchTop = ui.group(false);
        batchTop.setBackgroundColor(ui.paper);
        batchTop.setPadding(dp(19), 0, dp(8), 0);
        editTitle = ui.text("编辑白名单", 20, ui.ink, true);
        ui.flex(batchTop, editTitle, 0);
        batchTop.addView(ui.tool("search", "搜索应用", this::startSearch), dp(48), dp(48));
        page.addView(batchTop, -1, dp(58));

        find = ui.group(false);
        find.setBackgroundColor(ui.paper);
        find.setPadding(dp(6), dp(8), dp(12), dp(6));
        find.addView(ui.tool("back", "退出搜索", this::endSearch), dp(48), dp(48));
        LinearLayout field = ui.group(false);
        field.setPadding(dp(12), 0, 0, 0);
        field.setBackground(ui.round(ui.soft, 22));
        field.addView(ui.icon("search", ui.sub, 19));
        search = new EditText(this);
        search.setBackground(null);
        search.setSingleLine();
        search.setPadding(0, 0, 0, 0);
        search.setMinHeight(dp(43));
        search.setTextSize(15);
        search.setHint("搜索名称或包名");
        search.setTextColor(ui.ink);
        search.setHintTextColor(ui.sub);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(
                (v, id, key) -> {
                    hideKeyboard();
                    return true;
                });
        ui.flex(field, search, 7);
        reset =
                ui.tool(
                        "close",
                        "清空搜索",
                        () -> {
                            search.setText("");
                            startSearch();
                        });
        field.addView(reset, dp(44), dp(44));
        ui.flex(find, field, 0);
        page.addView(find, -1, -2);
        search.addTextChangedListener(
                new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                    public void onTextChanged(CharSequence s, int a, int b, int c) {}

                    public void afterTextChanged(Editable s) {
                        filterRows(true);
                    }
                });
    }

    private void buildFilters() {
        LinearLayout strip = ui.group(false);
        strip.setPadding(dp(9), dp(2), dp(9), 0);
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout choices = ui.group(false);
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            FrameLayout tab = new FrameLayout(this);
            tab.setBackground(ui.hit(0, 16));
            TextView t = tabs[i] = ui.text("", 15, ui.ink, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(10), 0, dp(10), 0);
            t.setSingleLine();
            t.setMinWidth(dp(57));
            tab.addView(t, -2, dp(51));
            View bar = underline[i] = new View(this);
            bar.setBackground(ui.round(ui.blue, 3));
            FrameLayout.LayoutParams lp =
                    new FrameLayout.LayoutParams(
                            dp(22), dp(3), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            lp.bottomMargin = dp(2);
            tab.addView(bar, lp);
            ui.press(
                    tab,
                    () -> {
                        if (filter == index) return;
                        filter = index;
                        filterRows(true);
                        bar.setScaleX(.4f);
                        bar.animate().scaleX(1).setDuration(170).start();
                    });
            choices.addView(tab);
        }
        scroller.addView(choices);
        ui.flex(strip, scroller, 0);
        command = action("批量", this::batchAction);
        strip.addView(command);
        body.addView(strip, -1, -2);
        notice = ui.group(false);
        notice.setPadding(dp(19), dp(10), dp(14), dp(7));
        notice.addView(ui.icon("shield", ui.sub, 15));
        hint = ui.text("", 12.5f, ui.sub, false);
        ui.flex(notice, hint, 6);
        body.addView(notice, -1, -2);
    }

    private void buildList() {
        FrameLayout stage = new FrameLayout(this);
        list = new ListView(this);
        list.setItemsCanFocus(true);
        list.setSelector(android.R.color.transparent);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        list.setOnScrollListener(
                new AbsListView.OnScrollListener() {
                    public void onScrollStateChanged(AbsListView v, int state) {
                        if (searching && state == SCROLL_STATE_TOUCH_SCROLL) hideKeyboard();
                    }

                    public void onScroll(AbsListView v, int start, int count, int total) {}
                });
        list.setAdapter(adapter);
        stage.addView(list, -1, -1);
        LinearLayout blank = ui.group(true);
        blank.setGravity(Gravity.CENTER);
        blank.setPadding(dp(20), 0, dp(20), dp(28));
        FrameLayout mark = new FrameLayout(this);
        mark.setBackground(ui.round(ui.tint, 32));
        mark.addView(
                ui.icon("snow", ui.blue, 30),
                new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        blank.addView(mark, dp(62), dp(62));
        empty = ui.text("", 17, ui.ink, true);
        empty.setGravity(Gravity.CENTER);
        ui.put(blank, empty, 15);
        emptyNote = ui.text("", 14, ui.sub, false);
        emptyNote.setGravity(Gravity.CENTER);
        ui.put(blank, emptyNote, 8);
        chooseApps =
                action(
                        "选择应用",
                        () -> {
                            if (!idle()) return;
                            filter = 0;
                            filterRows(true);
                            if (edit == null) batchAction();
                        });
        chooseApps.setBackground(ui.hit(ui.tint, 24));
        chooseApps.setPadding(dp(22), 0, dp(22), 0);
        LinearLayout.LayoutParams chooseParams = new LinearLayout.LayoutParams(-2, -2);
        chooseParams.topMargin = dp(18);
        blank.addView(chooseApps, chooseParams);
        stage.addView(blank, -1, -1);
        list.setEmptyView(blank);
        body.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void buildFooter() {
        body.addView(line(), -1, dp(.5f));
        footer = ui.group(false);
        repair =
                tool(
                        "repair",
                        "修复图标",
                        () -> {
                            Control.repair(this);
                            tick();
                        });
        update = tool("refresh", "更新应用", this::refreshApps);
        skip = tool("next", "跳过当前", IconJobs::skip);
        stop =
                tool(
                        "close",
                        "停止创建",
                        () -> {
                            IconJobs.stop();
                            tick();
                        });
        ui.flex(footer, repair, 0);
        ui.flex(footer, skip, 0);
        footer.addView(line(), dp(1), dp(18));
        ui.flex(footer, update, 0);
        ui.flex(footer, stop, 0);
        body.addView(footer, -1, -2);
        editBar = ui.group(false);
        editBar.setPadding(dp(16), dp(10), dp(16), dp(12));
        ui.flex(editBar, ui.button("取消", false, this::cancelEdit), 0);
        save = ui.button("保存", true, this::saveEdit);
        ui.flex(editBar, save, 12);
        body.addView(editBar, -1, -2);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("searching", searching);
        state.putString("query", search.getText().toString());
        state.putInt("filter", filter);
        if (edit != null) {
            state.putStringArrayList("scope", new ArrayList<>(editScope));
            state.putStringArrayList("original", new ArrayList<>(original));
            state.putStringArrayList("pending", new ArrayList<>(edit.pending()));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        wasBusy = IconJobs.busy();
        Control.restoreOutside(this);
        if (Control.active(this) && !Control.running()) Control.start(this);
        if (!wasBusy) GrayPin.refresh(this);
        load();
        tick();
    }

    @Override
    protected void onPause() {
        visible = false;
        revision++;
        checking = false;
        main.removeCallbacks(poll);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        worker.shutdownNow();
        art.shutdownNow();
        images.evictAll();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (searching) endSearch();
        else if (edit != null) cancelEdit();
        else super.onBackPressed();
    }

    private void permissions() {
        startActivity(new Intent(this, FreezePanel.class));
    }

    private void mode() {
        boolean home = !searching && edit == null;
        display(mountain, home && !compact);
        display(hero, home);
        display(find, searching);
        display(batchTop, !searching && edit != null);
        display(editBar, edit != null);
        display(footer, home || IconJobs.busy());
        ui.bars(home ? ui.sky : ui.paper, ui.paper);
        GradientDrawable skin = ui.round(ui.paper, 0);
        float r = home ? dp(23) : 0;
        skin.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        body.setBackground(skin);
    }

    private void startSearch() {
        searching = true;
        mode();
        search.requestFocus();
        search.post(
                () -> {
                    if (searching && visible)
                        getSystemService(InputMethodManager.class).showSoftInput(search, 0);
                });
    }

    private void hideKeyboard() {
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    private void endSearch() {
        hideKeyboard();
        search.clearFocus();
        searching = false;
        search.setText("");
        mode();
    }

    private void refreshApps() {
        if (!idle()) return;
        images.evictAll();
        Control.update(this);
        load();
        tick();
    }

    private boolean idle() {
        return visible && !isFinishing() && !checking && !loading && !IconJobs.busy();
    }

    private void load() {
        final int token = ++revision;
        loading = true;
        render();
        worker.execute(
                () -> {
                    try {
                        boolean granted = Control.readable(this) && Delegate.granted(this);
                        List<String> rows = FreezeCatalog.rows(this);
                        Map<String, String> titles = new HashMap<>();
                        Set<String> seen = new HashSet<>(), dupes = new HashSet<>();
                        for (String row : rows) {
                            if (Thread.currentThread().isInterrupted()) return;
                            String label = Freeze.label(this, row);
                            titles.put(row, label);
                            if (!seen.add(label)) dupes.add(label);
                        }
                        Set<String> ids = GrayPin.ids(this);
                        main.post(
                                () -> {
                                    if (!visible || token != revision) return;
                                    if (edit != null && !editScope.equals(new HashSet<>(rows))) {
                                        finishEdit();
                                        Freeze.say(this, "安装列表已变化，未保存的修改已取消，请重新核对");
                                    }
                                    access = granted;
                                    ready = true;
                                    loading = false;
                                    labels.clear();
                                    labels.putAll(titles);
                                    duplicate.clear();
                                    duplicate.addAll(dupes);
                                    apps.clear();
                                    apps.addAll(rows);
                                    pins = ids;
                                    readState();
                                    filterRows(false);
                                });
                    } catch (RuntimeException failure) {
                        main.post(
                                () -> {
                                    if (!visible || token != revision) return;
                                    loading = false;
                                    ready = false;
                                    filterRows(false);
                                    Freeze.say(this, "读取应用失败，请点「更新应用」重试");
                                });
                    }
                });
    }

    private void readState() {
        white = Control.matchWhite(this, apps);
        frozen = Freeze.owned(this);
        missing = 0;
        for (String row : frozen) if (!pins.contains(GrayPin.id(row))) missing++;
    }

    private void tick() {
        main.removeCallbacks(poll);
        if (!visible || isFinishing()) return;
        boolean busy = IconJobs.busy(), changed = !frozen.equals(Freeze.owned(this));
        if (busy && edit != null) {
            finishEdit();
            Freeze.say(this, "正在创建快捷方式，已退出批量编辑");
        }
        if (!checking && !loading && ((wasBusy && !busy) || changed)) load();
        if (wasBusy != busy || changed || !white.equals(Control.matchWhite(this, apps))) {
            readState();
            filterRows(false);
        } else render();
        wasBusy = busy;
        main.postDelayed(poll, busy ? 550 : 1800);
    }

    private void filterRows(boolean first) {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        reset.setVisibility(search.length() > 0 ? View.VISIBLE : View.INVISIBLE);
        shown.clear();
        for (String row : apps) {
            if ((filter == 1 && !(edit == null ? white.contains(row) : edit.has(row)))
                    || (filter == 2 && !frozen.contains(row))) continue;
            if (labels.get(row).toLowerCase(Locale.ROOT).contains(q)
                    || Freeze.pkg(row).toLowerCase(Locale.ROOT).contains(q)) shown.add(row);
        }
        empty.setText(
                !ready
                        ? (loading ? "正在读取应用…" : "未能读取应用")
                        : !q.isEmpty()
                                ? "没有匹配的应用"
                                : filter == 1
                                        ? (edit == null ? "白名单为空" : "尚未选择应用")
                                        : filter == 2 ? "暂无冻结应用" : "暂无可管理的应用");
        emptyNote.setText(
                !ready
                        ? (loading ? "" : "点「更新应用」重试")
                        : !q.isEmpty()
                                ? "试试其他名称或切换分类"
                                : filter == 1
                                        ? "加入白名单的应用不会被冻结"
                                        : filter == 2 ? "被冻结的应用会显示在这里" : "");
        display(chooseApps, filter == 1 && q.isEmpty() && !apps.isEmpty() && ready);
        adapter.notifyDataSetChanged();
        if (first) list.setSelection(0);
        render();
    }

    private void render() {
        boolean power = Control.enabled(this), busy = IconJobs.busy(), can = idle();
        master.bind(power, false, true);
        enable(master, power || (ready && can && frozen.isEmpty()));
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child instanceof Row) enable(((Row) child).exempt, ready && can);
        }
        String status = busy ? IconJobs.status(this) : Control.status(this);
        String info = power ? "已开启，保留最近任务和白名单应用" : "开启后，冻结最近任务以外的应用";
        boolean warn = false;
        if (!busy) {
            if (!ready && loading) info = "正在读取应用…";
            else if (!ready) {
                info = "无法读取应用，请更新列表";
                warn = true;
            } else if (!access) {
                info = "请在设置中完成授权  ›";
                warn = true;
            } else if (power && !Control.running()) {
                info = "监测未运行，点此重试  ›";
                warn = true;
            } else if (!power && !frozen.isEmpty()) {
                info = "仍有应用待解冻，点此查看  ›";
                warn = true;
            } else if (power
                    && (status.contains("暂停")
                            || status.contains("变化")
                            || status.contains("稍后")
                            || status.contains("缺图标"))) {
                info = status;
                warn = true;
            } else if (missing > 0) {
                info = missing + " 个应用缺少桌面图标";
                warn = true;
            }
        } else info = status;
        subtitle.setText(info);
        subtitle.setTextColor(warn ? ui.red : ui.dark ? 0xffc1d9f4 : 0xff475f7e);
        subtitle.setOnClickListener(
                warn
                        ? v -> {
                            if (!ready || (access && power && !Control.running())) refreshApps();
                            else permissions();
                        }
                        : null);
        subtitle.setClickable(warn);
        Set<String> selection = edit == null ? white : edit.pending();
        int[] counts = {apps.size(), selection.size(), frozen.size()};
        tabNames[1] = edit == null ? "白名单" : "已选";
        for (int i = 0; i < 3; i++) {
            TextView t = tabs[i];
            boolean chosen = filter == i;
            t.setText(getString(R.string.category_count, tabNames[i], counts[i]));
            t.setTextColor(chosen ? ui.blue : ui.sub);
            t.setTypeface(Typeface.DEFAULT, chosen ? Typeface.BOLD : Typeface.NORMAL);
            View tab = (View) t.getParent();
            tab.setSelected(chosen);
            tab.setContentDescription(tabNames[i] + "，" + counts[i] + " 个应用");
            underline[i].setVisibility(chosen ? View.VISIBLE : View.INVISIBLE);
        }
        boolean batch = edit != null;
        display(footer, busy || (!batch && !searching));
        display(editBar, batch && !busy);
        display(repair, !busy);
        display(update, !busy);
        display(skip, busy);
        display(stop, busy);
        enable(repair, ready && can);
        enable(update, can);
        display(notice, !shown.isEmpty() || busy);
        enable(command, ready && can && !shown.isEmpty());
        if (batch) {
            boolean all = !shown.isEmpty() && selection.containsAll(shown);
            command.setText(all ? "取消全选" : "全选");
            editTitle.setText("编辑白名单");
            int count = edit.added() + edit.removed();
            enable(save, count > 0 && can && ready);
            save.setText(count == 0 ? "保存" : "保存 (" + count + ")");
            hint.setText(
                    count == 0
                            ? "勾选需要保留运行的应用，保存后生效"
                            : "新增 " + edit.added() + " 个，移出 " + edit.removed() + " 个，保存后生效");
        } else {
            command.setText("批量");
            hint.setText(
                    busy
                            ? status
                            : filter == 1
                                    ? "白名单内的应用不会自动冻结"
                                    : filter == 2 ? "加入白名单后，应用会自动解冻" : "打开右侧开关，加入白名单后不再冻结");
        }
    }

    private void changePower() {
        if (!visible || isFinishing()) return;
        if (Control.enabled(this)) {
            if (IconJobs.busy()) IconJobs.stop();
            Control.disable(this);
            readState();
            load();
            tick();
            return;
        }
        if (!ready || !idle() || !frozen.isEmpty()) return;
        if (!access) {
            permissions();
            return;
        }
        Set<String> targets = new LinkedHashSet<>(apps);
        targets.removeAll(Control.matchWhite(this, targets));
        StringBuilder preview = new StringBuilder();
        for (String row : targets) {
            if (preview.length() > 0) preview.append("、");
            preview.append(labels.get(row));
            if (duplicate.contains(labels.get(row)))
                preview.append(" (").append(Freeze.pkg(row)).append(")");
        }
        LinearLayout box = ui.group(true);
        box.setPadding(dp(22), dp(25), dp(22), dp(20));
        box.addView(ui.text("开启自动冻结？", 21, ui.ink, true));
        TextView rule = ui.text("没有最近任务卡片的应用会被冻结。新装应用默认纳入管理。", 15, ui.sub, false);
        rule.setLineSpacing(dp(4), 1);
        ui.put(box, rule, 13);
        if (!targets.isEmpty()) {
            TextView items = ui.text("管理 " + targets.size() + " 个应用", 15, ui.ink, true);
            ui.put(box, items, 18);
            TextView names = ui.text(preview.toString(), 14, ui.sub, false);
            names.setLineSpacing(dp(4), 1);
            ui.put(box, names, 7);
        }
        TextView alert = ui.text("冻结可能中断消息和来电，请先将常用通讯应用加入白名单。", 14, ui.red, false);
        alert.setLineSpacing(dp(3), 1);
        ui.put(box, alert, 15);
        TextView way = ui.text("点灰色桌面图标可解冻并打开。关闭总开关会全部解冻，保留彩色图标。", 14, ui.sub, false);
        way.setLineSpacing(dp(3), 1);
        ui.put(box, way, 12);
        Dialog d = ui.sheet(box);
        LinearLayout buttons = ui.group(false);
        ui.flex(buttons, ui.button("取消", false, d::dismiss), 0);
        ui.flex(
                buttons,
                ui.button(
                        "确认开启",
                        true,
                        () -> {
                            d.dismiss();
                            if (idle() && !Control.enabled(this)) verify(targets, null);
                        }),
                12);
        ui.put(box, buttons, 22);
        show(d);
    }

    private void batchAction() {
        if (!ready || !idle() || shown.isEmpty()) return;
        if (edit == null) {
            beginEdit(apps, white);
            mode();
        } else edit.setAll(shown, !edit.pending().containsAll(shown));
        filterRows(false);
    }

    private void cancelEdit() {
        if (edit == null || checking) return;
        finishEdit();
        filterRows(false);
    }

    private void saveEdit() {
        if (!ready || !idle() || edit == null || edit.added() + edit.removed() == 0) return;
        WhiteEdit draft = edit;
        String msg = "新增 " + draft.added() + " 个，移出 " + draft.removed() + " 个。";
        if (draft.added() > 0) msg += "加入后自动解冻。";
        if (draft.removed() > 0) msg += "开启自动冻结后，移出的应用在最近任务中没有卡片时会被冻结，消息可能中断。";
        StringJoiner additions = new StringJoiner("、"), removals = new StringJoiner("、");
        for (String row : apps) {
            if (draft.has(row) == original.contains(row)) continue;
            String name = labels.get(row);
            if (duplicate.contains(name)) name += " (" + Freeze.pkg(row) + ")";
            (draft.has(row) ? additions : removals).add(name);
        }
        if (additions.length() > 0) msg += "\n\n加入白名单\n" + additions;
        if (removals.length() > 0) msg += "\n\n移出白名单\n" + removals;
        ui.confirm(
                "保存白名单？",
                msg,
                "保存",
                false,
                () -> {
                    if (edit == draft && idle()) verify(null, draft);
                });
    }

    private void select(String row) {
        if (!ready || !idle() || !apps.contains(row)) return;
        if (edit != null) {
            edit.set(row, !edit.has(row));
            filterRows(false);
            return;
        }
        boolean on = !white.contains(row);
        WhiteEdit one = new WhiteEdit(Control.white(this), apps);
        one.set(row, on);
        if (!on && Control.enabled(this)) {
            ui.confirm(
                    "移出白名单？",
                    labels.get(row) + " 在最近任务中没有卡片时会被冻结，消息和来电可能中断。",
                    "移出",
                    false,
                    () -> {
                        if (idle()) verify(null, one);
                    });
        } else verify(null, one);
    }

    /** Both enable and save are committed against a newly read installation catalog. */
    private void verify(Set<String> targets, WhiteEdit draft) {
        final int token = ++revision;
        checking = true;
        render();
        worker.execute(
                () -> {
                    List<String> rows;
                    try {
                        rows = FreezeCatalog.rows(this);
                    } catch (RuntimeException failure) {
                        rows = null;
                    }
                    final List<String> latest = rows;
                    main.post(
                            () -> {
                                if (!visible || token != revision || isFinishing()) return;
                                checking = false;
                                if (latest != null && !IconJobs.busy()) {
                                    if (targets != null) {
                                        Set<String> actual = new HashSet<>(latest);
                                        actual.removeAll(Control.matchWhite(this, actual));
                                        if (actual.equals(targets)
                                                && !Control.enabled(this)
                                                && Freeze.owned(this).isEmpty()) {
                                            Control.enable(this, targets);
                                            readState();
                                            tick();
                                            return;
                                        }
                                    } else {
                                        Set<String> merged =
                                                draft.commit(Control.white(this), latest);
                                        if (merged != null) {
                                            Control.setWhite(this, merged);
                                            if (edit == draft) {
                                                finishEdit();
                                                Toast.makeText(this, "白名单已保存", Toast.LENGTH_SHORT)
                                                        .show();
                                            }
                                            readState();
                                            filterRows(false);
                                            tick();
                                            return;
                                        }
                                    }
                                }
                                if (edit == draft) {
                                    finishEdit();
                                    filterRows(false);
                                }
                                Freeze.say(this, "应用列表或运行状态有变化，本次操作未生效，请重新核对");
                                load();
                            });
                });
    }

    private LinearLayout detailLine(String label, String status) {
        LinearLayout row = ui.group(false);
        row.setMinimumHeight(dp(41));
        ui.flex(row, ui.text(label, 15, ui.sub, false), 0);
        row.addView(ui.text(status, 15, ui.ink, false));
        return row;
    }

    private void details(String row) {
        if (edit != null) {
            select(row);
            return;
        }
        if (!visible || !ready || checking || !apps.contains(row)) return;
        boolean held = frozen.contains(row),
                allowed = white.contains(row),
                pinned = pins.contains(GrayPin.id(row));
        if (searching) hideKeyboard();
        LinearLayout box = ui.group(true);
        box.setPadding(dp(22), dp(24), dp(22), dp(19));
        LinearLayout head = ui.group(false), names = ui.group(true);
        ImageView icon = new ImageView(this);
        showIcon(icon, row);
        head.addView(icon, dp(48), dp(48));
        names.addView(ui.text(labels.get(row), 19, ui.ink, true));
        TextView pkg = ui.text(Freeze.pkg(row), 13, ui.sub, false);
        pkg.setTextIsSelectable(true);
        ui.put(names, pkg, 3);
        ui.flex(head, names, 12);
        box.addView(head, -1, -2);
        Dialog d = ui.sheet(box);
        head.addView(ui.tool("close", "关闭详情", d::dismiss), dp(46), dp(46));
        ui.put(box, detailLine("当前状态", held ? "已冻结" : "未冻结"), 19);
        box.addView(line(), -1, dp(.5f));
        box.addView(detailLine("桌面快捷方式", pinned ? (held ? "已添加 · 灰色" : "已添加 · 彩色") : "未添加"));
        box.addView(line(), -1, dp(.5f));
        TextView info =
                ui.text(
                        allowed
                                ? "已加入白名单，不会自动冻结。"
                                : held ? "加入白名单可解冻应用，之后不会再自动冻结。" : "开启自动冻结后，此应用没有最近任务卡片时会被冻结。",
                        14,
                        ui.sub,
                        false);
        info.setLineSpacing(dp(3), 1);
        ui.put(box, info, 16);
        LinearLayout buttons = ui.group(false);
        TextView button =
                ui.button(
                        allowed ? "移出白名单" : "加入白名单",
                        !held && !allowed,
                        () -> {
                            d.dismiss();
                            if (white.contains(row) == allowed) select(row);
                        });
        enable(button, idle());
        ui.flex(buttons, button, 0);
        if (held) {
            ui.flex(
                    buttons,
                    ui.button(
                            "解冻并打开",
                            true,
                            () -> {
                                d.dismiss();
                                if (!visible || !Freeze.owned(this).contains(row)) return;
                                if (Freeze.allowedLink(this, row) && GrayPin.pinned(this, row))
                                    Freeze.open(this, row);
                                else permissions();
                            }),
                    10);
        }
        ui.put(box, buttons, 22);
        show(d);
    }

    private void showIcon(ImageView icon, String row) {
        Bitmap cached = images.get(row);
        if (row.equals(icon.getTag()) && cached != null) return;
        icon.setTag(row);
        if (cached != null) {
            icon.setImageBitmap(cached);
            return;
        }
        icon.setImageDrawable(ui.round(ui.soft, 10));
        if (art.isShutdown()) return;
        int size = Math.min(dp(46), 168);
        art.execute(
                () -> {
                    Bitmap image = images.get(row);
                    if (image == null)
                        try {
                            Drawable src = IconCatalog.icon(this, row);
                            if (src != null) {
                                image = AppBadge.render(src, size);
                                images.put(row, image);
                            }
                        } catch (RuntimeException unavailable) {
                            image = null;
                        }
                    final Bitmap result = image;
                    main.post(
                            () -> {
                                if (!isDestroyed() && row.equals(icon.getTag())) {
                                    if (result != null) icon.setImageBitmap(result);
                                    else icon.setImageResource(android.R.drawable.sym_def_app_icon);
                                }
                            });
                });
    }

    private final class Rows extends BaseAdapter {
        public int getCount() {
            return shown.size();
        }

        public String getItem(int position) {
            return shown.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View reuse, ViewGroup parent) {
            Row row = reuse instanceof Row ? (Row) reuse : new Row();
            row.bind(getItem(position), position + 1 == getCount());
            return row;
        }
    }

    private final class Row extends LinearLayout {
        final ImageView icon;
        final TextView name, sub;
        final FrostSwitch exempt;
        final View rule;
        String value;
        boolean previousMode;

        Row() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            LinearLayout row = ui.group(false);
            row.setMinimumHeight(dp(63));
            row.setPadding(dp(19), dp(4), dp(14), dp(4));
            row.setBackground(ui.hit(0, 12));
            icon = new ImageView(MainActivity.this);
            row.addView(icon, dp(38), dp(38));
            LinearLayout caption = ui.group(true);
            caption.setPadding(0, 0, dp(6), 0);
            name = ui.text("", 16, ui.ink, false);
            sub = ui.text("", 12, ui.sub, false);
            for (TextView t : new TextView[] {name, sub}) {
                t.setSingleLine();
                t.setEllipsize(TextUtils.TruncateAt.END);
                caption.addView(t, -1, -2);
            }
            ui.flex(row, caption, 13);
            exempt = new FrostSwitch(ui, false, () -> select(value));
            row.addView(exempt, dp(54), dp(48));
            ui.press(row, () -> details(value));
            addView(row, -1, -2);
            rule = line();
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(.5f));
            p.leftMargin = dp(70);
            p.rightMargin = dp(20);
            addView(rule, p);
        }

        void bind(String row, boolean last) {
            boolean batch = edit != null, animate = row.equals(value) && previousMode == batch;
            if (value != null && !animate) {
                cancelPendingInputEvents();
                getChildAt(0).setPressed(false);
                exempt.setPressed(false);
            }
            previousMode = batch;
            value = row;
            showIcon(icon, row);
            display(rule, !last);
            boolean allowed = batch ? edit.has(row) : white.contains(row),
                    held = frozen.contains(row);
            boolean noPin = held && !pins.contains(GrayPin.id(row));
            String label = labels.get(row);
            name.setText(label);
            exempt.setContentDescription(
                    label + (duplicate.contains(label) ? " " + Freeze.pkg(row) : "") + " 白名单");
            exempt.bind(allowed, batch, animate);
            enable(exempt, ready && idle());
            boolean pkg =
                    duplicate.contains(label)
                            || (searching
                                    && search.length() > 0
                                    && !label.toLowerCase(Locale.ROOT)
                                            .contains(
                                                    search.getText()
                                                            .toString()
                                                            .trim()
                                                            .toLowerCase(Locale.ROOT)));
            display(sub, held || pkg);
            String status = white.contains(row) ? "等待解冻" : noPin ? "已冻结 · 缺少图标" : "已冻结";
            sub.setText(held ? status + (pkg ? " · " + Freeze.pkg(row) : "") : Freeze.pkg(row));
            sub.setTextColor(noPin ? ui.red : held ? ui.blue : ui.sub);
        }
    }
}
