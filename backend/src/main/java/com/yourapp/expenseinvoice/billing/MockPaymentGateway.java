package com.yourapp.expenseinvoice.billing;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** No money moves: only the token "tok_ok" is accepted. */
@Component
public class MockPaymentGateway implements PaymentGateway {
    @Override
    public boolean charge(String paymentToken, BigDecimal amount, String currency) {
        return "tok_ok".equals(paymentToken);
    }
}
