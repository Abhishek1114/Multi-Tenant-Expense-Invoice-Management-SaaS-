package com.yourapp.expenseinvoice.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Address used for per-IP limits. Set CLIENT_IP_HEADER only when every request passes through
 * a proxy that overwrites that header; otherwise a caller could forge it.
 */
@Component
class ClientIp {

    private final String header;

    ClientIp(@Value("${CLIENT_IP_HEADER:}") String header) {
        this.header = header;
    }

    String of(HttpServletRequest request) {
        String value = header.isBlank() ? null : request.getHeader(header);
        return value == null || value.isBlank() ? request.getRemoteAddr() : value.trim();
    }
}
