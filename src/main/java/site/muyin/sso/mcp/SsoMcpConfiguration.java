package site.muyin.sso.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import site.muyin.sso.service.SsoAuditLogCleanupRecordService;
import site.muyin.sso.service.SsoAuditLogCleanupStatusService;
import site.muyin.sso.service.SsoAuditLogService;
import site.muyin.sso.service.SsoClientService;
import site.muyin.sso.service.SsoRoleMappingService;
import site.muyin.sso.service.SsoUserBindingService;

/** API 只在 mcp-server 可用时由插件依赖类加载器提供。Provider 本身不能使用组件扫描。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")
public class SsoMcpConfiguration {
    @Bean
    McpToolSupport ssoMcpToolSupport() {
        return new McpToolSupport();
    }

    @Bean
    SsoMcpToolProvider ssoMcpToolProvider(McpToolSupport support, SsoClientService clients,
                                          SsoRoleMappingService roleMappings,
                                          SsoUserBindingService userBindings, SsoAuditLogService auditLogs,
                                          SsoAuditLogCleanupStatusService cleanupStatus,
                                          SsoAuditLogCleanupRecordService cleanupRecords) {
        return new SsoMcpToolProvider(support, clients, roleMappings, userBindings, auditLogs,
                cleanupStatus, cleanupRecords);
    }
}
