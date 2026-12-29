package ru.nikcalc.android.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Persistent calculator history / memory ("Память Калькулятора" in the original). */
public final class HistoryStore {
    private HistoryStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("nik_memory", Context.MODE_PRIVATE);
    }

    public static List<MemoryItem> load(Context context) {
        List<MemoryItem> out = new ArrayList<>();
        try {
            String raw = prefs(context).getString("items", "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) out.add(MemoryItem.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {}
        return out;
    }

    public static void save(Context context, List<MemoryItem> items) {
        JSONArray arr = new JSONArray();
        for (MemoryItem m : items) arr.put(m.toJson());
        prefs(context).edit().putString("items", arr.toString()).apply();
    }

    public static MemoryItem add(Context context, String expression, String result, String note, int calcCode, int limit) {
        List<MemoryItem> items = load(context);
        MemoryItem m = new MemoryItem(expression, result, note == null ? "" : note, calcCode, System.currentTimeMillis());
        items.add(m);
        int max = Math.max(10, Math.min(5000, limit));
        while (items.size() > max) items.remove(0);
        save(context, items);
        return m;
    }

    public static void clear(Context context) {
        prefs(context).edit().putString("items", "[]").apply();
    }
}
