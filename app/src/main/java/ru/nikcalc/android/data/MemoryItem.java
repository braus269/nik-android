package ru.nikcalc.android.data;

import org.json.JSONObject;

public class MemoryItem {
    public String expression = "";
    public String result = "";
    public String note = "";
    public int calcCode = 0;
    public long createdAt = 0L;

    public MemoryItem() {}

    public MemoryItem(String expression, String result, String note, int calcCode, long createdAt) {
        this.expression = expression;
        this.result = result;
        this.note = note;
        this.calcCode = calcCode;
        this.createdAt = createdAt;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("expression", expression == null ? "" : expression);
            o.put("result", result == null ? "" : result);
            o.put("note", note == null ? "" : note);
            o.put("calcCode", calcCode);
            o.put("createdAt", createdAt);
        } catch (Exception ignored) {}
        return o;
    }

    public static MemoryItem fromJson(JSONObject o) {
        MemoryItem m = new MemoryItem();
        m.expression = o.optString("expression", "");
        m.result = o.optString("result", "");
        m.note = o.optString("note", "");
        m.calcCode = o.optInt("calcCode", 0);
        m.createdAt = o.optLong("createdAt", 0);
        return m;
    }
}
