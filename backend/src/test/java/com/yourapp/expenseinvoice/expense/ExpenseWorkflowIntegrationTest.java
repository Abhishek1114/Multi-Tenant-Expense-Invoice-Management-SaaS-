package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.*;
import com.yourapp.expenseinvoice.expense.dto.*;
import com.yourapp.expenseinvoice.team.ReportingLineService;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpenseWorkflowIntegrationTest extends ExpenseIntegrationTestBase {

    @Autowired ExpenseService expenses;
    @Autowired ExpenseCategoryService categories;
    @Autowired ReportingLineService reporting;

    UUID tenant;
    Actor emp, mgr, fin, adm, otherMgr, otherEmp;
    UUID categoryId;

    @BeforeEach
    void setUp() {
        tenant = createTenant("exp");
        emp = createUser(tenant, Role.EMPLOYEE);
        mgr = createUser(tenant, Role.MANAGER);
        fin = createUser(tenant, Role.FINANCE);
        adm = createUser(tenant, Role.ADMIN);
        otherMgr = createUser(tenant, Role.MANAGER);
        otherEmp = createUser(tenant, Role.EMPLOYEE);
        inTenant(() -> {
            reporting.assign(emp.userId(), mgr.userId());
            categoryId = categories.create(new CategoryRequest("Travel", true)).id();
            return null;
        });
    }

    <T> T inTenant(Supplier<T> s) { return TenantContext.callAs(tenant, s); }

    ExpenseRequest req(String amount) {
        return new ExpenseRequest(categoryId, new BigDecimal(amount), "usd", LocalDate.now(), "Taxi");
    }

    static MockMultipartFile pdf(int size) {
        byte[] b = new byte[Math.max(size, 8)];
        System.arraycopy("%PDF-1.7\n".getBytes(), 0, b, 0, 8);
        return new MockMultipartFile("file", "receipt.pdf", "application/pdf", b);
    }

    @Test
    void smallExpense_managerApproves_financeReimburses_withFullAuditTrail() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("100.00")).id();
            ExpenseResponse submitted = expenses.submit(emp, id);
            assertThat(submitted.status()).isEqualTo(ExpenseStatus.SUBMITTED);
            assertThat(submitted.managerId()).isEqualTo(mgr.userId());
            assertThat(submitted.steps()).hasSize(1);
            assertThat(expenses.approve(mgr, id, "ok").status()).isEqualTo(ExpenseStatus.APPROVED);
            ExpenseResponse paid = expenses.reimburse(fin, id, "BANK-1");
            assertThat(paid.status()).isEqualTo(ExpenseStatus.REIMBURSED);
            assertThat(expenses.history(emp, id)).extracting(HistoryResponse::action)
                    .containsExactly(ExpenseAction.CREATE, ExpenseAction.SUBMIT, ExpenseAction.APPROVE, ExpenseAction.REIMBURSE);
            return null;
        });
    }

    @Test
    void highValue_needsReceipt_thenManagerThenFinance() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("1500.00")).id();
            assertThatThrownBy(() -> expenses.submit(emp, id)).isInstanceOf(BusinessRuleException.class);
            expenses.attachReceipt(emp, id, pdf(100));
            assertThat(expenses.submit(emp, id).steps()).hasSize(2);

            ExpenseResponse afterMgr = expenses.approve(mgr, id, null);
            assertThat(afterMgr.status()).isEqualTo(ExpenseStatus.SUBMITTED);
            assertThat(afterMgr.currentStage()).isEqualTo(ApprovalStage.FINANCE);
            assertThatThrownBy(() -> expenses.approve(mgr, id, null)).isInstanceOf(ForbiddenActionException.class);
            assertThat(expenses.approve(fin, id, null).status()).isEqualTo(ExpenseStatus.APPROVED);
            assertThat(expenses.history(emp, id)).extracting(HistoryResponse::action)
                    .contains(ExpenseAction.APPROVE_STAGE, ExpenseAction.APPROVE);
            return null;
        });
    }

    @Test
    void managerWithoutManager_goesToFinance_andCannotApproveOwn() {
        inTenant(() -> {
            UUID mine = expenses.create(mgr, req("50.00")).id();          // manager without a manager -> FINANCE stage
            expenses.submit(mgr, mine);
            assertThatThrownBy(() -> expenses.approve(mgr, mine, null))
                    .isInstanceOf(ForbiddenActionException.class).hasMessageContaining("own");
            // an unrelated employee cannot even see it
            assertThatThrownBy(() -> expenses.approve(emp, mine, null)).isInstanceOf(ResourceNotFoundException.class);
            assertThat(expenses.approve(fin, mine, null).status()).isEqualTo(ExpenseStatus.APPROVED);
            return null;
        });
    }

    @Test
    void financeUserCannotApproveOwnExpense_butAdminCan() {
        inTenant(() -> {
            UUID id = expenses.create(fin, req("50.00")).id();
            expenses.submit(fin, id);
            assertThatThrownBy(() -> expenses.approve(fin, id, null)).isInstanceOf(ForbiddenActionException.class);
            assertThat(expenses.approve(adm, id, "ok").status()).isEqualTo(ExpenseStatus.APPROVED);
            assertThatThrownBy(() -> expenses.reimburse(fin, id, null)).isInstanceOf(ForbiddenActionException.class);
            return null;
        });
    }

    @Test
    void rejectNeedsComment_andIsTerminal() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("40.00")).id();
            expenses.submit(emp, id);
            assertThatThrownBy(() -> expenses.reject(mgr, id, "  ")).isInstanceOf(BusinessRuleException.class);
            assertThat(expenses.reject(mgr, id, "No receipt").status()).isEqualTo(ExpenseStatus.REJECTED);
            assertThatThrownBy(() -> expenses.approve(mgr, id, null)).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> expenses.submit(emp, id)).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> expenses.reimburse(fin, id, null)).isInstanceOf(ConflictException.class);
            return null;
        });
    }

    @Test
    void invalidTransitions() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("40.00")).id();
            // a DRAFT is private: finance cannot see it, so the answer is 404 (not 409/403)
            assertThatThrownBy(() -> expenses.reimburse(fin, id, null)).isInstanceOf(ResourceNotFoundException.class);
            expenses.submit(emp, id);
            // visible but not yet approved -> illegal transition
            assertThatThrownBy(() -> expenses.reimburse(fin, id, null)).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> expenses.submit(emp, id)).isInstanceOf(ConflictException.class);
            return null;
        });
    }

    @Test
    void visibilityAndRoleAwareListing() {
        inTenant(() -> {
            UUID draft = expenses.create(emp, req("10.00")).id();
            UUID sub = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, sub);

            // drafts are private to the owner
            assertThatThrownBy(() -> expenses.get(mgr, draft)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.get(fin, draft)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.get(adm, draft)).isInstanceOf(ResourceNotFoundException.class);
            // submitted: own manager, finance, admin yes; unrelated manager / employee no
            assertThat(expenses.get(mgr, sub).id()).isEqualTo(sub);
            assertThat(expenses.get(fin, sub).id()).isEqualTo(sub);
            assertThat(expenses.get(adm, sub).id()).isEqualTo(sub);
            assertThatThrownBy(() -> expenses.get(otherMgr, sub)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.get(otherEmp, sub)).isInstanceOf(ResourceNotFoundException.class);

            assertThat(ids(expenses.list(emp, null, null, null, null, null, Pageable.unpaged()))).containsExactlyInAnyOrder(draft, sub);
            assertThat(ids(expenses.list(mgr, null, null, null, null, null, Pageable.unpaged()))).containsExactly(sub);
            assertThat(ids(expenses.list(fin, null, null, null, null, null, Pageable.unpaged()))).containsExactly(sub);
            assertThat(ids(expenses.list(otherMgr, null, null, null, null, null, Pageable.unpaged()))).isEmpty();
            assertThat(ids(expenses.list(otherEmp, null, null, null, null, null, Pageable.unpaged()))).isEmpty();
            return null;
        });
    }

    private static List<UUID> ids(org.springframework.data.web.PagedModel<ExpenseSummaryResponse> p) {
        return p.getContent().stream().map(ExpenseSummaryResponse::id).toList();
    }

    @Test
    void pendingApprovalQueue() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, id);
            assertThat(ids(expenses.pendingApproval(mgr, Pageable.unpaged()))).containsExactly(id);
            assertThat(ids(expenses.pendingApproval(adm, Pageable.unpaged()))).containsExactly(id);
            assertThat(ids(expenses.pendingApproval(fin, Pageable.unpaged()))).isEmpty();      // MANAGER stage
            assertThat(ids(expenses.pendingApproval(otherMgr, Pageable.unpaged()))).isEmpty();
            assertThat(ids(expenses.pendingApproval(emp, Pageable.unpaged()))).isEmpty();
            expenses.approve(mgr, id, null);
            assertThat(ids(expenses.pendingApproval(mgr, Pageable.unpaged()))).isEmpty();
            return null;
        });
    }

    @Test
    void listingAgreesWithViewPolicy() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, id);
            for (Actor a : List.of(emp, mgr, fin, adm, otherMgr, otherEmp)) {
                boolean listed = ids(expenses.list(a, null, null, null, null, null, Pageable.unpaged())).contains(id);
                boolean viewable;
                try { expenses.get(a, id); viewable = true; } catch (ResourceNotFoundException e) { viewable = false; }
                assertThat(listed).as("list vs get for %s", a.role()).isEqualTo(viewable);
            }
            return null;
        });
    }

    @Test
    void onlyOwnerEditsDraft_andEditsStopAfterSubmit() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, id);
            assertThatThrownBy(() -> expenses.update(emp, id, req("30.00"))).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> expenses.update(mgr, id, req("30.00"))).isInstanceOf(ForbiddenActionException.class);
            assertThatThrownBy(() -> expenses.delete(emp, id)).isInstanceOf(ConflictException.class);
            return null;
        });
    }

    @Test
    void receipts_validation_download_andAccess() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("20.00")).id();
            assertThatThrownBy(() -> expenses.attachReceipt(emp, id,
                    new MockMultipartFile("file", "x.pdf", "application/pdf", "not a pdf at all".getBytes())))
                    .isInstanceOf(BusinessRuleException.class);
            assertThatThrownBy(() -> expenses.attachReceipt(emp, id, pdf(70 * 1024)))      // limit is 64KB in tests
                    .isInstanceOf(BusinessRuleException.class);
            assertThatThrownBy(() -> expenses.attachReceipt(emp, id,
                    new MockMultipartFile("file", "x.pdf", "text/plain", "%PDF-1.7 hi".getBytes())))
                    .isInstanceOf(BusinessRuleException.class);

            ExpenseResponse withReceipt = expenses.attachReceipt(emp, id, pdf(200));
            assertThat(withReceipt.hasReceipt()).isTrue();
            assertThat(withReceipt.receiptContentType()).isEqualTo("application/pdf");
            var download = expenses.receipt(emp, id);
            assertThat(download.size()).isEqualTo(200);
            assertThat(download.resource().exists()).isTrue();

            // replacing deletes the old file; removing clears metadata
            expenses.attachReceipt(emp, id, pdf(300));
            assertThat(expenses.removeReceipt(emp, id).hasReceipt()).isFalse();
            assertThatThrownBy(() -> expenses.receipt(emp, id)).isInstanceOf(ResourceNotFoundException.class);

            expenses.attachReceipt(emp, id, pdf(200));
            expenses.submit(emp, id);
            assertThatThrownBy(() -> expenses.attachReceipt(emp, id, pdf(100))).isInstanceOf(ConflictException.class);
            assertThat(expenses.receipt(mgr, id).filename()).isEqualTo("receipt.pdf");            // approver may download
            assertThatThrownBy(() -> expenses.receipt(otherEmp, id)).isInstanceOf(ResourceNotFoundException.class);
            return null;
        });
    }

    @Test
    void categories_uniqueNames_andUsedCategoriesCannotBeDeleted() {
        inTenant(() -> {
            assertThatThrownBy(() -> categories.create(new CategoryRequest("  travel ", true))).isInstanceOf(ConflictException.class);
            expenses.create(emp, req("20.00"));
            assertThatThrownBy(() -> categories.delete(categoryId)).isInstanceOf(BusinessRuleException.class);
            categories.update(categoryId, new CategoryRequest("Travel", false));
            assertThatThrownBy(() -> expenses.create(emp, req("20.00"))).isInstanceOf(BusinessRuleException.class);   // inactive
            assertThat(categories.list(false)).isEmpty();
            return null;
        });
    }

    @Test
    void reportingLineRules() {
        inTenant(() -> {
            assertThatThrownBy(() -> reporting.assign(emp.userId(), emp.userId())).isInstanceOf(BusinessRuleException.class);
            assertThatThrownBy(() -> reporting.assign(emp.userId(), otherEmp.userId())).isInstanceOf(BusinessRuleException.class); // not a manager
            assertThatThrownBy(() -> reporting.assign(emp.userId(), UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
            reporting.assign(mgr.userId(), otherMgr.userId());
            assertThatThrownBy(() -> reporting.assign(otherMgr.userId(), mgr.userId()))                 // loop
                    .isInstanceOf(BusinessRuleException.class);
            reporting.assign(emp.userId(), otherMgr.userId());                                         // reassign works
            assertThat(reporting.managerOf(emp.userId())).contains(otherMgr.userId());
            return null;
        });
    }

    @Test
    void managerSnapshotSurvivesReassignment() {
        inTenant(() -> {
            UUID id = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, id);                                  // manager snapshot = mgr
            reporting.assign(emp.userId(), otherMgr.userId());         // reassigned after submission
            assertThatThrownBy(() -> expenses.approve(otherMgr, id, null)).isInstanceOf(ResourceNotFoundException.class);
            assertThat(expenses.approve(mgr, id, null).status()).isEqualTo(ExpenseStatus.APPROVED);
            return null;
        });
    }

    @Test
    void concurrentDecisions_exactlyOneWins() throws Exception {
        UUID id = inTenant(() -> {
            UUID e = expenses.create(emp, req("20.00")).id();
            expenses.submit(emp, e);
            return e;
        });
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<String>> results = List.of(decideAsync(pool, go, mgr, id), decideAsync(pool, go, adm, id));
        go.countDown();
        List<String> outcomes = List.of(results.get(0).get(30, TimeUnit.SECONDS), results.get(1).get(30, TimeUnit.SECONDS));
        pool.shutdown();
        assertThat(outcomes).containsExactlyInAnyOrder("OK", "CONFLICT");
        assertThat(inTenant(() -> expenses.history(emp, id))).filteredOn(h -> h.action() == ExpenseAction.APPROVE).hasSize(1);
    }

    private Future<String> decideAsync(ExecutorService pool, CountDownLatch go, Actor actor, UUID id) {
        return pool.submit(() -> {
            go.await();
            return TenantContext.callAs(tenant, () -> {
                try {
                    expenses.approve(actor, id, null);
                    return "OK";
                } catch (ConflictException e) {
                    return "CONFLICT";
                }
            });
        });
    }

    @Test
    void crossTenantAccessIsNotFound() {
        UUID id = inTenant(() -> expenses.create(emp, req("20.00")).id());
        UUID tenantB = createTenant("expb");
        Actor adminB = createUser(tenantB, Role.ADMIN);
        Actor financeB = createUser(tenantB, Role.FINANCE);
        TenantContext.runAs(tenantB, () -> {
            assertThatThrownBy(() -> expenses.get(adminB, id)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.approve(adminB, id, null)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.reimburse(financeB, id, null)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.history(adminB, id)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> expenses.create(adminB, req("5.00"))).isInstanceOf(ResourceNotFoundException.class); // A's category
            assertThatThrownBy(() -> categories.delete(categoryId)).isInstanceOf(ResourceNotFoundException.class);
            assertThat(categories.list(true)).isEmpty();
            assertThat(expenses.list(adminB, null, null, null, null, null, Pageable.unpaged()).getContent()).isEmpty();
        });
    }
}
