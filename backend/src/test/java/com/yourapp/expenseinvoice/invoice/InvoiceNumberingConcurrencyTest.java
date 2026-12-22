package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceNumberingConcurrencyTest extends InvoiceIntegrationTestBase {

    @Autowired InvoiceService invoiceService;
    @Autowired CustomerService customerService;
    @Autowired TransactionTemplate tx;

    private InvoiceRequest request(UUID customerId) {
        return new InvoiceRequest(customerId, LocalDate.now(), LocalDate.now().plusDays(14), "USD", null,
                List.of(new LineItemRequest("Consulting", BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO)),
                null);
    }

    private UUID customer(UUID tenant) {
        return TenantContext.callAs(tenant, () -> customerService.create(
                new CustomerRequest("Acme", "acme@example.com", null, null)).id());
    }

    @Test
    void fiftyConcurrentCreations_produceUniqueGaplessNumbers() throws Exception {
        UUID tenant = createTenant("numbering");
        UUID customerId = customer(tenant);
        int n = 50;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(() -> {
                go.await();
                return TenantContext.callAs(tenant, () -> invoiceService.create(request(customerId)).number());
            }));
        }
        go.countDown();
        Set<String> numbers = new TreeSet<>();
        for (Future<String> f : futures) numbers.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();

        Set<String> expected = new TreeSet<>();
        IntStream.rangeClosed(1, n).forEach(i -> expected.add(String.format("INV-%04d", i)));
        assertThat(numbers).isEqualTo(expected);   // unique AND gapless 0001..0050
    }

    @Test
    void numberingIsIndependentPerTenant() {
        UUID a = createTenant("seq-a");
        UUID b = createTenant("seq-b");
        UUID ca = customer(a);
        UUID cb = customer(b);
        assertThat(TenantContext.callAs(a, () -> invoiceService.create(request(ca)).number())).isEqualTo("INV-0001");
        assertThat(TenantContext.callAs(a, () -> invoiceService.create(request(ca)).number())).isEqualTo("INV-0002");
        assertThat(TenantContext.callAs(b, () -> invoiceService.create(request(cb)).number())).isEqualTo("INV-0001");
    }

    @Test
    void rolledBackCreation_doesNotConsumeANumber() {
        UUID t = createTenant("rollback");
        UUID c = customer(t);
        assertThatThrownBy(() -> TenantContext.callAs(t, () -> tx.execute(status -> {
            invoiceService.create(request(c));      // joins this transaction, takes INV-0001
            throw new IllegalStateException("boom"); // whole transaction rolls back
        }))).isInstanceOf(IllegalStateException.class);
        assertThat(TenantContext.callAs(t, () -> invoiceService.create(request(c)).number())).isEqualTo("INV-0001");
    }
}
