package com.yourapp.expenseinvoice.expense;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, UUID> {
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
    List<ExpenseCategory> findAllByOrderByNameAsc();
    List<ExpenseCategory> findAllByActiveTrueOrderByNameAsc();
}
