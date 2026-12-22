package com.yourapp.expenseinvoice.customer;

import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.customer.dto.CustomerResponse;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring", unmappedTargetPolicy = org.mapstruct.ReportingPolicy.IGNORE)
public interface CustomerMapper {

    CustomerResponse toResponse(Customer customer);

    /** Request has no tenant/id/audit fields, so nothing sensitive can be mass-assigned. */
    Customer toEntity(CustomerRequest request);

    void update(CustomerRequest request, @MappingTarget Customer customer);
}
