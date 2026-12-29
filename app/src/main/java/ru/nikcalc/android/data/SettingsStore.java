package ru.nikcalc.android.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.util.Map;

import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.AngleMode;
import ru.nikcalc.android.engine.ConstantsUtil;
import ru.nikcalc.android.engine.EvalEngine;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.NamedValue;

public final class SettingsStore {
    private static final String PREFS = "nik_settings";
    private SettingsStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static AppSettings load(Context context) {
        AppSettings defaults = new AppSettings();
        String raw = prefs(context).getString("json", null);
        if (raw == null) return defaults;
        try {
            JSONObject o = new JSONObject(raw);
            AppSettings s = new AppSettings();
            s.angleMode = AngleMode.fromKey(o.optString("angleMode", "deg"));
            s.accuracy = clamp(o.optInt("accuracy", 12), 1, 16);
            s.fixedPoint = o.optBoolean("fixedPoint", false);
            s.showKeypad = o.optBoolean("showKeypad", true);
            s.memoryLimit = clamp(o.optInt("memoryLimit", 255), 10, 5000);
            s.waterDensity = nonEmpty(o.optString("waterDensity", defaults.waterDensity), defaults.waterDensity);
            s.waterHeat = nonEmpty(o.optString("waterHeat", defaults.waterHeat), defaults.waterHeat);
            s.airHeat = nonEmpty(o.optString("airHeat", defaults.airHeat), defaults.airHeat);
            s.airVolHeat = nonEmpty(o.optString("airVolHeat", defaults.airVolHeat), defaults.airVolHeat);
            s.materialDensity = nonEmpty(o.optString("materialDensity", defaults.materialDensity), defaults.materialDensity);
            s.noiseCharacteristic = nonEmpty(o.optString("noiseCharacteristic", defaults.noiseCharacteristic), defaults.noiseCharacteristic);
            JSONArray arr = o.optJSONArray("constants");
            if (arr != null) {
                s.constants.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject c = arr.optJSONObject(i);
                    if (c == null) continue;
                    String name = c.optString("name", "");
                    String value = c.optString("value", "");
                    if (!name.isEmpty()) s.constants.add(new NamedValue(name, value));
                }
            }
            if (s.constants.isEmpty()) s.constants.addAll(defaults.constants);
            return s;
        } catch (Exception e) {
            return defaults;
        }
    }

    private static String nonEmpty(String v, String fallback) {
        return v == null || v.trim().isEmpty() ? fallback : v;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static void save(Context context, AppSettings s) {
        try {
            JSONObject o = new JSONObject();
            o.put("angleMode", s.angleMode.key);
            o.put("accuracy", s.accuracy);
            o.put("fixedPoint", s.fixedPoint);
            o.put("showKeypad", s.showKeypad);
            o.put("memoryLimit", s.memoryLimit);
            o.put("waterDensity", s.waterDensity);
            o.put("waterHeat", s.waterHeat);
            o.put("airHeat", s.airHeat);
            o.put("airVolHeat", s.airVolHeat);
            o.put("materialDensity", s.materialDensity);
            o.put("noiseCharacteristic", s.noiseCharacteristic);
            JSONArray arr = new JSONArray();
            for (NamedValue c : s.constants) {
                JSONObject cj = new JSONObject();
                cj.put("name", c.name);
                cj.put("value", c.value);
                arr.put(cj);
            }
            o.put("constants", arr);
            prefs(context).edit().putString("json", o.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static int selectedCode(Context context) {
        return prefs(context).getInt("selectedCode", 0);
    }

    public static void setSelectedCode(Context context, int code) {
        prefs(context).edit().putInt("selectedCode", code).apply();
    }

    /** Validates settings; returns null when valid, otherwise a human-readable error. */
    public static String validate(AppSettings s) {
        if (s.accuracy < 1 || s.accuracy > 16) return "Точность должна быть от 1 до 16 знаков после запятой";
        if (s.memoryLimit < 10 || s.memoryLimit > 5000) return "Размер памяти должен быть от 10 до 5000";
        try {
            Map<String, BigDecimal> constants = ConstantsUtil.buildConstants(s);
            for (String[] field : new String[][]{
                    {s.waterDensity, "Плотность воды"}, {s.waterHeat, "Теплоёмкость воды"},
                    {s.airHeat, "Теплоёмкость воздуха"}, {s.airVolHeat, "Объёмная теплоёмкость воздуха"},
                    {s.materialDensity, "Плотность материала труб"}}) {
                if (field[0] == null || field[0].trim().isEmpty()) return field[1] + " не может быть пустой";
                try {
                    BigDecimal v = EvalEngine.evaluate(field[0], s.angleMode, null, constants);
                    if (v.signum() <= 0) return field[1] + " должно быть положительным";
                } catch (EvalException e) {
                    return field[1] + ": " + e.getMessage();
                }
            }
            if (s.noiseCharacteristic == null || s.noiseCharacteristic.trim().isEmpty()) return "Укажите характеристику шумомера";
            for (String p : s.noiseCharacteristic.trim().split("\\s+")) {
                try { Double.parseDouble(p.replace(',', '.')); }
                catch (NumberFormatException e) { return "Характеристика шумомера должна состоять из чисел через пробел"; }
            }
        } catch (EvalException e) {
            return e.getMessage();
        }
        return null;
    }
}
