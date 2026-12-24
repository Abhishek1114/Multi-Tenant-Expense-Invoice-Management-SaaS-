package com.yourapp.expenseinvoice.invoice.recurring;

import com.yourapp.expenseinvoice.billing.QuotaExceededException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.customer.CustomerRepository;
import com.yourapp.expenseinvoice.invoice.InvoiceService;
import com.yourapp.expenseinvoice.reporting.ReportingProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecurringInvoiceService {

    private static final int MAX_CATCH_UP = 24;

    private final RecurringInvoiceRepository repository;
    private final CustomerRepository customers;
    private final InvoiceService invoices;
    private final ReportingProperties zone;
    private final TransactionTemplate tx;

    @Transactional
    public RecurringInvoiceResponse create(RecurringInvoiceRequest r) {
        if (customers.findById(r.customerId()).isEmpty()) {
            throw new ResourceNotFoundException("Customer", r.customerId());
        }
        if (r.startDate().isBefore(today())) {
            throw new BusinessRuleException("startDate must not be in the past");
        }
        if (r.endDate() != null && r.endDate().isBefore(r.startDate())) {
            throw new BusinessRuleException("endDate must not be before startDate");
        }
        boolean zeroTotal = r.lineItems().stream().allMatch(l -> l.unitPrice().compareTo(BigDecimal.ZERO) == 0);
        if (r.autoSend() && zeroTotal) {
            throw new BusinessRuleException("autoSend needs a total above zero");
        }
        return RecurringInvoiceResponse.of(repository.save(new RecurringInvoice(r)));
    }

    @Transactional(readOnly = true)
    public RecurringInvoiceResponse get(UUID id) {
        return RecurringInvoiceResponse.of(repository.findById(id).orElseThrow(() -> notFound(id)));
    }

    @Transactional(readOnly = true)
    public PagedModel<RecurringInvoiceResponse> list(Pageable pageable) {
        return new PagedModel<>(repository.findAll(pageable).map(RecurringInvoiceResponse::of));
    }

    @Transactional
    public RecurringInvoiceResponse pause(UUID id) {
        RecurringInvoice r = lock(id);
        r.pause();
        repository.flush();
        return RecurringInvoiceResponse.of(r);
    }

    @Transactional
    public RecurringInvoiceResponse resume(UUID id) {
        RecurringInvoice r = lock(id);
        r.resume(today());
        repository.flush();
        return RecurringInvoiceResponse.of(r);
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(lock(id));
    }

    /**
     * Generates the CURRENT tenant's due invoices. Not @Transactional: each invoice and its schedule
     * step commit together, and one broken template does not stop the others.
     */
    public void generateDue(LocalDate today) {
        for (UUID id : tx.execute(s -> repository.findDueIds(today))) {
            try {
                for (int i = 0; i < MAX_CATCH_UP && generateOne(id, today); i++) {
                    // next missed period
                }
            } catch (QuotaExceededException e) {
                // Schedules stay where they are and catch up after an upgrade or next month.
                log.warn("Recurring invoices paused for this run: {}", e.getMessage());
                return;
            } catch (RuntimeException e) {
                log.error("Recurring invoice {} failed", id, e);
            }
        }
    }

    private boolean generateOne(UUID id, LocalDate today) {
        return tx.execute(status -> {
            RecurringInvoice r = repository.findByIdForUpdate(id).orElse(null);
            if (r == null || !r.isDue(today)) {
                return false;
            }
            UUID invoiceId = invoices.create(r.nextInvoice()).id();
            if (r.isAutoSend()) {
                invoices.send(invoiceId);
            }
            r.advance();
            return true;
        });
    }

    private RecurringInvoice lock(UUID id) {
        return repository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
    }

    private LocalDate today() {
        return LocalDate.now(zone.zone());
    }

    private static ResourceNotFoundException notFound(UUID id) {
        return new ResourceNotFoundException("RecurringInvoice", id);
    }
}
