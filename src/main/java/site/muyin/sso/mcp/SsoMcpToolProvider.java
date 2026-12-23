package site.muyin.sso.mcp;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolProvider;
import site.muyin.sso.model.CreateSsoClientRequest;
import site.muyin.sso.model.SsoClientView;
import site.muyin.sso.model.audit.SsoAuditLogCleanupStatus;
import site.muyin.sso.query.SsoAuditLogQuery;
import site.muyin.sso.scheme.SsoClient;
import site.muyin.sso.scheme.SsoRoleMapping;
import site.muyin.sso.service.SsoAuditLogCleanupRecordService;
import site.muyin.sso.service.SsoAuditLogCleanupStatusService;
import site.muyin.sso.service.SsoAuditLogService;
import site.muyin.sso.service.SsoClientService;
import site.muyin.sso.service.SsoRoleMappingService;
import site.muyin.sso.service.SsoUserBindingService;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static site.muyin.sso.mcp.McpSchemas.*;

public final class SsoMcpToolProvider implements McpToolProvider {
    private final McpToolSupport support;
    private final SsoClientService clients;
    private final SsoRoleMappingService roleMappings;
    private final SsoUserBindingService userBindings;
    private final SsoAuditLogService auditLogs;
    private final SsoAuditLogCleanupStatusService cleanupStatus;
    private final SsoAuditLogCleanupRecordService cleanupRecords;

    SsoMcpToolProvider(McpToolSupport support, SsoClientService clients, SsoRoleMappingService roleMappings,
                       SsoUserBindingService userBindings, SsoAuditLogService auditLogs,
                       SsoAuditLogCleanupStatusService cleanupStatus,
                       SsoAuditLogCleanupRecordService cleanupRecords) {
        this.support = support;
        this.clients = clients;
        this.roleMappings = roleMappings;
        this.userBindings = userBindings;
        this.auditLogs = auditLogs;
        this.cleanupStatus = cleanupStatus;
        this.cleanupRecords = cleanupRecords;
    }

    @Override
    public Flux<McpToolDefinition> tools() {
        return Flux.just(
                support.tool("list_sso_clients", "查询 SSO 接入站列表", "List all SSO client (接入站) registrations. Read-only; never returns client secret hashes.",
                        true, true, object(fields()), object(fields("items", McpOutputs.arrayOf(McpOutputs.client())), "items"),
                        args -> clients.listAllWithRX().map(SsoClientView::from).map(McpViews::client)
                                .collectList().map(items -> Map.of("items", items))),
                support.tool("get_sso_client", "查询 SSO 接入站详情", "Get one SSO client by clientId. Read-only.",
                        true, true, object(fields("clientId", text(128)), "clientId"),
                        McpOutputs.client(),
                        args -> McpToolSupport.required(clients.getByClientIdWithRX((String) args.get("clientId")))
                                .map(SsoClientView::from).map(McpViews::client)),
                support.tool("create_sso_client", "创建 SSO 接入站", "Create an SSO client and return its generated clientId and clientSecret. The clientSecret is returned only once; store it securely. Not idempotent; retries create another client.",
                        false, false, object(fields("displayName", text(100), "siteUrl", text(500),
                                "redirectUris", stringArray(50), "enabled", bool()), "displayName", "siteUrl"),
                        McpOutputs.createdClient(),
                        args -> {
                            var request = new CreateSsoClientRequest();
                            request.setDisplayName((String) args.get("displayName"));
                            request.setSiteUrl((String) args.get("siteUrl"));
                            request.setRedirectUris(uriList(args.get("redirectUris")));
                            request.setEnabled(args.get("enabled") instanceof Boolean b ? b : null);
                            return clients.createWithRX(request)
                                    .map(response -> {
                                        var result = new java.util.LinkedHashMap<String, Object>();
                                        result.put("client", McpViews.client(response.getClient()));
                                        result.put("clientSecret", response.getClientSecret());
                                        return result;
                                    });
                        }),
                support.tool("update_sso_client", "更新 SSO 接入站", "Update displayName, siteUrl, redirectUris or enabled of an existing SSO client. Omitted fields stay unchanged; clientSecret is never changed here. Idempotent for the same input.",
                        false, false, object(fields("clientId", text(128), "displayName", optionalText(100),
                                "siteUrl", optionalText(500), "redirectUris", stringArray(50), "enabled", bool()),
                                "clientId"), McpOutputs.client(),
                        args -> {
                            String clientId = (String) args.get("clientId");
                            return McpToolSupport.required(clients.getByClientIdWithRX(clientId))
                                    .flatMap(existing -> {
                                        var patch = new SsoClient();
                                        patch.setClientId(clientId);
                                        patch.setDisplayName((String) args.get("displayName"));
                                        patch.setSiteUrl((String) args.get("siteUrl"));
                                        patch.setRedirectUris(uriList(args.get("redirectUris")));
                                        patch.setEnabled(args.get("enabled") instanceof Boolean b ? b : null);
                                        return clients.updateWithRX(patch);
                                    })
                                    .map(SsoClientView::from).map(McpViews::client);
                        }),
                support.tool("delete_sso_client", "删除 SSO 接入站", "Delete an SSO client by clientId. Does not remove existing user bindings. Not idempotent; a missing client returns NOT_FOUND.",
                        false, false, object(fields("clientId", text(128)), "clientId"),
                        McpOutputs.client(),
                        args -> McpToolSupport.required(clients.deleteWithRX((String) args.get("clientId")))
                                .map(SsoClientView::from).map(McpViews::client)),
                support.tool("list_sso_role_mappings", "查询中心站角色映射", "List all center-role to local Halo-role mappings ordered by sort. Read-only.",
                        true, true, object(fields()),
                        object(fields("items", McpOutputs.arrayOf(McpOutputs.roleMapping())), "items"),
                        args -> roleMappings.listAllWithRX().map(McpViews::roleMapping)
                                .collectList().map(items -> Map.of("items", items))),
                support.tool("save_sso_role_mapping", "保存中心站角色映射", "Create or update a role mapping keyed by centerRole: maps a center identity role to a local Halo role. Omitted enabled/sort keep defaults on create and stay unchanged on update.",
                        false, false, object(fields("centerRole", text(100), "localRole", optionalText(100),
                                "enabled", bool(), "sort", integer(Integer.MIN_VALUE, Integer.MAX_VALUE)), "centerRole"),
                        McpOutputs.roleMapping(),
                        args -> {
                            String centerRole = (String) args.get("centerRole");
                            var patch = new SsoRoleMapping();
                            patch.setCenterRole(centerRole);
                            patch.setLocalRole((String) args.get("localRole"));
                            patch.setEnabled(args.get("enabled") instanceof Boolean b ? b : null);
                            patch.setSort(args.get("sort") instanceof Number n ? n.intValue() : null);
                            return roleMappings.getByCenterRoleWithRX(centerRole)
                                    .flatMap(existing -> roleMappings.updateWithRX(patch))
                                    .switchIfEmpty(Mono.defer(() -> {
                                        if (patch.getLocalRole() == null) {
                                            return Mono.error(state("localRole is required when creating a mapping"));
                                        }
                                        return roleMappings.createWithRX(patch);
                                    }))
                                    .map(McpViews::roleMapping);
                        }),
                support.tool("delete_sso_role_mapping", "删除中心站角色映射", "Delete a role mapping by centerRole. Not idempotent; a missing mapping returns NOT_FOUND.",
                        false, false, object(fields("centerRole", text(100)), "centerRole"),
                        McpOutputs.roleMapping(),
                        args -> McpToolSupport.required(roleMappings.getByCenterRoleWithRX((String) args.get("centerRole")))
                                .flatMap(existing -> roleMappings.deleteWithRX(existing.getCenterRole()))
                                .map(McpViews::roleMapping)),
                support.tool("list_sso_user_bindings", "查询 SSO 用户绑定列表", "List all SSO user bindings (subject to local Halo username) ordered by last login. Read-only.",
                        true, true, object(fields()),
                        object(fields("items", McpOutputs.arrayOf(McpOutputs.binding())), "items"),
                        args -> userBindings.listAllWithRX().map(McpViews::binding)
                                .collectList().map(items -> Map.of("items", items))),
                support.tool("list_sso_audit_logs", "查询 SSO 审计日志", "Page through SSO login audit logs, newest first. Filter by outcome (success/failure), clientId or keyword. Page size 1-100; page is 1-based. Read-only.",
                        true, true, object(fields("page", integer(1, 100_000), "size", integer(1, 100),
                                "outcome", choice("success", "failure"), "clientId", optionalText(128),
                                "keyword", optionalText(200))),
                        McpOutputs.auditLogPage(),
                        args -> {
                            int page = ((Number) args.getOrDefault("page", 1)).intValue();
                            int size = ((Number) args.getOrDefault("size", 20)).intValue();
                            var query = new SsoAuditLogQuery((String) args.get("outcome"),
                                    (String) args.get("clientId"), (String) args.get("keyword"), page, size);
                            return auditLogs.listWithRX(query).map(McpViews::auditPage);
                        }),
                support.tool("list_recent_sso_failures", "查询最近 SSO 登录失败", "Group recent failed SSO logins by message, with counts and affected clientIds. limit 1-20, default 10. Read-only.",
                        true, true, object(fields("limit", integer(1, 20))),
                        object(fields("items", McpOutputs.arrayOf(McpOutputs.failure())), "items"),
                        args -> {
                            int limit = ((Number) args.getOrDefault("limit", 10)).intValue();
                            return auditLogs.listRecentFailuresWithRX(limit).map(McpViews::failure)
                                    .collectList().map(items -> Map.of("items", items));
                        }),
                support.tool("cleanup_sso_audit_logs", "清理 SSO 审计日志", "Delete SSO audit logs older than retentionDays (1-3650, default 90). dryRun defaults to true and only previews counts; set dryRun=false to actually delete. Records the cleanup status and history.",
                        false, false, object(fields("retentionDays", integer(1, 3650), "dryRun", bool())),
                        McpOutputs.cleanupResult(),
                        args -> {
                            int retentionDays = args.get("retentionDays") instanceof Number n ? n.intValue() : 90;
                            boolean dryRun = !(args.get("dryRun") instanceof Boolean b) || b;
                            Instant startedAt = Instant.now();
                            return auditLogs.cleanupExpiredWithRX(retentionDays, dryRun)
                                    .flatMap(result -> {
                                        var status = cleanupStatus.recordSuccess(
                                                SsoAuditLogCleanupStatusService.TRIGGER_MANUAL,
                                                startedAt, Instant.now(), result);
                                        return cleanupRecords.createWithRX(status)
                                                .thenReturn(result);
                                    })
                                    .map(McpViews::cleanupResult);
                        }),
                support.tool("get_sso_cleanup_status", "查询 SSO 审计清理状态", "Get the latest audit log cleanup status. Read-only; returns an empty object when no cleanup has run yet.",
                        true, true, object(fields()),
                        McpOutputs.cleanupStatus(),
                        args -> {
                            var current = cleanupStatus.current();
                            return Mono.just(current.isPresent() ? McpViews.cleanupStatus(current.get()) : Map.<String, Object>of());
                        }),
                support.tool("list_sso_cleanup_records", "查询 SSO 审计清理记录", "List recent audit log cleanup records ordered by finishedAt desc. limit 1-20, default 5. Read-only.",
                        true, true, object(fields("limit", integer(1, 20))),
                        object(fields("items", McpOutputs.arrayOf(McpOutputs.cleanupRecord())), "items"),
                        args -> {
                            int limit = ((Number) args.getOrDefault("limit", 5)).intValue();
                            return cleanupRecords.listRecentWithRX(limit).map(McpViews::cleanupRecord)
                                    .collectList().map(items -> Map.of("items", items));
                        })
        );
    }

    @SuppressWarnings("unchecked")
    private static List<String> uriList(Object value) {
        return value instanceof List<?> list ? (List<String>) list : null;
    }

    private static run.halo.mcpserver.api.McpToolException state(String message) {
        return new run.halo.mcpserver.api.McpToolException("INVALID_STATE", message);
    }
}
