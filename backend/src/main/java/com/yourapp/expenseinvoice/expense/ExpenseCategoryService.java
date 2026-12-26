package com.yourapp.expenseinvoice.expense;

import java.time.Instant;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.expense.dto.CategoryRequest;
import com.yourapp.expenseinvoice.expense.dto.CategoryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ExpenseCategoryService {

    private final ExpenseCategoryRepository categories;
    private final ExpenseRepository expenses;
    private final ExpenseMapper mapper;

    @Transactional
    public CategoryResponse create(CategoryRequest r) {
        String name = r.name().trim();
        if (categories.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A category named '" + name + "' already exists");
        }
        ExpenseCategory c = new ExpenseCategory();
        c.setName(name);
        c.setActive(r.active() == null || r.active());
        return mapper.toResponse(categories.save(c));
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(boolean includeInactive) {
        var rows = includeInactive ? categories.findAllByOrderByNameAsc() : categories.findAllByActiveTrueOrderByNameAsc();
        return rows.stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest r) {
        ExpenseCategory c = find(id);
        String name = r.name().trim();
        if (categories.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("A category named '" + name + "' already exists");
        }
        c.setName(name);
        if (r.active() != null) c.setActive(r.active());
        return mapper.toResponse(c);
    }

    @Transactional
    public void delete(UUID id) {
        ExpenseCategory c = find(id);
        if (expenses.existsByCategory_Id(id)) {
            throw new BusinessRuleException("Category is used by expenses; deactivate it instead");
        }
        c.setDeletedAt(Instant.now());
    }

    private ExpenseCategory find(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("ExpenseCategory", id));
    }
}
