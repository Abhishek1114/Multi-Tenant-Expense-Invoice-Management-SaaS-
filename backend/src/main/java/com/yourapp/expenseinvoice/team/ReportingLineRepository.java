package com.yourapp.expenseinvoice.team;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportingLineRepository extends JpaRepository<ReportingLine, UUID> {
    Optional<ReportingLine> findByEmployeeId(UUID employeeId);
    List<ReportingLine> findAllByOrderByEmployeeIdAsc();
}
