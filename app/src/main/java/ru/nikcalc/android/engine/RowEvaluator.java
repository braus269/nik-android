package ru.nikcalc.android.engine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Evaluates rows of the original expression-list calculator, including [N] references. */
public final class RowEvaluator {
    private RowEvaluator() {}

    public interface CancelCheck { boolean isCancelled(); }

    public static class CancelledException extends Exception {}

    public static List<String> calculateAll(List<String> expressions, List<Boolean> enabled,
                                            List<String> existingResults, AppSettings settings,
                                            Map<String, BigDecimal> constants, CancelCheck cancel)
            throws CancelledException {
        int n = expressions.size();
        List<String> out = new ArrayList<>(n);
        List<BigDecimal> values = new ArrayList<>(n);
        List<String> errors = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String prev = existingResults.size() > i ? existingResults.get(i) : "";
            out.add(prev);
            errors.add(null);
            values.add(parseResult(prev));
        }
        for (int i = 0; i < n; i++) {
            if (cancel != null && cancel.isCancelled()) throw new CancelledException();
            boolean en = i < enabled.size() && enabled.get(i);
            if (!en) continue;
            try {
                String expr = i < expressions.size() ? expressions.get(i) : "";
                BigDecimal val = evaluateExpression(expr, values, errors, existingResults, settings, constants);
                out.set(i, NumberFormatUtil.format(val, settings));
                values.set(i, val);
                errors.set(i, null);
            } catch (EvalException e) {
                out.set(i, "Ошибка: " + e.getMessage());
                values.set(i, null);
                errors.set(i, e.getMessage());
            }
        }
        return out;
    }

    public static String calculateOne(int target, List<String> expressions, List<Boolean> enabled,
                                      List<String> existingResults, AppSettings settings,
                                      Map<String, BigDecimal> constants) throws EvalException {
        int n = expressions.size();
        if (target < 0 || target >= n) throw new EvalException("Строка не выбрана");
        List<BigDecimal> values = new ArrayList<>(n);
        List<String> errors = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            errors.add(null);
            values.add(parseResult(existingResults.size() > i ? existingResults.get(i) : ""));
        }
        values.set(target, null);
        BigDecimal val = evaluateExpression(expressions.get(target), values, errors, existingResults, settings, constants);
        return NumberFormatUtil.format(val, settings);
    }

    private static BigDecimal evaluateExpression(String raw, List<BigDecimal> values, List<String> errors,
                                                 List<String> existingResults, AppSettings settings,
                                                 Map<String, BigDecimal> constants) throws EvalException {
        if (raw == null) throw new EvalException("Пустое выражение");
        int comment = raw.indexOf("//");
        String expr = (comment >= 0 ? raw.substring(0, comment) : raw).trim();
        if (expr.isEmpty()) throw new EvalException("Пустое выражение");
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < expr.length()) {
            char c = expr.charAt(i);
            if (c == '[') {
                int end = expr.indexOf(']', i + 1);
                if (end < 0) throw new EvalException("Не закрыта квадратная скобка");
                String inside = expr.substring(i + 1, end).trim();
                int ref;
                try { ref = Integer.parseInt(inside); }
                catch (NumberFormatException e) { throw new EvalException("Некорректная ссылка [" + inside + "]"); }
                if (ref < 1 || ref > values.size()) throw new EvalException("Ссылка на несуществующую строку [" + ref + "]");
                int idx = ref - 1;
                if (errors.get(idx) != null) throw new EvalException("Строка " + ref + " содержит ошибку");
                BigDecimal v = values.get(idx);
                if (v == null) {
                    v = parseResult(existingResults.size() > idx ? existingResults.get(idx) : "");
                    if (v == null) throw new EvalException("Строка " + ref + " ещё не вычислена");
                    values.set(idx, v);
                }
                sb.append('(').append(v.toPlainString()).append(')');
                i = end + 1;
            } else if (c == ']') {
                throw new EvalException("Лишняя закрывающая квадратная скобка");
            } else {
                sb.append(c);
                i++;
            }
        }
        return EvalEngine.evaluate(sb.toString(), settings.angleMode, null, constants);
    }

    private static BigDecimal parseResult(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty() || t.startsWith("Ошибка")) return null;
        try { return new BigDecimal(t.replace(',', '.')); }
        catch (Exception e) { return null; }
    }
}
