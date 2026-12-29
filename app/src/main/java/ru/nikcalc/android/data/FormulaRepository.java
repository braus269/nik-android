package ru.nikcalc.android.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.nikcalc.android.engine.Formula;

/** Loads the built-in calculation metadata extracted from the original NIK executable. */
public final class FormulaRepository {
    private static FormulaRepository instance;
    private final List<Formula> nodes = new ArrayList<>();
    private final List<Formula> leaves = new ArrayList<>();
    private final List<Formula> roots = new ArrayList<>();
    private final Map<Integer, Formula> byCode = new LinkedHashMap<>();

    private FormulaRepository(Context context) throws Exception {
        String json = readAsset(context, "data/nik_builtin.json");
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.getJSONArray("nodes");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Formula f = new Formula();
            f.code = o.getInt("code");
            f.title = trim(o.optString("title", ""));
            f.path = trim(o.optString("path", ""));
            f.formula = o.has("formula") && !o.isNull("formula") ? o.optString("formula", "") : null;
            f.resultLabel = o.has("resultLabel") && !o.isNull("resultLabel") ? trim(o.optString("resultLabel", "")) : "";
            f.picture = o.has("picture") && !o.isNull("picture") ? o.optString("picture", "") : null;
            f.section = o.has("section") && !o.isNull("section") ? o.optString("section", "") : "";
            f.helpTitle = o.has("helpTitle") && !o.isNull("helpTitle") ? o.optString("helpTitle", "") : "";
            f.specialNote = o.has("specialNote") && !o.isNull("specialNote") ? o.optString("specialNote", "") : "";
            f.inputCount = o.optInt("inputCount", 0);
            f.special = o.optBoolean("special", false);
            f.leaf = o.optBoolean("isLeaf", false);
            JSONArray children = o.optJSONArray("children");
            if (children != null) for (int j = 0; j < children.length(); j++) f.children.add(children.getInt(j));
            JSONArray inputs = o.optJSONArray("inputs");
            if (inputs != null) for (int j = 0; j < inputs.length(); j++) f.inputs.add(trim(inputs.optString(j, "")));
            nodes.add(f);
            byCode.put(f.code, f);
            if (f.leaf) leaves.add(f);
        }
        JSONArray rootArr = root.optJSONArray("roots");
        if (rootArr != null) {
            for (int i = 0; i < rootArr.length(); i++) {
                Formula f = byCode.get(rootArr.getInt(i));
                if (f != null) roots.add(f);
            }
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    public static synchronized FormulaRepository get(Context context) {
        if (instance == null) {
            try {
                instance = new FormulaRepository(context.getApplicationContext());
            } catch (Exception e) {
                throw new IllegalStateException("Не удалось загрузить базу расчётов", e);
            }
        }
        return instance;
    }

    public List<Formula> allNodes() { return nodes; }
    public List<Formula> leaves() { return leaves; }
    public List<Formula> roots() { return roots; }
    public Formula byCode(int code) { return byCode.get(code); }

    public List<Formula> leavesUnder(int rootCode) {
        List<Formula> out = new ArrayList<>();
        collectLeaves(byCode.get(rootCode), out);
        return out;
    }

    private void collectLeaves(Formula f, List<Formula> out) {
        if (f == null) return;
        if (f.leaf) { out.add(f); return; }
        for (int code : f.children) collectLeaves(byCode.get(code), out);
    }

    public static String readAsset(Context context, String path) throws Exception {
        InputStream in = context.getAssets().open(path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }
}
