package com.auto.keysolver;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Shared solve flow, used by MainActivity (manual) and AutoService (daily job).
 */
public final class KeyRunner {

    public interface Log {
        void log(String s);
    }

    private KeyRunner() {}

    /** Run one full solve cycle and write the key back. Returns the key. */
    public static String run(Context ctx, Log log) throws Exception {
        log.log("=== 小白忍者自动续卡 ===");

        // 1) HWID
        log.log("[1/4] 正在读取设备 HWID …");
        String hwid = DeltaStore.extractHwid(ctx, s -> log.log(s));
        if (hwid == null) {
            throw new Exception("未找到 HWID（检查文件访问权限，或先启动一次 Delta）");
        }
        log.log("[HWID] " + hwid);

        String ident = Solver.identifierFor(hwid);

        // 2) Fast path: if the cached key is still valid, skip solving but rewrite cache files
        log.log("[2/4] 正在检查现有卡密 …");
        String existing = DeltaStore.findExistingKey();
        if (existing != null && Solver.whitelistValid(ident, existing)) {
            log.log("[+] 现有卡密仍然有效，重新写入缓存：" + existing);
            java.util.List<String> w = DeltaStore.writeKey(existing, s -> log.log(s));
            if (w.isEmpty()) {
                log.log("[!] 写入缓存失败（见上方错误）");
            }
            saveLast(ctx, existing);
            return existing;
        }
        if (existing != null) {
            log.log("[i] 现有卡密已过期，重新续期");
        } else {
            log.log("[i] 没有缓存卡密，直接求解");
        }

        // 3) Solve
        log.log("[3/4] 正在通过 Platoboost 求解（约 5-15 秒）…");
        long t0 = android.os.SystemClock.elapsedRealtime();
        String key = Solver.solveForHwid(hwid, s -> log.log(s));
        log.log("[+] 求解成功（耗时 " + (android.os.SystemClock.elapsedRealtime() - t0) / 1000 + " 秒）");

        // 4) Write back
        log.log("[4/4] 正在写入卡密缓存 …");
        java.util.List<String> written = DeltaStore.writeKey(key, s -> log.log(s));
        if (written.isEmpty()) {
            log.log("[!] 写入缓存失败（见上方错误），卡密：" + key);
        } else {
            log.log("[+] 已写入：" + android.text.TextUtils.join(", ", written));
        }
        saveLast(ctx, key);
        return key;
    }

    public static void saveLast(Context ctx, String key) {
        SharedPreferences p = ctx.getSharedPreferences("state", Context.MODE_PRIVATE);
        long expiry = System.currentTimeMillis() + 24L * 3600_000L; // 24h key period fallback
        p.edit()
                .putString("last_key", key)
                .putLong("last_time", System.currentTimeMillis())
                .apply();
        // Also fetch the session's real remaining minutes (idempotent start + status.minutesLeft)
        try {
            String hwid = DeltaStore.extractHwid(ctx, null);
            if (hwid != null) {
                Solver.SessionInfo si = Solver.sessionStatus(hwid, s -> { });
                if (si != null && key.equals(si.key) && si.minutesLeft >= 0) {
                    expiry = System.currentTimeMillis() + si.minutesLeft * 60_000L;
                    p.edit()
                            .putLong("key_minutes_left", si.minutesLeft)
                            .putLong("key_status_time", System.currentTimeMillis())
                            .apply();
                }
            }
        } catch (Exception ignore) {}
        // Drives the expiry-based auto renewal (Scheduler.nextExpiryMillis)
        p.edit().putLong("expiry_at", expiry).apply();
    }

    public static String lastKey(Context ctx) {
        return ctx.getSharedPreferences("state", Context.MODE_PRIVATE).getString("last_key", null);
    }

    public static long lastTime(Context ctx) {
        return ctx.getSharedPreferences("state", Context.MODE_PRIVATE).getLong("last_time", 0);
    }

    /** Remaining minutes captured from the last session status (-1 = unknown). */
    public static long keyMinutesLeft(Context ctx) {
        return ctx.getSharedPreferences("state", Context.MODE_PRIVATE).getLong("key_minutes_left", -1);
    }

    /** When key_minutes_left was captured. */
    public static long keyStatusTime(Context ctx) {
        return ctx.getSharedPreferences("state", Context.MODE_PRIVATE).getLong("key_status_time", 0);
    }
}
