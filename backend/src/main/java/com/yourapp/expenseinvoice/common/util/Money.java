package com.yourapp.expenseinvoice.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Single place that defines money scale and rounding. */
public final class Money {
    /** Scale of computed amounts (line totals, tax, invoice totals, payments). */
    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE);

    private Money() {}

    public static BigDecimal round(BigDecimal v) {
        return v.setScale(SCALE, ROUNDING);
    }

    /** Display form (2 dp); DB keeps 4 dp. Null-safe. */
    public static BigDecimal display(BigDecimal v) {
        return v == null ? null : v.setScale(SCALE, ROUNDING);
    }
}
