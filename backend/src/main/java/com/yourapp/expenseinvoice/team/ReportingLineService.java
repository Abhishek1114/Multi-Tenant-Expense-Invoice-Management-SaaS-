package com.yourapp.expenseinvoice.team;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportingLineService {

    private static final int MAX_DEPTH = 25;

    private final ReportingLineRepository lines;
    private final UserDirectory users;

    @Transactional
    public ReportingLine assign(UUID employeeId, UUID managerId) {
        if (employeeId.equals(managerId)) {
            throw new BusinessRuleException("A user cannot be their own manager");
        }
        users.find(employeeId).orElseThrow(() -> new ResourceNotFoundException("User", employeeId));
        UserDirectory.UserInfo manager = users.find(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("User", managerId));
        if (!manager.enabled() || (manager.role() != Role.MANAGER && manager.role() != Role.ADMIN)) {
            throw new BusinessRuleException("Manager must be an enabled user with role MANAGER or ADMIN");
        }
        assertNoCycle(employeeId, managerId);
        return lines.findByEmployeeId(employeeId)
                .map(l -> { l.reassign(managerId); return l; })
                .orElseGet(() -> lines.save(new ReportingLine(employeeId, managerId)));
    }

    @Transactional
    public void remove(UUID employeeId) {
        lines.findByEmployeeId(employeeId).ifPresent(lines::delete);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> managerOf(UUID employeeId) {
        return lines.findByEmployeeId(employeeId).map(ReportingLine::getManagerId);
    }

    @Transactional(readOnly = true)
    public Page<ReportingLine> list(Pageable pageable) {
        return lines.findAll(pageable);
    }

    /** Walk up from the proposed manager: reaching the employee would create a loop. */
    private void assertNoCycle(UUID employeeId, UUID managerId) {
        UUID current = managerId;
        for (int i = 0; i < MAX_DEPTH && current != null; i++) {
            if (current.equals(employeeId)) {
                throw new BusinessRuleException("This assignment would create a reporting loop");
            }
            current = lines.findByEmployeeId(current).map(ReportingLine::getManagerId).orElse(null);
        }
    }
}
