package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.auth.CurrentUser;
import com.yourapp.expenseinvoice.expense.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Thin controller: every authenticated role may create/read own expenses; approvals and reimbursement are role-gated. */
@RestController
@RequestMapping("/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ExpenseRequest request) {
        return service.create(Actors.of(user), request);
    }

    @GetMapping
    public PagedModel<ExpenseSummaryResponse> list(
            @AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) ExpenseStatus status,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID submittedBy,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(Actors.of(user), status, categoryId, submittedBy, from, to, pageable);
    }

    @GetMapping("/pending-approval")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE','MANAGER')")
    public PagedModel<ExpenseSummaryResponse> pending(
            @AuthenticationPrincipal CurrentUser user,
            @PageableDefault(size = 20, sort = "submittedAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.pendingApproval(Actors.of(user), pageable);
    }

    @GetMapping("/{id}")
    public ExpenseResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.get(Actors.of(user), id);
    }

    @PutMapping("/{id}")
    public ExpenseResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                  @Valid @RequestBody ExpenseRequest request) {
        return service.update(Actors.of(user), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        service.delete(Actors.of(user), id);
    }

    @PostMapping("/{id}/submit")
    public ExpenseResponse submit(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.submit(Actors.of(user), id);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE','MANAGER')")
    public ExpenseResponse approve(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                   @Valid @RequestBody(required = false) DecisionRequest body) {
        return service.approve(Actors.of(user), id, body == null ? null : body.comment());
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE','MANAGER')")
    public ExpenseResponse reject(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                  @Valid @RequestBody(required = false) DecisionRequest body) {
        return service.reject(Actors.of(user), id, body == null ? null : body.comment());
    }

    @PostMapping("/{id}/reimburse")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public ExpenseResponse reimburse(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                     @Valid @RequestBody(required = false) ReimburseRequest body) {
        return service.reimburse(Actors.of(user), id, body == null ? null : body.reference());
    }

    @GetMapping("/{id}/history")
    public List<HistoryResponse> history(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.history(Actors.of(user), id);
    }

    // ---- receipts ----

    @PostMapping(value = "/{id}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseResponse attachReceipt(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                         @RequestPart("file") MultipartFile file) {
        return service.attachReceipt(Actors.of(user), id, file);
    }

    @GetMapping("/{id}/receipt")
    public ResponseEntity<Resource> downloadReceipt(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        ExpenseService.ReceiptDownload d = service.receipt(Actors.of(user), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .contentLength(d.size())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(d.resource());
    }

    @DeleteMapping("/{id}/receipt")
    public ExpenseResponse removeReceipt(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.removeReceipt(Actors.of(user), id);
    }
}
