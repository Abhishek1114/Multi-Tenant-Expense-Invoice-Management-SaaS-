package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.billing.QuotaService;
import com.yourapp.expenseinvoice.notification.EmailOutboxService;
import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.expense.dto.*;
import com.yourapp.expenseinvoice.team.ReportingLine;
import com.yourapp.expenseinvoice.team.ReportingLineService;
import lombok.RequiredArgsConstructor;

import org.mapstruct.ReportingPolicy;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Tenant isolation comes from @TenantId (the tenant is set before the transaction opens, see phase-2 notes).
 * Visibility is enforced by ApprovalPolicy / ExpenseSpecifications: an expense the actor may not see is a 404.
 */
@Service
@RequiredArgsConstructor
public class ExpenseService {

    public record ReceiptDownload(Resource resource, String filename, String contentType, long size) {}

    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;
    private final ExpenseStatusHistoryRepository historyRepo;
    private final ReportingLineService reporting;
    private final ReceiptService receipts;
    private final ExpenseProperties props;
    private final ExpenseMapper mapper;
    private final EmailOutboxService emails;
    private final QuotaService quota;

    // ---------- drafting ----------

    @Transactional
    public ExpenseResponse create(Actor actor, ExpenseRequest r) {
        Expense e = new Expense(actor.userId(), activeCategory(r.categoryId()), Money.round(r.amount()),
                r.currency().toUpperCase(Locale.ROOT), r.expenseDate(), r.description());
        expenses.save(e);
        log(e, ExpenseAction.CREATE, null, actor, null);
        return mapper.toResponse(e);
    }

    @Transactional
    public ExpenseResponse update(Actor actor, UUID id, ExpenseRequest r) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireOwner(e, actor, "edit");
        e.updateDraft(activeCategory(r.categoryId()), Money.round(r.amount()),
                r.currency().toUpperCase(Locale.ROOT), r.expenseDate(), r.description());
        log(e, ExpenseAction.UPDATE, ExpenseStatus.DRAFT, actor, null);
        return mapper.toResponse(e);
    }

    @Transactional
    public void delete(Actor actor, UUID id) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireOwner(e, actor, "delete");
        if (e.getStatus() != ExpenseStatus.DRAFT) {
            throw new com.yourapp.expenseinvoice.common.exception.ConflictException("Only DRAFT expenses can be deleted");
        }
        String key = e.getReceiptKey();
        expenses.delete(e);
        expenses.flush();
        receipts.delete(key);
    }

    // ---------- reading ----------

    @Transactional(readOnly = true)
    public ExpenseResponse get(Actor actor, UUID id) {
        return mapper.toResponse(loadVisible(actor, id, false));
    }

    @Transactional(readOnly = true)
    public PagedModel<ExpenseSummaryResponse> list(Actor actor, ExpenseStatus status, UUID categoryId, UUID submittedBy,
                                                   LocalDate from, LocalDate to, Pageable pageable) {
        Specification<Expense> spec = Specification.where(ExpenseSpecifications.visibleTo(actor))
                .and(ExpenseSpecifications.status(status))
                .and(ExpenseSpecifications.category(categoryId))
                .and(ExpenseSpecifications.submittedBy(submittedBy))
                .and(ExpenseSpecifications.dateFrom(from))
                .and(ExpenseSpecifications.dateTo(to));
        return new PagedModel<>(expenses.findAll(spec, pageable).map(mapper::toSummary));
    }

    @Transactional(readOnly = true)
    public PagedModel<ExpenseSummaryResponse> pendingApproval(Actor actor, Pageable pageable) {
        Specification<Expense> spec = Specification.where(ExpenseSpecifications.visibleTo(actor))
                .and(ExpenseSpecifications.pendingFor(actor));
        return new PagedModel<>(expenses.findAll(spec, pageable).map(mapper::toSummary));
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(Actor actor, UUID id) {
        loadVisible(actor, id, false);
        return historyRepo.findByExpenseIdOrderByCreatedAtAscIdAsc(id).stream().map(mapper::toResponse).toList();
    }

    // ---------- workflow ----------

    @Transactional
    public ExpenseResponse submit(Actor actor, UUID id) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireOwner(e, actor, "submit");
        ExpenseStatus from = e.getStatus();
        UUID manager = reporting.managerOf(actor.userId()).orElse(null);
        e.submit(manager, props.getFinanceApprovalThreshold(), Instant.now());
        log(e, ExpenseAction.SUBMIT, from, actor, null);
        return flushAndMap(e);
    }

    @Transactional
    public ExpenseResponse approve(Actor actor, UUID id, String comment) {
        return decide(actor, id, true, comment);
    }

    @Transactional
    public ExpenseResponse reject(Actor actor, UUID id, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new BusinessRuleException("A comment is required when rejecting an expense");
        }
        return decide(actor, id, false, comment);
    }

    private ExpenseResponse decide(Actor actor, UUID id, boolean approve, String comment) {
        Expense e = loadVisible(actor, id, true);
        if (e.getStatus() != ExpenseStatus.SUBMITTED) {
            throw new com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException(
                    "Expense is " + e.getStatus() + " and cannot be approved or rejected");
        }
        ApprovalPolicy.requireMayDecide(e, actor);
        ApprovalStage stage = e.getCurrentStage();
        ExpenseStatus from = e.getStatus();
        e.decide(actor.userId(), approve, comment, Instant.now());
        ExpenseAction action = !approve ? ExpenseAction.REJECT : e.isDecided() ? ExpenseAction.APPROVE : ExpenseAction.APPROVE_STAGE;
        String note = action == ExpenseAction.APPROVE_STAGE ? stage + " approved" + (comment == null ? "" : ": " + comment) : comment;
        log(e, action, from, actor, note);
        if (e.isDecided()) {
            emails.expenseDecided(e);
        }
        return flushAndMap(e);
    }

    @Transactional
    public ExpenseResponse reimburse(Actor actor, UUID id, String reference) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireMayReimburse(e, actor);
        ExpenseStatus from = e.getStatus();
        e.reimburse(reference, Instant.now());
        log(e, ExpenseAction.REIMBURSE, from, actor, reference);
        return flushAndMap(e);
    }

    // ---------- receipts ----------

    @Transactional
    public ExpenseResponse attachReceipt(Actor actor, UUID id, MultipartFile file) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireOwner(e, actor, "attach a receipt to");
        if (e.getStatus() != ExpenseStatus.DRAFT) {
            throw new com.yourapp.expenseinvoice.common.exception.ConflictException("Receipts can only be attached to a DRAFT expense");
        }
        String oldKey = e.getReceiptKey();
        // Before the file is written to disk. An empty or missing file is rejected by store().
        if (file != null) {
            quota.checkStorage(file.getSize(), e.getReceiptSize() == null ? 0 : e.getReceiptSize());
        }
        ReceiptService.Stored s = receipts.store(e.getId(), file);
        e.attachReceipt(s.key(), s.filename(), s.contentType(), s.size());
        log(e, ExpenseAction.RECEIPT_ATTACHED, ExpenseStatus.DRAFT, actor, s.filename());
        expenses.flush();
        receipts.delete(oldKey);
        return mapper.toResponse(e);
    }

    @Transactional
    public ExpenseResponse removeReceipt(Actor actor, UUID id) {
        Expense e = loadVisible(actor, id, true);
        ApprovalPolicy.requireOwner(e, actor, "remove the receipt from");
        String key = e.getReceiptKey();
        e.clearReceipt();
        log(e, ExpenseAction.RECEIPT_REMOVED, ExpenseStatus.DRAFT, actor, null);
        expenses.flush();
        receipts.delete(key);
        return mapper.toResponse(e);
    }

    @Transactional(readOnly = true)
    public ReceiptDownload receipt(Actor actor, UUID id) {
        Expense e = loadVisible(actor, id, false);
        if (!e.hasReceipt()) {
            throw new ResourceNotFoundException("Receipt", id);
        }
        return new ReceiptDownload(receipts.load(e.getReceiptKey()), e.getReceiptFilename(),
                e.getReceiptContentType(), e.getReceiptSize());
    }

    // ---------- helpers ----------

    /** Loads by id (tenant-scoped), then applies the visibility rule: not visible == not found. */
    private Expense loadVisible(Actor actor, UUID id, boolean lock) {
        Expense e = (lock ? expenses.findByIdForUpdate(id) : expenses.findWithSteps(id))
                .orElseThrow(() -> new ResourceNotFoundException("Expense", id));
        if (!ApprovalPolicy.canView(e, actor)) {
            throw new ResourceNotFoundException("Expense", id);
        }
        return e;
    }

    private ExpenseCategory activeCategory(UUID id) {
        ExpenseCategory c = categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("ExpenseCategory", id));
        if (!c.isActive()) {
            throw new BusinessRuleException("Category '" + c.getName() + "' is inactive");
        }
        return c;
    }

    private void log(Expense e, ExpenseAction action, ExpenseStatus from, Actor actor, String comment) {
        historyRepo.save(new ExpenseStatusHistory(e.getId(), action, from, e.getStatus(), actor.userId(), comment));
    }

    private ExpenseResponse flushAndMap(Expense e) {
        expenses.flush();
        return mapper.toResponse(e);
    }
}
