package com.yourapp.expenseinvoice.notification;

import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Sends over HTTPS, because free Render services block SMTP ports. A failure is retried by the outbox. */
@Component
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "brevo")
class BrevoEmailSender implements EmailSender {

    private final RestClient http;
    private final String from;

    BrevoEmailSender(@Value("${BREVO_API_KEY}") String apiKey, @Value("${app.mail.from}") String from) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().requestFactory(factory)
                .baseUrl("https://api.brevo.com/v3").defaultHeader("api-key", apiKey).build();
        this.from = from;
    }

    @Override
    public void send(EmailComposer.Mail mail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sender", Map.of("email", from));
        body.put("to", List.of(Map.of("email", mail.to())));
        body.put("subject", mail.subject());
        body.put("htmlContent", mail.html());
        if (mail.attachment() != null) {
            body.put("attachment", List.of(Map.of(
                    "name", mail.attachment().filename(),
                    "content", Base64.getEncoder().encodeToString(mail.attachment().content()))));
        }
        http.post().uri("/smtp/email").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toBodilessEntity();
    }
}
