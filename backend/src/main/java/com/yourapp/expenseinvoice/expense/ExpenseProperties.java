package com.yourapp.expenseinvoice.expense;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.math.BigDecimal;
import java.nio.file.Path;

/** app.expense.* . Threshold is compared with the raw amount (no FX in this system, so it is currency-agnostic). */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.expense")
public class ExpenseProperties {
    /** Expenses above this also need a FINANCE approval and a receipt. */
    private BigDecimal financeApprovalThreshold = new BigDecimal("1000.00");
    private Path receiptsDir = Path.of("./data/receipts");
    private DataSize maxReceiptSize = DataSize.ofMegabytes(5);
}
