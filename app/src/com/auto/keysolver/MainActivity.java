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
    private ScrollView adminScroll;
    private TextView navAdmin;
    private LinearLayout adminListBox;
    private int adminPage = 1;
    static final boolean AUTHOR_BUILD = true;   // 作者版 = true；普通版 = false
    private static final String ADMIN_TOKEN = "[ADMIN_TOKEN]";
    private static final String WHITELIST_URL = "https://raw.githubusercontent.com/by10080/Key/main/whitelist.json";
    private static final String GH_TOKEN = "[GH_TOKEN]";
    private LinearLayout whiteListBox;
    private LinearLayout blackListBox;
    private LinearLayout wlViewBox;
    private LinearLayout blViewBox;
    private boolean banDlgShowing = false;
    private boolean bannedNow = false;
    private TextView userLine;
    private TextView usEmailTv, usRobloxTv;
    private LinearLayout loginPanel, navBar;
    private FrameLayout mainWrap;
    private EditText loginEmailEt, loginCodeEt, loginRobloxEt;
    private static long ghBlockedUntil = 0;
    private static android.content.Context appCtx = null;
    private static long jnkieChallengeReloadAt = 0;
    private static long jnkieChallengeSince = 0;
    private WebView jnkieWeb;
    private AlertDialog challengeDlg;
    private final android.os.Handler cdHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private int cdLeft = 0;
    private TextView jnkieCdTv;
    private static String annEtag = null;
    private static org.json.JSONObject annCache = null;
    private boolean annDlgShowing = false;
    private EditText annEt;
    private TextView wlTitle, blTitle, wlReadTitle;
    private int wlCount = 0, blCount = 0;
    private boolean wlOpen = false, blOpen = false, wlReadOpen = false;
    private final android.os.Handler wlPoll = new android.os.Handler(android.os.Looper.getMainLooper());
    private static String wlEtag = null;
    private static org.json.JSONObject wlJsonCache = null;
    private static final String SMTP_HOST = "smtp.qq.com";
    private static final String SMTP_USER = "[SMTP_USER]";   // 发件 QQ 邮箱（需要你填）
    private static final String SMTP_AUTH = "[SMTP_AUTH]";   // QQ 邮箱 SMTP 授权码（需要你填）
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
        appCtx = getApplicationContext();
        buildUi();
        rebuildUserList();
        rebuildJnkieList();
        refreshStatus();
        ensurePermissions();
        if (!AUTHOR_BUILD) {
            loadWhitelistReadonly();
            startWhitelistPolling();
            if (!getSharedPreferences("state", MODE_PRIVATE).getBoolean("logged_in", false)) {
                showLoginPanel();
                showLoginAnnouncement();
            }
        }
    }

    // ------------------------- 远程公告（announce.json） -------------------------

    // ===================== 米验 V2（UpdateV2） =====================
    private static final String MY_KEY_ID = "df3e80a79c740dea675c0072e0876a18";
    private static final String MY_API_KEY = "[MY_API_KEY]";
    private static final String MY_PUB = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAwgFI07iaKp3LCSxjXuuhFHh2+0Ze5O/V98stOa6kEpgWn5O58llEi3zqr2QJnVfZEke1eMO020Lf+DnFNfMSHJMKi1W5j2RG16a9ma9zC+qKSqYpKiDsaqcN1dJ6xRLu6eHmflWWNqx6v4lwQ5hnIsbcJuoKE0sGItmQ9XBkaiskOiaG7UXUyaCJHhVXSAW8F4zGmPDQ9uvozKE64Wm+OjfirSoQaVhJAMTkJ5NGrF1Jgzv8EV+gKlsRCKoqq8eMcEBwlb0DGKw5llNybSR5qqKrnKmlFb/q94Q/I0NJwBtpg3Dn5jmnCM9mIJ0wEU2PYg81SdRGujZylx9/2XDBeQIDAQAB";
    private static final String MY_UPDATE_URL = "https://my.b6w.cn/api/UpdateV2.php";

    private static String miyanNonce() {
        byte[] b = new byte[16];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private static org.json.JSONObject miyanUpdate() {
        try {
            byte[] aesKey = new byte[32];
            byte[] iv = new byte[16];
            java.security.SecureRandom rnd = new java.security.SecureRandom();
            rnd.nextBytes(aesKey);
            rnd.nextBytes(iv);

            org.json.JSONObject body = new org.json.JSONObject();
            body.put("action", "update");
            body.put("api_key", MY_API_KEY);
            body.put("timestamp", System.currentTimeMillis() / 1000L);
            body.put("nonce", miyanNonce());
            body.put("version", "1.0.0");

            byte[] pubDer = android.util.Base64.decode(MY_PUB, android.util.Base64.DEFAULT);
            java.security.PublicKey pk = java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(pubDer));
            javax.crypto.Cipher c1 = javax.crypto.Cipher.getInstance("RSA/ECB/PKCS1Padding");
            c1.init(javax.crypto.Cipher.ENCRYPT_MODE, pk);
            String encKey = android.util.Base64.encodeToString(c1.doFinal(aesKey), android.util.Base64.NO_WRAP);

            javax.crypto.Cipher c2 = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
            c2.init(javax.crypto.Cipher.ENCRYPT_MODE,
                    new javax.crypto.spec.SecretKeySpec(aesKey, "AES"),
                    new javax.crypto.spec.IvParameterSpec(iv));
            String encData = android.util.Base64.encodeToString(
                    c2.doFinal(body.toString().getBytes("UTF-8")), android.util.Base64.NO_WRAP);

            String form = "key_id=" + MY_KEY_ID
                    + "&action=update"
                    + "&iv=" + java.net.URLEncoder.encode(
                            android.util.Base64.encodeToString(iv, android.util.Base64.NO_WRAP), "UTF-8")
                    + "&encrypted_key=" + java.net.URLEncoder.encode(encKey, "UTF-8")
                    + "&encrypted_data=" + java.net.URLEncoder.encode(encData, "UTF-8");

            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                    new java.net.URL(MY_UPDATE_URL).openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.getOutputStream().write(form.getBytes("UTF-8"));
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            if (in != null) in.close();
            String resp = new String(bo.toByteArray(), "UTF-8");
            if (code >= 400) return null;
            org.json.JSONObject ro = new org.json.JSONObject(resp);
            if (!ro.optBoolean("encrypted", false)) return ro;
            String dB64 = ro.optString("data", "").replace("\\/", "/");
            String ivB64 = ro.optString("iv", "").replace("\\/", "/");
            javax.crypto.Cipher c3 = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
            c3.init(javax.crypto.Cipher.DECRYPT_MODE,
                    new javax.crypto.spec.SecretKeySpec(aesKey, "AES"),
                    new javax.crypto.spec.IvParameterSpec(
                            android.util.Base64.decode(ivB64, android.util.Base64.DEFAULT)));
            String plain = new String(c3.doFinal(
                    android.util.Base64.decode(dB64, android.util.Base64.DEFAULT)), "UTF-8");
            return new org.json.JSONObject(plain);
        } catch (Exception e) {
            return null;
        }
    }

    private static org.json.JSONObject fetchAnnounceJson() {
        try {
            if (annEtag == null && appCtx != null) {
                android.content.SharedPreferences sp = appCtx.getSharedPreferences("state", android.content.Context.MODE_PRIVATE);
                annEtag = sp.getString("ann_etag", null);
                String jj = sp.getString("ann_json", null);
                if (jj != null) annCache = new org.json.JSONObject(jj);
            }
            if (System.currentTimeMillis() < ghBlockedUntil)
                return annCache != null ? annCache : new org.json.JSONObject();
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                    "https://api.github.com/repos/by10080/Key/contents/announce.json").openConnection();
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "xs-app");
            if (!GH_TOKEN.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + GH_TOKEN);
            if (annEtag != null) c.setRequestProperty("If-None-Match", annEtag);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            int code = c.getResponseCode();
            if (code == 304 && annCache != null) return annCache;
            if (code == 403 || code == 429) {
                String rst = c.getHeaderField("X-RateLimit-Reset");
                long tt = 0;
                try { tt = Long.parseLong(rst) * 1000L; } catch (Exception ignore) {}
                ghBlockedUntil = tt > System.currentTimeMillis() ? tt : System.currentTimeMillis() + 60000;
                return annCache != null ? annCache : new org.json.JSONObject();
            }
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            if (in != null) in.close();
            if (code >= 400) return annCache != null ? annCache : new org.json.JSONObject();
            String et = c.getHeaderField("ETag");
            if (et != null) annEtag = et;
            org.json.JSONObject meta = new org.json.JSONObject(new String(bo.toByteArray(), "UTF-8"));
            String b64 = meta.optString("content", "").replace("\n", "").replace("\r", "");
            String raw = new String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT), "UTF-8");
            org.json.JSONObject out = new org.json.JSONObject(raw);
            annCache = out;
            if (appCtx != null) {
                android.content.SharedPreferences.Editor ed = appCtx.getSharedPreferences("state", android.content.Context.MODE_PRIVATE).edit();
                if (annEtag != null) ed.putString("ann_etag", annEtag);
                ed.putString("ann_json", out.toString());
                ed.apply();
            }
            return out;
        } catch (Exception e) {
            return annCache != null ? annCache : new org.json.JSONObject();
        }
    }

    private void checkAnnouncement() {
        new Thread(() -> {
            org.json.JSONObject j = fetchAnnounceJson();
            final String text = j.optString("text", "").trim();
            final long id = j.optLong("id", 0);
            if (text.isEmpty()) return;
            long seen = getSharedPreferences("state", MODE_PRIVATE).getLong("announce_seen", -1);
            if (seen == id) return;
            runOnUiThread(() -> showAnnouncementDialog(text, id));
        }, "ann").start();
    }

    private void showAnnouncementDialog(final String text, final long id) {
        if (annDlgShowing || isFinishing()) return;
        annDlgShowing = true;
        new AlertDialog.Builder(this)
                .setTitle("公告")
                .setMessage(text)
                .setCancelable(false)
                .setPositiveButton("我知道了", (d, w) -> {
                    annDlgShowing = false;
                    getSharedPreferences("state", MODE_PRIVATE).edit().putLong("announce_seen", id).apply();
                })
                .show();
    }

    private void putRepoFileRetry(String path, String jsonText, String message) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                String content = android.util.Base64.encodeToString(jsonText.getBytes("UTF-8"), android.util.Base64.NO_WRAP);
                String sha = null;
                try {
                    String cur = ghGet("https://api.github.com/repos/by10080/Key/contents/" + path);
                    sha = new org.json.JSONObject(cur).optString("sha", null);
                } catch (Exception ignore) {}
                org.json.JSONObject put = new org.json.JSONObject();
                put.put("message", message);
                put.put("content", content);
                put.put("branch", "main");
                if (sha != null && !sha.isEmpty()) put.put("sha", sha);
                java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                        new java.net.URL("https://api.github.com/repos/by10080/Key/contents/" + path).openConnection();
                c.setRequestMethod("PUT");
                c.setRequestProperty("Authorization", "Bearer " + GH_TOKEN);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                c.getOutputStream().write(put.toString().getBytes("UTF-8"));
                int code = c.getResponseCode();
                if (code < 400) { annEtag = null; wlEtag = null; return; }
                last = new Exception("GitHub HTTP " + code);
                if (code != 409 && code != 422) break;
                Thread.sleep(600 + attempt * 400);
            } catch (Exception e) {
                last = e;
                try { Thread.sleep(400); } catch (Exception ignore) {}
            }
        }
        throw (last != null ? last : new Exception("put failed"));
    }

    private void putRepoFile(String path, String jsonText, String message) throws Exception {
        putRepoFileRetry(path, jsonText, message);
    }

    private void publishAnnouncement(final String text) {
        if (text == null || text.isEmpty()) { toast("公告内容不能为空"); return; }
        new Thread(() -> {
            try {
                org.json.JSONObject body = new org.json.JSONObject();
                body.put("text", text);
                body.put("id", System.currentTimeMillis());
                putRepoFile("announce.json", body.toString(), "发布远程公告");
                runOnUiThread(() -> toast("公告已发布，普通版会自动弹窗"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("发布失败：" + e.getMessage()));
            }
        }, "ann-pub").start();
    }

    private void clearAnnouncement() {
        new Thread(() -> {
            try {
                org.json.JSONObject body = new org.json.JSONObject();
                body.put("text", "");
                body.put("id", System.currentTimeMillis());
                putRepoFile("announce.json", body.toString(), "清空远程公告");
                runOnUiThread(() -> toast("公告已清空"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("清空失败：" + e.getMessage()));
            }
        }, "ann-clr").start();
    }

    private void startWhitelistPolling() {
        wlPoll.postDelayed(new Runnable() {
            @Override
            public void run() {
                loadWhitelistReadonly();
                checkAnnouncement();
                wlPoll.postDelayed(this, 60000);
            }
        }, 4000);
    }

    @Override
    protected void onDestroy() {
        wlPoll.removeCallbacksAndMessages(null);
        super.onDestroy();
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
        mainWrap = wrap;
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
        if (!AUTHOR_BUILD) {
            userLine = label("", 12, 0xFF7A7488);
            ov.addView(userLine);
        }

        // ---- 状态卡 ----
        LinearLayout cardStatus = new LinearLayout(this);
        cardStatus.setOrientation(LinearLayout.HORIZONTAL);
        cardStatus.setBackground(bg(0xFFDFF3E3, 24));
        cardStatus.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        c1.topMargin = dp(16);
        ov.addView(cardStatus, c1);
        if (!AUTHOR_BUILD) cardStatus.setVisibility(View.GONE);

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
        if (!AUTHOR_BUILD) row.setVisibility(View.GONE);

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
        jnkieCdTv = label("", 13, 0xFF4B3FA8);
        jnkieCdTv.setVisibility(View.GONE);
        ov.addView(jnkieCdTv);

        if (!AUTHOR_BUILD) {
            ov.addView(sectionHeader("白名单用户 / 黑名单用户"));
            LinearLayout wlRow = new LinearLayout(this);
            wlRow.setOrientation(LinearLayout.HORIZONTAL);
            ov.addView(wlRow);
            wlViewBox = new LinearLayout(this);
            wlViewBox.setOrientation(LinearLayout.VERTICAL);
            wlRow.addView(wlViewBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            blViewBox = new LinearLayout(this);
            blViewBox.setOrientation(LinearLayout.VERTICAL);
            wlRow.addView(blViewBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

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

        if (!AUTHOR_BUILD) {
            cfg.addView(sectionHeader("用户设置"));
            usEmailTv = label("", 13, 0xFF141318);
            usRobloxTv = label("", 13, 0xFF141318);
            cfg.addView(usEmailTv);
            cfg.addView(usRobloxTv);
            final EditText rbEdit = new EditText(this);
            rbEdit.setSingleLine(true);
            rbEdit.setHint("Roblox 用户名（可选）");
            cfg.addView(rbEdit);
            addAction(cfg, "保存 Roblox 用户名", 0xFFF1EDFF, 0xFF4B3FA8, v -> {
                String n = rbEdit.getText().toString().trim().replace("@", "");
                if (n.isEmpty()) { toast("请输入 Roblox 用户名"); return; }
                getSharedPreferences("state", MODE_PRIVATE).edit().putString("roblox_user", n).apply();
                resolveRoblox(n);
                toast("已保存，正在解析 Roblox 名字…");
            });
            addAction(cfg, "退出登录", 0xFFFFEDEA, 0xFFB3261E, v -> {
                getSharedPreferences("state", MODE_PRIVATE).edit().putBoolean("logged_in", false).apply();
                showLoginPanel();
            });
        }

        cfg.addView(sectionHeader("操作"));
        addAction(cfg, "立即续期", 0xFF4B3FA8, 0xFFFFFFFF, v -> startSolve());
        addAction(cfg, "手动设置 HWID", 0xFFF1EDFF, 0xFF4B3FA8, v -> showManualHwidDialog());
        addAction(cfg, "添加用户 HWID（多用户）", 0xFFF1EDFF, 0xFF4B3FA8, v -> showAddUserDialog());
        addAction(cfg, "全部续期（多用户列表）", 0xFFF1EDFF, 0xFF4B3FA8, v -> startRefreshAllUsers());
        addAction(cfg, "加群 977376529（重型钓鱼脚本）", 0xFFF1EDFF, 0xFF4B3FA8, v -> openGroupLink());
        addAction(cfg, "重型钓鱼卡密（JNKIE 自动获取）", 0xFFF1EDFF, 0xFF4B3FA8, v -> openJnkieDialog());

        // ===================== 作者后台 =====================
        adminScroll = new ScrollView(this);
        adminScroll.setVisibility(View.GONE);
        wrap.addView(adminScroll);
        LinearLayout adm = new LinearLayout(this);
        adm.setOrientation(LinearLayout.VERTICAL);
        adm.setPadding(dp(18), dp(20), dp(18), dp(24));
        adminScroll.addView(adm);
        TextView admTitle = label("作者后台（JNKIE）", 24, 0xFF141318);
        admTitle.setTypeface(Typeface.DEFAULT_BOLD);
        adm.addView(admTitle);
        adm.addView(label("查看卡密创建时间 / 使用人 / 删除卡密", 12, 0xFF7A7488));
        if (AUTHOR_BUILD) {
            TextView annTitle = label("远程公告（普通版打开会自动弹窗显示）", 14, 0xFF5B5B66);
            LinearLayout.LayoutParams anlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            anlp.topMargin = dp(16);
            adm.addView(annTitle, anlp);
            annEt = new EditText(this);
            annEt.setHint("输入公告内容…");
            annEt.setMinLines(2);
            adm.addView(annEt);
            Button annPub = cardButton("发布公告", 0xFF4B3FA8, 0xFFFFFFFF);
            annPub.setOnClickListener(v -> publishAnnouncement(annEt.getText().toString().trim()));
            adm.addView(annPub);
            Button annClr = cardButton("清空公告", 0xFFF1EDFF, 0xFF4B3FA8);
            annClr.setOnClickListener(v -> clearAnnouncement());
            adm.addView(annClr);
        }
        wlTitle = label("白名单用户（0）▼ 点此展开", 14, 0xFF5B5B66);
        wlTitle.setOnClickListener(v -> {
            wlOpen = !wlOpen;
            whiteListBox.setVisibility(wlOpen ? View.VISIBLE : View.GONE);
            wlTitle.setText("白名单用户（" + wlCount + "）" + (wlOpen ? "▲" : "▼") + " 点此展开");
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(18);
        adm.addView(wlTitle, wlp);
        LinearLayout wlRow = new LinearLayout(this);
        wlRow.setOrientation(LinearLayout.HORIZONTAL);
        adm.addView(wlRow);
        final EditText wlInput = new EditText(this);
        wlInput.setSingleLine(false);
        wlInput.setMinLines(3);
        wlInput.setHint("每行一个：Roblox 用户名 / QQ 邮箱（可批量粘贴）");
        wlRow.addView(wlInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button wlAddBtn = cardButton("批量添加", 0xFF4B3FA8, 0xFFFFFFFF);
        wlAddBtn.setOnClickListener(v -> addWhitelistBatch(wlInput.getText().toString()));
        wlRow.addView(wlAddBtn);
        Button wlImportBtn = cardButton("导入TXT", 0xFFF1EDFF, 0xFF4B3FA8);
        wlImportBtn.setOnClickListener(v -> pickWhitelistFile());
        wlRow.addView(wlImportBtn);
        whiteListBox = new LinearLayout(this);
        whiteListBox.setOrientation(LinearLayout.VERTICAL);
        whiteListBox.setVisibility(View.GONE);
        adm.addView(whiteListBox);

        blTitle = label("黑名单（0）▼ 点此展开", 14, 0xFF5B5B66);
        blTitle.setOnClickListener(v -> {
            blOpen = !blOpen;
            blackListBox.setVisibility(blOpen ? View.VISIBLE : View.GONE);
            blTitle.setText("黑名单（" + blCount + "）" + (blOpen ? "▲" : "▼") + " 点此展开");
        });
        LinearLayout.LayoutParams blpm = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blpm.topMargin = dp(18);
        adm.addView(blTitle, blpm);
        LinearLayout blRow = new LinearLayout(this);
        blRow.setOrientation(LinearLayout.HORIZONTAL);
        adm.addView(blRow);
        final EditText blInput = new EditText(this);
        blInput.setSingleLine(true);
        blInput.setHint("QQ邮箱 / Roblox 用户名 / HWID");
        blRow.addView(blInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button blAddBtn = cardButton("拉黑", 0xFFFFEDEA, 0xFFB3261E);
        blAddBtn.setOnClickListener(v -> addBlacklist(blInput.getText().toString().trim()));
        blRow.addView(blAddBtn);
        blackListBox = new LinearLayout(this);
        blackListBox.setOrientation(LinearLayout.VERTICAL);
        blackListBox.setVisibility(View.GONE);
        adm.addView(blackListBox);
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        adm.addView(searchRow);
        final EditText adminSearch = new EditText(this);
        adminSearch.setSingleLine(true);
        adminSearch.setHint("搜索：用户名 / 卡密 / HWID / Discord ID");
        searchRow.addView(adminSearch, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button searchBtn = cardButton("搜索", 0xFF4B3FA8, 0xFFFFFFFF);
        searchBtn.setOnClickListener(v -> adminSearchKeys(adminSearch.getText().toString().trim()));
        searchRow.addView(searchBtn);

        Button createKeyBtn = cardButton("＋ 创建卡密", 0xFFF1EDFF, 0xFF4B3FA8);
        createKeyBtn.setOnClickListener(v -> showCreateKeyDialog());
        adm.addView(createKeyBtn);
        Button refreshAdmin = cardButton("刷新卡密列表", 0xFF4B3FA8, 0xFFFFFFFF);
        refreshAdmin.setOnClickListener(v -> loadAdminKeys(adminPage));
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = dp(12);
        adm.addView(refreshAdmin, arp);
        LinearLayout pageRow = new LinearLayout(this);
        pageRow.setOrientation(LinearLayout.HORIZONTAL);
        adm.addView(pageRow);
        Button prevBtn = cardButton("上一页", 0xFFF1EDFF, 0xFF4B3FA8);
        prevBtn.setOnClickListener(v -> { if (adminPage > 1) { adminPage--; loadAdminKeys(adminPage); } });
        pageRow.addView(prevBtn);
        Button nextBtn = cardButton("下一页", 0xFFF1EDFF, 0xFF4B3FA8);
        nextBtn.setOnClickListener(v -> { adminPage++; loadAdminKeys(adminPage); });
        pageRow.addView(nextBtn);
        adminListBox = new LinearLayout(this);
        adminListBox.setOrientation(LinearLayout.VERTICAL);
        adm.addView(adminListBox);


        // ===================== 底部导航 =====================
        LinearLayout nav = new LinearLayout(this);
        navBar = nav;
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

        navOverview.setOnClickListener(v -> showPanel(0));
        navConfig.setOnClickListener(v -> showPanel(1));
        navAdmin = label("管理员", 14, 0xFF7A7488);
        navAdmin.setGravity(Gravity.CENTER);
        navAdmin.setPadding(dp(8), dp(12), dp(8), dp(12));
        navAdmin.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (AUTHOR_BUILD) {
            nav.addView(navAdmin);
            navAdmin.setOnClickListener(v -> { showPanel(2); loadAdminKeys(adminPage); loadWhitelist(); });
        }

        jnkieHolder = new FrameLayout(this);
        jnkieHolder.setLayoutParams(new LinearLayout.LayoutParams(1, 1));
        jnkieHolder.setAlpha(0f);
        rootV.addView(jnkieHolder);

        setContentView(rootV);
        showPanel(0);

        // ===================== 全屏登录页（普通版） =====================
        if (!AUTHOR_BUILD) {
            loginPanel = new LinearLayout(this);
            loginPanel.setOrientation(LinearLayout.VERTICAL);
            loginPanel.setPadding(dp(18), dp(24), dp(18), dp(20));
            loginPanel.setVisibility(View.GONE);
            rootV.addView(loginPanel, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            TextView lt = label("小白忍者自动续卡", 26, 0xFF141318);
            lt.setTypeface(Typeface.DEFAULT_BOLD);
            loginPanel.addView(lt);
            loginPanel.addView(label("QQ 邮箱验证码登录", 12, 0xFF7A7488));

            LinearLayout lcard = new LinearLayout(this);
            lcard.setOrientation(LinearLayout.VERTICAL);
            lcard.setBackground(bg(0xFFFFFFFF, 24));
            lcard.setPadding(dp(18), dp(16), dp(18), dp(16));
            LinearLayout.LayoutParams lclp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lclp.topMargin = dp(16);
            loginPanel.addView(lcard, lclp);

            loginEmailEt = new EditText(this);
            loginEmailEt.setSingleLine(true);
            loginEmailEt.setHint("QQ 邮箱，例如 12345@qq.com");
            lcard.addView(loginEmailEt);

            loginCodeEt = new EditText(this);
            loginCodeEt.setSingleLine(true);
            loginCodeEt.setHint("邮件里的 6 位验证码");
            loginCodeEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            lcard.addView(loginCodeEt);

            loginRobloxEt = new EditText(this);
            loginRobloxEt.setSingleLine(true);
            loginRobloxEt.setHint("Roblox 用户名（可选）");
            lcard.addView(loginRobloxEt);

            Button sendCodeBtn = cardButton("发送验证码", 0xFFF1EDFF, 0xFF4B3FA8);
            sendCodeBtn.setOnClickListener(v -> doSendLoginCode());
            lcard.addView(sendCodeBtn);

            Button doLoginBtn = cardButton("登录", 0xFF4B3FA8, 0xFFFFFFFF);
            doLoginBtn.setOnClickListener(v -> doLogin());
            lcard.addView(doLoginBtn);

            Button groupBtn = cardButton("加群 977376529（重型钓鱼脚本）", 0xFFF1EDFF, 0xFF4B3FA8);
            groupBtn.setOnClickListener(v -> openGroupLink());
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            glp.topMargin = dp(14);
            loginPanel.addView(groupBtn, glp);

            int vid = getResources().getIdentifier("jnkie_intro", "raw", getPackageName());
            if (vid != 0) {
                android.widget.VideoView vv = new android.widget.VideoView(this);
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
                vlp.topMargin = dp(14);
                loginPanel.addView(vv, vlp);
                vv.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + vid));
                vv.setOnPreparedListener(mp -> { mp.setLooping(true); vv.start(); });
            }
        }
    }

    private void showLoginAnnouncement() {
        new AlertDialog.Builder(this)
                .setTitle("公告")
                .setMessage("不会使用点下面加群，并承诺不随便透露别人的信息还有自己的信息")
                .setPositiveButton("我知道了", null)
                .setNeutralButton("加群 977376529", (d, w) -> openGroupLink())
                .show();
    }

    private void showLoginPanel() {
        if (loginPanel == null) return;
        if (mainWrap != null) mainWrap.setVisibility(View.GONE);
        if (navBar != null) navBar.setVisibility(View.GONE);
        loginPanel.setVisibility(View.VISIBLE);
    }

    private void hideLoginPanel() {
        if (loginPanel == null) return;
        loginPanel.setVisibility(View.GONE);
        if (mainWrap != null) mainWrap.setVisibility(View.VISIBLE);
        if (navBar != null) navBar.setVisibility(View.VISIBLE);
    }

    private void doSendLoginCode() {
        final String em = loginEmailEt.getText().toString().trim();
        if (!em.contains("@")) { toast("请输入正确的邮箱"); return; }
        new Thread(() -> {
            if (SMTP_USER.isEmpty() || SMTP_AUTH.isEmpty()) {
                runOnUiThread(() -> toast("发件邮箱未配置"));
                return;
            }
            if (emailBlacklisted(em)) {
                runOnUiThread(() -> toast("你已被拉黑"));
                return;
            }
            String c = String.valueOf(100000 + new java.util.Random().nextInt(900000));
            boolean ok = smtpSendMail(em, "小白忍者自动续卡 登录验证码", "你的登录验证码是：" + c + "（5 分钟内有效）");
            if (ok) {
                getSharedPreferences("state", MODE_PRIVATE).edit()
                        .putString("login_email", em)
                        .putString("login_code", c)
                        .putLong("login_code_time", System.currentTimeMillis())
                        .apply();
                runOnUiThread(() -> toast("验证码已发送"));
            } else {
                runOnUiThread(() -> toast("发送失败，请检查邮箱"));
            }
        }, "mail").start();
    }

    private void doLogin() {
        final android.content.SharedPreferences p = getSharedPreferences("state", MODE_PRIVATE);
        final String em = loginEmailEt.getText().toString().trim();
        final String c = loginCodeEt.getText().toString().trim();
        long t = p.getLong("login_code_time", 0);
        if (!em.contains("@")) { toast("请输入正确的邮箱"); return; }
        String savedCode = p.getString("login_code", "");
        if (savedCode.isEmpty()) { toast("请先点「发送验证码」"); return; }
        if (c.isEmpty()) { toast("请输入邮件里的验证码"); return; }
        if (!c.equals(savedCode)) { toast("验证码错误"); return; }
        if (System.currentTimeMillis() - t > 300000) { toast("验证码已过期，请重新发送"); return; }
        new Thread(() -> {
            boolean blocked = emailBlacklisted(em);
            runOnUiThread(() -> {
                if (blocked) { toast("你已被拉黑"); return; }
                String rbName = loginRobloxEt.getText().toString().trim().replace("@", "");
                p.edit().putString("login_email", em)
                        .putString("roblox_user", rbName)
                        .putBoolean("logged_in", true).apply();
                hideLoginPanel();
                toast("登录成功");
                if (!rbName.isEmpty()) resolveRoblox(rbName);
                loadWhitelistReadonly();
            });
        }, "mail-verify").start();
    }

    private void addAction(LinearLayout parent, String text, int bgColor, int textColor, View.OnClickListener l) {
        Button b = cardButton(text, bgColor, textColor);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        parent.addView(b, lp);
    }

    private void showPanel(int mode) {
        if (overviewScroll == null) return;
        overviewScroll.setVisibility(mode == 0 ? View.VISIBLE : View.GONE);
        configScroll.setVisibility(mode == 1 ? View.VISIBLE : View.GONE);
        adminScroll.setVisibility(mode == 2 && AUTHOR_BUILD ? View.VISIBLE : View.GONE);
        navOverview.setBackground(mode == 0 ? bg(0xFFE9E4FF, 20) : null);
        navConfig.setBackground(mode == 1 ? bg(0xFFE9E4FF, 20) : null);
        if (navAdmin != null) navAdmin.setBackground(mode == 2 ? bg(0xFFE9E4FF, 20) : null);
        navOverview.setTextColor(mode == 0 ? 0xFF141318 : 0xFF7A7488);
        navConfig.setTextColor(mode == 1 ? 0xFF141318 : 0xFF7A7488);
        if (navAdmin != null) navAdmin.setTextColor(mode == 2 ? 0xFF141318 : 0xFF7A7488);
    }

    // ------------------------------------------------------------------
    // 作者后台：管理员 API（api/v2/keys）
    // ------------------------------------------------------------------

    private void loadAdminKeys(final int page) {
        toast("正在加载卡密…");
        new Thread(() -> {
            try {
                String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&page=" + page, null);
                final org.json.JSONObject j = new org.json.JSONObject(out);
                final org.json.JSONArray arr = j.optJSONArray("keys");
                final org.json.JSONObject pg = j.optJSONObject("pagination");
                disableBlacklisted(arr);
                runOnUiThread(() -> renderAdminKeys(arr, pg));
            } catch (Exception e) {
                runOnUiThread(() -> toast("加载失败：" + e.getMessage()));
            }
        }, "admin-keys").start();
    }

    private void disableBlacklisted(org.json.JSONArray arr) {
        if (arr == null) return;
        org.json.JSONArray bl = null;
        try {
            String wl = fetchWhitelistJson().toString();
            bl = new org.json.JSONObject(wl).optJSONArray("blacklist");
        } catch (Exception ignore) {}
        if (bl == null) return;
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject k = arr.optJSONObject(i);
            if (k == null || k.optBoolean("is_invalidated", false)) continue;
            if (blacklistHit(k, bl)) {
                try {
                    adminHttp("PUT", "https://api.jnkie.com/api/v2/keys/" + k.optLong("id"),
                            "{\"is_invalidated\":true}");
                    try { k.put("is_invalidated", true); } catch (Exception ignore) {}
                } catch (Exception ignore) {}
            }
        }
    }

    private static boolean blacklistHit(org.json.JSONObject k, org.json.JSONArray bl) {
        String un = js(k, "roblox_username").toLowerCase();
        String dg = js(k, "discord_id");
        org.json.JSONArray hw = k.optJSONArray("hwids");
        for (int j = 0; j < bl.length(); j++) {
            String b = bl.optString(j, "").trim().toLowerCase();
            if (b.isEmpty()) continue;
            if (!un.isEmpty() && un.equals(b)) return true;
            if (!dg.isEmpty() && dg.equals(b)) return true;
            if (hw != null) for (int i = 0; i < hw.length(); i++) {
                org.json.JSONObject h = hw.optJSONObject(i);
                if (h != null && js(h, "hwid").toLowerCase().equals(b)) return true;
            }
        }
        return false;
    }

    private String adminHttp(String method, String url, String body) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setRequestMethod(method);
        c.setRequestProperty("Authorization", "Bearer " + ADMIN_TOKEN);
        c.setRequestProperty("Accept", "application/json");
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.getOutputStream().write(body.getBytes("UTF-8"));
        }
        int code = c.getResponseCode();
        java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        if (in != null) in.close();
        String resp = new String(bo.toByteArray(), "UTF-8");
        if (code >= 400) throw new Exception("HTTP " + code + " " + resp);
        return resp;
    }

    private static String js(org.json.JSONObject o, String k) {
        if (o == null || o.isNull(k)) return "";
        String v = o.optString(k, "");
        return "null".equals(v) ? "" : v;
    }

    private static long parseIso(String s) {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            return f.parse(s.substring(0, 19)).getTime();
        } catch (Exception e) { return 0; }
    }

    private static String ago(long t) {
        if (t <= 0) return "";
        long m = (System.currentTimeMillis() - t) / 60000;
        if (m < 1) return "刚刚";
        if (m < 60) return m + " 分钟前";
        long h = m / 60;
        if (h < 48) return h + " 小时前";
        return (h / 24) + " 天前";
    }

    private void renderAdminKeys(org.json.JSONArray arr, org.json.JSONObject pg) {
        adminListBox.removeAllViews();
        if (pg != null) {
            adminListBox.addView(label("共 " + pg.optInt("total") + " 条 · 第 " + pg.optInt("page")
                    + " / " + pg.optInt("totalPages") + " 页", 11, 0xFF7A7488));
        }
        if (arr == null || arr.length() == 0) {
            adminListBox.addView(label("没有卡密", 12, 0xFF8A8496));
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            final org.json.JSONObject k = arr.optJSONObject(i);
            if (k == null) continue;
            final long kid = k.optLong("id");
            final String kv = k.optString("key_value", "");
            LinearLayout card = card();
            adminListBox.addView(card);

            boolean used = !js(k, "used_at").isEmpty();
            boolean invalid = k.optBoolean("is_invalidated", false);
            long usedT = parseIso(js(k, "used_at"));
            long expT = parseIso(js(k, "expires_at"));
            String exec = js(k, "executor_name");
            if (exec.isEmpty()) {
                org.json.JSONArray hw = k.optJSONArray("hwids");
                if (hw != null) for (int j = 0; j < hw.length() && exec.isEmpty(); j++) {
                    org.json.JSONObject h = hw.optJSONObject(j);
                    if (h != null) exec = js(h, "executor_name");
                }
            }
            String user = js(k, "roblox_username");
            String dg = js(k, "discord_id");

            // 第一行：● Used / ● Active  +  ⚡Delta  +  in 61h
            String status = invalid ? "已失效" : (used ? "Used" : "Active");
            String tail = "";
            if (expT > 0) {
                long d = expT - System.currentTimeMillis();
                tail = d > 0 ? ("in " + (d / 3600000) + "h") : "已过期";
            } else if (k.optBoolean("expiry_on_first_use", false)) {
                tail = used ? "已用" : "首次使用后计时";
            }
            StringBuilder head = new StringBuilder();
            head.append("● ").append(status);
            if (!exec.isEmpty()) head.append("   ⚡ ").append(exec);
            if (!tail.isEmpty()) head.append("   ⏱ ").append(tail);
            TextView headTv = label(head.toString(), 13, invalid ? 0xFFB3261E : (used ? 0xFF4B3FA8 : 0xFF2E7D32));
            card.addView(headTv);
            card.setOnClickListener(v -> copyText(kv));

            TextView keyTv = label(kv, 13, 0xFF141318);
            keyTv.setTypeface(Typeface.MONOSPACE);
            card.addView(keyTv);

            // 用户行
            String who = user.isEmpty() ? (dg.isEmpty() ? "" : ("Discord " + dg)) : user;
            if (!who.isEmpty()) {
                String line = "👤 " + who;
                if (usedT > 0) line += "   ·   " + ago(usedT) + " 使用";
                card.addView(label(line, 12, 0xFFE94FA8));
            } else if (usedT > 0) {
                card.addView(label("👤 ——   ·   " + ago(usedT) + " 使用", 12, 0xFF7A7488));
            }

            // 详情
            final TextView details = label("", 11, 0xFF7A7488);
            details.setVisibility(View.GONE);
            StringBuilder sb = new StringBuilder();
            sb.append("创建：").append(js(k, "created_at").replace("T", " ").replace(".000Z", ""));
            sb.append("\n使用：").append(js(k, "used_at").isEmpty() ? "未使用" : js(k, "used_at").replace("T", " ").replace(".000Z", ""));
            sb.append("\n到期：").append(js(k, "expires_at").isEmpty() ? "首次使用后 " + (k.optInt("validity_minutes") / 60) + " 小时" : js(k, "expires_at").replace("T", " ").replace(".000Z", ""));
            if (!user.isEmpty()) sb.append("\nRoblox：").append(user);
            if (!dg.isEmpty()) sb.append("\nDiscord：").append(dg);
            org.json.JSONArray hw = k.optJSONArray("hwids");
            if (hw != null) for (int j = 0; j < hw.length(); j++) {
                org.json.JSONObject h = hw.optJSONObject(j);
                if (h != null) sb.append("\nHWID：").append(js(h, "hwid"))
                        .append(h == null ? "" : ("  " + js(h, "executor_name")));
            }
            sb.append("\nID：").append(kid).append("   service ").append(js(k, "service_name"));
            details.setText(sb.toString());
            card.addView(details);

            final TextView toggle = label("ⓘ 显示详情", 12, 0xFF4B3FA8);
            toggle.setOnClickListener(v -> {
                boolean show = details.getVisibility() != View.VISIBLE;
                details.setVisibility(show ? View.VISIBLE : View.GONE);
                toggle.setText(show ? "收起详情" : "ⓘ 显示详情");
            });
            card.addView(toggle);

            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(btnRow);
            Button cp = cardButton("复制", 0xFFF1EDFF, 0xFF4B3FA8);
            cp.setOnClickListener(v -> copyText(kv));
            btnRow.addView(cp);
            Button del = cardButton("删除", 0xFFFFEDEA, 0xFFB3261E);
            del.setOnClickListener(v -> deleteAdminKey(kid, kv));
            btnRow.addView(del);

            LinearLayout actRow = new LinearLayout(this);
            actRow.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(actRow);
            Button banBtn = cardButton(invalid ? "启用" : "禁用", 0xFFF1EDFF, 0xFF4B3FA8);
            banBtn.setOnClickListener(v -> toggleInvalid(kid, !invalid));
            actRow.addView(banBtn);
            Button renewBtn = cardButton("续费", 0xFFF1EDFF, 0xFF4B3FA8);
            renewBtn.setOnClickListener(v -> showRenewDialog(kid, k));
            actRow.addView(renewBtn);
            Button resetBtn = cardButton("重置HWID", 0xFFF1EDFF, 0xFF4B3FA8);
            resetBtn.setOnClickListener(v -> resetKeyHwid(kid));
            actRow.addView(resetBtn);
            Button editBtn = cardButton("编辑", 0xFFF1EDFF, 0xFF4B3FA8);
            editBtn.setOnClickListener(v -> showEditKeyDialog(kid, k));
            actRow.addView(editBtn);
        }
    }

    private static String isoUtc(long t) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(t));
    }

    private void adminPatchKey(final long id, final String jsonBody, final String okMsg) {
        new Thread(() -> {
            try {
                adminHttp("PUT", "https://api.jnkie.com/api/v2/keys/" + id, jsonBody);
                runOnUiThread(() -> { toast(okMsg); loadAdminKeys(adminPage); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("失败：" + e.getMessage()));
            }
        }, "admin-patch").start();
    }

    private void toggleInvalid(final long id, final boolean toInvalid) {
        adminPatchKey(id, "{\"is_invalidated\":" + toInvalid + "}",
                toInvalid ? "已禁用该卡密" : "已启用该卡密");
    }

    private void resetKeyHwid(final long id) {
        new Thread(() -> {
            try {
                adminHttp("POST", "https://api.jnkie.com/api/v2/keys/" + id + "/reset-hwid", "{}");
                runOnUiThread(() -> { toast("已重置该卡密的 HWID"); loadAdminKeys(adminPage); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("重置失败：" + e.getMessage()));
            }
        }, "admin-resethw").start();
    }

    private void showRenewDialog(final long id, final org.json.JSONObject k) {
        final long expT0 = parseIso(js(k, "expires_at"));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        box.addView(label("当前到期：" + (expT0 > 0 ? isoUtc(expT0) : "未使用（首次使用后计时）"), 12, 0xFF7A7488));
        box.addView(label("续费时长", 12, 0xFF7A7488));
        LinearLayout q = new LinearLayout(this);
        q.setOrientation(LinearLayout.HORIZONTAL);
        final int[] addMin = {60, 1440, 7 * 1440, 30 * 1440, 90 * 1440};
        final String[] names = {"+1小时", "+1天", "+7天", "+30天", "+90天"};
        final int[] sel = {1440};
        for (int i = 0; i < names.length; i++) {
            final int j = i;
            TextView t = quickChip(names[i]);
            t.setOnClickListener(v -> sel[0] = addMin[j]);
            q.addView(t);
        }
        box.addView(q);
        new AlertDialog.Builder(this)
                .setTitle("续费卡密")
                .setView(box)
                .setPositiveButton("续费", (d, w) -> {
                    long base = Math.max(expT0, System.currentTimeMillis());
                    long newExp = base + sel[0] * 60000L;
                    adminPatchKey(id, "{\"expires_at\":\"" + isoUtc(newExp) + "\"}", "已续费至 " + isoUtc(newExp));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showEditKeyDialog(final long id, final org.json.JSONObject k) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        final EditText name = new EditText(this);
        name.setHint("名称/备注");
        name.setText(js(k, "key_name"));
        box.addView(name);
        final android.widget.Switch prem = new android.widget.Switch(this);
        prem.setText("高级密钥");
        prem.setChecked(k.optBoolean("is_premium", false));
        box.addView(prem);
        new AlertDialog.Builder(this)
                .setTitle("编辑卡密")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String nm = name.getText().toString().replace("\\", "\\\\").replace("\"", "\\\"");
                    StringBuilder sb = new StringBuilder();
                    sb.append("{\"key_name\":\"").append(nm).append("\"");
                    sb.append(",\"is_premium\":").append(prem.isChecked()).append("}");
                    adminPatchKey(id, sb.toString(), "已保存");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ------------------------------------------------------------------
    // 白名单（存 GitHub 仓库 whitelist.json，普通版读同一文件做校验）
    // ------------------------------------------------------------------

    private String httpGetPlain(String url) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        int code = c.getResponseCode();
        java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        if (in != null) in.close();
        String s = new String(bo.toByteArray(), "UTF-8");
        if (code >= 400) throw new Exception("HTTP " + code);
        return s;
    }

    /** 走 GitHub Contents API 读 whitelist.json：不走 raw CDN（raw 有 ~5 分钟缓存，会读到旧名单） */
    private static org.json.JSONObject fetchWhitelistJson() {
        try {
            if (wlEtag == null && appCtx != null) {
                android.content.SharedPreferences sp = appCtx.getSharedPreferences("state", android.content.Context.MODE_PRIVATE);
                wlEtag = sp.getString("wl_etag", null);
                String jj = sp.getString("wl_json", null);
                if (jj != null) wlJsonCache = new org.json.JSONObject(jj);
            }
            if (System.currentTimeMillis() < ghBlockedUntil)
                return wlJsonCache != null ? wlJsonCache : new org.json.JSONObject();
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                    "https://api.github.com/repos/by10080/Key/contents/whitelist.json").openConnection();
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "xs-app");
            if (!GH_TOKEN.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + GH_TOKEN);
            if (wlEtag != null) c.setRequestProperty("If-None-Match", wlEtag);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            int code = c.getResponseCode();
            if (code == 304 && wlJsonCache != null) return wlJsonCache;
            if (code == 403 || code == 429) {
                String rst = c.getHeaderField("X-RateLimit-Reset");
                long tt = 0;
                try { tt = Long.parseLong(rst) * 1000L; } catch (Exception ignore) {}
                ghBlockedUntil = tt > System.currentTimeMillis() ? tt : System.currentTimeMillis() + 60000;
                return wlJsonCache != null ? wlJsonCache : new org.json.JSONObject();
            }
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            if (in != null) in.close();
            if (code >= 400) return wlJsonCache != null ? wlJsonCache : new org.json.JSONObject();
            String et = c.getHeaderField("ETag");
            if (et != null) wlEtag = et;
            org.json.JSONObject meta = new org.json.JSONObject(new String(bo.toByteArray(), "UTF-8"));
            String b64 = meta.optString("content", "").replace("\n", "").replace("\r", "");
            String raw = new String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT), "UTF-8");
            org.json.JSONObject out = new org.json.JSONObject(raw);
            wlJsonCache = out;
            if (appCtx != null) {
                android.content.SharedPreferences.Editor ed = appCtx.getSharedPreferences("state", android.content.Context.MODE_PRIVATE).edit();
                if (wlEtag != null) ed.putString("wl_etag", wlEtag);
                ed.putString("wl_json", out.toString());
                ed.apply();
            }
            return out;
        } catch (Exception e) {
            return wlJsonCache != null ? wlJsonCache : new org.json.JSONObject();
        }
    }

    private org.json.JSONArray loadWhitelistNow() {
        try {
            org.json.JSONArray a = fetchWhitelistJson().optJSONArray("users");
            return a == null ? new org.json.JSONArray() : a;
        } catch (Exception e) {
            return new org.json.JSONArray();
        }
    }

    private String ghGet(String url) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setRequestProperty("Authorization", "Bearer " + GH_TOKEN);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "dsh-push");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        int code = c.getResponseCode();
        java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        if (in != null) while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        if (in != null) in.close();
        String s = new String(bo.toByteArray(), "UTF-8");
        if (code >= 400) throw new Exception("GitHub HTTP " + code + " " + s);
        return s;
    }

    private void putWhitelistFile(org.json.JSONArray users, org.json.JSONArray bl) throws Exception {
        org.json.JSONObject body = new org.json.JSONObject();
        body.put("users", users);
        body.put("blacklist", bl);
        putRepoFileRetry("whitelist.json", body.toString(), "更新白名单/黑名单");
    }

    private void saveWhitelist(org.json.JSONArray users) throws Exception {
        org.json.JSONArray bl = new org.json.JSONArray();
        try {
            org.json.JSONArray b0 = fetchWhitelistJson().optJSONArray("blacklist");
            if (b0 != null) bl = b0;
        } catch (Exception ignore) {}
        putWhitelistFile(users, bl);
    }

    private static org.json.JSONArray[] parseMiyanConfigs(org.json.JSONObject up) {
        org.json.JSONArray a = null, bl = null;
        if (up != null) {
            org.json.JSONArray cfgs = up.optJSONArray("custom_configs");
            if (cfgs != null) for (int i = 0; i < cfgs.length(); i++) {
                org.json.JSONObject cf = cfgs.optJSONObject(i);
                if (cf == null) continue;
                if (cf.optJSONArray("users") != null) a = cf.optJSONArray("users");
                if (cf.optJSONArray("blacklist") != null) bl = cf.optJSONArray("blacklist");
                java.util.Iterator<String> it = cf.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    Object v = cf.opt(k);
                    if (v instanceof String) {
                        String sv = ((String) v).trim();
                        if (sv.startsWith("{")) try {
                            org.json.JSONObject in = new org.json.JSONObject(sv);
                            if (in.optJSONArray("users") != null) a = in.optJSONArray("users");
                            if (in.optJSONArray("blacklist") != null) bl = in.optJSONArray("blacklist");
                        } catch (Exception ignore) {}
                    }
                }
            }
        }
        return new org.json.JSONArray[]{a, bl};
    }

    private void loadWhitelist() {
        new Thread(() -> {
            final org.json.JSONArray a = loadWhitelistNow();
            runOnUiThread(() -> renderWhitelist(a));
            try {
                String out = fetchWhitelistJson().toString();
                final org.json.JSONArray bl = new org.json.JSONObject(out).optJSONArray("blacklist");
                runOnUiThread(() -> renderBlacklist(bl == null ? new org.json.JSONArray() : bl));
            } catch (Exception e) {
                runOnUiThread(() -> renderBlacklist(new org.json.JSONArray()));
            }
        }, "wl-load").start();
    }

    private void pickWhitelistFile() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/*");
            startActivityForResult(i, 1001);
        } catch (Exception e) {
            toast("无法打开文件选择器：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            new Thread(() -> {
                try {
                    java.io.InputStream in = getContentResolver().openInputStream(uri);
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    if (in != null) in.close();
                    String text = new String(bo.toByteArray(), "UTF-8");
                    runOnUiThread(() -> toast("已读取文件，正在导入…"));
                    addWhitelistBatch(text);
                } catch (Exception e) {
                    runOnUiThread(() -> toast("读取文件失败：" + e.getMessage()));
                }
            }, "wl-file").start();
        }
    }

    /** 批量添加白名单：多行文本，一次写盘（1 次 PUT） */
    private void addWhitelistBatch(final String text) {
        if (text == null || text.trim().isEmpty()) return;
        new Thread(() -> {
            try {
                org.json.JSONObject cur = fetchWhitelistJson();
                org.json.JSONArray users = cur.optJSONArray("users");
                org.json.JSONArray bl = cur.optJSONArray("blacklist");
                org.json.JSONArray newUsers = new org.json.JSONArray();
                java.util.Set<String> seen = new java.util.HashSet<>();
                if (users != null) for (int i = 0; i < users.length(); i++) {
                    String v = users.optString(i, "").trim();
                    newUsers.put(v);
                    seen.add(v.toLowerCase());
                }
                int added = 0;
                for (String ln : text.split("\\n")) {
                    String t = ln.replace("\uFEFF", "").trim();
                    t = t.replaceAll("^\\s*\\d+\\s*[\\.\\u3001\\)]\\s*", "").trim();
                    if (t.startsWith("@")) t = t.substring(1);
                    t = t.replace(",", "").replace("，", "").trim();
                    if (t.isEmpty()) continue;
                    if (seen.contains(t.toLowerCase())) continue;
                    newUsers.put(t);
                    seen.add(t.toLowerCase());
                    added++;
                }
                final int fa = added;
                if (fa > 0) {
                    putWhitelistFile(newUsers, bl == null ? new org.json.JSONArray() : bl);
                }
                final org.json.JSONArray fu = newUsers;
                runOnUiThread(() -> {
                    toast(fa > 0 ? ("已添加 " + fa + " 个白名单") : "都已在白名单里");
                    renderWhitelist(fu);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("批量添加失败：" + e.getMessage()));
            }
        }, "wl-batch").start();
    }

    private void renderBlacklist(org.json.JSONArray list) {
        if (blackListBox == null) return;
        blCount = list == null ? 0 : list.length();
        if (blTitle != null)
            blTitle.setText("黑名单（" + blCount + "）" + (blOpen ? "▲" : "▼") + " 点此展开");
        blackListBox.removeAllViews();
        if (list == null || list.length() == 0) {
            blackListBox.addView(label("（黑名单为空）", 12, 0xFF8A8496));
            return;
        }
        for (int i = 0; i < list.length(); i++) {
            final org.json.JSONArray cur = list;
            final String em = list.optString(i, "");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            blackListBox.addView(row);
            TextView t = label("🚫 " + em, 13, 0xFFB3261E);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(t);
            Button del = cardButton("移出", 0xFFF1EDFF, 0xFF4B3FA8);
            final int idx = i;
            del.setOnClickListener(v -> removeBlacklist(idx, cur));
            row.addView(del);
        }
    }

    private void addBlacklist(final String email) {
        if (email == null || email.isEmpty()) return;
        final String raw = email.trim();
        final String v = raw.startsWith("@") ? raw.substring(1) : raw;
        new Thread(() -> {
            try {
                org.json.JSONObject cur = fetchWhitelistJson();
                org.json.JSONArray users = cur.optJSONArray("users");
                org.json.JSONArray bl = cur.optJSONArray("blacklist");

                // 1) 从白名单里剔除
                org.json.JSONArray newUsers = new org.json.JSONArray();
                boolean removedFromWhite = false;
                if (users != null) for (int i = 0; i < users.length(); i++) {
                    String u = users.optString(i, "").trim();
                    String uc = u.startsWith("@") ? u.substring(1) : u;
                    if (uc.equalsIgnoreCase(v)) { removedFromWhite = true; continue; }
                    newUsers.put(u);
                }

                // 2) 黑名单写入
                org.json.JSONArray newBl = new org.json.JSONArray();
                boolean inBl = false;
                if (bl != null) for (int i = 0; i < bl.length(); i++) {
                    String b = bl.optString(i, "").trim();
                    if (b.equalsIgnoreCase(raw) || b.equalsIgnoreCase(v)) inBl = true;
                    newBl.put(b);
                }
                if (!inBl) newBl.put(v);

                // 3) 翻页找该用户卡密（用户名 / HWID / Discord 任一匹配）→ 删除，并收集 HWID
                int deleted = 0;
                java.util.List<String> hwidAdd = new java.util.ArrayList<>();
                for (int page = 1; page <= 12; page++) {
                    String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&page=" + page, null);
                    org.json.JSONObject jj = new org.json.JSONObject(out);
                    org.json.JSONArray arr = jj.optJSONArray("keys");
                    if (arr == null) break;
                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject k = arr.optJSONObject(i);
                        if (k == null) continue;
                        String un = js(k, "roblox_username").trim();
                        String dg = js(k, "discord_id").trim();
                        boolean hit = un.equalsIgnoreCase(v) || dg.equalsIgnoreCase(v);
                        org.json.JSONArray hw = k.optJSONArray("hwids");
                        if (hw != null) for (int x = 0; x < hw.length(); x++) {
                            org.json.JSONObject h = hw.optJSONObject(x);
                            if (h != null && js(h, "hwid").trim().equalsIgnoreCase(v)) hit = true;
                        }
                        if (hit) {
                            try {
                                adminHttp("DELETE", "https://api.jnkie.com/api/v2/keys/" + k.optLong("id"), null);
                                deleted++;
                            } catch (Exception ignore) {}
                            if (hw != null) for (int x = 0; x < hw.length(); x++) {
                                org.json.JSONObject h = hw.optJSONObject(x);
                                if (h != null) {
                                    String hid = js(h, "hwid").trim();
                                    if (!hid.isEmpty()) hwidAdd.add(hid);
                                }
                            }
                        }
                    }
                    org.json.JSONObject pg = jj.optJSONObject("pagination");
                    if (pg == null || pg.optInt("page") >= pg.optInt("totalPages")) break;
                }
                for (String hid : hwidAdd) {
                    boolean has = false;
                    for (int x = 0; x < newBl.length(); x++)
                        if (newBl.optString(x, "").equalsIgnoreCase(hid)) has = true;
                    if (!has) newBl.put(hid);
                }

                // 4) 写回仓库
                putWhitelistFile(newUsers, newBl);

                // 4.5) 自动发一条公告（所有普通版都会弹）
                try {
                    org.json.JSONObject ab = new org.json.JSONObject();
                    ab.put("text", "🚫 用户 " + v + " 已被拉入黑名单，无法使用本软件");
                    ab.put("id", System.currentTimeMillis());
                    putRepoFileRetry("announce.json", ab.toString(), "拉黑自动公告");
                } catch (Exception ignore) {}

                final int fd = deleted;
                final int fr = removedFromWhite ? 1 : 0;
                final int fh = hwidAdd.size();
                runOnUiThread(() -> {
                    toast("已拉黑 " + raw + "｜白名单移除 " + fr + "｜删卡密 " + fd + "｜拉黑 HWID " + fh);
                    renderBlacklist(newBl);
                    renderWhitelist(newUsers);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("拉黑失败：" + e.getMessage()));
            }
        }, "bl-add").start();
    }

    private void removeBlacklist(final int idx, final org.json.JSONArray cur) {
        new Thread(() -> {
            try {
                org.json.JSONArray bl = new org.json.JSONArray();
                for (int i = 0; i < cur.length(); i++) if (i != idx) bl.put(cur.optString(i, ""));
                saveBlacklist(bl);
                runOnUiThread(() -> { toast("已移出黑名单"); renderBlacklist(bl); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("失败：" + e.getMessage()));
            }
        }, "bl-del").start();
    }

    private void saveBlacklist(org.json.JSONArray bl) throws Exception {
        org.json.JSONArray users = loadWhitelistNow();
        putWhitelistFile(users, bl);
    }

    // ------------------------- QQ 邮箱 SMTP 发验证码 -------------------------

    private static void smtpWrite(java.io.Writer out, String s) throws Exception {
        out.write(s + "\r\n");
        out.flush();
    }

    private static String smtpRead(java.io.BufferedReader in) throws Exception {
        String line;
        StringBuilder sb = new StringBuilder();
        while ((line = in.readLine()) != null) {
            sb.append(line).append('\n');
            if (line.length() >= 4 && line.charAt(3) == ' ') break;
        }
        return sb.toString();
    }

    private static boolean smtpSendMail(String to, String subject, String body) {
        if (SMTP_USER.isEmpty() || SMTP_AUTH.isEmpty()) return false;
        java.net.Socket s = null;
        try {
            javax.net.ssl.SSLSocketFactory sf = (javax.net.ssl.SSLSocketFactory)
                    javax.net.ssl.SSLSocketFactory.getDefault();
            s = sf.createSocket(SMTP_HOST, 465);
            s.setSoTimeout(20000);
            java.io.BufferedReader in = new java.io.BufferedReader(
                    new java.io.InputStreamReader(s.getInputStream(), "UTF-8"));
            java.io.Writer out = new java.io.OutputStreamWriter(s.getOutputStream(), "UTF-8");
            smtpRead(in);
            smtpWrite(out, "EHLO localhost");
            smtpRead(in);
            smtpWrite(out, "AUTH LOGIN");
            smtpRead(in);
            smtpWrite(out, android.util.Base64.encodeToString(SMTP_USER.getBytes("UTF-8"), android.util.Base64.NO_WRAP));
            smtpRead(in);
            smtpWrite(out, android.util.Base64.encodeToString(SMTP_AUTH.getBytes("UTF-8"), android.util.Base64.NO_WRAP));
            String r = smtpRead(in);
            if (!r.startsWith("235")) { s.close(); return false; }
            smtpWrite(out, "MAIL FROM:<" + SMTP_USER + ">");
            smtpRead(in);
            smtpWrite(out, "RCPT TO:<" + to + ">");
            smtpRead(in);
            smtpWrite(out, "DATA");
            smtpRead(in);
            out.write("From: " + SMTP_USER + "\r\nTo: " + to + "\r\nSubject: " + subject
                    + "\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"
                    + body + "\r\n.\r\n");
            out.flush();
            r = smtpRead(in);
            smtpWrite(out, "QUIT");
            s.close();
            return r.startsWith("250");
        } catch (Exception e) {
            try { if (s != null) s.close(); } catch (Exception ignore) {}
            return false;
        }
    }

    private boolean emailBlacklisted(String email) {
        try {
            String out = fetchWhitelistJson().toString();
            org.json.JSONArray bl = new org.json.JSONObject(out).optJSONArray("blacklist");
            if (bl != null) for (int i = 0; i < bl.length(); i++)
                if (bl.optString(i, "").equalsIgnoreCase(email)) return true;
        } catch (Exception ignore) {}
        return false;
    }

    private void showLoginDialog() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        final EditText email = new EditText(this);
        email.setSingleLine(true);
        email.setHint("QQ 邮箱，例如 12345@qq.com");
        box.addView(email);
        final EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setHint("邮件里的 6 位验证码");
        code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(code);
        final EditText rbUser = new EditText(this);
        rbUser.setSingleLine(true);
        rbUser.setHint("Roblox 用户名（可选）");
        rbUser.setText(getSharedPreferences("state", MODE_PRIVATE).getString("roblox_user", ""));
        box.addView(rbUser);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("登录（邮箱验证码）")
                .setView(box)
                .setPositiveButton("发送验证码", null)
                .setNegativeButton("登录", null)
                .setCancelable(false)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final String em = email.getText().toString().trim();
            if (!em.contains("@")) { toast("请输入正确的邮箱"); return; }
            new Thread(() -> {
                if (SMTP_USER.isEmpty() || SMTP_AUTH.isEmpty()) {
                    runOnUiThread(() -> toast("发件邮箱未配置（需要在作者版填写 SMTP）"));
                    return;
                }
                if (emailBlacklisted(em)) {
                    runOnUiThread(() -> toast("你已被拉黑"));
                    return;
                }
                String c = String.valueOf(100000 + new java.util.Random().nextInt(900000));
                boolean ok = smtpSendMail(em, "小白忍者自动续卡 登录验证码", "你的登录验证码是：" + c + "（5 分钟内有效）");
                if (ok) {
                    getSharedPreferences("state", MODE_PRIVATE).edit()
                            .putString("login_email", em)
                            .putString("login_code", c)
                            .putLong("login_code_time", System.currentTimeMillis())
                            .apply();
                    runOnUiThread(() -> toast("验证码已发送"));
                } else {
                    runOnUiThread(() -> toast("发送失败，请检查 SMTP 配置"));
                }
            }, "mail").start();
        });
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
            android.content.SharedPreferences p = getSharedPreferences("state", MODE_PRIVATE);
            String em = email.getText().toString().trim();
            String c = code.getText().toString().trim();
            long t = p.getLong("login_code_time", 0);
            if (!em.equalsIgnoreCase(p.getString("login_email", ""))) { toast("邮箱不匹配"); return; }
            if (System.currentTimeMillis() - t > 300000) { toast("验证码已过期，请重新发送"); return; }
            if (!c.equals(p.getString("login_code", ""))) { toast("验证码错误"); return; }
            new Thread(() -> {
                boolean blocked = emailBlacklisted(em);
                runOnUiThread(() -> {
                    if (blocked) { toast("你已被拉黑"); return; }
                    String rbName = rbUser.getText().toString().trim().replace("@", "");
                    p.edit().putString("login_email", em)
                            .putString("roblox_user", rbName)
                            .putBoolean("logged_in", true).apply();
                    toast("登录成功");
                    if (!rbName.isEmpty()) resolveRoblox(rbName);
                    dlg.dismiss();
                });
            }, "mail-verify").start();
        });
    }

    private void renderWhitelist(org.json.JSONArray users) {
        if (whiteListBox == null) return;
        wlCount = users == null ? 0 : users.length();
        if (wlTitle != null)
            wlTitle.setText("白名单用户（" + wlCount + "）" + (wlOpen ? "▲" : "▼") + " 点此展开");
        whiteListBox.removeAllViews();
        if (users == null || users.length() == 0) {
            whiteListBox.addView(label("（白名单为空）", 12, 0xFF8A8496));
            return;
        }
        for (int i = 0; i < users.length(); i++) {
            final int idx = i;
            final String name = users.optString(i, "");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            whiteListBox.addView(row);
            TextView t = label("● " + name, 13, 0xFF2E7D32);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(t);
            Button del = cardButton("删除", 0xFFFFEDEA, 0xFFB3261E);
            del.setOnClickListener(v -> removeWhitelist(idx, users));
            row.addView(del);
        }
    }

    private void addWhitelist(final String name) {
        if (name == null || name.isEmpty()) return;
        final String n = name.startsWith("@") ? name.substring(1) : name;
        new Thread(() -> {
            try {
                org.json.JSONArray users = loadWhitelistNow();
                for (int i = 0; i < users.length(); i++) {
                    if (users.optString(i, "").equalsIgnoreCase(n)) {
                        runOnUiThread(() -> toast("已在白名单"));
                        return;
                    }
                }
                users.put(n);
                saveWhitelist(users);
                runOnUiThread(() -> { toast("已添加白名单：" + n); renderWhitelist(users); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("添加失败：" + e.getMessage()));
            }
        }, "wl-add").start();
    }

    private void removeWhitelist(final int idx, final org.json.JSONArray cur) {
        new Thread(() -> {
            try {
                org.json.JSONArray users = new org.json.JSONArray();
                for (int i = 0; i < cur.length(); i++) if (i != idx) users.put(cur.optString(i, ""));
                saveWhitelist(users);
                runOnUiThread(() -> { toast("已删除"); renderWhitelist(users); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("删除失败：" + e.getMessage()));
            }
        }, "wl-del").start();
    }

    private void adminSearchKeys(final String q) {
        if (q == null || q.isEmpty()) { adminPage = 1; loadAdminKeys(1); return; }
        toast("搜索中…");
        new Thread(() -> {
            try {
                String enc = java.net.URLEncoder.encode(q, "UTF-8");
                if (q.matches("[0-9a-fA-F]{64}")) {
                    String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&hwid=" + enc, null);
                    org.json.JSONObject j = new org.json.JSONObject(out);
                    runOnUiThread(() -> renderAdminKeys(j.optJSONArray("keys"), j.optJSONObject("pagination")));
                    return;
                }
                if (q.matches("[0-9a-fA-F-]{36}")) {
                    String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&key=" + enc, null);
                    org.json.JSONObject j = new org.json.JSONObject(out);
                    runOnUiThread(() -> renderAdminKeys(j.optJSONArray("keys"), j.optJSONObject("pagination")));
                    return;
                }
                if (q.matches("[0-9]{5,20}")) {
                    String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&discord_id=" + enc, null);
                    org.json.JSONObject j = new org.json.JSONObject(out);
                    runOnUiThread(() -> renderAdminKeys(j.optJSONArray("keys"), j.optJSONObject("pagination")));
                    return;
                }
                // 用户名：翻页抓取全部再过滤
                org.json.JSONArray all = new org.json.JSONArray();
                String lq = q.toLowerCase();
                for (int p = 1; p <= 10; p++) {
                    String out = adminHttp("GET", "https://api.jnkie.com/api/v2/keys?limit=100&page=" + p, null);
                    org.json.JSONObject j = new org.json.JSONObject(out);
                    org.json.JSONArray a = j.optJSONArray("keys");
                    if (a == null) break;
                    for (int i = 0; i < a.length(); i++) {
                        org.json.JSONObject o = a.optJSONObject(i);
                        if (o == null) continue;
                        String un = o.optString("roblox_username", "");
                        String dg = o.optString("discord_id", "");
                        String kv = o.optString("key_value", "");
                        if (un.toLowerCase().contains(lq) || dg.contains(q) || kv.startsWith(q)) all.put(o);
                    }
                    org.json.JSONObject pg = j.optJSONObject("pagination");
                    if (pg == null || pg.optInt("page") >= pg.optInt("totalPages")) break;
                }
                final org.json.JSONArray res = all;
                runOnUiThread(() -> renderAdminKeys(res, null));
            } catch (Exception e) {
                runOnUiThread(() -> toast("搜索失败：" + e.getMessage()));
            }
        }, "admin-search").start();
    }

    private TextView quickChip(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(12);
        v.setTextColor(0xFF4B3FA8);
        v.setPadding(dp(10), dp(6), dp(10), dp(6));
        v.setBackground(bg(0xFFF1EDFF, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        v.setLayoutParams(lp);
        return v;
    }

    private void showCreateKeyDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        sv.addView(box);

        box.addView(label("服务", 12, 0xFF7A7488));
        box.addView(label("重型钓鱼  #82247", 15, 0xFF141318));

        box.addView(label("数量（1 到 100）", 12, 0xFF7A7488));
        final EditText cnt = new EditText(this);
        cnt.setHint("1");
        cnt.setText("1");
        cnt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(cnt);
        LinearLayout q1 = new LinearLayout(this);
        q1.setOrientation(LinearLayout.HORIZONTAL);
        for (final String n : new String[]{"1", "10", "50", "100"}) {
            TextView t = quickChip(n);
            t.setOnClickListener(v -> cnt.setText(n));
            q1.addView(t);
        }
        box.addView(q1);

        box.addView(label("期限", 12, 0xFF7A7488));
        final android.widget.Switch never = new android.widget.Switch(this);
        never.setText("永不过期");
        box.addView(never);

        final EditText days = new EditText(this); days.setHint("天"); days.setText("0");
        final EditText hours = new EditText(this); hours.setHint("小时"); hours.setText("1");
        final EditText mins = new EditText(this); mins.setHint("分钟"); mins.setText("0");
        days.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        hours.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        mins.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);

        LinearLayout q2 = new LinearLayout(this);
        q2.setOrientation(LinearLayout.HORIZONTAL);
        String[] quicks = {"1小时", "1天", "7天", "30天", "90天"};
        final int[] qd = {0, 1, 7, 30, 90};
        final int[] qh = {1, 0, 0, 0, 0};
        for (int i = 0; i < quicks.length; i++) {
            final int d = qd[i], h = qh[i];
            TextView t = quickChip(quicks[i]);
            t.setOnClickListener(v -> { days.setText(String.valueOf(d)); hours.setText(String.valueOf(h)); mins.setText("0"); });
            q2.addView(t);
        }
        box.addView(q2);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.addView(days, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeRow.addView(hours, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeRow.addView(mins, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(timeRow);
        box.addView(label("天 / 小时 / 分钟", 11, 0xFF8A8496));

        box.addView(label("名称和文件夹（可选）", 12, 0xFF7A7488));
        final EditText name = new EditText(this);
        name.setHint("名称 / 备注");
        box.addView(name);

        final android.widget.Switch prem = new android.widget.Switch(this);
        prem.setText("高级密钥");
        box.addView(prem);
        box.addView(label("如果密钥涵盖了高级服务，才能开启。不会升级你的 JNKIE 账户。", 11, 0xFF8A8496));

        new AlertDialog.Builder(this)
                .setTitle("创建密钥")
                .setView(sv)
                .setPositiveButton("创建", (d, w) -> {
                    int amount = parseIntSafe(cnt.getText().toString(), 1);
                    if (amount < 1) amount = 1;
                    if (amount > 100) amount = 100;
                    int validity;
                    if (never.isChecked()) validity = 0;
                    else validity = parseIntSafe(days.getText().toString(), 0) * 1440
                            + parseIntSafe(hours.getText().toString(), 0) * 60
                            + parseIntSafe(mins.getText().toString(), 0);
                    if (!never.isChecked() && validity <= 0) validity = 60;
                    doCreateKeys(amount, validity, name.getText().toString().trim(), prem.isChecked());
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private void doCreateKeys(final int amount, final int validityMinutes, final String keyName, final boolean premium) {
        toast("正在创建…");
        new Thread(() -> {
            try {
                StringBuilder body = new StringBuilder();
                body.append("{\"provider_id\":21887,\"service_id\":82247,\"amount\":").append(amount);
                body.append(",\"validity_minutes\":").append(validityMinutes);
                if (keyName != null && !keyName.isEmpty())
                    body.append(",\"key_name\":\"").append(keyName.replace("\\", "\\\\").replace("\"", "\\\"")).append("\"");
                if (premium) body.append(",\"is_premium\":true");
                body.append("}");
                adminHttp("POST", "https://api.jnkie.com/api/v2/keys/batch", body.toString());
                runOnUiThread(() -> {
                    toast("已创建 " + amount + " 张卡密");
                    adminPage = 1;
                    loadAdminKeys(1);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("创建失败：" + e.getMessage()));
            }
        }, "admin-create").start();
    }

    private void deleteAdminKey(final long id, final String kv) {
        new AlertDialog.Builder(this)
                .setTitle("删除卡密")
                .setMessage(kv + "\n确定删除这张卡密？")
                .setPositiveButton("删除", (d, w) -> new Thread(() -> {
                    try {
                        adminHttp("DELETE", "https://api.jnkie.com/api/v2/keys/" + id, null);
                        runOnUiThread(() -> { toast("已删除"); loadAdminKeys(adminPage); });
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("删除失败：" + e.getMessage()));
                    }
                }, "admin-del").start())
                .setNegativeButton("取消", null)
                .show();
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
        if (blockIfBanned()) return;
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
        if (blockIfBanned()) return;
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
        JnkieList.prune(this);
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
            final int idx = i;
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

            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(btnRow);

            Button cp = cardButton("复制", 0xFFF1EDFF, 0xFF4B3FA8);
            cp.setOnClickListener(v -> copyText(it.key));
            btnRow.addView(cp);

            Button del = cardButton("删除", 0xFFFFEDEA, 0xFFB3261E);
            del.setOnClickListener(v -> {
                JnkieList.removeAt(this, idx);
                rebuildJnkieList();
            });
            btnRow.addView(del);
        }
    }

    private void showAddUserDialog() {
        if (blockIfBanned()) return;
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
        if (blockIfBanned()) return;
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
        "var bs=document.querySelectorAll('button,a,[role=button]');" +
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
        "},1000);" +
        "})();";

    private class JnkieBridge {
        @JavascriptInterface
        public void onKey(final String key) {
            runOnUiThread(() -> {
                stopJnkieCountdown();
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
        if (blockIfBanned()) return;
        if (AUTHOR_BUILD) { startJnkieFlow(); return; }
        final String em = getSharedPreferences("state", MODE_PRIVATE).getString("login_email", "");
        final String rb = getSharedPreferences("state", MODE_PRIVATE).getString("roblox_user", "");
        if (em == null || em.trim().isEmpty()) {
            toast("请先登录");
            return;
        }
        toast("正在校验白名单…");
        new Thread(() -> {
            boolean ok = false;
            org.json.JSONArray a = loadWhitelistNow();
            String rbClean = rb.trim();
            if (rbClean.startsWith("@")) rbClean = rbClean.substring(1);
            for (int i = 0; i < a.length(); i++) {
                String raw = a.optString(i, "").trim();
                String v = raw.startsWith("@") ? raw.substring(1) : raw;
                if (v.equalsIgnoreCase(em.trim())) { ok = true; break; }
                if (!rbClean.isEmpty() && v.equalsIgnoreCase(rbClean)) { ok = true; break; }
            }
            final boolean f = ok;
            runOnUiThread(() -> {
                if (f) startJnkieFlow();
                else toast("你不在白名单，无法获取卡密");
            });
        }, "wl-check").start();
    }

    /** 普通版：左栏白名单、右栏黑名单（不可编辑，一直显示不折叠） */
    private void loadWhitelistReadonly() {
        if (wlViewBox == null || blViewBox == null) return;
        new Thread(() -> {
            org.json.JSONObject j = fetchWhitelistJson();
            final org.json.JSONArray a = j.optJSONArray("users");
            final org.json.JSONArray bl = j.optJSONArray("blacklist");
            runOnUiThread(() -> renderReadonlyLists(
                    a == null ? new org.json.JSONArray() : a,
                    bl == null ? new org.json.JSONArray() : bl));
        }, "wl-view").start();
    }

    private void refreshUserSettings() {
        if (usEmailTv == null || usRobloxTv == null) return;
        android.content.SharedPreferences sp = getSharedPreferences("state", MODE_PRIVATE);
        String em = sp.getString("login_email", "");
        String rb = sp.getString("roblox_user", "");
        String disp = sp.getString("roblox_display", "");
        usEmailTv.setText("账号（QQ 邮箱）：" + (em.isEmpty() ? "未登录" : em));
        usRobloxTv.setText("Roblox：" + (rb.isEmpty() ? "未填写" : (rb + (disp.isEmpty() ? "" : "（显示名：" + disp + "）"))));
    }

    private void renderReadonlyLists(org.json.JSONArray a, org.json.JSONArray bl) {
        java.util.Set<String> blSet = new java.util.HashSet<>();
        if (bl != null) for (int i = 0; i < bl.length(); i++) {
            String x = bl.optString(i, "").trim().toLowerCase();
            if (x.startsWith("@")) x = x.substring(1);
            if (!x.isEmpty()) blSet.add(x);
        }
        wlViewBox.removeAllViews();
        wlViewBox.addView(label("白名单", 13, 0xFF141318));
        if (a == null || a.length() == 0) {
            wlViewBox.addView(label("（空）", 12, 0xFF8A8496));
        } else {
            for (int i = 0; i < a.length(); i++) {
                String n = a.optString(i, "");
                if (n.isEmpty()) continue;
                String nn = n.trim();
                if (nn.startsWith("@")) nn = nn.substring(1);
                if (blSet.contains(nn.toLowerCase())) continue;
                boolean isMail = n.contains("@");
                wlViewBox.addView(label((isMail ? "✉ " : "👤 ") + n, 12, 0xFF2E7D32));
            }
        }

        blViewBox.removeAllViews();
        blViewBox.addView(label("黑名单", 13, 0xFFB3261E));
        if (bl == null || bl.length() == 0) {
            blViewBox.addView(label("（空）", 12, 0xFF8A8496));
        } else {
            for (int i = 0; i < bl.length(); i++) {
                String n = bl.optString(i, "");
                if (n.isEmpty()) continue;
                blViewBox.addView(label("🚫 " + n, 12, 0xFFB3261E));
            }
        }

        android.content.SharedPreferences sp = getSharedPreferences("state", MODE_PRIVATE);
        String em = sp.getString("login_email", "");
        String rb = sp.getString("roblox_user", "");
        String disp = sp.getString("roblox_display", "");
        if (userLine != null) {
            userLine.setText("👤 " + (rb.isEmpty() ? "未填 Roblox 用户名" : (rb + (disp.isEmpty() ? "" : "（" + disp + "）")))
                    + "    ✉ " + em);
        }
        refreshUserSettings();
        bannedNow = false;
        if (bl != null) {
            for (int i = 0; i < bl.length(); i++) {
                String raw = bl.optString(i, "").trim();
                String v = raw.startsWith("@") ? raw.substring(1) : raw;
                String rbClean = rb.trim();
                if (rbClean.startsWith("@")) rbClean = rbClean.substring(1);
                boolean hit = (!em.isEmpty() && raw.equalsIgnoreCase(em))
                        || (!em.isEmpty() && v.equalsIgnoreCase(em))
                        || (!rbClean.isEmpty() && v.equalsIgnoreCase(rbClean));
                if (hit) {
                    bannedNow = true;
                    sp.edit().putBoolean("logged_in", false).apply();
                    if (loginPanel != null) showLoginPanel();
                    showBanDialog(raw, em, rbClean);
                    break;
                }
            }
        }
    }

    private void showBanDialog(String entry, String email, String roblox) {
        if (banDlgShowing || isFinishing()) return;
        banDlgShowing = true;
        String disp = getSharedPreferences("state", MODE_PRIVATE).getString("roblox_display", "");
        String detail = "Roblox 名字：" + (roblox.isEmpty() ? "—" : roblox)
                + (disp.isEmpty() ? "" : "（" + disp + "）")
                + "\n邮箱：" + (email.isEmpty() ? "—" : email)
                + "\n黑名单条目：" + entry;
        new AlertDialog.Builder(this)
                .setTitle("公告")
                .setMessage("你已被拉黑\n你已被拉入黑名单无法使用此软件\n\n" + detail)
                .setCancelable(false)
                .setPositiveButton("我知道了", (d, w) -> banDlgShowing = false)
                .show();
    }

    /** 被拉黑就拦住所有功能入口 */
    private boolean blockIfBanned() {
        if (bannedNow) { toast("你已被拉黑"); return true; }
        return false;
    }

    /** 用 Roblox 接口把用户名解析成真实用户名 + 显示名（官方不通时走 roproxy 镜像） */
    private void resolveRoblox(final String uname) {
        new Thread(() -> {
            String[] hosts = {"https://users.roblox.com/v1/usernames/users", "https://users.roproxy.com/v1/usernames/users"};
            for (String host : hosts) {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(host).openConnection();
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setDoOutput(true);
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(15000);
                    String body = "{\"usernames\":[\"" + uname.replace("\"", "") + "\"],\"excludeBannedUsers\":false}";
                    c.getOutputStream().write(body.getBytes("UTF-8"));
                    int code = c.getResponseCode();
                    if (code >= 400) continue;
                    java.io.InputStream in = c.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    org.json.JSONObject j = new org.json.JSONObject(new String(bo.toByteArray(), "UTF-8"));
                    org.json.JSONArray d = j.optJSONArray("data");
                    if (d != null && d.length() > 0) {
                        org.json.JSONObject u = d.optJSONObject(0);
                        final String name = u.optString("name", uname);
                        final String disp = u.optString("displayName", "");
                        getSharedPreferences("state", MODE_PRIVATE).edit()
                                .putString("roblox_user", name)
                                .putString("roblox_display", disp)
                                .putString("roblox_id", u.optString("id", ""))
                                .apply();
                        return;
                    }
                } catch (Exception ignore) {}
            }
        }, "rb-resolve").start();
    }

    private void showChallengeDialog(final WebView w) {
        if (challengeDlg != null && challengeDlg.isShowing()) return;
        try {
            if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
            FrameLayout box = new FrameLayout(this);
            int h = getResources().getDisplayMetrics().heightPixels * 6 / 10;
            box.addView(w, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
            challengeDlg = new AlertDialog.Builder(this)
                    .setTitle("请完成 Cloudflare 验证（勾选“确认您是真人”）")
                    .setView(box)
                    .setPositiveButton("完成，继续获取", null)
                    .setOnDismissListener(d -> {
                        try {
                            if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
                            if (jnkieHolder != null) jnkieHolder.addView(w, new FrameLayout.LayoutParams(1, 1));
                        } catch (Exception ignore) {}
                        challengeDlg = null;
                    })
                    .show();
            appendLog("[jnkie] CF 挑战页：已弹出校验窗口，请手动点选验证");
        } catch (Exception e) {
            appendLog("[jnkie] 弹校验窗口失败：" + e);
        }
    }

    private void startJnkieCountdown(int sec) {
        cdLeft = sec;
        cdHandler.removeCallbacksAndMessages(null);
        if (jnkieCdTv == null) return;
        jnkieCdTv.setVisibility(View.VISIBLE);
        jnkieCdTv.setText("正在获取卡密… 剩余 " + cdLeft + " 秒");
        cdHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (cdLeft > 0) cdLeft--;
                if (jnkieCdTv != null) {
                    jnkieCdTv.setText(cdLeft > 0 ? ("正在获取卡密… 剩余 " + cdLeft + " 秒")
                            : "正在获取卡密… 请稍候");
                }
                cdHandler.postDelayed(this, 1000);
            }
        }, 1000);
    }

    private void stopJnkieCountdown() {
        cdHandler.removeCallbacksAndMessages(null);
        if (jnkieCdTv != null) jnkieCdTv.setVisibility(View.GONE);
    }

    private void startJnkieFlow() {
        if (jnkieHolder == null) return;
        jnkieHolder.removeAllViews();
        WebView wv = new WebView(this);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.getSettings().setDomStorageEnabled(true);
        wv.getSettings().setDatabaseEnabled(true);
        try {
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(wv, true);
        } catch (Exception ignore) {}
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
                }, 2000);
            }

            @Override
            public void onReceivedError(WebView view, android.webkit.WebResourceRequest req,
                                        android.webkit.WebResourceError err) {
                try { appendLog("[jnkie] 加载错误：" + req.getUrl() + " → " + err.getErrorCode() + " " + err.getDescription()); } catch (Exception ignore) {}
            }

            @Override
            public void onReceivedHttpError(WebView view, android.webkit.WebResourceRequest req,
                                           android.webkit.WebResourceResponse resp) {
                try { appendLog("[jnkie] HTTP " + resp.getStatusCode() + " " + req.getUrl()); } catch (Exception ignore) {}
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                appendLog("[jnkie] onPageFinished " + url);
                view.evaluateJavascript(JNKIE_JS, null);
            }
        });
        wv.loadUrl("https://jnkie.com/overview/tikcet");
        jnkieHolder.addView(wv, new FrameLayout.LayoutParams(1, 1));
        jnkieWeb = wv;
        startJnkieCountdown(30);
        toast("正在后台获取卡密，请稍候…");
        appendLog("[jnkie] 开始后台获取卡密");
        jnkieHolder.postDelayed(new Runnable() {
            int tick = 0;
            @Override
            public void run() {
                try {
                    WebView w = jnkieWeb;
                    if (w == null) return;
                    String t = w.getTitle();
                    if (t != null && (t.contains("请稍候") || t.contains("請稍候") || t.contains("Checking your browser"))) {
                        if (jnkieChallengeSince == 0) jnkieChallengeSince = System.currentTimeMillis();
                        if (System.currentTimeMillis() - jnkieChallengeSince > 8000) showChallengeDialog(w);
                        if (System.currentTimeMillis() - jnkieChallengeReloadAt > 90000) {
                            jnkieChallengeReloadAt = System.currentTimeMillis();
                            appendLog("[jnkie] CF 挑战页卡住，reload 重试");
                            w.reload();
                        }
                        try { jnkieHolder.postDelayed(this, 1000); } catch (Exception ignore) {}
                        return;
                    }
                    jnkieChallengeSince = 0;
                    if (challengeDlg != null && challengeDlg.isShowing()) {
                        try { challengeDlg.dismiss(); } catch (Exception ignore) {}
                    }
                    String u = w.getUrl();
                    if (u == null || u.startsWith("about:")) {
                        try { jnkieHolder.postDelayed(this, 1000); } catch (Exception ignore) {}
                        return;
                    }
                    w.evaluateJavascript(JNKIE_JS, null);
                    if (tick % 4 == 0) {
                        w.evaluateJavascript("(function(){var b=document.querySelectorAll('button,a,[role=button]');var a=[];for(var i=0;i<b.length&&i<12;i++)a.push((b[i].textContent||'').trim().replace(/\\s+/g,' ').slice(0,16));var bt=(document.body?document.body.innerText:'').replace(/\\s+/g,' ').slice(0,120);return location.href+' | '+document.title+' | btns='+b.length+' ['+a.join('/')+'] | txt='+bt;})()",
                                value -> appendLog("[jnkie state] " + value));
                    }
                    tick++;
                } catch (Exception ignore) {}
                try { jnkieHolder.postDelayed(this, 1000); } catch (Exception ignore) {}
            }
        }, 1000);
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
