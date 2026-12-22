package com.yourapp.expenseinvoice.tenant.isolation;

import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantTaskDecorator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

class TenantAsyncPropagationTest extends AbstractIsolationTest {

    @Autowired @Qualifier("tenantAwareExecutor") ThreadPoolTaskExecutor executor;
    @Autowired AsyncProbeService asyncService;

    final UUID tenantA = UUID.randomUUID();
    final UUID tenantB = UUID.randomUUID();

    @BeforeEach
    void seed() {
        runIn(tenantA, () -> probes.save(new IsolationProbe("a-secret")));
        runIn(tenantB, () -> probes.save(new IsolationProbe("b-secret")));
        assertThat(rawCount()).isEqualTo(2);
    }

    private List<String> labelsSeenOnWorker(Executor ex) throws Exception {
        CompletableFuture<List<String>> f = new CompletableFuture<>();
        ex.execute(() -> {
            try {
                f.complete(probes.findAll().stream().map(IsolationProbe::getLabel).toList());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f.get(10, TimeUnit.SECONDS);
    }

    @Test
    void tenantAwareExecutorPropagatesTheSubmittersTenant() throws Exception {
        assertThat(inTenant(tenantA, () -> sneaky(() -> labelsSeenOnWorker(executor)))).containsExactly("a-secret");
        assertThat(inTenant(tenantB, () -> sneaky(() -> labelsSeenOnWorker(executor)))).containsExactly("b-secret");
    }

    @Test
    void asyncAnnotatedMethodRunsInTheCallersTenant() throws Exception {
        List<String> a = inTenant(tenantA, () -> sneaky(() -> asyncService.labelsAsync().get(10, TimeUnit.SECONDS)));
        List<String> b = inTenant(tenantB, () -> sneaky(() -> asyncService.labelsAsync().get(10, TimeUnit.SECONDS)));
        assertThat(a).containsExactly("a-secret");
        assertThat(b).containsExactly("b-secret");
    }

    @Test
    void plainExecutorWithoutDecoratorFailsClosed() throws Exception {
        ExecutorService plain = Executors.newSingleThreadExecutor();
        try {
            List<String> seen = inTenant(tenantA, () -> sneaky(() -> labelsSeenOnWorker(plain)));
            assertThat(seen).as("no context on the worker thread => sees nothing, never someone else's data")
                .isEmpty();
        } finally {
            plain.shutdownNow();
        }
    }

    @Test
    void workerThreadIsCleanAfterTheTaskFinishes() throws Exception {
        ThreadPoolTaskExecutor single = new ThreadPoolTaskExecutor();
        single.setCorePoolSize(1);
        single.setMaxPoolSize(1);
        single.setTaskDecorator(new TenantTaskDecorator());
        single.initialize();
        try {
            inTenant(tenantA, () -> sneaky(() -> single.submit(() -> TenantContext.require()).get(10, TimeUnit.SECONDS)));
            // same single worker thread, submitted with NO tenant: must not inherit tenant A
            Optional<UUID> leftover = single.submit(TenantContext::current).get(10, TimeUnit.SECONDS);
            assertThat(leftover).isEmpty();
        } finally {
            single.shutdown();
        }
    }

    @Test
    void parallelThreadsNeverSeeEachOthersData() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                final boolean useA = i % 2 == 0;
                results.add(pool.submit(() -> TenantContext.callAs(useA ? tenantA : tenantB, () -> {
                    List<String> labels = probes.findAll().stream().map(IsolationProbe::getLabel).toList();
                    return labels.equals(List.of(useA ? "a-secret" : "b-secret"));
                })));
            }
            for (Future<Boolean> f : results) {
                assertThat(f.get(30, TimeUnit.SECONDS)).isTrue();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- helpers ----
    private interface ThrowingSupplier<T> { T get() throws Exception; }

    private static <T> T sneaky(ThrowingSupplier<T> s) {
        try {
            return s.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

}
