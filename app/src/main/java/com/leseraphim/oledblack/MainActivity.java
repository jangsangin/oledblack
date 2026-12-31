package com.leseraphim.oledblack;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 적용할 앱을 고르는 화면 */
public class MainActivity extends Activity {
    static final int BLUE = 0xFF2B7CF6;
    private static final int CARD = 0xFF242424;
    private static final int TEXT = 0xFFF2F2F2;
    private static final int SUB = 0xFF9A9A9A;

    private static final class App {
        String label;
        String packageName;
        boolean basic; // 직접 설치했거나 홈 화면에서 열 수 있는 앱
        ApplicationInfo info;
    }

    private final ExecutorService worker = Executors.newFixedThreadPool(3);
    private final LruCache<String, Drawable> icons = new LruCache<>(120);
    private final List<App> all = new ArrayList<>();
    private final List<App> shown = new ArrayList<>();
    private final Set<String> exceptions = new HashSet<>();
    private final AppAdapter adapter = new AppAdapter();

    private SharedPreferences prefs; // null이면 LSPosed에서 모듈이 꺼져 있는 상태
    private boolean defaultOn = true;
    private boolean showSystem;
    private boolean loaded;
    private String query = "";
    private TextView status;
    private TextView systemButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = openPrefs();
        if (prefs != null) {
            defaultOn = prefs.getBoolean(Config.KEY_DEFAULT_ON, true);
            exceptions.addAll(prefs.getStringSet(Config.KEY_EXCEPTIONS, new HashSet<>()));
        }
        setContentView(buildLayout());
        updateStatus();
        worker.execute(this::loadApps);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    /** 다른 앱에서 읽을 수 있는 설정. 모듈이 켜져 있을 때만 LSPosed가 허용하고, 아니면 예외가 난다. */
    @SuppressWarnings("deprecation")
    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(Config.PREFS, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            return null;
        }
    }

    private void save() {
        if (prefs == null) return;
        prefs.edit()
                .putBoolean(Config.KEY_DEFAULT_ON, defaultOn)
                .putStringSet(Config.KEY_EXCEPTIONS, new HashSet<>(exceptions))
                .apply();
    }

    // ---------------------------------------------------------------- 앱 목록

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Set<String> launchable = new HashSet<>();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        pm.queryIntentActivities(main, 0).forEach(r -> launchable.add(r.activityInfo.packageName));

        List<App> found = new ArrayList<>();
        for (ApplicationInfo info : pm.getInstalledApplications(0)) {
            if (Config.PACKAGE.equals(info.packageName) || Config.isExcluded(info.packageName)) continue;
            App app = new App();
            app.info = info;
            app.packageName = info.packageName;
            app.label = String.valueOf(info.loadLabel(pm));
            app.basic = (info.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                    || launchable.contains(info.packageName);
            found.add(app);
        }
        Collator order = Collator.getInstance(Locale.KOREAN);
        found.sort((a, b) -> order.compare(a.label, b.label));
        runOnUiThread(() -> {
            if (isDestroyed()) return;
            all.addAll(found);
            loaded = true;
            refresh();
        });
    }

    /** 검색어와 시스템 앱 표시 여부에 맞춰 목록을 다시 만든다. */
    private void refresh() {
        shown.clear();
        for (App app : all) {
            boolean matches = query.isEmpty()
                    || app.label.toLowerCase(Locale.ROOT).contains(query)
                    || app.packageName.toLowerCase(Locale.ROOT).contains(query);
            if (matches && (showSystem || app.basic)) shown.add(app);
        }
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void updateStatus() {
        if (prefs == null) {
            status.setTextColor(0xFFFFB74D);
            status.setText("LSPosed에서 모듈을 켠 뒤 이 앱을 완전히 닫았다가 다시 열어 주세요.");
            return;
        }
        if (!loaded) {
            status.setText("앱 목록을 불러오는 중…");
            return;
        }
        int on = 0;
        for (App app : shown) if (isOn(app)) on++;
        status.setText("목록 " + shown.size() + "개 중 " + on + "개 선택 · 바꾼 앱은 강제 종료 후 다시 열면 적용");
    }

    private boolean isOn(App app) {
        return Config.isOn(defaultOn, exceptions, app.packageName);
    }

    private void setAll(boolean on) {
        if (prefs == null || !loaded) return;
        if (query.isEmpty()) {
            // 숨겨진 시스템 앱과 나중에 설치할 앱까지 모두
            defaultOn = on;
            exceptions.clear();
        } else {
            // 검색 중에는 보이는 앱만
            for (App app : shown) Config.set(defaultOn, exceptions, app.packageName, on);
        }
        save();
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void toggle(App app) {
        if (prefs == null) return;
        Config.set(defaultOn, exceptions, app.packageName, !isOn(app));
        save();
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void openAppInfo(App app) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", app.packageName, null)));
        } catch (RuntimeException ignored) {
            // 앱 정보 화면을 열 수 없는 앱
        }
    }

    // ---------------------------------------------------------------- 화면

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setFitsSystemWindows(true);
        // 처음 열 때 검색창이 키보드를 띄우지 않게 한다.
        root.setFocusableInTouchMode(true);

        TextView title = text("OledBlack", 34, TEXT);
        title.setPadding(dp(28), dp(24), dp(28), dp(14));
        root.addView(title);

        root.addView(buildMasterCard(), margins(-1, dp(68), 0));

        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(button("모두 선택", v -> setAll(true)), weighted(0));
        buttons.addView(button("모두 해제", v -> setAll(false)), weighted(dp(8)));
        systemButton = button("시스템 앱 보기", v -> {
            showSystem = !showSystem;
            systemButton.setText(showSystem ? "시스템 앱 숨김" : "시스템 앱 보기");
            refresh();
        });
        buttons.addView(systemButton, weighted(dp(8)));
        root.addView(buttons, margins(-1, dp(46), dp(10)));

        root.addView(buildSearch(), margins(-1, dp(48), dp(10)));

        status = text("", 13, SUB);
        status.setPadding(dp(28), dp(10), dp(28), dp(10));
        root.addView(status);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setFastScrollEnabled(true);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> toggle(shown.get(position)));
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            openAppInfo(shown.get(position));
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private View buildMasterCard() {
        Switch master = new Switch(this);
        master.setText("완전 검정 사용");
        master.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        master.setTextColor(TEXT);
        master.setPadding(dp(20), 0, dp(20), 0);
        master.setBackground(card(CARD, 28));
        int[][] states = {{android.R.attr.state_checked}, {}};
        master.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        master.setTrackTintList(new ColorStateList(states, new int[]{BLUE, 0xFF6E6E6E}));
        master.setChecked(prefs != null && prefs.getBoolean(Config.KEY_ENABLED, true));
        master.setEnabled(prefs != null);
        master.setOnCheckedChangeListener((v, on) ->
                prefs.edit().putBoolean(Config.KEY_ENABLED, on).apply());
        return master;
    }

    private View buildSearch() {
        EditText search = new EditText(this);
        search.setHint("앱 이름 또는 패키지 검색");
        search.setHintTextColor(SUB);
        search.setTextColor(TEXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(dp(20), 0, dp(20), 0);
        search.setBackground(card(CARD, 24));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });
        return search;
    }

    private TextView button(String label, View.OnClickListener action) {
        TextView view = text(label, 14, TEXT);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setBackground(ripple(card(CARD, 23), 23));
        view.setOnClickListener(action);
        return view;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable card(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    private Drawable ripple(Drawable content, int radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, card(0xFFFFFFFF, radiusDp));
    }

    private LinearLayout.LayoutParams margins(int width, int height, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(dp(14), top, dp(14), 0);
        return p;
    }

    private LinearLayout.LayoutParams weighted(int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.leftMargin = left;
        return p;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** 앱 한 줄: 아이콘, 이름, 패키지명, 체크 */
    private final class Row extends FrameLayout {
        final ImageView icon;
        final TextView label;
        final TextView packageName;
        final CheckView check;

        Row(Context context) {
            super(context);
            setPadding(dp(14), 0, dp(14), dp(10));

            LinearLayout box = new LinearLayout(context);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(dp(16), dp(12), dp(18), dp(12));
            box.setBackground(card(CARD, 22));
            addView(box, new LayoutParams(-1, -2));

            icon = new ImageView(context);
            box.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(16), 0, dp(12), 0);
            label = text("", 18, TEXT);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            packageName = text("", 13, SUB);
            packageName.setSingleLine(true);
            packageName.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            texts.addView(label);
            texts.addView(packageName);
            box.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

            check = new CheckView(context);
            box.addView(check, new LinearLayout.LayoutParams(dp(28), dp(28)));
        }

        void bind(App app) {
            boolean on = isOn(app);
            label.setText(app.label);
            packageName.setText(app.packageName);
            check.setChecked(on);
            setStateDescription(on ? "선택됨" : "선택 안 됨");
            setAlpha(prefs == null ? 0.5f : 1f);

            icon.setTag(app.packageName);
            Drawable cached = icons.get(app.packageName);
            icon.setImageDrawable(cached);
            if (cached != null || worker.isShutdown()) return;
            worker.execute(() -> {
                Drawable loadedIcon = app.info.loadIcon(getPackageManager());
                runOnUiThread(() -> {
                    icons.put(app.packageName, loadedIcon);
                    if (app.packageName.equals(icon.getTag())) icon.setImageDrawable(loadedIcon);
                });
            });
        }
    }

    private final class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public App getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View reuse, ViewGroup parent) {
            Row row = reuse instanceof Row ? (Row) reuse : new Row(MainActivity.this);
            row.bind(getItem(position));
            return row;
        }
    }
}
