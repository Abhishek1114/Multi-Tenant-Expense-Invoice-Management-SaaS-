package com.yourapp.expenseinvoice.platform;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.tenant.TenantStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** Operator endpoints, outside tenant roles. Switched off (404) unless app.platform.api-key is set. */
@RestController
@RequestMapping("/platform/tenants")
public class PlatformController {

    private final PlatformService service;
    private final String apiKey;

    public PlatformController(PlatformService service, @Value("${app.platform.api-key:}") String apiKey) {
        this.service = service;
        this.apiKey = apiKey;
    }

    @GetMapping("/{id}")
    public PlatformService.TenantView get(@PathVariable UUID id,
                                          @RequestHeader(value = "X-Platform-Key", required = false) String key) {
        authorize(key);
        return service.get(id);
    }

    @PostMapping("/{id}/suspend")
    public PlatformService.TenantView suspend(@PathVariable UUID id,
                                              @RequestHeader(value = "X-Platform-Key", required = false) String key) {
        authorize(key);
        return service.setStatus(id, TenantStatus.SUSPENDED);
    }

    @PostMapping("/{id}/activate")
    public PlatformService.TenantView activate(@PathVariable UUID id,
                                               @RequestHeader(value = "X-Platform-Key", required = false) String key) {
        authorize(key);
        return service.setStatus(id, TenantStatus.ACTIVE);
    }

    private void authorize(String key) {
        if (apiKey.isBlank()) {
            throw new ResourceNotFoundException("Resource", "platform");
        }
        if (key == null || !MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_PLATFORM_KEY", "Invalid platform key");
        }
    }
}
