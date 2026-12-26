package com.yourapp.expenseinvoice.seed;

import com.yourapp.expenseinvoice.auth.AuthService;
import com.yourapp.expenseinvoice.auth.RegisterTenantRequest;
import com.yourapp.expenseinvoice.billing.BillingService;
import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.expense.Actor;
import com.yourapp.expenseinvoice.expense.ExpenseCategoryService;
import com.yourapp.expenseinvoice.expense.ExpenseService;
import com.yourapp.expenseinvoice.expense.dto.CategoryRequest;
import com.yourapp.expenseinvoice.expense.dto.ExpenseRequest;
import com.yourapp.expenseinvoice.invoice.InvoiceService;
import com.yourapp.expenseinvoice.invoice.PaymentMethod;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;
import com.yourapp.expenseinvoice.invoice.dto.PaymentRequest;
import com.yourapp.expenseinvoice.team.ReportingLineService;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantRepository;
import com.yourapp.expenseinvoice.user.CreateUserRequest;
import com.yourapp.expenseinvoice.user.Role;
import com.yourapp.expenseinvoice.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Two demo tenants, created once through the normal services. Enabled with SEED_ENABLED=true. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
class DemoDataSeeder implements ApplicationRunner {

    private final AuthService auth;
    private final TenantRepository tenants;
    private final BillingService billing;
    private final UserService users;
    private final ReportingLineService reportingLines;
    private final ExpenseCategoryService categories;
    private final ExpenseService expenses;
    private final CustomerService customers;
    private final InvoiceService invoices;

    @Value("${app.seed.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (password.length() < 8) {
            throw new IllegalStateException("SEED_PASSWORD (at least 8 characters) is required when seeding");
        }
        if (!tenants.existsBySubdomain("demo-acme")) {
            acme();
        }
        if (!tenants.existsBySubdomain("demo-globex")) {
            globex();
        }
    }

    /** PRO tenant: invoices, payment and the approval flow. */
    private void acme() {
        UUID tenant = register("Acme Traders", "demo-acme", "admin@acme.example.com");
        TenantContext.runAs(tenant, () -> {
            billing.changePlan("PRO", "tok_ok");
            user("finance@acme.example.com", Role.FINANCE);
            UUID manager = user("manager@acme.example.com", Role.MANAGER);
            UUID employee = user("employee@acme.example.com", Role.EMPLOYEE);
            reportingLines.assign(employee, manager);

            UUID travel = categories.create(new CategoryRequest("Travel", true)).id();
            categories.create(new CategoryRequest("Meals", true));
            Actor emp = new Actor(employee, Role.EMPLOYEE);
            UUID approved = expense(emp, travel, "850.00", "Cab to client site");
            expenses.approve(new Actor(manager, Role.MANAGER), approved, "Looks fine");
            expense(emp, travel, "420.00", "Train tickets"); // left waiting for the demo

            UUID customer = customers.create(new CustomerRequest("Bharat Retail",
                    "accounts@bharat.example.com", "Ahmedabad", null)).id();
            UUID paid = invoice(customer, "Consulting (\u20B9 rates)", "10", "1500.00");
            invoices.send(paid);
            invoices.recordPayment(paid,
                    new PaymentRequest(new BigDecimal("5000.00"), PaymentMethod.BANK_TRANSFER, null, "UTR-DEMO"));
            invoice(customer, "Support retainer", "1", "8000.00"); // stays DRAFT
        });
        log.info("Seeded tenant demo-acme");
    }

    /** FREE tenant already at its 3-user limit: shows the quota block and isolation. */
    private void globex() {
        UUID tenant = register("Globex Services", "demo-globex", "admin@globex.example.com");
        TenantContext.runAs(tenant, () -> {
            user("finance@globex.example.com", Role.FINANCE);
            user("employee@globex.example.com", Role.EMPLOYEE);
            UUID customer = customers.create(new CustomerRequest("Initech",
                    "billing@initech.example.com", "Surat", null)).id();
            invoice(customer, "Audit", "1", "12000.00");
        });
        log.info("Seeded tenant demo-globex");
    }

    private UUID register(String company, String subdomain, String email) {
        auth.registerTenant(new RegisterTenantRequest(company, subdomain, email, password, null));
        return tenants.findBySubdomain(subdomain).orElseThrow().getId();
    }

    private UUID user(String email, Role role) {
        return users.createUser(new CreateUserRequest(email, password, role)).id();
    }

    private UUID expense(Actor actor, UUID category, String amount, String description) {
        UUID id = expenses.create(actor, new ExpenseRequest(category, new BigDecimal(amount), "INR",
                today().minusDays(2), description)).id();
        expenses.submit(actor, id);
        return id;
    }

    private UUID invoice(UUID customer, String description, String quantity, String unitPrice) {
        return invoices.create(new InvoiceRequest(customer, today(), today().plusDays(30), "INR", null,
                List.of(new LineItemRequest(description, new BigDecimal(quantity), new BigDecimal(unitPrice),
                        new BigDecimal("18"))), null)).id();
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata"));
    }
}
