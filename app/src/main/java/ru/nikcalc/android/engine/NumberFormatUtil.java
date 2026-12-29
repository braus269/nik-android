package ru.nikcalc.android.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class NumberFormatUtil {
    private NumberFormatUtil() {}

    public static int adjustedExponent(BigDecimal x) {
        if (x.signum() == 0) return 0;
        BigDecimal a = x.abs();
        return a.precision() - a.scale() - 1;
    }

    public static String format(BigDecimal value, AppSettings settings) {
        if (value == null) return "";
        if (value.signum() == 0) return "0";
        int accuracy = Math.max(1, Math.min(16, settings.accuracy));
        int exp = adjustedExponent(value);
        boolean scientific = !settings.fixedPoint && (exp < -12 || exp > 20);
        if (scientific) {
            BigDecimal abs = value.abs();
            BigDecimal mant = abs.scaleByPowerOfTen(-exp);
            mant = mant.setScale(accuracy, RoundingMode.HALF_UP);
            if (mant.compareTo(BigDecimal.TEN) >= 0) {
                mant = mant.movePointLeft(1);
                exp++;
            }
            String sign = value.signum() < 0 ? "-" : "";
            String expStr = String.format("%+05d", exp);
            return sign + mant.toPlainString() + "E" + expStr;
        }
        BigDecimal rounded = value.setScale(accuracy, RoundingMode.HALF_UP).stripTrailingZeros();
        if (rounded.scale() < 0) rounded = rounded.setScale(0);
        if (rounded.signum() == 0) return "0";
        return rounded.toPlainString();
    }
}
