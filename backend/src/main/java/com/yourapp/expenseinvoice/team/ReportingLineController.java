package com.yourapp.expenseinvoice.team;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Who reports to whom. ADMIN assigns; ADMIN/FINANCE read. Drives which manager approves an employee's expenses. */
@RestController
@RequestMapping("/reporting-lines")
@RequiredArgsConstructor
public class ReportingLineController {

    public record AssignRequest(@NotNull UUID managerId) {}

    public record LineResponse(UUID employeeId, UUID managerId) {}

    private final ReportingLineService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public List<LineResponse> list() {
        return service.list().stream().map(l -> new LineResponse(l.getEmployeeId(), l.getManagerId())).toList();
    }

    @PutMapping("/{employeeId}")
    @PreAuthorize("hasRole('ADMIN')")
    public LineResponse assign(@PathVariable UUID employeeId, @Valid @RequestBody AssignRequest request) {
        ReportingLine l = service.assign(employeeId, request.managerId());
        return new LineResponse(l.getEmployeeId(), l.getManagerId());
    }

    @DeleteMapping("/{employeeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void remove(@PathVariable UUID employeeId) {
        service.remove(employeeId);
    }
}
