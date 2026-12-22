package com.yourapp.expenseinvoice.tenant.isolation;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@Service
public class AsyncProbeService {

    private final IsolationProbeRepository repo;

    public AsyncProbeService(IsolationProbeRepository repo) {
        this.repo = repo;
    }

    @Async("tenantAwareExecutor")
    public CompletableFuture<List<String>> labelsAsync() {
        return CompletableFuture.completedFuture(
            repo.findAll().stream().map(IsolationProbe::getLabel).toList());
    }
}
