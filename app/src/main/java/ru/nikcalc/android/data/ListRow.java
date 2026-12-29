package ru.nikcalc.android.data;

import org.json.JSONObject;

public class ListRow {
    public String expression = "";
    public String result = "";
    public String note = "";
    public boolean enabled = true;

    public ListRow() {}

    public ListRow(String expression, String result, String note, boolean enabled) {
        this.expression = expression;
        this.result = result;
        this.note = note;
        this.enabled = enabled;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("expression", expression == null ? "" : expression);
            o.put("result", result == null ? "" : result);
            o.put("note", note == null ? "" : note);
            o.put("enabled", enabled);
        } catch (Exception ignored) {}
        return o;
    }

    public static ListRow fromJson(JSONObject o) {
        ListRow r = new ListRow();
        r.expression = o.optString("expression", "");
        r.result = o.optString("result", "");
        r.note = o.optString("note", "");
        r.enabled = o.optBoolean("enabled", true);
        return r;
    }
}
