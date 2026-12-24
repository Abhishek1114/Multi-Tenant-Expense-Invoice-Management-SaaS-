package com.yourapp.expenseinvoice.billing;

import java.math.BigDecimal;

/** Replace the mock with a real provider behind this interface. */
public interface PaymentGateway {
    boolean charge(String paymentToken, BigDecimal amount, String currency);
}
