package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.billing.QuotaService;
import com.yourapp.expenseinvoice.notification.EmailOutboxService;
import com.yourapp.expenseinvoice.reporting.ReportingProperties;
import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.customer.Customer;
import com.yourapp.expenseinvoice.customer.CustomerRepository;
import com.yourapp.expenseinvoice.invoice.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Every method runs inside the caller tenant's transaction (TenantContext is set by the filter BEFORE
 * the transaction opens, see phase-2 notes). Tenant isolation comes from @TenantId; nothing here
 * accepts a tenant id.
 */
@Service
@RequiredArgsConstructor
public class InvoiceService {

    public static final String INVOICE_SEQUENCE = "INVOICE";

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final CustomerRepository customers;
    private final TenantSequenceService sequences;
    private final InvoiceMapper mapper;
    private final EmailOutboxService emails;
    private final ReportingProperties zone;
    private final QuotaService quota;

    @Transactional
    public InvoiceResponse create(InvoiceRequest r) {
        Customer customer = findCustomer(r.customerId());
        quota.checkNewInvoice(); // before the number, so a refused invoice never takes one
        // Allocate the number LAST: the sequence row lock is held until commit, so keep the work before it small.
        String number = formatNumber(sequences.next(INVOICE_SEQUENCE));
        Invoice invoice = new Invoice(customer, number, r.issueDate(), r.dueDate(),
                r.currency().toUpperCase(Locale.ROOT), r.notes(), toData(r.lineItems()));
        return toResponse(invoices.saveAndFlush(invoice));
    }

    @Transactional
    public InvoiceResponse update(UUID id, InvoiceRequest r) {
        if (r.version() == null) {
            throw new BusinessRuleException("version is required when updating an invoice");
        }
        Invoice invoice = invoices.findWithLines(id).orElseThrow(() -> notFound(id));
        if (!r.version().equals(invoice.getVersion())) {
            throw new com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException(
                    "Invoice was modified by someone else (version " + invoice.getVersion() + "); reload and retry");
        }
        invoice.updateDraft(findCustomer(r.customerId()), r.issueDate(), r.dueDate(),
                r.currency().toUpperCase(Locale.ROOT), r.notes(), toData(r.lineItems()));
        return toResponse(invoices.saveAndFlush(invoice));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse get(UUID id) {
        return toResponse(invoices.findWithLines(id).orElseThrow(() -> notFound(id)));
    }

    @Transactional(readOnly = true)
    public PagedModel<InvoiceSummaryResponse> list(InvoiceStatus status, UUID customerId, Boolean overdue, Pageable pageable) {
        LocalDate today = LocalDate.now(zone.zone());
        Specification<Invoice> spec = Specification.where(InvoiceSpecifications.withStatus(status))
                .and(InvoiceSpecifications.forCustomer(customerId))
                .and(InvoiceSpecifications.overdue(overdue, today));
        return new PagedModel<>(invoices.findAll(spec, pageable).map(i -> mapper.toSummary(i, today)));
    }

    @Transactional
    public InvoiceResponse send(UUID id) {
        Invoice invoice = invoices.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        invoice.send();
        emails.invoiceSent(invoice);
        return reload(invoice);
    }

    @Transactional
    public InvoiceResponse voidInvoice(UUID id) {
        Invoice invoice = invoices.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        invoice.voidInvoice();
        return reload(invoice);
    }

    @Transactional
    public PaymentResponse recordPayment(UUID invoiceId, PaymentRequest r) {
        // Lock the invoice row: serialises concurrent payments so the balance check is race-free.
        Invoice invoice = invoices.findByIdForUpdate(invoiceId).orElseThrow(() -> notFound(invoiceId));
        invoice.applyPayment(Money.round(r.amount()));
        Payment payment = payments.save(new Payment(invoice, Money.round(r.amount()), r.method(),
                r.paidAt() == null ? Instant.now() : r.paidAt(), r.reference()));
        invoices.flush();
        emails.paymentReceived(payment);
        return mapper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listPayments(UUID invoiceId) {
        if (!invoices.existsById(invoiceId)) {
            throw notFound(invoiceId);
        }
        return payments.findByInvoice_IdOrderByPaidAtAscIdAsc(invoiceId).stream().map(mapper::toResponse).toList();
    }

    // ---- helpers ----

    static String formatNumber(long n) {
        return String.format("INV-%04d", n);
    }

    private Customer findCustomer(UUID id) {
        return customers.findById(id).orElseThrow(() -> new ResourceNotFoundException("Customer", id));
    }

    private static List<LineItemData> toData(List<LineItemRequest> lines) {
        return lines.stream()
                .map(l -> new LineItemData(l.description(), l.quantity(), l.unitPrice(), l.taxRate()))
                .toList();
    }

    private InvoiceResponse reload(Invoice invoice) {
        invoices.flush();
        return toResponse(invoice);
    }

    private InvoiceResponse toResponse(Invoice invoice) {
        return mapper.toResponse(invoice, LocalDate.now(zone.zone()));
    }

    private static ResourceNotFoundException notFound(UUID id) {
        return new ResourceNotFoundException("Invoice", id);
    }
}
