package com.auto.keysolver;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.ClipboardManager;
import android.content.ClipData;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Auto Key Solver: read HWID -> solve key -> write it back to Delta's cache.
 * Pure native Android APIs, no third-party dependencies.
 */
public class MainActivity extends Activity {

    private TextView statusView;
    private TextView validityView;
    private TextView logView;
    private LinearLayout userListBox;
    private Switch dailySwitch;
    private boolean solving = false;
    private boolean checking = false;
    private final ArrayDeque<String> logLines = new ArrayDeque<>();
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        rebuildUserList();
        refreshStatus();
        ensurePermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Self-heal: swiping the app away (force-stop) cancels all alarms on
        // some ROMs; re-arm the alarms every time the app is opened.
        if (Scheduler.automationEnabled(this)) {
            Scheduler.scheduleNextDaily(this);
        }
        refreshStatus();
    }

    // ------------------------------------------------------------------
    // UI (built in code, no layout XML)
    // ------------------------------------------------------------------

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("小白忍者自动续卡");
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setTextSize(13);
        statusView.setPadding(0, pad / 2, 0, 0);
        root.addView(statusView);

        validityView = new TextView(this);
        validityView.setTextSize(13);
        validityView.setPadding(0, pad / 4, 0, pad / 2);
        root.addView(validityView);

        dailySwitch = new Switch(this);
        dailySwitch.setText(dailyText());
        dailySwitch.setChecked(Scheduler.isDaily(this));
        dailySwitch.setOnCheckedChangeListener((b, on) -> {
            Scheduler.setDaily(this, on);
            toast(on ? "已开启每日自动续期" : "已关闭每日自动续期");
        });
        dailySwitch.setOnClickListener(v -> showTimePicker());
        root.addView(dailySwitch);

        Switch expirySwitch = new Switch(this);
        expirySwitch.setText("卡密到期时自动续期");
        expirySwitch.setChecked(Scheduler.isAutoExpiry(this));
        expirySwitch.setOnCheckedChangeListener((b, on) -> {
            Scheduler.setAutoExpiry(this, on);
            toast(on ? "已开启到期自动续期" : "已关闭到期自动续期");
        });
        root.addView(expirySwitch);

        Button solve = new Button(this);
        solve.setText("立即续期");
        solve.setOnClickListener(v -> startSolve());
        root.addView(solve, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button hwidBtn = new Button(this);
        hwidBtn.setText("手动设置 HWID");
        hwidBtn.setOnClickListener(v -> showManualHwidDialog());
        root.addView(hwidBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button groupBtn = new Button(this);
        groupBtn.setText("加群 977376529（重型钓鱼脚本）");
        groupBtn.setOnClickListener(v -> openGroupLink());
        root.addView(groupBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button addUserBtn = new Button(this);
        addUserBtn.setText("添加用户 HWID（多用户）");
        addUserBtn.setOnClickListener(v -> showAddUserDialog());
        root.addView(addUserBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button allUserBtn = new Button(this);
        allUserBtn.setText("全部续期（多用户列表）");
        allUserBtn.setOnClickListener(v -> startRefreshAllUsers());
        root.addView(allUserBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        userListBox = new LinearLayout(this);
        userListBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(userListBox);

        Button jnkieBtn = new Button(this);
        jnkieBtn.setText("重型钓鱼卡密（jnkie 自动获取）");
        jnkieBtn.setOnClickListener(v -> openJnkieDialog());
        root.addView(jnkieBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        logView = new TextView(this);
        logView.setTextSize(12);
        logView.setTextIsSelectable(true);
        ScrollView sc = new ScrollView(this);
        sc.addView(logView);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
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
        StringBuilder sb = new StringBuilder();
        boolean ok = hasStorage();
        sb.append("文件访问：").append(ok ? "已授权" : "未授权").append('\n');
        if (ok) {
            sb.append("电池优化：")
                    .append(((android.os.PowerManager) getSystemService(POWER_SERVICE))
                            .isIgnoringBatteryOptimizations(getPackageName())
                            ? "已忽略（续期更可靠）"
                            : "生效中（可能阻断续期，请允许忽略）").append('\n');
            String hwid = DeltaStore.extractHwid(this, null);
            if (hwid != null) {
                sb.append("HWID：").append(hwid)
                        .append(DeltaStore.manualHwid(this) != null ? "（手动）" : "")
                        .append('\n');
                try {
                    sb.append("identifier：").append(Solver.identifierFor(hwid)).append('\n');
                } catch (Exception ignore) {}
            } else {
                sb.append("未找到 HWID（请先启动一次 Delta 执行器）\n");
            }
            String key = DeltaStore.findExistingKey();
            if (key != null) sb.append("缓存卡密：").append(key).append('\n');
        }
        long t = KeyRunner.lastTime(this);
        if (t > 0) {
            sb.append("上次续期：")
                    .append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(t)))
                    .append("  (").append(KeyRunner.lastKey(this)).append(")");
            long ml = KeyRunner.keyMinutesLeft(this);
            long st = KeyRunner.keyStatusTime(this);
            if (ml >= 0 && st > 0) {
                // Ground truth: session status minutesLeft, adjusted to now
                long remainMin = ml - (System.currentTimeMillis() - st) / 60000L;
                long expiryAt = st + ml * 60000L;
                sb.append("\n卡密到期：")
                        .append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                .format(new Date(expiryAt)));
                if (remainMin > 0) {
                    sb.append(String.format(Locale.US, "（剩余 %d 小时 %02d 分）",
                            remainMin / 60, remainMin % 60));
                } else {
                    sb.append("（已过期）");
                }
            } else {
                // No ground truth yet: 24h estimate
                sb.append("\n预计到期：")
                        .append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                .format(new Date(t + 24L * 3600_000L)))
                        .append("（按 24 小时估算，实际以在线状态为准）");
            }
        }
        statusView.setText(sb.toString());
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
                // Session query failed (rate limited / offline) -> light whitelist check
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
                        // Store ground truth for offline display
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

    /**
     * Battery-optimization exemption: OEM battery managers freeze apps and drop
     * their alarms otherwise — the main practical killer of scheduled renewals.
     */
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
    // Solve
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
    // 多用户 HWID 列表
    // ------------------------------------------------------------------

    private void rebuildUserList() {
        if (userListBox == null) return;
        userListBox.removeAllViews();
        java.util.List<HwidList.Item> list = HwidList.load(this);
        if (list.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("（多用户列表为空：点「添加用户 HWID」）");
            tv.setTextSize(12);
            userListBox.addView(tv);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            final HwidList.Item it = list.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = new TextView(this);
            long rem = it.remainingNow();
            String st = it.key.isEmpty() ? "未续期" : ("卡密 " + it.key + "  剩余 " + (rem < 0 ? "未知" : (rem / 60) + "小时" + (rem % 60) + "分"));
            tv.setText((i + 1) + ". " + HwidList.shortHwid(it.hwid) + "\n" + st);
            tv.setTextSize(12);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);

            Button b = new Button(this);
            b.setText("续期");
            b.setOnClickListener(v -> startRefreshUser(idx));
            row.addView(b);

            Button del = new Button(this);
            del.setText("删");
            del.setOnClickListener(v -> {
                HwidList.removeAt(this, idx);
                rebuildUserList();
            });
            row.addView(del);
            userListBox.addView(row);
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
        "if(window.__jnkTimer)clearInterval(window.__jnkTimer);" +
        "window.__jnkTimer=setInterval(function(){" +
        "var bs=document.querySelectorAll('button');" +
        "for(var i=0;i<bs.length;i++){var b=bs[i];var tx=(b.textContent||'').trim();if(b.disabled)continue;" +
        "if((tx==='Open'||tx==='Get key')&&!b.__jnkClicked){b.__jnkClicked=true;try{b.click();}catch(e){}}}" +
        "},1500);" +
        "})();";

    private class JnkieBridge {
        @JavascriptInterface
        public void onKey(final String key) {
            runOnUiThread(() -> {
                appendLog("[jnkie] 已获取卡密：" + key);
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("jnkie", key));
                } catch (Exception ignore) {}
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("重型钓鱼卡密（已复制）")
                        .setMessage(key)
                        .setPositiveButton("好", null)
                        .show();
            });
        }

        @JavascriptInterface
        public void log(String s) {
            appendLog("[jnkie] " + s);
        }
    }

    private void openJnkieDialog() {
        WebView wv = new WebView(this);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.getSettings().setDomStorageEnabled(true);
        wv.getSettings().setDatabaseEnabled(true);
        wv.addJavascriptInterface(new JnkieBridge(), "AndroidJnkie");
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(JNKIE_JS, null);
            }
        });
        wv.loadUrl("https://jnkie.com/overview/tikcet");
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("重型钓鱼卡密（jnkie）")
                .setView(wv)
                .setNegativeButton("关闭", null)
                .create();
        dlg.show();
        try {
            android.view.WindowManager.LayoutParams lp = dlg.getWindow().getAttributes();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = (int) (getResources().getDisplayMetrics().heightPixels * 0.78);
            dlg.getWindow().setAttributes(lp);
        } catch (Exception ignore) {}
    }


    private void appendLog(String s) {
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
