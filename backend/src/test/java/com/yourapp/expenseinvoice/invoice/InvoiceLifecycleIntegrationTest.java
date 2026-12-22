package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.invoice.dto.*;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceLifecycleIntegrationTest extends InvoiceIntegrationTestBase {

    @Autowired InvoiceService invoices;
    @Autowired CustomerService customers;

    private InvoiceRequest req(UUID customerId, String price) {
        return new InvoiceRequest(customerId, LocalDate.now(), LocalDate.now().plusDays(30), "usd", "n",
                List.of(new LineItemRequest("Item", new BigDecimal("2"), new BigDecimal(price), new BigDecimal("10"))),
                null);
    }

    @Test
    void totalsComputedServerSide_paymentsUpdateStatus() {
        UUID t = createTenant("life");
        TenantContext.runAs(t, () -> {
            UUID c = customers.create(new CustomerRequest("Acme", null, null, null)).id();
            InvoiceResponse inv = invoices.create(req(c, "50.00"));     // 2 x 50 = 100.00 + 10% = 110.00
            assertThat(inv.subtotal()).isEqualByComparingTo("100.00");
            assertThat(inv.tax()).isEqualByComparingTo("10.00");
            assertThat(inv.total()).isEqualByComparingTo("110.00");
            assertThat(inv.currency()).isEqualTo("USD");
            assertThat(inv.status()).isEqualTo(InvoiceStatus.DRAFT);

            assertThatThrownBy(() -> invoices.recordPayment(inv.id(),
                    new PaymentRequest(new BigDecimal("1.00"), PaymentMethod.CASH, null, null)))
                    .isInstanceOf(InvalidStateTransitionException.class);

            invoices.send(inv.id());
            PaymentResponse p1 = invoices.recordPayment(inv.id(),
                    new PaymentRequest(new BigDecimal("30.00"), PaymentMethod.CARD, null, "ref-1"));
            assertThat(p1.invoiceStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
            assertThat(p1.balanceDue()).isEqualByComparingTo("80.00");

            assertThatThrownBy(() -> invoices.recordPayment(inv.id(),
                    new PaymentRequest(new BigDecimal("80.01"), PaymentMethod.CARD, null, null)))
                    .isInstanceOf(BusinessRuleException.class);

            PaymentResponse p2 = invoices.recordPayment(inv.id(),
                    new PaymentRequest(new BigDecimal("80.00"), PaymentMethod.BANK_TRANSFER, null, null));
            assertThat(p2.invoiceStatus()).isEqualTo(InvoiceStatus.PAID);
            assertThat(invoices.listPayments(inv.id())).hasSize(2);
            assertThatThrownBy(() -> invoices.voidInvoice(inv.id())).isInstanceOf(InvalidStateTransitionException.class);
        });
    }

    @Test
    void draftEditRecomputesTotals_andStaleVersionIsRejected() {
        UUID t = createTenant("edit");
        TenantContext.runAs(t, () -> {
            UUID c = customers.create(new CustomerRequest("Acme", null, null, null)).id();
            InvoiceResponse inv = invoices.create(req(c, "50.00"));
            InvoiceRequest edit = new InvoiceRequest(c, LocalDate.now(), LocalDate.now().plusDays(5), "USD", null,
                    List.of(new LineItemRequest("Only", BigDecimal.ONE, new BigDecimal("5.00"), BigDecimal.ZERO)),
                    inv.version());
            InvoiceResponse updated = invoices.update(inv.id(), edit);
            assertThat(updated.total()).isEqualByComparingTo("5.00");
            assertThat(updated.lineItems()).hasSize(1);
            assertThatThrownBy(() -> invoices.update(inv.id(), edit))   // stale version now
                    .isInstanceOf(InvalidStateTransitionException.class);
        });
    }

    @Test
    void concurrentPayments_cannotOverpay() throws Exception {
        UUID t = createTenant("pay-race");
        UUID invoiceId = TenantContext.callAs(t, () -> {
            UUID c = customers.create(new CustomerRequest("Acme", null, null, null)).id();
            InvoiceResponse inv = invoices.create(req(c, "50.00"));    // total 110.00
            invoices.send(inv.id());
            return inv.id();
        });
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Boolean>> results = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {                                  // 8 x 20.00 = 160 > 110
            results.add(pool.submit(() -> TenantContext.callAs(t, () -> {
                try {
                    invoices.recordPayment(invoiceId, new PaymentRequest(new BigDecimal("20.00"), PaymentMethod.CASH, null, null));
                    return true;
                } catch (BusinessRuleException | InvalidStateTransitionException e) {
                    return false;
                }
            })));
        }
        int ok = 0;
        for (Future<Boolean> f : results) if (f.get(30, TimeUnit.SECONDS)) ok++;
        pool.shutdown();
        assertThat(ok).isEqualTo(5);                                   // 5 x 20 = 100; the 6th would exceed
        InvoiceResponse after = TenantContext.callAs(t, () -> invoices.get(invoiceId));
        assertThat(after.amountPaid()).isEqualByComparingTo("100.00");
        assertThat(after.balanceDue()).isEqualByComparingTo("10.00");
    }

    @Test
    void crossTenantAccess_isNotFound() {
        UUID a = createTenant("iso-a");
        UUID b = createTenant("iso-b");
        UUID customerA = TenantContext.callAs(a, () -> customers.create(new CustomerRequest("A Corp", null, null, null)).id());
        UUID invoiceA = TenantContext.callAs(a, () -> invoices.create(req(customerA, "10.00")).id());

        TenantContext.runAs(b, () -> {
            assertThatThrownBy(() -> customers.get(customerA)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> invoices.get(invoiceA)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> invoices.send(invoiceA)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> invoices.listPayments(invoiceA)).isInstanceOf(ResourceNotFoundException.class);
            // B cannot attach its invoice to A's customer either
            assertThatThrownBy(() -> invoices.create(req(customerA, "10.00"))).isInstanceOf(ResourceNotFoundException.class);
            assertThat(invoices.list(null, null, null, org.springframework.data.domain.Pageable.unpaged()).getContent()).isEmpty();
        });
    }

    @Test
    void overdueFilterIsDerived() {
        UUID t = createTenant("overdue");
        TenantContext.runAs(t, () -> {
            UUID c = customers.create(new CustomerRequest("Acme", null, null, null)).id();
            InvoiceResponse inv = invoices.create(new InvoiceRequest(c, LocalDate.now().minusDays(40), LocalDate.now().minusDays(10),
                    "USD", null, List.of(new LineItemRequest("x", BigDecimal.ONE, BigDecimal.TEN, null)), null));
            assertThat(invoices.list(null, null, true, org.springframework.data.domain.Pageable.unpaged()).getContent()).isEmpty(); // DRAFT
            invoices.send(inv.id());
            var overdue = invoices.list(null, null, true, org.springframework.data.domain.Pageable.unpaged()).getContent();
            assertThat(overdue).hasSize(1);
            assertThat(overdue.get(0).overdue()).isTrue();
        });
    }
}
