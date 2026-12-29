package ru.nikcalc.android.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** References from the original Nik.lit file. */
public final class LiteratureRepository {
    private static LiteratureRepository instance;
    private final JSONObject sources;
    private final JSONObject points;
    private final List<String> sourceLines = new ArrayList<>();

    private LiteratureRepository(Context context) throws Exception {
        JSONObject root = new JSONObject(FormulaRepository.readAsset(context, "data/literature.json"));
        sources = root.optJSONObject("sources");
        points = root.optJSONObject("points");
        if (sources != null) {
            List<String> keys = new ArrayList<>();
            Iterator<String> it = sources.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys);
            for (String k : keys) sourceLines.add("[" + k + "] " + sources.optString(k, ""));
        }
    }

    public static synchronized LiteratureRepository get(Context context) {
        if (instance == null) {
            try {
                instance = new LiteratureRepository(context.getApplicationContext());
            } catch (Exception e) {
                throw new IllegalStateException("Не удалось загрузить литературу", e);
            }
        }
        return instance;
    }

    public String rawPoint(int code) {
        if (points == null) return null;
        return points.optString(String.valueOf(code), null);
    }

    public List<String> referencesFor(int code) {
        String raw = rawPoint(code);
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.singletonList("Для этого расчёта ссылка на литературу не указана.");
        }
        raw = raw.trim();
        List<String> refs = new ArrayList<>();
        if (!raw.contains(":")) {
            refs.add(raw);
            return refs;
        }
        for (String part : raw.split("/")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int colon = p.indexOf(':');
            String idx = colon >= 0 ? p.substring(0, colon).trim() : "";
            String ptr = colon >= 0 ? p.substring(colon + 1).trim() : p;
            if (idx.matches("\\d+")) {
                int n = Integer.parseInt(idx);
                String src = sources == null ? null : sources.optString(String.format(java.util.Locale.ROOT, "%02d", n), null);
                if (src != null) {
                    String ref = src;
                    if (!ptr.isEmpty() && !ptr.equals("/")) ref += " — " + ptr;
                    refs.add(ref);
                } else if (!ptr.isEmpty() && !ptr.equals("/")) {
                    refs.add(ptr);
                }
            } else if (!p.isEmpty()) {
                refs.add(p);
            }
        }
        if (refs.isEmpty()) refs.add(raw);
        return refs;
    }

    public List<String> sources() {
        return sourceLines;
    }
}
