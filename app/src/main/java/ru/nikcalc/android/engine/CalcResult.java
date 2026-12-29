package ru.nikcalc.android.engine;

import java.math.BigDecimal;

public class CalcResult {
    /** Numeric result, null for a formatted non-numeric result such as a time sum. */
    public BigDecimal number;
    /** Display text. */
    public String text;

    public CalcResult(BigDecimal number, String text) {
        this.number = number;
        this.text = text;
    }

    public CalcResult(String text) {
        this.text = text;
    }
}
