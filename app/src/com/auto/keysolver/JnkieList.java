package com.auto.keysolver;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** jnkie.com 取得的「重型钓鱼」卡密记录（UUID），用于总览列表展示。 */
public final class JnkieList {

    public static class Item {
        public String key = "";
        public long time = 0;
    }

    private static final String PREF = "state";
    private static final String KEY = "jnkie_keys";

    private JnkieList() {}

    public static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        try {
            String s = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]");
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.key = o.optString("k", "");
                it.time = o.optLong("t", 0);
                if (!it.key.isEmpty()) out.add(it);
            }
        } catch (Exception ignore) {}
        return out;
    }

    public static void save(Context ctx, List<Item> list) {
        JSONArray a = new JSONArray();
        for (Item it : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("k", it.key);
                o.put("t", it.time);
                a.put(o);
            } catch (Exception ignore) {}
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, a.toString()).apply();
    }

    public static void add(Context ctx, String key) {
        if (key == null || key.isEmpty()) return;
        List<Item> l = load(ctx);
        for (Item it : l) if (it.key.equals(key)) return;
        Item it = new Item();
        it.key = key;
        it.time = System.currentTimeMillis();
        l.add(0, it);
        while (l.size() > 20) l.remove(l.size() - 1);
        save(ctx, l);
    }

    /** 3 天有效期过了就自动删（按创建时间算） */
    public static void prune(Context ctx) {
        long cut = System.currentTimeMillis() - 3L * 24 * 3600 * 1000;
        List<Item> l = load(ctx);
        boolean ch = false;
        java.util.Iterator<Item> it = l.iterator();
        while (it.hasNext()) {
            if (it.next().time < cut) { it.remove(); ch = true; }
        }
        if (ch) save(ctx, l);
    }

    public static void removeAt(Context ctx, int idx) {
        List<Item> l = load(ctx);
        if (idx >= 0 && idx < l.size()) {
            l.remove(idx);
            save(ctx, l);
        }
    }
}
