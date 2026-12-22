package com.yourapp.expenseinvoice.expense;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {

    @Query("select e from Expense e left join fetch e.steps where e.id = :id")
    Optional<Expense> findWithSteps(@Param("id") UUID id);

    /** Row lock: serialises submit / approve / reject / reimburse on one expense. Tenant predicate via @TenantId. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Expense e where e.id = :id")
    Optional<Expense> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByCategory_Id(UUID categoryId);

    @Override
    @EntityGraph(attributePaths = "category")
    Page<Expense> findAll(Specification<Expense> spec, Pageable pageable);
}
