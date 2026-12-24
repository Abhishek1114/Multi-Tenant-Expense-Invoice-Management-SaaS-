package com.yourapp.expenseinvoice.document;

import com.yourapp.expenseinvoice.billing.QuotaService;
import java.io.IOException;
import java.util.Base64;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BrandingService {

    static final long MAX_LOGO_BYTES = 512 * 1024;

    /** logoDataUri is null without a logo. */
    public record Branding(String name, String address, String logoDataUri) {}

    private final TenantBrandingRepository repository;
    private final TenantRepository tenants;
    private final QuotaService quota;

    @Transactional(readOnly = true)
    public Branding current() {
        String name = tenants.findById(TenantContext.require()).orElseThrow().getName();
        TenantBranding b = repository.findCurrent().orElse(null);
        if (b == null) {
            return new Branding(name, null, null);
        }
        String logo = b.getLogo() == null ? null
                : "data:" + b.getLogoContentType() + ";base64," + Base64.getEncoder().encodeToString(b.getLogo());
        return new Branding(name, b.getAddress(), logo);
    }

    @Transactional
    public void updateAddress(String address) {
        TenantBranding b = repository.findCurrent().orElseGet(TenantBranding::new);
        b.setAddress(address);
        repository.save(b);
    }

    @Transactional
    public void updateLogo(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_LOGO_BYTES) {
            throw new BusinessRuleException("Logo must be a PNG or JPEG of at most 512 KB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessRuleException("Logo could not be read");
        }
        TenantBranding b = repository.findCurrent().orElseGet(TenantBranding::new);
        quota.checkStorage(bytes.length, b.getLogo() == null ? 0 : b.getLogo().length);
        b.setLogo(bytes);
        b.setLogoContentType(detectType(bytes));
        repository.save(b);
    }

    /** Decides from the file's first bytes, not from the client's Content-Type. */
    static String detectType(byte[] b) {
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        throw new BusinessRuleException("Logo must be a PNG or JPEG of at most 512 KB");
    }
}
