package com.yourapp.expenseinvoice.customer;

import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceRepository;
import java.time.Instant;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.customer.dto.CustomerResponse;
import com.yourapp.expenseinvoice.invoice.InvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customers;
    private final InvoiceRepository invoices;
    private final RecurringInvoiceRepository recurring;
    private final CustomerMapper mapper;

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        return mapper.toResponse(customers.save(mapper.toEntity(request)));
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Transactional(readOnly = true)
    public PagedModel<CustomerResponse> search(String q, Pageable pageable) {
        String pattern = (q == null || q.isBlank()) ? "%" : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return new PagedModel<>(customers.search(pattern, pageable).map(mapper::toResponse));
    }

    @Transactional
    public CustomerResponse update(UUID id, CustomerRequest request) {
        Customer c = find(id);
        mapper.update(request, c);
        return mapper.toResponse(c);
    }

    @Transactional
    public void delete(UUID id) {
        Customer c = find(id);
        if (invoices.existsByCustomer_Id(id)) {
            throw new BusinessRuleException("Customer has invoices and cannot be deleted");
        }
        if (recurring.existsByCustomerId(id)) {
            throw new BusinessRuleException("Customer has recurring invoices; delete them first");
        }
        c.setDeletedAt(Instant.now());
    }

    private Customer find(UUID id) {
        return customers.findById(id).orElseThrow(() -> new ResourceNotFoundException("Customer", id));
    }
}
