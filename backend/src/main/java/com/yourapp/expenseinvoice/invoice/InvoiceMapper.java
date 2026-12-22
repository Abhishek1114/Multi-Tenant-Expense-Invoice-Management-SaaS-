package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.invoice.dto.*;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.LocalDate;

@Mapper(componentModel = "spring")
public interface InvoiceMapper {

    @Mapping(target = "customerId", source = "invoice.customer.id")
    @Mapping(target = "customerName", source = "invoice.customer.name")
    @Mapping(target = "balanceDue", expression = "java(invoice.getBalanceDue())")
    @Mapping(target = "overdue", expression = "java(invoice.isOverdue(today))")
    InvoiceResponse toResponse(Invoice invoice, @Context LocalDate today);

    @Mapping(target = "customerId", source = "invoice.customer.id")
    @Mapping(target = "customerName", source = "invoice.customer.name")
    @Mapping(target = "balanceDue", expression = "java(invoice.getBalanceDue())")
    @Mapping(target = "overdue", expression = "java(invoice.isOverdue(today))")
    InvoiceSummaryResponse toSummary(Invoice invoice, @Context LocalDate today);

    LineItemResponse toResponse(InvoiceLineItem item);

    @Mapping(target = "invoiceId", source = "payment.invoice.id")
    @Mapping(target = "invoiceStatus", source = "payment.invoice.status")
    @Mapping(target = "balanceDue", expression = "java(payment.getInvoice().getBalanceDue())")
    PaymentResponse toResponse(Payment payment);
}
