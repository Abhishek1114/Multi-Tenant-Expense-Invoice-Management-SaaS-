package com.yourapp.expenseinvoice.config;

import com.yourapp.expenseinvoice.tenant.TenantTaskDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    @Bean(name = "tenantAwareExecutor")
    public ThreadPoolTaskExecutor tenantAwareExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(4);
        ex.setMaxPoolSize(16);
        ex.setQueueCapacity(200);
        ex.setThreadNamePrefix("tenant-async-");
        ex.setTaskDecorator(new TenantTaskDecorator());
        ex.initialize();
        return ex;
    }

    /** Plain @Async (no qualifier) also gets the tenant-aware executor. */
    @Override
    public Executor getAsyncExecutor() {
        return tenantAwareExecutor();
    }
}
