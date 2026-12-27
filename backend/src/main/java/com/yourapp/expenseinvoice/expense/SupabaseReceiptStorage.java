package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Receipts in a private Supabase Storage bucket. The key stays on the server. */
@Component
@ConditionalOnProperty(name = "RECEIPT_STORAGE", havingValue = "supabase")
class SupabaseReceiptStorage implements ReceiptStorage {

    private final RestClient http;
    private final String objects;

    SupabaseReceiptStorage(@Value("${SUPABASE_URL}") String url,
                           @Value("${SUPABASE_KEY}") String key,
                           @Value("${SUPABASE_BUCKET:receipts}") String bucket) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().requestFactory(factory).defaultHeaders(h -> {
            h.set("apikey", key);
            if (key.startsWith("ey")) {
                h.setBearerAuth(key); // legacy service_role keys are JWTs; sb_secret_ keys are not
            }
        }).build();
        this.objects = url.replaceAll("/+$", "") + "/storage/v1/object/" + bucket + "/";
    }

    @Override
    public void store(String key, InputStream in) throws IOException {
        http.post().uri(uri(key)).header("x-upsert", "true")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(in.readAllBytes()).retrieve().toBodilessEntity();
    }

    @Override
    public Resource load(String key) {
        try {
            byte[] bytes = http.get().uri(uri(key)).retrieve().body(byte[].class);
            if (bytes == null) {
                throw new ResourceNotFoundException("Receipt", key);
            }
            return new ByteArrayResource(bytes);
        } catch (HttpClientErrorException e) {
            if (isMissing(e)) {
                throw new ResourceNotFoundException("Receipt", key);
            }
            throw e;
        }
    }

    @Override
    public void delete(String key) {
        try {
            http.delete().uri(uri(key)).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException e) {
            if (!isMissing(e)) {
                throw e;
            }
        }
    }

    private URI uri(String key) {
        if (key.contains("..")) {
            throw new IllegalArgumentException("Illegal storage key");
        }
        return URI.create(objects + key.replace('\\', '/'));
    }

    private static boolean isMissing(HttpClientErrorException e) {
        // Storage can answer 400 with a "not found" body instead of 404.
        return e.getStatusCode().value() == 404
                || e.getResponseBodyAsString().toLowerCase().contains("not found")
                        && !e.getResponseBodyAsString().toLowerCase().contains("bucket");
    }
}
