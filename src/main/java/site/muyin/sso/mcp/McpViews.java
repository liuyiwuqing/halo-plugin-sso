package site.muyin.sso.mcp;

import site.muyin.sso.model.SsoClientView;
import site.muyin.sso.model.audit.SsoAuditFailureSummary;
import site.muyin.sso.model.audit.SsoAuditLogCleanupResult;
import site.muyin.sso.model.audit.SsoAuditLogCleanupStatus;
import site.muyin.sso.model.audit.SsoAuditLogPage;
import site.muyin.sso.scheme.SsoAuditLog;
import site.muyin.sso.scheme.SsoAuditLogCleanupRecord;
import site.muyin.sso.scheme.SsoRoleMapping;
import site.muyin.sso.scheme.SsoUserBinding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 明确的输出白名单，不序列化 Extension metadata、密钥哈希或清理执行细节。 */
final class McpViews {
    private McpViews() {
    }

    static Map<String, Object> values(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            if (value != null) result.put((String) pairs[i], value instanceof Enum<?> e ? e.name() : value);
        }
        return result;
    }

    static Map<String, Object> client(SsoClientView c) {
        return values("clientId", c.getClientId(), "displayName", c.getDisplayName(), "siteUrl", c.getSiteUrl(),
                "redirectUris", c.getRedirectUris(), "enabled", c.getEnabled(),
                "createdAt", c.getCreatedAt(), "updatedAt", c.getUpdatedAt());
    }

    static Map<String, Object> roleMapping(SsoRoleMapping m) {
        return values("name", m.getMetadata() != null ? m.getMetadata().getName() : null,
                "centerRole", m.getCenterRole(), "localRole", m.getLocalRole(),
                "enabled", m.getEnabled(), "sort", m.getSort());
    }

    static Map<String, Object> binding(SsoUserBinding b) {
        return values("subject", b.getSubject(), "email", b.getEmail(), "localUsername", b.getLocalUsername(),
                "displayName", b.getDisplayName(), "avatar", b.getAvatar(),
                "boundAt", b.getBoundAt(), "lastLoginAt", b.getLastLoginAt());
    }

    static Map<String, Object> auditLog(SsoAuditLog l) {
        return values("eventType", l.getEventType(), "outcome", l.getOutcome(), "clientId", l.getClientId(),
                "subject", l.getSubject(), "email", l.getEmail(), "message", l.getMessage(),
                "ipAddress", l.getIpAddress(), "createdAt", l.getCreatedAt());
    }

    static Map<String, Object> auditPage(SsoAuditLogPage page) {
        var items = page.getItems() == null ? List.of() : page.getItems().stream().map(McpViews::auditLog).toList();
        return values("page", page.getPage(), "size", page.getSize(), "total", page.getTotal(),
                "totalPages", page.getTotalPages(), "hasNext", page.isHasNext(),
                "hasPrevious", page.isHasPrevious(), "items", items);
    }

    static Map<String, Object> failure(SsoAuditFailureSummary f) {
        return values("message", f.getMessage(), "count", f.getCount(),
                "lastOccurredAt", f.getLastOccurredAt(), "clientIds", f.getClientIds());
    }

    static Map<String, Object> cleanupResult(SsoAuditLogCleanupResult r) {
        return values("dryRun", r.isDryRun(), "retentionDays", r.getRetentionDays(), "cutoffAt", r.getCutoffAt(),
                "scanned", r.getScanned(), "matched", r.getMatched(),
                "deleted", r.getDeleted(), "retained", r.getRetained());
    }

    static Map<String, Object> cleanupStatus(SsoAuditLogCleanupStatus s) {
        return values("trigger", s.getTrigger(), "success", s.isSuccess(), "startedAt", s.getStartedAt(),
                "finishedAt", s.getFinishedAt(), "message", s.getMessage(),
                "result", s.getResult() == null ? null : cleanupResult(s.getResult()));
    }

    static Map<String, Object> cleanupRecord(SsoAuditLogCleanupRecord r) {
        return values("name", r.getMetadata() != null ? r.getMetadata().getName() : null,
                "trigger", r.getTrigger(), "success", r.getSuccess(), "dryRun", r.getDryRun(),
                "startedAt", r.getStartedAt(), "finishedAt", r.getFinishedAt(), "message", r.getMessage(),
                "retentionDays", r.getRetentionDays(), "cutoffAt", r.getCutoffAt(),
                "scanned", r.getScanned(), "matched", r.getMatched(),
                "deleted", r.getDeleted(), "retained", r.getRetained());
    }
}
