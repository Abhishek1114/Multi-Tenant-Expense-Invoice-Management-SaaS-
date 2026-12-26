package com.yourapp.expenseinvoice.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Refuses to start in prod with a placeholder or development secret. */
@Component
@Profile("prod")
class ProdSecretCheck {

    ProdSecretCheck(JwtProperties props) {
        String s = String.valueOf(props.getSecret()).toLowerCase();
        if (s.startsWith("dev-only") || s.startsWith("test-only") || s.contains("change-me")) {
            throw new IllegalStateException("JWT_SECRET is a placeholder; set a random value");
        }
    }
}
