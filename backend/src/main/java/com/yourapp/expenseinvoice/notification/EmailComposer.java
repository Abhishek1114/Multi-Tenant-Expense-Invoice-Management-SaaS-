package com.yourapp.expenseinvoice.notification;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.document.BrandingService;
import com.yourapp.expenseinvoice.document.InvoicePdfService;
import com.yourapp.expenseinvoice.expense.ApprovalStep;
import com.yourapp.expenseinvoice.expense.Expense;
import com.yourapp.expenseinvoice.expense.ExpenseRepository;
import com.yourapp.expenseinvoice.invoice.Invoice;
import com.yourapp.expenseinvoice.invoice.InvoiceRepository;
import com.yourapp.expenseinvoice.invoice.InvoiceStatus;
import com.yourapp.expenseinvoice.invoice.Payment;
import com.yourapp.expenseinvoice.invoice.PaymentRepository;

import lombok.RequiredArgsConstructor;

/** Builds a mail from current data. Empty means "no longer relevant" (for example: paid or voided). */
@Component
@RequiredArgsConstructor
class EmailComposer {

    record Mail(String to, String subject, String html, InvoicePdfService.Pdf attachment) {}

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final ExpenseRepository expenses;
    private final BrandingService branding;
    private final InvoicePdfService pdfs;
    private final TemplateEngine templates;

    /** Call inside a transaction (lazy associations). */
    Optional<Mail> compose(EmailOutbox e) {
        return switch (e.getType()) {
            case INVOICE_SENT, INVOICE_REMINDER -> invoiceMail(e);
            case PAYMENT_RECEIVED -> paymentMail(e);
            case EXPENSE_DECISION -> expenseMail(e);
        };
    }

    private Optional<Mail> invoiceMail(EmailOutbox e) {
        Invoice i = invoices.findById(e.getReferenceId()).orElse(null);
        if (i == null || i.getStatus() == InvoiceStatus.VOID) {
            return Optional.empty();
        }
        boolean reminder = e.getType() == EmailType.INVOICE_REMINDER;
        if (reminder && !i.getStatus().acceptsPayments()) {
            return Optional.empty();
        }
        String subject = (reminder ? "Payment reminder: " : "Invoice ") + i.getNumber();
        return Optional.of(mail(e, subject, reminder ? "mail/invoice-reminder" : "mail/invoice-sent",
                Map.of("customerName", i.getCustomer().getName(), "number", i.getNumber(),
                        "dueDate", i.getDueDate().toString(),
                        "amount", amount(i.getCurrency(), i.getBalanceDue())),
                pdfs.render(i.getId())));
    }

    private Optional<Mail> paymentMail(EmailOutbox e) {
        Payment p = payments.findById(e.getReferenceId()).orElse(null);
        if (p == null) {
            return Optional.empty();
        }
        Invoice i = p.getInvoice();
        return Optional.of(mail(e, "Payment received for " + i.getNumber(), "mail/payment-received",
                Map.of("customerName", i.getCustomer().getName(), "number", i.getNumber(),
                        "amount", amount(i.getCurrency(), p.getAmount()),
                        "balance", amount(i.getCurrency(), i.getBalanceDue())),
                null));
    }

    private Optional<Mail> expenseMail(EmailOutbox e) {
        UUID id = e.getReferenceId();
        Expense x = expenses.findWithSteps(id).orElse(null);
        if (x == null) {
            return Optional.empty();
        }
        String decision = x.getStatus().name().equals("REJECTED") ? "rejected" : "approved";
        String comment = x.getSteps().stream().map(ApprovalStep::getComment)
                .filter(c -> c != null && !c.isBlank()).reduce((first, last) -> last).orElse("");
        return Optional.of(mail(e, "Your expense was " + decision, "mail/expense-decision",
                Map.of("decision", decision, "amount", amount(x.getCurrency(), x.getAmount()),
                        "date", x.getExpenseDate().toString(), "comment", comment),
                null));
    }

    private Mail mail(EmailOutbox e, String subject, String template, Map<String, Object> vars,
                      InvoicePdfService.Pdf attachment) {
        Context ctx = new Context();
        ctx.setVariables(vars);
        ctx.setVariable("company", branding.current().name());
        return new Mail(e.getRecipient(), subject, templates.process(template, ctx), attachment);
    }

    private static String amount(String currency, java.math.BigDecimal v) {
        return currency + " " + Money.display(v).toPlainString();
    }
}
