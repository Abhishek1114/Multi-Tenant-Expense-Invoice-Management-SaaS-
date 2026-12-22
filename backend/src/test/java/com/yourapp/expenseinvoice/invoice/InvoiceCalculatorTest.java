package com.yourapp.expenseinvoice.invoice;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InvoiceCalculatorTest {

    private static BigDecimal bd(String v) { return new BigDecimal(v); }

    @Test
    void lineAmountsAreRoundedHalfUpToTwoDecimals() {
        // 3 x 0.335 = 1.005 -> 1.01 (HALF_UP); tax 18% of 1.01 = 0.1818 -> 0.18
        var a = InvoiceCalculator.line(bd("3"), bd("0.335"), bd("18"));
        assertThat(a.subtotal()).isEqualByComparingTo("1.01");
        assertThat(a.tax()).isEqualByComparingTo("0.18");
        assertThat(a.subtotal().scale()).isEqualTo(2);
    }

    @Test
    void nullTaxRateMeansZeroTax() {
        assertThat(InvoiceCalculator.line(bd("2"), bd("10"), null).tax()).isEqualByComparingTo("0.00");
    }

    @Test
    void totalsAreSumsOfRoundedLines_soLinesAlwaysAddUp() {
        // Three lines of 0.10 at 5% tax: each line tax 0.005 -> 0.01, invoice tax 0.03 (not round(0.015)=0.02)
        var line = InvoiceCalculator.line(bd("1"), bd("0.10"), bd("5"));
        var t = InvoiceCalculator.totals(List.of(line, line, line));
        assertThat(t.subtotal()).isEqualByComparingTo("0.30");
        assertThat(t.tax()).isEqualByComparingTo("0.03");
        assertThat(t.total()).isEqualByComparingTo("0.33");
    }

    @Test
    void largeValuesDoNotLosePrecision() {
        var a = InvoiceCalculator.line(bd("1234567.1234"), bd("9999.9999"), bd("12.5"));
        assertThat(a.subtotal()).isEqualByComparingTo("12345671110.54");
    }

    @Test
    void emptyInvoiceTotalsZero() {
        assertThat(InvoiceCalculator.totals(List.of()).total()).isEqualByComparingTo("0.00");
    }
}
