package com.yourapp.expenseinvoice.invoice;

import java.math.BigDecimal;

/** Validated input for one line; never carries amounts, those are computed. */
public record LineItemData(String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate) {}
