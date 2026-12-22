package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.util.Money;

import java.math.BigDecimal;
import java.util.List;

/**
 * All invoice arithmetic lives here (pure, no Spring) so it is trivially unit-testable.
 * Rules:
 *   lineSubtotal = round2(quantity * unitPrice)
 *   lineTax      = round2(lineSubtotal * taxRate / 100)      (taxRate is a percentage, e.g. 18.0)
 *   invoice subtotal / tax = SUM of the already-rounded line amounts (so lines always add up to the totals)
 *   total = subtotal + tax
 * Rounding is HALF_UP at scale 2.
 */
public final class InvoiceCalculator {

    private InvoiceCalculator() {}

    public record LineAmounts(BigDecimal subtotal, BigDecimal tax) {}

    public record Totals(BigDecimal subtotal, BigDecimal tax, BigDecimal total) {}

    public static LineAmounts line(BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate) {
        BigDecimal rate = taxRate == null ? BigDecimal.ZERO : taxRate;
        BigDecimal subtotal = Money.round(quantity.multiply(unitPrice));
        BigDecimal tax = Money.round(subtotal.multiply(rate).divide(BigDecimal.valueOf(100)));
        return new LineAmounts(subtotal, tax);
    }

    public static Totals totals(List<LineAmounts> lines) {
        BigDecimal subtotal = Money.ZERO;
        BigDecimal tax = Money.ZERO;
        for (LineAmounts l : lines) {
            subtotal = subtotal.add(l.subtotal());
            tax = tax.add(l.tax());
        }
        return new Totals(subtotal, tax, subtotal.add(tax));
    }
}
