package com.loopbase.kernel.identity.service;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AdminOverviewService {
    private final JdbcTemplate jdbc;
    private final String notifications;
    private final String ai;
    public AdminOverviewService(JdbcTemplate jdbc,@Value("${loopbase.notifications.mode:disabled}") String notifications,
            @Value("${loopbase.ai.mode:disabled}") String ai) {
        this.jdbc=jdbc;this.notifications=notifications;this.ai=ai;
    }
    public Map<String,Object> overview() {
        return Map.of("tenants",jdbc.queryForMap("SELECT count(*) AS total,count(*) FILTER (WHERE status='ACTIVE') AS active,count(*) FILTER (WHERE status='DISABLED') AS disabled FROM tenant"),
            "recentActions",jdbc.queryForList("SELECT created_at AS \"createdAt\",op_code AS \"opCode\",target_tenant_id::text AS \"tenantId\" FROM admin_audit WHERE op_code<>'AUDIT_QUERY' ORDER BY created_at DESC,id DESC LIMIT 6"),
            "services",Map.of("notifications",notifications,"ai",ai,"backup","尚未接入平台状态记录，请查看运维备份记录"));
    }
}
