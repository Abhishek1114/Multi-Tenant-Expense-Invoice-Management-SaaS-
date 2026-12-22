package com.yourapp.expenseinvoice.invoice.dto;

import com.yourapp.expenseinvoice.common.util.Money;

import java.math.BigDecimal;
import java.util.UUID;

public record LineItemResponse(UUID id, int position, String description, BigDecimal quantity,
                               BigDecimal unitPrice, BigDecimal taxRate,
                               BigDecimal lineSubtotal, BigDecimal lineTax) {
    public LineItemResponse {
        unitPrice = Money.display(unitPrice);
        lineSubtotal = Money.display(lineSubtotal);
        lineTax = Money.display(lineTax);
    }
}
