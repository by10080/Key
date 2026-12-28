package com.auto.keysolver;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 多用户 HWID 列表（SharedPreferences 里存 JSON 数组）。
 * 每条：h = HWID(64 位 hex)，k = 最近一次取得的卡密，m = 剩余分钟，s = 采集时间戳。
 */
public final class HwidList {

    public static class Item {
        public String hwid = "";
        public String key = "";
        public long minutesLeft = -1;
        public long statusAt = 0;

        public long remainingNow() {
            if (minutesLeft < 0) return -1;
            long elapsedMin = (System.currentTimeMillis() - statusAt) / 60000L;
            long r = minutesLeft - elapsedMin;
            return r < 0 ? 0 : r;
        }
    }

    private static final String PREF = "state";
    private static final String KEY = "hwid_list";

    private HwidList() {}

    public static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        String s = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]");
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.hwid = o.optString("h", "");
                it.key = o.optString("k", "");
                it.minutesLeft = o.optLong("m", -1);
                it.statusAt = o.optLong("s", 0);
                if (it.hwid.length() == 64) out.add(it);
            }
        } catch (Exception ignore) {}
        return out;
    }

    public static void save(Context ctx, List<Item> list) {
        JSONArray a = new JSONArray();
        for (Item it : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("h", it.hwid);
                o.put("k", it.key);
                o.put("m", it.minutesLeft);
                o.put("s", it.statusAt);
                a.put(o);
            } catch (Exception ignore) {}
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, a.toString()).apply();
    }

    /** @return true 新增成功；false 格式不对或已存在 */
    public static boolean add(Context ctx, String hwid) {
        if (hwid == null) return false;
        String h = hwid.trim().toLowerCase();
        if (h.length() != 64 || !h.matches("[0-9a-f]{64}")) return false;
        List<Item> list = load(ctx);
        for (Item it : list) if (it.hwid.equals(h)) return false;
        Item it = new Item();
        it.hwid = h;
        list.add(it);
        save(ctx, list);
        return true;
    }

    public static void removeAt(Context ctx, int index) {
        List<Item> list = load(ctx);
        if (index >= 0 && index < list.size()) {
            list.remove(index);
            save(ctx, list);
        }
    }

    public static void update(Context ctx, int index, String key, long minutesLeft) {
        List<Item> list = load(ctx);
        if (index >= 0 && index < list.size()) {
            Item it = list.get(index);
            it.key = key == null ? "" : key;
            it.minutesLeft = minutesLeft;
            it.statusAt = System.currentTimeMillis();
            save(ctx, list);
        }
    }

    public static String shortHwid(String h) {
        if (h == null) return "";
        if (h.length() < 16) return h;
        return h.substring(0, 8) + "…" + h.substring(h.length() - 4);
    }
}
