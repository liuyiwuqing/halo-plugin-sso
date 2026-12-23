package site.muyin.sso.mcp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.mcpserver.api.McpToolResult;
import site.muyin.sso.model.CreateSsoClientRequest;
import site.muyin.sso.model.CreateSsoClientResponse;
import site.muyin.sso.model.SsoClientView;
import site.muyin.sso.model.audit.SsoAuditLogCleanupResult;
import site.muyin.sso.model.audit.SsoAuditLogCleanupStatus;
import site.muyin.sso.model.audit.SsoAuditLogPage;
import site.muyin.sso.model.audit.SsoAuditFailureSummary;
import site.muyin.sso.service.SsoAuditLogCleanupRecordService;
import site.muyin.sso.service.SsoAuditLogCleanupStatusService;
import site.muyin.sso.service.SsoAuditLogService;
import site.muyin.sso.service.SsoClientService;
import site.muyin.sso.service.SsoRoleMappingService;
import site.muyin.sso.service.SsoUserBindingService;
import site.muyin.sso.query.SsoAuditLogQuery;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SsoMcpToolProviderTest {
    private SsoClientService clients;
    private SsoRoleMappingService roleMappings;
    private SsoUserBindingService bindings;
    private SsoAuditLogService auditLogs;
    private SsoAuditLogCleanupStatusService cleanupStatus;
    private SsoAuditLogCleanupRecordService cleanupRecords;
    private List<McpToolDefinition> tools;

    @BeforeEach
    void setup() {
        clients = mock(SsoClientService.class);
        roleMappings = mock(SsoRoleMappingService.class);
        bindings = mock(SsoUserBindingService.class);
        auditLogs = mock(SsoAuditLogService.class);
        cleanupStatus = mock(SsoAuditLogCleanupStatusService.class);
        cleanupRecords = mock(SsoAuditLogCleanupRecordService.class);
        tools = new SsoMcpToolProvider(new McpToolSupport(), clients, roleMappings, bindings,
                auditLogs, cleanupStatus, cleanupRecords).tools().collectList().block();
    }

    private McpToolDefinition tool(String name) {
        return tools.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    private McpToolResult invoke(String name, Map<String, Object> args) {
        return tool(name).handler().execute(new McpToolInvocation(name, args)).block();
    }

    private SsoClientView view(String clientId) {
        return SsoClientView.builder().clientId(clientId).displayName("Demo")
                .siteUrl("https://demo.example").redirectUris(List.of("https://demo.example/cb"))
                .enabled(true).build();
    }

    private static void assertError(McpToolResult result, String code) {
        assertTrue(result.error());
        assertEquals(code, ((Map<?, ?>) result.structuredContent().get("error")).get("code"));
    }

    @Test
    void registersToolsAndReadOnlyFlags() {
        assertEquals(14, tools.size());
        var readOnly = tools.stream().filter(t -> t.annotations().readOnlyHint()).map(McpToolDefinition::name).toList();
        assertEquals(List.of("list_sso_clients", "get_sso_client", "list_sso_role_mappings",
                "list_sso_user_bindings", "list_sso_audit_logs", "list_recent_sso_failures",
                "get_sso_cleanup_status", "list_sso_cleanup_records"), readOnly);
    }

    @Test
    void invalidArgumentsReturnStructuredError() {
        var missing = invoke("get_sso_client", Map.of());
        assertTrue(missing.error());
        assertError(missing, "INVALID_ARGUMENT");

        var unknown = invoke("list_sso_audit_logs", Map.of("outcome", "OK"));
        assertError(unknown, "INVALID_ARGUMENT");

        var wrongType = invoke("list_sso_audit_logs", Map.of("size", "ten"));
        assertError(wrongType, "INVALID_ARGUMENT");
        verifyNoInteractions(clients, auditLogs);
    }

    @Test
    void getClientMissingReturnsNotFound() {
        when(clients.getByClientIdWithRX("missing")).thenReturn(Mono.empty());
        var result = invoke("get_sso_client", Map.of("clientId", "missing"));
        assertTrue(result.error());
        assertError(result, "NOT_FOUND");
    }

    @Test
    void createClientReturnsOneTimeSecret() {
        var response = CreateSsoClientResponse.builder().client(view("c1")).clientSecret("secret-once").build();
        when(clients.createWithRX(any(CreateSsoClientRequest.class))).thenReturn(Mono.just(response));

        var result = invoke("create_sso_client", Map.of(
                "displayName", "Demo", "siteUrl", "https://demo.example",
                "redirectUris", List.of("https://demo.example/cb")));
        assertFalse(result.error());
        assertEquals("secret-once", result.structuredContent().get("clientSecret"));
        @SuppressWarnings("unchecked")
        var client = (Map<String, Object>) result.structuredContent().get("client");
        assertEquals("c1", client.get("clientId"));
        verify(clients).createWithRX(argThat(r -> r.getEnabled() == null));
    }

    @Test
    void updateClientMergesOmittedFields() {
        when(clients.getByClientIdWithRX("c1")).thenReturn(Mono.just(new site.muyin.sso.scheme.SsoClient()));
        when(clients.updateWithRX(any())).thenReturn(Mono.just(new site.muyin.sso.scheme.SsoClient()));
        var result = invoke("update_sso_client", Map.of("clientId", "c1", "enabled", false));
        assertFalse(result.error());
        verify(clients).updateWithRX(argThat(patch -> patch.getDisplayName() == null
                && Boolean.FALSE.equals(patch.getEnabled())));
    }

    @Test
    void auditLogQueryPassesFiltersAndPage() {
        var page = new SsoAuditLogPage();
        page.setPage(2);
        page.setSize(5);
        page.setTotal(8);
        page.setTotalPages(2);
        page.setHasNext(false);
        page.setHasPrevious(true);
        page.setItems(List.of());
        when(auditLogs.listWithRX(any())).thenReturn(Mono.just(page));

        var result = invoke("list_sso_audit_logs", Map.of(
                "outcome", "failure", "clientId", "c1", "keyword", "login", "page", 2, "size", 5));
        assertFalse(result.error());
        assertEquals(8L, ((Number) result.structuredContent().get("total")).longValue());
        verify(auditLogs).listWithRX(eq(new SsoAuditLogQuery("failure", "c1", "login", 2, 5)));
    }

    @Test
    void recentFailuresClampLimitAndProject() {
        when(auditLogs.listRecentFailuresWithRX(5)).thenReturn(Flux.just(
                new SsoAuditFailureSummary().setMessage("bad secret").setCount(3L)
                        .setLastOccurredAt(Instant.parse("2026-01-01T00:00:00Z")).setClientIds(List.of("c1"))));
        var result = invoke("list_recent_sso_failures", Map.of("limit", 5));
        assertFalse(result.error());
        @SuppressWarnings("unchecked")
        var items = (List<Map<String, Object>>) result.structuredContent().get("items");
        assertEquals(1, items.size());
        assertEquals(3L, ((Number) items.get(0).get("count")).longValue());
        assertEquals(List.of("c1"), items.get(0).get("clientIds"));
    }

    @Test
    void cleanupRecordsStatusAndReturnsResult() {
        var cleanupResult = new SsoAuditLogCleanupResult();
        cleanupResult.setDryRun(false);
        cleanupResult.setRetentionDays(30);
        cleanupResult.setDeleted(4);
        when(auditLogs.cleanupExpiredWithRX(30, false)).thenReturn(Mono.just(cleanupResult));
        var status = new SsoAuditLogCleanupStatus().setTrigger("manual").setSuccess(true);
        when(cleanupStatus.recordSuccess(eq(SsoAuditLogCleanupStatusService.TRIGGER_MANUAL),
                any(), any(), eq(cleanupResult))).thenReturn(status);
        when(cleanupRecords.createWithRX(status)).thenReturn(Mono.just(
                new site.muyin.sso.scheme.SsoAuditLogCleanupRecord()));

        var result = invoke("cleanup_sso_audit_logs", Map.of("retentionDays", 30, "dryRun", false));
        assertFalse(result.error());
        assertEquals(4L, ((Number) result.structuredContent().get("deleted")).longValue());
        assertTrue(result.structuredContent().containsKey("dryRun"));
        assertEquals(false, result.structuredContent().get("dryRun"));
        verify(cleanupRecords).createWithRX(status);
        verify(cleanupStatus).recordSuccess(eq("manual"), any(), any(), eq(cleanupResult));
    }

    @Test
    void cleanupStatusEmptyWhenNeverRan() {
        when(cleanupStatus.current()).thenReturn(Optional.empty());
        var result = invoke("get_sso_cleanup_status", Map.of());
        assertFalse(result.error());
        assertTrue(result.structuredContent() == null || result.structuredContent().isEmpty());
    }

    @Test
    void errorsDoNotLeakExceptionMessage() {
        when(clients.listAllWithRX()).thenReturn(Flux.error(new IllegalStateException("secret=token")));
        var result = invoke("list_sso_clients", Map.of());
        assertError(result, "INTERNAL");
        assertFalse(result.structuredContent().toString().contains("secret=token"));
    }
}
