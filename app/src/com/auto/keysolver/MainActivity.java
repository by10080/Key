package com.auto.keysolver;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * 小白忍者自动续卡：读 HWID → 解卡 → 写回 Delta 缓存。
 * 纯系统 API，无第三方依赖。界面按「小白」卡片风格自绘。
 */
public class MainActivity extends Activity {

    private TextView statusView;      // 兼容保留（不使用）
    private TextView validityView;    // 状态卡第三行（有效性 / 剩余）
    private TextView logView;
    private LinearLayout userListBox;
    private LinearLayout jnkieListBox;
    private Switch dailySwitch;
    private ScrollView overviewScroll;
    private ScrollView configScroll;
    private TextView navOverview;
    private TextView navConfig;
    private FrameLayout jnkieHolder;
    private String jnkieLastUrl;

    private TextView tvStatusTitle;
    private TextView tvStatusSub;
    private TextView tvVersion;
    private TextView tvEnv1;
    private TextView tvEnv2;

    private boolean solving = false;
    private boolean checking = false;
    private final ArrayDeque<String> logLines = new ArrayDeque<>();
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        rebuildUserList();
        rebuildJnkieList();
        refreshStatus();
        ensurePermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Scheduler.automationEnabled(this)) {
            Scheduler.scheduleNextDaily(this);
        }
        refreshStatus();
    }

    // ------------------------------------------------------------------
    // 小工具
    // ------------------------------------------------------------------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable bg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button cardButton(String s, int color, int textColor) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setBackground(bg(color, 14));
        return b;
    }

    private TextView sectionHeader(String s) {
        TextView t = label(s, 14, 0xFF5B5B66);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(bg(0xFFFFFFFF, 20));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }

    private void copyText(String s) {
        if (s == null || s.isEmpty()) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("key", s));
            toast("已复制");
        } catch (Exception ignore) {}
    }

    // ------------------------------------------------------------------
    // 界面
    // ------------------------------------------------------------------

    private void buildUi() {
        LinearLayout rootV = new LinearLayout(this);
        rootV.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable appBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFEDE8FF, 0xFFF6F3FF, 0xFFFFF8FD});
        rootV.setBackground(appBg);

        FrameLayout wrap = new FrameLayout(this);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rootV.addView(wrap);

        // ===================== 总览 =====================
        overviewScroll = new ScrollView(this);
        wrap.addView(overviewScroll);
        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.VERTICAL);
        ov.setPadding(dp(18), dp(20), dp(18), dp(24));
        overviewScroll.addView(ov);

        TextView title = label("小白忍者自动续卡", 26, 0xFF141318);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        ov.addView(title);

        TextView sub = label("Delta 自动续期 · 免费模块，请勿倒卖", 12, 0xFF7A7488);
        ov.addView(sub);

        // ---- 状态卡 ----
        LinearLayout cardStatus = new LinearLayout(this);
        cardStatus.setOrientation(LinearLayout.HORIZONTAL);
        cardStatus.setBackground(bg(0xFFDFF3E3, 24));
        cardStatus.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        c1.topMargin = dp(16);
        ov.addView(cardStatus, c1);

        LinearLayout stCol = new LinearLayout(this);
        stCol.setOrientation(LinearLayout.VERTICAL);
        stCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardStatus.addView(stCol);

        tvStatusTitle = label("等待续期", 19, 0xFF141318);
        stCol.addView(tvStatusTitle);

        tvStatusSub = label("", 12, 0xFF5E7A66);
        stCol.addView(tvStatusSub);

        validityView = label("", 12, 0xFF5E7A66);
        stCol.addView(validityView);

        TextView tick = label("✓", 26, 0xFF7FA88B);
        tick.setGravity(Gravity.CENTER_VERTICAL);
        cardStatus.addView(tick);

        // ---- 两张小卡：版本 / 运行环境 ----
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        ov.addView(row, rlp);

        LinearLayout cardA = new LinearLayout(this);
        cardA.setOrientation(LinearLayout.VERTICAL);
        cardA.setBackground(bg(0xFFFFFFFF, 20));
        cardA.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp.rightMargin = dp(6);
        row.addView(cardA, alp);
        cardA.addView(label("版本", 12, 0xFF7A7488));
        String verName = "?";
        try { verName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignore) {}
        tvVersion = label("v" + verName, 22, 0xFF141318);
        cardA.addView(tvVersion);
        cardA.addView(label("Android · 卡密续期", 11, 0xFF8A8496));

        LinearLayout cardB = new LinearLayout(this);
        cardB.setOrientation(LinearLayout.VERTICAL);
        cardB.setBackground(bg(0xFFFFFFFF, 20));
        cardB.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.leftMargin = dp(6);
        row.addView(cardB, blp);
        cardB.addView(label("运行环境", 12, 0xFF7A7488));
        tvEnv1 = label("文件访问：检测中", 11, 0xFF5B5B66);
        cardB.addView(tvEnv1);
        tvEnv2 = label("电池优化：检测中", 11, 0xFF5B5B66);
        cardB.addView(tvEnv2);

        // ---- 卡密列表（多用户） ----
        ov.addView(sectionHeader("卡密列表（多用户）"));
        userListBox = new LinearLayout(this);
        userListBox.setOrientation(LinearLayout.VERTICAL);
        ov.addView(userListBox);

        // ---- jnkie 卡密列表 ----
        ov.addView(sectionHeader("重型钓鱼卡密（JNKIE）"));
        jnkieListBox = new LinearLayout(this);
        jnkieListBox.setOrientation(LinearLayout.VERTICAL);
        ov.addView(jnkieListBox);

        // ---- 日志（界面不显示，仅写入 logcat 便于排查）----
        logView = label("", 11, 0xFF77737F);

        // ===================== 配置 =====================
        configScroll = new ScrollView(this);
        configScroll.setVisibility(View.GONE);
        wrap.addView(configScroll);
        LinearLayout cfg = new LinearLayout(this);
        cfg.setOrientation(LinearLayout.VERTICAL);
        cfg.setPadding(dp(18), dp(20), dp(18), dp(24));
        configScroll.addView(cfg);

        TextView cfgTitle = label("配置", 24, 0xFF141318);
        cfgTitle.setTypeface(Typeface.DEFAULT_BOLD);
        cfg.addView(cfgTitle);

        dailySwitch = new Switch(this);
        dailySwitch.setText(dailyText());
        dailySwitch.setTextSize(14);
        dailySwitch.setTextColor(0xFF141318);
        dailySwitch.setChecked(Scheduler.isDaily(this));
        dailySwitch.setOnCheckedChangeListener((b, on) -> {
            Scheduler.setDaily(this, on);
            toast(on ? "已开启每日自动续期" : "已关闭每日自动续期");
        });
        dailySwitch.setOnClickListener(v -> showTimePicker());
        cfg.addView(dailySwitch);

        Switch expirySwitch = new Switch(this);
        expirySwitch.setText("卡密到期时自动续期");
        expirySwitch.setTextSize(14);
        expirySwitch.setTextColor(0xFF141318);
        expirySwitch.setChecked(Scheduler.isAutoExpiry(this));
        expirySwitch.setOnCheckedChangeListener((b, on) -> {
            Scheduler.setAutoExpiry(this, on);
            toast(on ? "已开启到期自动续期" : "已关闭到期自动续期");
        });
        cfg.addView(expirySwitch);

        cfg.addView(sectionHeader("操作"));
        addAction(cfg, "立即续期", 0xFF4B3FA8, 0xFFFFFFFF, v -> startSolve());
        addAction(cfg, "手动设置 HWID", 0xFFF1EDFF, 0xFF4B3FA8, v -> showManualHwidDialog());
        addAction(cfg, "添加用户 HWID（多用户）", 0xFFF1EDFF, 0xFF4B3FA8, v -> showAddUserDialog());
        addAction(cfg, "全部续期（多用户列表）", 0xFFF1EDFF, 0xFF4B3FA8, v -> startRefreshAllUsers());
        addAction(cfg, "加群 977376529（重型钓鱼脚本）", 0xFFF1EDFF, 0xFF4B3FA8, v -> openGroupLink());
        addAction(cfg, "重型钓鱼卡密（JNKIE 自动获取）", 0xFFF1EDFF, 0xFF4B3FA8, v -> openJnkieDialog());

        // ===================== 底部导航 =====================
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(0xFFFFFFFF);
        nav.setPadding(dp(12), dp(6), dp(12), dp(6));
        rootV.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        navOverview = label("总览", 14, 0xFF141318);
        navOverview.setGravity(Gravity.CENTER);
        navOverview.setPadding(dp(8), dp(12), dp(8), dp(12));
        navOverview.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(navOverview);

        navConfig = label("配置", 14, 0xFF7A7488);
        navConfig.setGravity(Gravity.CENTER);
        navConfig.setPadding(dp(8), dp(12), dp(8), dp(12));
        navConfig.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(navConfig);

        navOverview.setOnClickListener(v -> showPanel(true));
        navConfig.setOnClickListener(v -> showPanel(false));

        jnkieHolder = new FrameLayout(this);
        jnkieHolder.setLayoutParams(new LinearLayout.LayoutParams(1, 1));
        jnkieHolder.setAlpha(0f);
        rootV.addView(jnkieHolder);

        setContentView(rootV);
        showPanel(true);
    }

    private void addAction(LinearLayout parent, String text, int bgColor, int textColor, View.OnClickListener l) {
        Button b = cardButton(text, bgColor, textColor);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        parent.addView(b, lp);
    }

    private void showPanel(boolean overview) {
        if (overviewScroll == null) return;
        overviewScroll.setVisibility(overview ? View.VISIBLE : View.GONE);
        configScroll.setVisibility(overview ? View.GONE : View.VISIBLE);
        navOverview.setBackground(overview ? bg(0xFFE9E4FF, 20) : null);
        navConfig.setBackground(overview ? null : bg(0xFFE9E4FF, 20));
        navOverview.setTextColor(overview ? 0xFF141318 : 0xFF7A7488);
        navConfig.setTextColor(overview ? 0xFF7A7488 : 0xFF141318);
    }

    private String dailyText() {
        int[] t = Scheduler.getTime(this);
        return String.format(Locale.US, "每天 %02d:%02d 自动续期（点此改时间）", t[0], t[1]);
    }

    /**
     * Manual HWID override: saved as-is and used for the identifier until
     * cleared (empty input). Survives Delta deleting .license on key expiry.
     */
    private void showManualHwidDialog() {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("64 位十六进制（留空即清除）");
        String cur = DeltaStore.manualHwid(this);
        et.setText(cur == null ? "" : cur);
        new AlertDialog.Builder(this)
                .setTitle("手动设置 HWID")
                .setMessage("将原样用作卡密 identifier；留空则恢复自动探测。")
                .setView(et)
                .setPositiveButton("保存", (d, w) -> {
                    String v = et.getText().toString().trim()
                            .toLowerCase(Locale.US).replaceAll("[^0-9a-f]", "");
                    if (v.isEmpty()) {
                        DeltaStore.setManualHwid(this, null);
                        toast("已清除手动 HWID");
                    } else if (v.length() == 64) {
                        DeltaStore.setManualHwid(this, v);
                        toast("已保存手动 HWID");
                    } else {
                        toast("HWID 无效：需要正好 64 位十六进制");
                    }
                    refreshStatus();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showTimePicker() {
        int[] t = Scheduler.getTime(this);
        TimePickerDialog dlg = new TimePickerDialog(this, (TimePicker tp, int h, int m) -> {
            Scheduler.setTime(this, h, m);
            dailySwitch.setText(dailyText());
            toast(String.format(Locale.US, "已改为每天 %02d:%02d", h, m));
        }, t[0], t[1], true);
        dlg.show();
    }

    private void refreshStatus() {
        boolean ok = hasStorage();
        String hwid = DeltaStore.extractHwid(this, null);
        String key = DeltaStore.findExistingKey();

        tvEnv1.setText("文件访问：" + (ok ? "已授权" : "未授权"));
        boolean batt = ((android.os.PowerManager) getSystemService(POWER_SERVICE))
                .isIgnoringBatteryOptimizations(getPackageName());
        tvEnv2.setText("电池优化：" + (batt ? "已忽略" : "生效中"));

        // 状态卡
        String lastKey = KeyRunner.lastKey(this);
        if (lastKey != null) {
            long ml = KeyRunner.keyMinutesLeft(this);
            long st = KeyRunner.keyStatusTime(this);
            if (ml >= 0 && st > 0) {
                long remain = ml - (System.currentTimeMillis() - st) / 60000L;
                if (remain > 0) {
                    tvStatusTitle.setText("卡密有效");
                    tvStatusSub.setText("剩余 " + (remain / 60) + " 小时 " + (remain % 60) + " 分");
                } else {
                    tvStatusTitle.setText("卡密已过期");
                    tvStatusSub.setText("点配置里的「立即续期」");
                }
            } else {
                tvStatusTitle.setText("已有卡密");
                tvStatusSub.setText(lastKey);
            }
        } else {
            tvStatusTitle.setText("等待续期");
            tvStatusSub.setText(hwid != null ? ("HWID " + HwidList.shortHwid(hwid)) : "未找到 HWID");
        }
        if (key != null && hwid != null) {
            tvStatusSub.setText(tvStatusSub.getText() + " · " + HwidList.shortHwid(key));
        }

        checkValidityAsync();
    }

    /** Live session query (idempotent start -> status): validity + real remaining minutes. */
    private void checkValidityAsync() {
        if (checking) return;
        final String key = KeyRunner.lastKey(this);
        if (key == null) {
            validityView.setText("");
            return;
        }
        checking = true;
        validityView.setTextColor(0xFF666666);
        validityView.setText("卡密状态：检查中…");
        new Thread(() -> {
            boolean valid = false;
            long minutesLeft = -1;
            try {
                String hwid = DeltaStore.extractHwid(this, null);
                if (hwid != null) {
                    Solver.SessionInfo si = Solver.sessionStatus(hwid, s -> { });
                    if (si != null && key.equals(si.key)) {
                        valid = true;
                        minutesLeft = si.minutesLeft;
                    }
                }
            } catch (Exception e) {
                try {
                    String hwid = DeltaStore.extractHwid(this, null);
                    valid = hwid != null
                            && Solver.whitelistValid(Solver.identifierFor(hwid), key);
                } catch (Exception ignore) {}
            }
            final boolean v = valid;
            final long ml = minutesLeft;
            runOnUiThread(() -> {
                checking = false;
                if (isFinishing() || isDestroyed()) return;
                if (v) {
                    if (ml >= 0) {
                        getSharedPreferences("state", MODE_PRIVATE).edit()
                                .putLong("key_minutes_left", ml)
                                .putLong("key_status_time", System.currentTimeMillis())
                                .apply();
                        validityView.setText(String.format(Locale.US,
                                "卡密状态：有效（剩余 %d 小时 %02d 分）", ml / 60, ml % 60));
                    } else {
                        validityView.setText("卡密状态：有效");
                    }
                    validityView.setTextColor(0xFF1B7E3C);
                } else {
                    validityView.setText("卡密状态：已过期（点「立即续期」）");
                    validityView.setTextColor(0xFFB3261E);
                }
            });
        }, "validity").start();
    }

    private void ensurePermissions() {
        if (hasStorage()) {
            askIgnoreBatteryOptimizations();
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            toast("需要「所有文件访问权限」才能读写 Delta 目录");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception ignore) {}
            }
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, 2);
        }
    }

    private void askIgnoreBatteryOptimizations() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignore) {}
    }

    private boolean hasStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ------------------------------------------------------------------
    // 续期
    // ------------------------------------------------------------------

    private void startSolve() {
        if (solving) {
            toast("正在续期…");
            return;
        }
        if (!hasStorage()) {
            toast("请先授予文件访问权限");
            ensurePermissions();
            return;
        }
        solving = true;
        new Thread(() -> {
            try {
                KeyRunner.run(this, s -> appendLog(s));
            } catch (Exception e) {
                appendLog("[-] " + e.getMessage());
            } finally {
                solving = false;
                runOnUiThread(this::refreshStatus);
            }
        }, "solve").start();
    }

    /** 点击按键跳转到 QQ 群「重型钓鱼脚本」（群号 977376529） */
    private void openGroupLink() {
        String url = "https://qun.qq.com/universal-share/share?ac=1&authKey=BRaE%2Fj%2FX9bxUltKkjqsvu3R9jbEPd3vSoll5vUbRPx%2B1cDwkZUeO12zN3e9VdyhP&busi_data=eyJncm91cENvZGUiOiI5NzczNzY1MjkiLCJ0b2tlbiI6ImloazA1NktEdlU0eW1WVGU0OHRTR3ZlMjNhMzh5Q0FNTXFJb3Jsc3BnaVlHTVB4eXFBd0lJM3QyQXUxZi92WWYiLCJ1aW4iOiIzNTQ3MjUzMzEzIn0%3D&data=etJXNX_yendBYux5oheggy3ilhsZdaC4pRDgewHtCF81Qu5EdiH-Hfdt4_pVeiLHeHKCYiHHa2LQ5uQTpwOU5w&svctype=4&tempid=h5_group_info";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开链接：" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 多用户 HWID 卡密列表
    // ------------------------------------------------------------------

    private void rebuildUserList() {
        if (userListBox == null) return;
        userListBox.removeAllViews();
        java.util.List<HwidList.Item> list = HwidList.load(this);
        Button addMore = cardButton("＋ 添加 HWID（多用户）", 0xFFF1EDFF, 0xFF4B3FA8);
        addMore.setOnClickListener(v -> showAddUserDialog());
        userListBox.addView(addMore);
        if (list.isEmpty()) {
            TextView tv = label("点上面「＋ 添加 HWID」，填 64 位 HWID 后自动获取卡密", 12, 0xFF8A8496);
            userListBox.addView(tv);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            final HwidList.Item it = list.get(i);
            LinearLayout card = card();
            userListBox.addView(card);

            long rem = it.remainingNow();
            boolean on = !it.key.isEmpty() && rem > 0;
            TextView head = label("#" + (i + 1) + "   " + (on ? "● Active" : "● 未续期")
                    + "   " + HwidList.shortHwid(it.hwid), 13, on ? 0xFF2E7D32 : 0xFFB3261E);
            card.addView(head);
            card.setOnClickListener(v -> copyText(it.key));

            TextView keyTv = label(it.key.isEmpty() ? "（未取得卡密）" : it.key, 13, 0xFF141318);
            keyTv.setTypeface(Typeface.MONOSPACE);
            card.addView(keyTv);

            TextView info = label(rem < 0 ? "剩余时间：未知"
                    : (rem > 0 ? ("剩余 " + (rem / 60) + " 小时 " + (rem % 60) + " 分") : "已过期"),
                    11, 0xFF7A7488);
            card.addView(info);

            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(btnRow);

            Button b = cardButton("续期", 0xFFF1EDFF, 0xFF4B3FA8);
            b.setOnClickListener(v -> startRefreshUser(idx));
            btnRow.addView(b);

            Button cp = cardButton("复制", 0xFFF1EDFF, 0xFF4B3FA8);
            cp.setOnClickListener(v -> copyText(it.key));
            btnRow.addView(cp);

            Button del = cardButton("删除", 0xFFFFEDEA, 0xFFB3261E);
            del.setOnClickListener(v -> {
                HwidList.removeAt(this, idx);
                rebuildUserList();
            });
            btnRow.addView(del);
        }
    }

    private void rebuildJnkieList() {
        if (jnkieListBox == null) return;
        jnkieListBox.removeAllViews();
        java.util.List<JnkieList.Item> list = JnkieList.load(this);
        Button getNew = cardButton("＋ 获取新卡密（JNKIE 自动）", 0xFFF1EDFF, 0xFF4B3FA8);
        getNew.setOnClickListener(v -> openJnkieDialog());
        jnkieListBox.addView(getNew);
        if (list.isEmpty()) {
            TextView tv = label("点上面「＋ 获取新卡密」自动跑完流程，卡密会显示在这里", 12, 0xFF8A8496);
            jnkieListBox.addView(tv);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final JnkieList.Item it = list.get(i);
            LinearLayout card = card();
            jnkieListBox.addView(card);

            TextView head = label("重型钓鱼   ● Active", 13, 0xFF2E7D32);
            card.addView(head);
            card.setOnClickListener(v -> copyText(it.key));

            TextView keyTv = label(it.key, 13, 0xFF141318);
            keyTv.setTypeface(Typeface.MONOSPACE);
            card.addView(keyTv);

            TextView info = label("3 天有效（首次使用后计时）", 11, 0xFF7A7488);
            card.addView(info);

            Button cp = cardButton("复制", 0xFFF1EDFF, 0xFF4B3FA8);
            cp.setOnClickListener(v -> copyText(it.key));
            card.addView(cp);
        }
    }

    private void showAddUserDialog() {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("输入对方 HWID（64 位十六进制）");
        new AlertDialog.Builder(this)
                .setTitle("添加用户 HWID")
                .setView(et)
                .setPositiveButton("添加", (d, w) -> {
                    String v = et.getText().toString().trim().toLowerCase(Locale.US).replaceAll("[^0-9a-f]", "");
                    if (HwidList.add(this, v)) {
                        toast("已添加");
                        rebuildUserList();
                    } else {
                        toast("HWID 无效或已存在（需要 64 位十六进制）");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void startRefreshUser(final int index) {
        final java.util.List<HwidList.Item> list = HwidList.load(this);
        if (index < 0 || index >= list.size()) return;
        final String hwid = list.get(index).hwid;
        toast("正在续期…");
        new Thread(() -> {
            try {
                String key = KeyRunner.refreshUser(hwid, s -> appendLog(s));
                long ml = -1;
                try { Solver.SessionInfo si = Solver.sessionStatus(hwid, s -> { }); if (si != null) ml = si.minutesLeft; } catch (Exception ignore) {}
                HwidList.update(this, index, key, ml);
            } catch (Exception e) {
                appendLog("[-] " + e.getMessage());
            }
            runOnUiThread(this::rebuildUserList);
        }, "user-solve").start();
    }

    private void startRefreshAllUsers() {
        toast("正在批量续期…");
        new Thread(() -> {
            KeyRunner.refreshAllUsers(this, s -> appendLog(s));
            runOnUiThread(this::rebuildUserList);
        }, "user-solve-all").start();
    }

    // ------------------------------------------------------------------
    // 重型钓鱼卡密（jnkie.com）自动获取：WebView 内自动点 Open / Get key
    // ------------------------------------------------------------------

    private static final String JNKIE_JS =
        "(function(){" +
        "if(window.__jnk)return;window.__jnk=true;" +
        "try{window.open=function(u){try{if(window.AndroidJnkie)AndroidJnkie.log('open '+u);}catch(e){}return null;};}catch(e){}" +
        "try{var of=window.fetch;window.fetch=function(){" +
        "var p=of.apply(this,arguments);" +
        "try{p.then(function(r){try{r.clone().text().then(function(t){" +
        "if(t&&t.indexOf('\"key\"')>=0){try{var j=JSON.parse(t);var k=j&&(j.key||(j.data&&j.data.key));" +
        "if(k&&typeof k==='string'&&k.length>8){if(window.AndroidJnkie)AndroidJnkie.onKey(k);}}catch(e){}}" +
        "});}catch(e){}});}catch(e){}" +
        "return p;};}catch(e){}" +
        "try{var oo=XMLHttpRequest.prototype.open,os=XMLHttpRequest.prototype.send;XMLHttpRequest.prototype.open=function(m,u){this.__u=u;return oo.apply(this,arguments);};XMLHttpRequest.prototype.send=function(){var x=this;x.addEventListener('load',function(){try{var t=x.responseText;if(t&&t.indexOf('\"key\"')>=0){var j=JSON.parse(t);var k=j&&(j.key||(j.data&&j.data.key));if(k&&typeof k==='string'&&k.length>8){if(window.AndroidJnkie)AndroidJnkie.onKey(k);}}}catch(e){}});return os.apply(this,arguments);};}catch(e){}" +
        "if(window.__jnkTimer)clearInterval(window.__jnkTimer);" +
        "window.__jnkTimer=setInterval(function(){" +
        "var bs=document.querySelectorAll('button');" +
        "var liked=null,O=null,G=null,T=null;" +
        "for(var i=0;i<bs.length;i++){var b=bs[i];var tx=(b.textContent||'').trim();if(b.disabled)continue;" +
        "if(tx.indexOf('liked it')>=0)liked=b;" +
        "else if(tx==='Open'&&!O)O=b;" +
        "else if(tx.indexOf('Get key')>=0)G=b;" +
        "else if(tx==='Try again')T=b;}" +
        "function clk(b,name){if(b&&!b.__jnkClicked){b.__jnkClicked=true;try{if(window.AndroidJnkie)AndroidJnkie.log('click '+name);b.click();}catch(e){}}}" +
        "if(T){clk(T,'Try again');return;}" +
        "if(liked){clk(liked,'liked it');return;}" +
        "if(O){clk(O,'Open');return;}" +
        "if(G){clk(G,'Get key');return;}" +
        "},1500);" +
        "})();";

    private class JnkieBridge {
        @JavascriptInterface
        public void onKey(final String key) {
            runOnUiThread(() -> {
                appendLog("[jnkie] 已获取卡密：" + key);
                JnkieList.add(MainActivity.this, key);
                rebuildJnkieList();
                copyText(key);
                if (jnkieHolder != null) jnkieHolder.removeAllViews();
                toast("已获取卡密并复制：" + key);
            });
        }

        @JavascriptInterface
        public void log(String s) {
            appendLog("[jnkie] " + s);
        }
    }

    private void openJnkieDialog() {
        if (jnkieHolder == null) return;
        jnkieHolder.removeAllViews();
        WebView wv = new WebView(this);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.getSettings().setDomStorageEnabled(true);
        wv.getSettings().setDatabaseEnabled(true);
        wv.addJavascriptInterface(new JnkieBridge(), "AndroidJnkie");
        wv.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onConsoleMessage(String message, int lineNumber, String sourceID) {
                if (message == null) return;
                String m = message.length() > 200 ? message.substring(0, 200) : message;
                if (m.contains("object Object") || m.contains("HTMLDivElement") || m.contains("Access to image")) return;
                appendLog("[jnkie console] " + m);
            }
        });
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url == null) return true;
                if (url.startsWith("http://") || url.startsWith("https://")) return false;
                appendLog("[jnkie] 拦截协议跳转：" + url);
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                if (url == null) return;
                if (url.startsWith("https://jnkie.com")) {
                    jnkieLastUrl = url;
                    return;
                }
                if (url.startsWith("about:")) return;
                jnkieLastUrl = jnkieLastUrl == null ? "https://jnkie.com/overview/tikcet" : jnkieLastUrl;
                final String backTo = jnkieLastUrl;
                appendLog("[jnkie] 跳到外部页，5 秒后自动返回：" + url);
                view.postDelayed(() -> {
                    try {
                        if (view.canGoBack()) {
                            appendLog("[jnkie] 5秒到，goBack");
                            view.goBack();
                        } else {
                            appendLog("[jnkie] 5秒到，canGoBack=false，loadUrl 回 " + backTo);
                            view.loadUrl(backTo);
                        }
                    } catch (Exception e) {
                        appendLog("[jnkie] 返回异常：" + e);
                    }
                }, 5000);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(JNKIE_JS, null);
            }
        });
        wv.loadUrl("https://jnkie.com/overview/tikcet");
        jnkieHolder.addView(wv, new FrameLayout.LayoutParams(1, 1));
        toast("正在后台获取卡密，请稍候…");
        appendLog("[jnkie] 开始后台获取卡密");
        jnkieHolder.postDelayed(new Runnable() {
            int tick = 0;
            @Override
            public void run() {
                try {
                    if (jnkieHolder == null || jnkieHolder.getChildCount() == 0) return;
                    WebView w = (WebView) jnkieHolder.getChildAt(0);
                    w.evaluateJavascript(JNKIE_JS, null);
                    if (tick++ % 4 == 0) {
                        w.evaluateJavascript("(function(){return location.href})()",
                                value -> appendLog("[jnkie state] " + value));
                    }
                } catch (Exception ignore) {}
                try { jnkieHolder.postDelayed(this, 1500); } catch (Exception ignore) {}
            }
        }, 1500);
    }

    private void appendLog(String s) {
        try { android.util.Log.d("jnkie", s); } catch (Exception ignore) {}
        try {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(
                    new java.io.File(getFilesDir(), "jnkie.log"), true);
            fos.write((s + "\n").getBytes("UTF-8"));
            fos.close();
        } catch (Exception ignore) {}
        runOnUiThread(() -> {
            logLines.addLast(fmt.format(new Date()) + ' ' + s);
            while (logLines.size() > 200) logLines.removeFirst();
            logView.setText(TextUtils.join("\n", logLines));
        });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
