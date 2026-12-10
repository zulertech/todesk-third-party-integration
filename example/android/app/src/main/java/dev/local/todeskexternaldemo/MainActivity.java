package dev.local.todeskexternaldemo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.UUID;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView bindingHint, state, requestUrl, callbackUrl;
    private Button fullscreen, pip;
    private static final String ToDesk = "youqu.android.todesk";
    private static final String SCHEME = "todeskdemolocal";
    // ToDesk waits at most 180 seconds; allow 30 seconds for delivery/scheduling.
    private static final long CALLBACK_TIMEOUT_MS = 210_000L;
    private final android.os.Handler timeoutHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable timeoutCheck = () -> expirePending();

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("todesk_demo", MODE_PRIVATE);
        buildUi();
        expirePending();
        handleCallback(getIntent());
    }
    @Override protected void onResume() {
        super.onResume(); expirePending(); scheduleTimeout(); refresh();
    }
    @Override protected void onPause() {
        timeoutHandler.removeCallbacks(timeoutCheck); super.onPause();
    }
    @Override protected void onDestroy() {
        timeoutHandler.removeCallbacks(timeoutCheck); super.onDestroy();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); expirePending(); handleCallback(intent);
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(LinearLayout parent, String value, int size) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size);
        v.setTextColor(getColor(R.color.text)); v.setPadding(0, dp(8), 0, dp(8));
        parent.addView(v, new LinearLayout.LayoutParams(-1, -2)); return v;
    }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(getColor(color));
        background.setCornerRadius(dp(radius));
        return background;
    }
    private Button button(LinearLayout parent, String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(36));
        b.setMinimumHeight(dp(36));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        int[][] states = {{-android.R.attr.state_enabled}, {}};
        GradientDrawable fill = rounded(R.color.accent, 8);
        fill.setColor(new ColorStateList(states, new int[]{getColor(R.color.disabled_fill), getColor(R.color.accent)}));
        b.setBackgroundTintList(null);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), fill, null));
        b.setTextColor(new ColorStateList(states, new int[]{getColor(R.color.secondary_text), android.graphics.Color.WHITE}));
        b.setOnClickListener(action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        if (parent.getChildCount() > 0) params.setMarginStart(dp(12));
        parent.addView(b, params);
        return b;
    }
    private TextView section(LinearLayout column, String title) {
        TextView heading = text(column, title, 13);
        heading.setTextColor(getColor(R.color.secondary_text));
        heading.setPadding(dp(16), dp(24), dp(16), dp(6));
        TextView value = text(column, "", 17);
        value.setBackground(rounded(R.color.surface, 10));
        value.setPadding(dp(16), dp(12), dp(16), dp(12));
        value.setTextIsSelectable(true);
        return value;
    }
    // MARK: - [FEATURE] 与 iOS Demo 对齐操作区和结果分组
    // 三个操作复用 Android 的绑定与远控流程，分开展示最近一次请求和收到的回调。
    private void buildUi() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.background));
        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame, new ScrollView.LayoutParams(-1, -2));
        LinearLayout column = new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(16), dp(20), dp(24));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        frame.addView(column, cp);
        frame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int width = Math.min(r-l, dp(640));
            if (column.getLayoutParams().width != width) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) column.getLayoutParams();
                lp.width = width; column.setLayoutParams(lp);
            }
        });
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(dp(16), dp(8), dp(16), dp(8));
        actions.setBackground(rounded(R.color.surface, 10));
        column.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        button(actions, "绑定", v -> bind());
        pip = button(actions, "小窗", v -> control(true));
        fullscreen = button(actions, "全屏", v -> control(false));
        bindingHint = text(column, "请先绑定一台电脑。", 13);
        bindingHint.setTextColor(getColor(R.color.secondary_text));
        bindingHint.setPadding(dp(16), dp(6), dp(16), 0);
        state = section(column, "结果");
        requestUrl = section(column, "请求 URL");
        callbackUrl = section(column, "回调 URL");
        setContentView(scroll); scroll.requestApplyInsets(); refresh();
    }
    private Intent toDeskIntent(Uri uri) { return new Intent(Intent.ACTION_VIEW, uri).setPackage(ToDesk).addCategory(Intent.CATEGORY_BROWSABLE); }
    private boolean hasPending() {
        return !prefs.getString("pending_bind", "").isEmpty() ||
                !prefs.getString("pending_control", "").isEmpty();
    }
    private void clearPending() {
        timeoutHandler.removeCallbacks(timeoutCheck);
        prefs.edit().remove("pending_bind").remove("pending_control").remove("pending_started_at").apply();
    }
    private void expirePending() {
        if (!hasPending()) return;
        long started = prefs.getLong("pending_started_at", 0L);
        long age = System.currentTimeMillis() - started;
        // Also migrate old builds' timeless pending flags and handle a clock rollback.
        if (started <= 0L || age < 0L || age >= CALLBACK_TIMEOUT_MS) {
            clearPending();
            event("上次请求已超时或中断，已结束本地等待，可以重新发起。原设备绑定保留。");
        }
    }
    private void scheduleTimeout() {
        timeoutHandler.removeCallbacks(timeoutCheck);
        if (hasPending()) {
            long remaining = CALLBACK_TIMEOUT_MS - (System.currentTimeMillis() - prefs.getLong("pending_started_at", 0L));
            timeoutHandler.postDelayed(timeoutCheck, Math.max(1L, remaining));
        }
    }
    private boolean busy() {
        expirePending();
        if (hasPending()) {
            event("仍在等待上一次回调。如请求已中断，可点击“绑定”重新发起。"); return true;
        }
        return false;
    }
    private void bind() {
        expirePending();
        if (hasPending()) {
            new AlertDialog.Builder(this)
                    .setMessage("上次请求尚未返回。如果已中断，是否结束本地等待并重新绑定？旧请求的迟到结果将被忽略，已有绑定会保留。这不会结束 ToDesk 中仍在进行的操作。")
                    .setPositiveButton("重新绑定", (dialog, which) -> { clearPending(); bind(); })
                    .setNegativeButton("继续等待", null).show();
            return;
        }
        String requestState = UUID.randomUUID().toString();
        Uri uri = Uri.parse("todesk://external/bind").buildUpon()
                .appendQueryParameter("callback", SCHEME + "://bindresult")
                .appendQueryParameter("state", requestState).build();
        prefs.edit().putString("pending_bind", requestState).putLong("pending_started_at", System.currentTimeMillis()).apply();
        scheduleTimeout();
        if (!launch(uri, "绑定 · 等待回调")) clearPending();
    }
    private void control(boolean small) {
        if (busy()) return;
        String id = prefs.getString("device", "");
        if (id.isEmpty()) { event("请先绑定设备"); return; }
        Uri.Builder builder = Uri.parse("todesk://external/connect").buildUpon()
                .appendQueryParameter("anonymous_device_id", id)
                .appendQueryParameter("mode", small ? "pip" : "fullscreen");
        if (small) {
            String request = UUID.randomUUID().toString();
            prefs.edit().putString("pending_control", request).putLong("pending_started_at", System.currentTimeMillis()).apply();
            scheduleTimeout();
            builder.appendQueryParameter("callback", SCHEME + "://controlresult")
                    .appendQueryParameter("state", request);
        }
        if (!launch(builder.build(), small ? "小窗 · 等待回调" : "已打开 ToDesk，请在 ToDesk 中查看连接状态。"))
            clearPending();
    }
    private boolean launch(Uri uri, String message) {
        prefs.edit().putString("request_url", uri.toString()).remove("callback_url").apply();
        Intent intent = toDeskIntent(uri);
        if (intent.resolveActivity(getPackageManager()) == null) {
            event("未检测到可用的 ToDesk，请安装或升级客户端。");
            return false;
        }
        try {
            startActivity(intent);
            event(message);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            event("系统未能打开 ToDesk"); return false;
        }
    }
    private void handleCallback(Intent intent) {
        Uri uri = intent == null ? null : intent.getData();
        if (uri == null) return;
        intent.setData(null); // Avoid processing the same callback again after rotation.
        if (!uri.isHierarchical() || !SCHEME.equals(uri.getScheme())) return;
        String host = uri.getHost();
        if (!"bindresult".equals(host) && !"controlresult".equals(host)) return;
        prefs.edit().putString("callback_url", uri.toString()).apply();
        try {
            for (String key : new String[]{"code", "state", "anonymous_device_id"}) {
                if (uri.getQueryParameters(key).size() > 1) {
                    event("忽略包含重复参数的回调"); return;
                }
            }
            if (uri.getQueryParameter("code") == null || uri.getQueryParameter("code").isEmpty()) {
                event("忽略缺少结果码的回调"); return;
            }
            boolean binding = "bindresult".equals(host);
            String pending = prefs.getString(binding ? "pending_bind" : "pending_control", "");
            if (pending.isEmpty() || !pending.equals(uri.getQueryParameter("state"))) {
                // 旧回调只展示在回调记录中，不覆盖当前请求状态。
                refresh();
                return;
            }
            clearPending();
            String code = uri.getQueryParameter("code");
            String result = (binding ? "绑定" : "小窗") + " · code=" + code;
            if (binding && "ok".equals(code)) {
                String id = uri.getQueryParameter("anonymous_device_id");
                if (id == null || id.isEmpty()) {
                    result += "（回调缺少 anonymous_device_id）";
                } else {
                    prefs.edit().putString("device", id).apply();
                }
            }
            event(result);
        } catch (RuntimeException e) { event("回调解析失败：" + e.getClass().getSimpleName()); }
    }
    private void event(String message) {
        prefs.edit().putString("state", message).apply();
        refresh();
    }
    private void refresh() {
        boolean bound = !prefs.getString("device", "").isEmpty();
        bindingHint.setVisibility(bound ? View.GONE : View.VISIBLE);
        fullscreen.setEnabled(bound);
        pip.setEnabled(bound);
        state.setText(prefs.getString("state", "等待操作"));
        requestUrl.setText(prefs.getString("request_url", "尚未发送"));
        callbackUrl.setText(prefs.getString("callback_url", "尚未收到"));
    }
}
