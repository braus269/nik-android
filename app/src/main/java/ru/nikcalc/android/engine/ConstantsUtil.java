package ru.nikcalc.android.engine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resolves the editable system and user constants to numeric values. */
public final class ConstantsUtil {
    private ConstantsUtil() {}

    public static Map<String, BigDecimal> buildConstants(AppSettings settings) throws EvalException {
        Map<String, BigDecimal> resolved = new LinkedHashMap<>();
        List<NamedValue> pending = new ArrayList<>(settings.constants);
        for (int pass = 0; pass < pending.size() + 2; pass++) {
            if (pending.isEmpty()) return resolved;
            boolean progress = false;
            List<NamedValue> next = new ArrayList<>();
            for (NamedValue nv : pending) {
                if (nv == null || nv.name == null || nv.name.trim().isEmpty()) {
                    next.add(nv);
                    continue;
                }
                try {
                    BigDecimal v = EvalEngine.evaluate(nv.value, settings.angleMode, null, resolved);
                    resolved.put(nv.name, v);
                    progress = true;
                } catch (EvalException ex) {
                    next.add(nv);
                }
            }
            pending = next;
            if (!progress) {
                NamedValue bad = pending.get(0);
                String name = bad == null ? "?" : String.valueOf(bad.name);
                throw new EvalException("Не удалось вычислить константу «" + name + "»");
            }
        }
        if (!pending.isEmpty()) throw new EvalException("Циклическая зависимость констант");
        return resolved;
    }
}
