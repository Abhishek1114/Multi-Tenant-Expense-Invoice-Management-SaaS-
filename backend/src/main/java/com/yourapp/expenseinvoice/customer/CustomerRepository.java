package com.yourapp.expenseinvoice.customer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    /** {@code pattern} is already lower-cased and wrapped in %...% by the service. Tenant filter comes from @TenantId. */
    @Query("""
            select c from Customer c
            where lower(c.name) like :pattern or lower(coalesce(c.email, '')) like :pattern
            """)
    Page<Customer> search(@Param("pattern") String pattern, Pageable pageable);
}
