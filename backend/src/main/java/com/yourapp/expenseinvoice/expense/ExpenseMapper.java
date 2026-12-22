package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.expense.dto.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ExpenseMapper {

    @Mapping(target = "submittedById", source = "submittedBy")
    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "hasReceipt", expression = "java(expense.hasReceipt())")
    ExpenseResponse toResponse(Expense expense);

    @Mapping(target = "submittedById", source = "submittedBy")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "hasReceipt", expression = "java(expense.hasReceipt())")
    ExpenseSummaryResponse toSummary(Expense expense);

    ApprovalStepResponse toResponse(ApprovalStep step);

    CategoryResponse toResponse(ExpenseCategory category);

    @Mapping(target = "at", source = "createdAt")
    HistoryResponse toResponse(ExpenseStatusHistory history);
}
