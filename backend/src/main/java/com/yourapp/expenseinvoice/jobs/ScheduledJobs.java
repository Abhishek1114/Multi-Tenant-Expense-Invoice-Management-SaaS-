package com.yourapp.expenseinvoice.jobs;

import com.yourapp.expenseinvoice.auth.RefreshTokenService;

import java.time.LocalDate;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceService;
import com.yourapp.expenseinvoice.notification.EmailDispatcher;
import com.yourapp.expenseinvoice.notification.ReminderService;
import com.yourapp.expenseinvoice.reporting.ReportingProperties;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class ScheduledJobs {

    private final TenantJobRunner runner;
    private final EmailDispatcher dispatcher;
    private final ReminderService reminders;
    private final RecurringInvoiceService recurring;
    private final ReportingProperties zone;
    private final RefreshTokenService refreshTokens;

    @Bean
    static LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }

    @Scheduled(cron = "${app.jobs.token-purge-cron:0 30 3 * * *}", zone = "${app.reporting.zone:Asia/Kolkata}")
    @SchedulerLock(name = "refreshTokenPurge")
    public void purgeRefreshTokens() {
        runner.forEachActiveTenant("refreshTokenPurge", tenant -> refreshTokens.purgeExpired());
    }

    @Scheduled(fixedDelayString = "${app.jobs.email-delay:PT15S}")
    @SchedulerLock(name = "emailDispatch")
    public void dispatchEmails() {
        runner.forEachActiveTenant("emailDispatch", tenant -> dispatcher.dispatchPending());
    }

    @Scheduled(cron = "${app.jobs.reminder-cron:0 0 9 * * *}", zone = "${app.reporting.zone:Asia/Kolkata}")
    @SchedulerLock(name = "invoiceReminders")
    public void queueReminders() {
        LocalDate today = LocalDate.now(zone.zone());
        runner.forEachActiveTenant("invoiceReminders", tenant -> reminders.queueDue(today));
    }

    /** Hourly, so a restart or an outage is caught up the same day. */
    @Scheduled(cron = "${app.jobs.recurring-cron:0 0 * * * *}", zone = "${app.reporting.zone:Asia/Kolkata}")
    @SchedulerLock(name = "recurringInvoices")
    public void generateRecurringInvoices() {
        LocalDate today = LocalDate.now(zone.zone());
        runner.forEachActiveTenant("recurringInvoices", tenant -> recurring.generateDue(today));
    }
}
