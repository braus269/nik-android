package ru.nikcalc.android.engine;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Evaluates the 115 calculations of the original NIK program. */
public final class BuiltinEngine {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ALPHA_LIMIT = new BigDecimal("0.015");
    private static final BigDecimal ALPHA_BASE = new BigDecimal("0.2");
    private static final BigDecimal ALPHA_COEF = new BigDecimal("0.777");
    private static final BigDecimal ALPHA_EXP = new BigDecimal("0.686");

    private BuiltinEngine() {}

    public static String substituteSettings(Formula f, AppSettings s) {
        if (f == null || f.formula == null) return "";
        String text = f.formula;
        text = text.replace("{rho_w}", s.waterDensity);
        text = text.replace("{cp_w}", s.waterHeat);
        text = text.replace("{cp_air}", s.airHeat);
        text = text.replace("{cv_air}", s.airVolHeat);
        text = text.replace("{rho_mat}", s.materialDensity);
        return text;
    }

    public static String bracketExpression(Formula f, List<String> rawArgs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rawArgs.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append('[').append(rawArgs.get(i)).append(']');
        }
        return sb.toString();
    }

    /** Builds a plain expression from the formula with numeric inputs substituted. */
    public static String substitutedExpression(Formula f, List<String> rawArgs, AppSettings s) {
        if (f == null || f.special) return "";
        String template = substituteSettings(f, s);
        if (template == null || template.trim().isEmpty()) return "";
        for (int i = 0; i < f.inputCount; i++) {
            String value = i < rawArgs.size() && rawArgs.get(i) != null ? rawArgs.get(i).trim() : "0";
            String replacement = value.matches("[-+]?[0-9]+([.,][0-9]+)?([eE][-+]?[0-9]+)?")
                    ? value : "(" + value + ")";
            template = template.replaceAll("\\bX" + (i + 1) + "\\b", java.util.regex.Matcher.quoteReplacement(replacement));
        }
        return template;
    }

    public static CalcResult calculate(Formula f, List<String> rawArgs, AppSettings s,
                                       Map<String, BigDecimal> constants) throws EvalException {
        if (f == null) throw new EvalException("Расчёт не выбран");
        int code = f.code;
        AngleMode mode = s.angleMode;
        if (code == 5001 || code == 5002) return noise(code, rawArgs, s, mode, constants);
        if (code == 50301) return time(rawArgs);
        if (code == 6011) return alpha(rawArgs, s, constants);
        if (code == 6003) return waterDemand(rawArgs, s, constants);
        if (code == 50026) return geron(rawArgs, s, constants);

        BigDecimal[] values = new BigDecimal[10];
        for (int i = 0; i < 10; i++) values[i] = ZERO;
        for (int i = 0; i < rawArgs.size() && i < 10; i++) {
            values[i] = EvalEngine.evaluate(rawArgs.get(i), mode, null, constants);
        }
        String expr = substituteSettings(f, s);
        Map<String, BigDecimal> vars = new LinkedHashMap<>();
        for (int i = 0; i < 10; i++) vars.put("X" + (i + 1), values[i]);
        vars.put("pi", EvalEngine.TRUE_PI);
        BigDecimal result = EvalEngine.evaluate(expr, mode, vars, constants);
        return new CalcResult(result, null);
    }

    private static BigDecimal valueAt(BigDecimal[] values, int index) {
        return index >= 0 && index < values.length ? values[index] : ZERO;
    }

    private static BigDecimal[] numericArgs(List<String> rawArgs, int max, AppSettings s,
                                            Map<String, BigDecimal> constants) throws EvalException {
        BigDecimal[] values = new BigDecimal[Math.max(max, rawArgs.size())];
        for (int i = 0; i < values.length; i++) values[i] = ZERO;
        for (int i = 0; i < rawArgs.size() && i < values.length; i++) {
            values[i] = EvalEngine.evaluate(rawArgs.get(i), s.angleMode, null, constants);
        }
        return values;
    }

    private static CalcResult noise(int code, List<String> rawArgs, AppSettings s, AngleMode mode,
                                    Map<String, BigDecimal> constants) throws EvalException {
        List<Double> levels = new ArrayList<>();
        for (String arg : rawArgs) {
            if (arg == null) continue;
            String[] parts = arg.trim().split("\\s+");
            if (arg.trim().isEmpty()) continue;
            for (String part : parts) {
                BigDecimal v = EvalEngine.evaluate(part, mode, null, constants);
                levels.add(v.doubleValue());
            }
        }
        if (levels.isEmpty()) throw new EvalException("Введите уровни шума");
        double[] corrections = null;
        if (code == 5001) {
            String[] parts = s.noiseCharacteristic.trim().split("\\s+");
            corrections = new double[parts.length];
            for (int i = 0; i < parts.length; i++) {
                try { corrections[i] = Double.parseDouble(parts[i].replace(',', '.')); }
                catch (NumberFormatException ex) { throw new EvalException("Некорректная характеристика шумомера"); }
            }
        }
        double sum = 0.0;
        for (int i = 0; i < levels.size(); i++) {
            double l = levels.get(i);
            if (corrections != null && i < corrections.length) l += corrections[i];
            sum += Math.pow(10.0, l / 10.0);
        }
        if (!(sum > 0.0) || Double.isInfinite(sum)) throw new EvalException("Некорректные уровни шума");
        double result = 10.0 * Math.log10(sum);
        return new CalcResult(BigDecimal.valueOf(result), null);
    }

    private static CalcResult time(List<String> rawArgs) throws EvalException {
        long total = 0;
        boolean any = false;
        for (String arg : rawArgs) {
            if (arg == null) continue;
            String trimmed = arg.trim();
            if (trimmed.isEmpty()) continue;
            for (String token : trimmed.split("\\s+")) {
                if (token.isEmpty()) continue;
                any = true;
                boolean neg = false;
                String t = token;
                if (t.startsWith("-")) { neg = true; t = t.substring(1); }
                else if (t.startsWith("+")) { t = t.substring(1); }
                String[] p = t.split(":");
                if (p.length != 3) throw new EvalException("Время вводите в формате чч:мм:сс");
                long h, m, sec;
                try {
                    h = Long.parseLong(p[0]);
                    m = Long.parseLong(p[1]);
                    sec = Long.parseLong(p[2]);
                } catch (NumberFormatException ex) {
                    throw new EvalException("Время вводите в формате чч:мм:сс");
                }
                if (m < 0 || m > 59 || sec < 0 || sec > 59) throw new EvalException("Минуты и секунды должны быть от 0 до 59");
                long amount = h * 3600L + m * 60L + sec;
                total += neg ? -amount : amount;
            }
        }
        if (!any) throw new EvalException("Введите значение времени");
        return new CalcResult(formatTime(total));
    }

    public static String formatTime(long seconds) {
        boolean neg = seconds < 0;
        long abs = Math.abs(seconds);
        long h = abs / 3600L;
        long m = (abs % 3600L) / 60L;
        long s = abs % 60L;
        return (neg ? "-" : "") + String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", h, m, s);
    }

    private static BigDecimal alphaValue(BigDecimal p, AppSettings s, Map<String, BigDecimal> constants) throws EvalException {
        if (p.compareTo(ALPHA_LIMIT) < 0) return ALPHA_BASE;
        if (p.compareTo(ALPHA_LIMIT) == 0) return ALPHA_BASE;
        BigDecimal base = p.subtract(ALPHA_LIMIT, EvalEngine.MC);
        BigDecimal pow = EvalEngine.power(base, ALPHA_EXP);
        return ALPHA_BASE.add(ALPHA_COEF.multiply(pow, EvalEngine.MC), EvalEngine.MC);
    }

    private static CalcResult alpha(List<String> rawArgs, AppSettings s, Map<String, BigDecimal> constants) throws EvalException {
        BigDecimal[] v = numericArgs(rawArgs, 1, s, constants);
        return new CalcResult(alphaValue(v[0], s, constants), null);
    }

    private static CalcResult waterDemand(List<String> rawArgs, AppSettings s, Map<String, BigDecimal> constants) throws EvalException {
        BigDecimal[] v = numericArgs(rawArgs, 3, s, constants);
        BigDecimal norm = v.length > 0 ? v[0] : ZERO;
        BigDecimal q0 = v.length > 1 ? v[1] : ZERO;
        BigDecimal people = v.length > 2 ? v[2] : ZERO;
        if (q0.signum() == 0) throw new EvalException("Нормативный расход прибора не может быть нулевым");
        BigDecimal p = norm.multiply(people, EvalEngine.MC).divide(q0.multiply(new BigDecimal("3600"), EvalEngine.MC), EvalEngine.MC);
        BigDecimal alpha = alphaValue(p, s, constants);
        BigDecimal q = q0.multiply(alpha, EvalEngine.MC).multiply(new BigDecimal("5"), EvalEngine.MC);
        return new CalcResult(q, null);
    }

    private static CalcResult geron(List<String> rawArgs, AppSettings s, Map<String, BigDecimal> constants) throws EvalException {
        BigDecimal[] v = numericArgs(rawArgs, 3, s, constants);
        BigDecimal a = v.length > 0 ? v[0] : ZERO;
        BigDecimal b = v.length > 1 ? v[1] : ZERO;
        BigDecimal c = v.length > 2 ? v[2] : ZERO;
        BigDecimal p = a.add(b, EvalEngine.MC).add(c, EvalEngine.MC).divide(BigDecimal.valueOf(2), EvalEngine.MC);
        BigDecimal product = p.multiply(p.subtract(a, EvalEngine.MC), EvalEngine.MC)
                .multiply(p.subtract(b, EvalEngine.MC), EvalEngine.MC)
                .multiply(p.subtract(c, EvalEngine.MC), EvalEngine.MC);
        if (product.signum() <= 0) throw new EvalException("Стороны не образуют треугольника");
        return new CalcResult(EvalEngine.sqrt(product), null);
    }
}
