package com.yourapp.expenseinvoice.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/emails")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class EmailAdminController {

    private final EmailAdminService service;

    @GetMapping
    public PagedModel<EmailAdminService.MailView> list(
            @RequestParam(defaultValue = "FAILED") EmailStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(service.list(status, pageable));
    }

    @PostMapping("/{id}/retry")
    public EmailAdminService.MailView retry(@PathVariable UUID id) {
        return service.retry(id);
    }
}
