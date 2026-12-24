# SSO 插件接入 Halo MCP Server

SSO 插件贡献 14 个 MCP Tools：8 个查询工具、6 个写入工具，覆盖接入站管理、中心站角色映射、用户绑定与审计日志清理。协议入口、访问密钥、逐工具授权和调用记录由 Halo MCP Server 提供；插件复用现有领域服务。

- API 版本：`run.halo.mcpserver:api:1.5.0`（`compileOnly` + `testImplementation`）。
- 可选依赖：`mcp-server?: ">=1.5.0 & <2.0.0"`。
- 注册方式：`SsoMcpConfiguration` 使用 `@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")`，Provider 不参与组件扫描。
- 权限：插件无独立授权开关，`permission` 回调固定放行，由 MCP Server 的访问密钥与逐工具授权控制。

## 工具清单

| 类型 | 本地名称 | 能力与边界 |
| --- | --- | --- |
| 查询 | `list_sso_clients` | 列出全部 SSO 接入站 |
| 查询 | `get_sso_client` | 按 clientId 查询接入站 |
| 写入 | `create_sso_client` | 创建接入站，一次性返回 `clientSecret` |
| 写入 | `update_sso_client` | 更新接入站，省略字段保持不变，不改 clientSecret |
| 写入 | `delete_sso_client` | 删除接入站 |
| 查询 | `list_sso_role_mappings` | 列出中心站角色映射 |
| 写入 | `save_sso_role_mapping` | 按 centerRole 新建或更新角色映射 |
| 写入 | `delete_sso_role_mapping` | 删除角色映射 |
| 查询 | `list_sso_user_bindings` | 列出用户绑定（按最近登录排序） |
| 查询 | `list_sso_audit_logs` | 分页查询登录审计日志 |
| 查询 | `list_recent_sso_failures` | 查询最近登录失败汇总（limit 1-20） |
| 写入 | `cleanup_sso_audit_logs` | 清理过期审计日志（retentionDays 1-3650，默认 dryRun） |
| 查询 | `get_sso_cleanup_status` | 查询最近清理状态 |
| 查询 | `list_sso_cleanup_records` | 查询最近清理记录（limit 1-20） |

## 输入与输出

- `create_sso_client` 的 `clientSecret` 仅返回一次，需及时保存。
- `list_sso_audit_logs` 支持 `outcome`（success/failure）、`clientId`、`keyword`、`page`、`size`（1-100）。
- `cleanup_sso_audit_logs` 的 `dryRun` 默认 `true`，仅预览；设为 `false` 才真正删除，并记录清理状态与历史。
- 输出为显式白名单字段，不返回 Extension metadata 与密钥哈希。
- 错误统一返回结构化的 `INVALID_ARGUMENT`、`NOT_FOUND`、`CONFLICT`、`FORBIDDEN`、`TOOL_TIMEOUT`、`INTERNAL`。

## 验证

```bash
./gradlew test --tests 'site.muyin.sso.*' -x processResources -x processUiResources
```
