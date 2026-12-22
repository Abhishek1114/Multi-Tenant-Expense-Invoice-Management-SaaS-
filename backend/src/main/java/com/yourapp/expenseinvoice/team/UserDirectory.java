package com.yourapp.expenseinvoice.team;

import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.user.Role;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only lookup of users by id using the app_user table directly (no dependency on Phase 1 classes).
 * NATIVE SQL bypasses @TenantId, so tenant_id comes from TenantContext.require() on every query.
 */
@Component
public class UserDirectory {

    public record UserInfo(UUID id, Role role, boolean enabled) {}

    private final NamedParameterJdbcTemplate jdbc;

    public UserDirectory(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserInfo> find(UUID userId) {
        var rows = jdbc.query(
                "SELECT id, role, enabled FROM app_user WHERE id = :id AND tenant_id = :tenantId",
                new MapSqlParameterSource("id", userId).addValue("tenantId", TenantContext.require()),
                (rs, i) -> new UserInfo(rs.getObject("id", UUID.class), Role.valueOf(rs.getString("role")),
                        rs.getBoolean("enabled")));
        return rows.stream().findFirst();
    }
}
