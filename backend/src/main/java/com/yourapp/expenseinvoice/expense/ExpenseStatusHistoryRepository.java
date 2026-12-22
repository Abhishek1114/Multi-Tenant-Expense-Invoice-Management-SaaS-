package com.yourapp.expenseinvoice.expense;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExpenseStatusHistoryRepository extends JpaRepository<ExpenseStatusHistory, UUID> {
    List<ExpenseStatusHistory> findByExpenseIdOrderByCreatedAtAscIdAsc(UUID expenseId);
}
