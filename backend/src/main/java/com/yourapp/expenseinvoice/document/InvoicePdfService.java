package com.yourapp.expenseinvoice.document;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.invoice.Invoice;
import com.yourapp.expenseinvoice.invoice.InvoiceRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InvoicePdfService {

    public record Pdf(String filename, byte[] content) {}

    public record Line(String description, String quantity, String unitPrice, String taxRate, String total) {}

    private final InvoiceRepository invoices;
    private final BrandingService branding;
    private final TemplateEngine templates;

    /** Every amount is read from the database; nothing is recalculated from quantities and prices. */
    @Transactional(readOnly = true)
    public Pdf render(UUID invoiceId) {
        Invoice i = invoices.findWithLines(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        List<Line> lines = i.getLineItems().stream()
                .map(l -> new Line(l.getDescription(),
                        l.getQuantity().stripTrailingZeros().toPlainString(),
                        money(l.getUnitPrice()),
                        l.getTaxRate().stripTrailingZeros().toPlainString() + "%",
                        money(l.getLineSubtotal().add(l.getLineTax()))))
                .toList();

        Context ctx = new Context();
        ctx.setVariable("brand", branding.current());
        ctx.setVariable("invoice", i);
        ctx.setVariable("customer", i.getCustomer());
        ctx.setVariable("lines", lines);
        ctx.setVariable("subtotal", money(i.getSubtotal()));
        ctx.setVariable("tax", money(i.getTax()));
        ctx.setVariable("total", money(i.getTotal()));
        ctx.setVariable("paid", money(i.getAmountPaid()));
        ctx.setVariable("balance", money(i.getBalanceDue()));
        String html = templates.process("pdf/invoice", ctx);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            font(builder, "NotoSans-Regular.ttf", 400);
            font(builder, "NotoSans-Bold.ttf", 700);
            builder.withHtmlContent(html, null);
            builder.toStream(out);
            builder.run();
            return new Pdf(i.getNumber() + ".pdf", out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("PDF generation failed for " + i.getNumber(), e);
        }
    }

    private static void font(PdfRendererBuilder builder, String file, int weight) {
        builder.useFont(() -> InvoicePdfService.class.getResourceAsStream("/fonts/" + file),
                "Noto Sans", weight, BaseRendererBuilder.FontStyle.NORMAL, true);
    }

    private static String money(java.math.BigDecimal v) {
        return String.format(java.util.Locale.US, "%,.2f", Money.display(v));
    }
}
