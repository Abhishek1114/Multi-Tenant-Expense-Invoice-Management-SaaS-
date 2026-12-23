package com.yourapp.expenseinvoice.document;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/branding")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BrandingController {

    public record AddressRequest(@Size(max = 500) String address) {}

    public record BrandingResponse(String name, String address, boolean hasLogo) {}

    private final BrandingService service;

    @GetMapping
    public BrandingResponse get() {
        BrandingService.Branding b = service.current();
        return new BrandingResponse(b.name(), b.address(), b.logoDataUri() != null);
    }

    @PutMapping
    public BrandingResponse updateAddress(@Valid @RequestBody AddressRequest request) {
        service.updateAddress(request.address());
        return get();
    }

    @PutMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BrandingResponse updateLogo(@RequestPart("file") MultipartFile file) {
        service.updateLogo(file);
        return get();
    }
}
