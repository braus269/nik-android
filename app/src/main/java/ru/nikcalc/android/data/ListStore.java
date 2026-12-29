package ru.nikcalc.android.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class ListStore {
    private ListStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("nik_lists", Context.MODE_PRIVATE);
    }

    public static List<ListRow> load(Context context) {
        List<ListRow> rows = new ArrayList<>();
        try {
            String raw = prefs(context).getString("rows", "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) rows.add(ListRow.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {}
        if (rows.isEmpty()) {
            for (int i = 0; i < 5; i++) rows.add(new ListRow());
        }
        return rows;
    }

    public static void save(Context context, List<ListRow> rows) {
        JSONArray arr = new JSONArray();
        for (ListRow r : rows) arr.put(r.toJson());
        prefs(context).edit().putString("rows", arr.toString()).apply();
    }
}
