package ru.nikcalc.android.engine;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Map;

/** Expression evaluator compatible with the original NIK calculator. */
public final class EvalEngine {
    public static final MathContext MC = new MathContext(40, RoundingMode.HALF_EVEN);
    public static final BigDecimal TRUE_PI = new BigDecimal("3.141592653589793238462643383279502884197");
    private static final BigDecimal LN10 = new BigDecimal("2.302585092994045684017991454684364207601");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private EvalEngine() {}

    public static BigDecimal evaluate(String source, AngleMode mode, Map<String, BigDecimal> variables,
                                      Map<String, BigDecimal> constants) throws EvalException {
        if (source == null) throw new EvalException("Пустое выражение");
        int comment = source.indexOf("//");
        if (comment >= 0) source = source.substring(0, comment);
        source = source.trim();
        if (source.isEmpty()) throw new EvalException("Пустое выражение");
        Parser p = new Parser(source, mode == null ? AngleMode.DEG : mode, variables, constants);
        BigDecimal result = p.parseExpression();
        p.expectEnd();
        if (result == null) throw new EvalException("Не удалось вычислить выражение");
        return result;
    }

    public static BigDecimal evaluate(String source, AngleMode mode) throws EvalException {
        return evaluate(source, mode, null, null);
    }

    private static BigDecimal lookup(Map<String, BigDecimal> map, String name) {
        if (map == null) return null;
        BigDecimal direct = map.get(name);
        if (direct != null) return direct;
        for (Map.Entry<String, BigDecimal> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) return e.getValue();
        }
        return null;
    }

    private enum TokType { NUMBER, IDENT, PLUS, MINUS, MUL, DIV, POW, BANG, LPAREN, RPAREN, END }

    private static final class Token {
        final TokType type;
        final String text;
        final BigDecimal number;
        Token(TokType type, String text, BigDecimal number) {
            this.type = type; this.text = text; this.number = number;
        }
    }

    private static final class Lexer {
        private final String s;
        private int i = 0;
        Lexer(String s) { this.s = s; }

        Token next() throws EvalException {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= s.length()) return new Token(TokType.END, "", null);
            char c = s.charAt(i);
            switch (c) {
                case '+': i++; return new Token(TokType.PLUS, "+", null);
                case '-': i++; return new Token(TokType.MINUS, "-", null);
                case '*': i++; return new Token(TokType.MUL, "*", null);
                case '/': i++; return new Token(TokType.DIV, "/", null);
                case '^': i++; return new Token(TokType.POW, "^", null);
                case '!': i++; return new Token(TokType.BANG, "!", null);
                case '(': i++; return new Token(TokType.LPAREN, "(", null);
                case ')': i++; return new Token(TokType.RPAREN, ")", null);
                case '[': case ']':
                    throw new EvalException("Квадратные скобки здесь недопустимы");
                default:
                    if (Character.isDigit(c) || c == '.' || c == ',') return readNumber();
                    if (Character.isLetter(c) || c == '_') return readIdent();
                    throw new EvalException("Неизвестный символ: " + c);
            }
        }

        private Token readNumber() throws EvalException {
            int start = i;
            boolean seenDigit = false;
            while (i < s.length() && Character.isDigit(s.charAt(i))) { i++; seenDigit = true; }
            if (i < s.length() && (s.charAt(i) == '.' || s.charAt(i) == ',')) {
                i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) { i++; seenDigit = true; }
            }
            if (!seenDigit) throw new EvalException("Некорректное число");
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                int save = i;
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
                int expStart = i;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
                if (i == expStart) i = save;
            }
            String raw = s.substring(start, i).replace(',', '.');
            try {
                BigDecimal v = new BigDecimal(raw);
                int adj = adjustedExponent(v);
                if (v.signum() != 0 && adj > 4932) throw new EvalException("Переполнение: слишком большое число");
                if (v.signum() != 0 && adj < -4950) return new Token(TokType.NUMBER, raw, ZERO);
                return new Token(TokType.NUMBER, raw, v);
            } catch (NumberFormatException ex) {
                throw new EvalException("Некорректное число: " + raw);
            }
        }

        private Token readIdent() {
            int start = i;
            i++;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isLetterOrDigit(c) || c == '_') i++;
                else break;
            }
            return new Token(TokType.IDENT, s.substring(start, i), null);
        }
    }

    private static int adjustedExponent(BigDecimal x) {
        if (x.signum() == 0) return 0;
        BigDecimal a = x.abs();
        return a.precision() - a.scale() - 1;
    }

    private static final class Parser {
        private final Lexer lexer;
        private final Map<String, BigDecimal> variables;
        private final Map<String, BigDecimal> constants;
        private final AngleMode mode;
        private Token tok;

        Parser(String source, AngleMode mode, Map<String, BigDecimal> variables, Map<String, BigDecimal> constants) throws EvalException {
            this.lexer = new Lexer(source);
            this.mode = mode;
            this.variables = variables;
            this.constants = constants;
            this.tok = lexer.next();
        }

        private void advance() throws EvalException { tok = lexer.next(); }

        void expectEnd() throws EvalException {
            if (tok.type != TokType.END) throw new EvalException("Лишние символы в выражении");
        }

        BigDecimal parseExpression() throws EvalException {
            BigDecimal left = parseMulDiv();
            while (tok.type == TokType.PLUS || tok.type == TokType.MINUS) {
                boolean plus = tok.type == TokType.PLUS;
                advance();
                BigDecimal right = parseMulDiv();
                left = plus ? left.add(right, MC) : left.subtract(right, MC);
            }
            return left;
        }

        private BigDecimal parseMulDiv() throws EvalException {
            BigDecimal left = parseUnary();
            while (tok.type == TokType.MUL || tok.type == TokType.DIV) {
                boolean mul = tok.type == TokType.MUL;
                advance();
                BigDecimal right = parseUnary();
                if (mul) left = left.multiply(right, MC);
                else {
                    if (right.signum() == 0) throw new EvalException("Деление на ноль");
                    left = left.divide(right, MC);
                }
            }
            return left;
        }

        private BigDecimal parseUnary() throws EvalException {
            if (tok.type == TokType.PLUS) { advance(); return parseUnary(); }
            if (tok.type == TokType.MINUS) { advance(); return parseUnary().negate(); }
            return parsePower();
        }

        private BigDecimal parsePower() throws EvalException {
            BigDecimal left = parsePostfix();
            while (tok.type == TokType.POW) {
                advance();
                boolean neg = false;
                if (tok.type == TokType.MINUS) { neg = true; advance(); }
                else if (tok.type == TokType.PLUS) { advance(); }
                BigDecimal right = parsePostfix();
                if (neg) right = right.negate();
                left = power(left, right);
            }
            return left;
        }

        private BigDecimal parsePostfix() throws EvalException {
            BigDecimal v = parsePrimary();
            while (tok.type == TokType.BANG) {
                advance();
                v = factorial(v);
            }
            return v;
        }

        private BigDecimal parsePrimary() throws EvalException {
            if (tok.type == TokType.NUMBER) {
                BigDecimal v = tok.number;
                advance();
                return v;
            }
            if (tok.type == TokType.LPAREN) {
                advance();
                BigDecimal v = parseExpression();
                if (tok.type != TokType.RPAREN) throw new EvalException("Ожидалась закрывающая скобка");
                advance();
                return v;
            }
            if (tok.type == TokType.IDENT) {
                String name = tok.text;
                advance();
                if (tok.type == TokType.LPAREN && isFunction(name)) {
                    advance();
                    BigDecimal arg = parseExpression();
                    if (tok.type != TokType.RPAREN) throw new EvalException("Ожидалась закрывающая скобка после аргумента функции");
                    advance();
                    return applyFunctionMode(name, arg, mode);
                }
                BigDecimal v = lookup(variables, name);
                if (v == null) v = lookup(constants, name);
                if (v == null) throw new EvalException("Неизвестная величина: " + name);
                return v;
            }
            throw new EvalException("Ожидалось значение");
        }
    }

    public static boolean isFunction(String name) {
        switch (name) {
            case "sin": case "cos": case "tg": case "ctg":
            case "arcsin": case "arccos": case "arctg": case "arcctg":
            case "sh": case "ch": case "tgh": case "ctgh":
            case "lg": case "ln": case "exp": case "abs":
            case "sec": case "cosec": case "F": case "D":
                return true;
            default:
                return false;
        }
    }

    private static BigDecimal applyFunctionMode(String name, BigDecimal x, AngleMode mode) throws EvalException {
        if ("abs".equals(name)) return x.abs();
        if ("F".equals(name)) return TRUE_PI.multiply(x).multiply(x).divide(BigDecimal.valueOf(4), MC);
        if ("D".equals(name)) {
            if (x.signum() < 0) throw new EvalException("Аргумент D(x) не может быть отрицательным");
            return sqrt(x.multiply(BigDecimal.valueOf(4)).divide(TRUE_PI, MC));
        }
        if ("ln".equals(name)) return ln(x);
        if ("lg".equals(name)) return ln(x).divide(LN10, MC);
        if ("exp".equals(name)) return expBig(x);

        if ("sh".equals(name) || "ch".equals(name) || "tgh".equals(name) || "ctgh".equals(name)) {
            return hyperbolic(name, x);
        }

        double raw = x.doubleValue();
        if (Double.isNaN(raw)) throw new EvalException("Некорректный аргумент функции " + name);
        if (Double.isInfinite(raw)) throw new EvalException("Слишком большое значение для функции " + name);
        double radians = toRadians(raw, mode);
        double y;
        switch (name) {
            case "sin": y = Math.sin(radians); break;
            case "cos": y = Math.cos(radians); break;
            case "tg": {
                double c = Math.cos(radians);
                if (c == 0.0) throw new EvalException("Тангенс не определён");
                y = Math.tan(radians); break;
            }
            case "ctg": {
                double s = Math.sin(radians);
                if (s == 0.0) throw new EvalException("Котангенс не определён");
                y = Math.cos(radians) / s; break;
            }
            case "sec": {
                double c = Math.cos(radians);
                if (c == 0.0) throw new EvalException("Секанс не определён");
                y = 1.0 / c; break;
            }
            case "cosec": {
                double s = Math.sin(radians);
                if (s == 0.0) throw new EvalException("Косеканс не определён");
                y = 1.0 / s; break;
            }
            case "arcsin": {
                if (raw < -1.0 || raw > 1.0) throw new EvalException("Аргумент arcsin должен быть от -1 до 1");
                y = fromRadians(Math.asin(raw), mode); break;
            }
            case "arccos": {
                if (raw < -1.0 || raw > 1.0) throw new EvalException("Аргумент arccos должен быть от -1 до 1");
                y = fromRadians(Math.acos(raw), mode); break;
            }
            case "arctg": y = fromRadians(Math.atan(raw), mode); break;
            case "arcctg": y = fromRadians(TRUE_PI.divide(TWO, MC).doubleValue() - Math.atan(raw), mode); break;
            default: throw new EvalException("Неизвестная функция: " + name);
        }
        if (Double.isNaN(y) || Double.isInfinite(y)) throw new EvalException("Функция " + name + " не определена");
        return BigDecimal.valueOf(y);
    }

    private static BigDecimal hyperbolic(String name, BigDecimal x) throws EvalException {
        double raw = x.doubleValue();
        if (!Double.isInfinite(raw) && Math.abs(raw) <= 700.0) {
            double y;
            if ("sh".equals(name)) y = Math.sinh(raw);
            else if ("ch".equals(name)) y = Math.cosh(raw);
            else if ("tgh".equals(name)) y = Math.tanh(raw);
            else {
                double s = Math.sinh(raw);
                if (s == 0.0) throw new EvalException("Гиперболический котангенс не определён");
                y = Math.cosh(raw) / s;
            }
            return BigDecimal.valueOf(y);
        }
        BigDecimal ex = expBig(x);
        BigDecimal emx = expBig(x.negate());
        if ("sh".equals(name)) return ex.subtract(emx, MC).divide(TWO, MC);
        if ("ch".equals(name)) return ex.add(emx, MC).divide(TWO, MC);
        if ("tgh".equals(name)) return ex.subtract(emx, MC).divide(ex.add(emx, MC), MC);
        if (ex.subtract(emx, MC).signum() == 0) throw new EvalException("Гиперболический котангенс не определён");
        return ex.add(emx, MC).divide(ex.subtract(emx, MC), MC);
    }

    private static double toRadians(double v, AngleMode mode) {
        if (mode == AngleMode.DEG) return v * TRUE_PI.doubleValue() / 180.0;
        if (mode == AngleMode.GRAD) return v * TRUE_PI.doubleValue() / 200.0;
        return v;
    }

    private static double fromRadians(double v, AngleMode mode) {
        if (mode == AngleMode.DEG) return v * 180.0 / TRUE_PI.doubleValue();
        if (mode == AngleMode.GRAD) return v * 200.0 / TRUE_PI.doubleValue();
        return v;
    }

    public static BigDecimal sqrt(BigDecimal x) throws EvalException {
        if (x.signum() < 0) throw new EvalException("Корень из отрицательного числа");
        if (x.signum() == 0) return ZERO;
        BigDecimal a = x;
        int e = Math.floorDiv(a.precision() - a.scale(), 2);
        BigDecimal guess = BigDecimal.ONE.scaleByPowerOfTen(e);
        for (int i = 0; i < 200; i++) {
            BigDecimal next = guess.add(a.divide(guess, MC), MC).divide(TWO, MC);
            if (next.compareTo(guess) == 0) return next;
            if (next.subtract(guess).abs().compareTo(new BigDecimal("1e-45")) < 0) return next;
            guess = next;
        }
        return guess;
    }

    public static void checkRange(BigDecimal v) throws EvalException {
        if (v.signum() == 0) return;
        int adj = adjustedExponent(v);
        if (adj > 4932) throw new EvalException("Переполнение: слишком большое число");
    }

    public static BigDecimal power(BigDecimal base, BigDecimal exponent) throws EvalException {
        if (exponent.signum() == 0) return ONE;
        BigDecimal e = exponent.stripTrailingZeros();
        if (e.scale() <= 0) {
            BigInteger n;
            try { n = e.toBigIntegerExact(); }
            catch (ArithmeticException ex) { throw new EvalException("Некорректная степень"); }
            return powInteger(base, n);
        }
        if (base.signum() == 0) {
            if (exponent.signum() > 0) return ZERO;
            throw new EvalException("Ноль нельзя возвести в отрицательную степень");
        }
        if (base.signum() < 0) throw new EvalException("Отрицательное число нельзя возвести в дробную степень");

        BigDecimal prefix = e;
        for (int k = 1; k <= 4; k++) {
            prefix = prefix.multiply(TWO);
            if (prefix.stripTrailingZeros().scale() <= 0) {
                BigInteger num = prefix.toBigIntegerExact();
                BigDecimal root = base;
                for (int j = 0; j < k; j++) root = sqrt(root);
                return powInteger(root, num);
            }
        }
        return expBig(e.multiply(ln(base), MC));
    }

    private static double log10Abs(BigDecimal base) {
        BigDecimal a = base.abs();
        int e = adjustedExponent(a);
        BigDecimal m = a.scaleByPowerOfTen(-e);
        return e + Math.log10(m.doubleValue());
    }

    private static BigDecimal powInteger(BigDecimal base, BigInteger n) throws EvalException {
        if (n.signum() == 0) return ONE;
        if (base.signum() == 0) {
            if (n.signum() < 0) throw new EvalException("Ноль нельзя возвести в отрицательную степень");
            return ZERO;
        }
        if (base.compareTo(ONE) == 0) return ONE;
        if (base.compareTo(ONE.negate()) == 0) return n.testBit(0) ? ONE.negate() : ONE;
        if (n.abs().compareTo(BigInteger.valueOf(20000)) > 0) throw new EvalException("Слишком большая степень");
        try {
            int k = n.abs().intValueExact();
            if (k > 1) {
                double lg = log10Abs(base) * k;
                if (Double.isFinite(lg) && Math.abs(lg) > 5000) throw new EvalException("Переполнение: слишком большое число");
            }
            BigDecimal p = base.pow(k, MC);
            if (n.signum() < 0) p = ONE.divide(p, MC);
            checkRange(p);
            return p;
        } catch (ArithmeticException ex) {
            throw new EvalException("Ошибка возведения в степень");
        }
    }

    public static BigDecimal factorial(BigDecimal x) throws EvalException {
        if (x.signum() < 0) throw new EvalException("Факториал отрицательного числа не определён");
        BigDecimal rounded = x.setScale(0, RoundingMode.HALF_UP);
        if (rounded.compareTo(BigDecimal.valueOf(1754)) > 0) throw new EvalException("Слишком большое число для факториала");
        int n = rounded.intValueExact();
        BigInteger r = BigInteger.ONE;
        for (int i = 2; i <= n; i++) r = r.multiply(BigInteger.valueOf(i));
        return new BigDecimal(r);
    }

    public static BigDecimal ln(BigDecimal x) throws EvalException {
        if (x.signum() <= 0) throw new EvalException("Логарифм определён только для положительных чисел");
        int e = x.precision() - x.scale() - 1;
        BigDecimal m = x.scaleByPowerOfTen(-e);
        double md = m.doubleValue();
        BigDecimal part = BigDecimal.valueOf(Math.log(md));
        BigDecimal res = part.add(new BigDecimal(e).multiply(LN10, MC), MC);
        checkRange(res);
        return res;
    }

    public static BigDecimal expBig(BigDecimal x) throws EvalException {
        if (x.signum() == 0) return ONE;
        BigDecimal y = x.divide(LN10, MC);
        BigDecimal q = y.setScale(0, RoundingMode.FLOOR);
        if (q.compareTo(BigDecimal.valueOf(4932)) > 0) throw new EvalException("Переполнение: слишком большое число");
        if (q.compareTo(BigDecimal.valueOf(-5000)) < 0) return ZERO;
        BigDecimal frac = y.subtract(q, MC);
        double m = Math.pow(10.0, frac.doubleValue());
        BigDecimal res = BigDecimal.valueOf(m).multiply(BigDecimal.ONE.scaleByPowerOfTen(q.intValueExact()), MC);
        checkRange(res);
        return res;
    }
}
