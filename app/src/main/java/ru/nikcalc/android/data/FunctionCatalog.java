package ru.nikcalc.android.data;

public final class FunctionCatalog {
    private FunctionCatalog() {}
    public static final String[] FUNCTIONS = {
            "sin", "cos", "tg", "ctg", "arcsin", "arccos", "arctg", "arcctg",
            "sh", "ch", "tgh", "ctgh", "lg", "ln", "exp", "abs", "sec", "cosec", "F", "D"
    };
    public static final String[] DESCRIPTIONS = {
            "sin(x) — синус значения x",
            "cos(x) — косинус значения x",
            "tg(x) — тангенс значения x",
            "ctg(x) — котангенс значения x",
            "arcsin(x) — арксинус значения x",
            "arccos(x) — арккосинус значения x",
            "arctg(x) — арктангенс значения x",
            "arcctg(x) — арккотангенс значения x",
            "sh(x) — гиперболический синус",
            "ch(x) — гиперболический косинус",
            "tgh(x) — гиперболический тангенс",
            "ctgh(x) — гиперболический котангенс",
            "lg(x) — десятичный логарифм",
            "ln(x) — натуральный логарифм",
            "exp(x) — e в степени x",
            "abs(x) — абсолютная величина",
            "sec(x) — секанс",
            "cosec(x) — косеканс",
            "F(x) — площадь круга диаметром x: πx²/4",
            "D(x) — диаметр круга площадью x: √(4x/π)",
            "x^y — возведение в степень (левоассоциативно)",
            "x! — факториал; дробное x округляется до целого"
    };
}
