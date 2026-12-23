package site.muyin.sso.mcp;

import java.util.Map;

import static site.muyin.sso.mcp.McpSchemas.fields;
import static site.muyin.sso.mcp.McpSchemas.object;

final class McpOutputs {
    private McpOutputs() {
    }

    static Map<String, Object> type(String type) {
        return Map.of("type", type);
    }

    static Map<String, Object> model(String strings, String integers, String numbers, String booleans) {
        var properties = fields();
        add(properties, strings, "string");
        add(properties, integers, "integer");
        add(properties, numbers, "number");
        add(properties, booleans, "boolean");
        return object(properties);
    }

    private static void add(Map<String, Object> properties, String names, String type) {
        if (!names.isBlank()) for (String name : names.split(" ")) properties.put(name, type(type));
    }

    static Map<String, Object> client() {
        var schema = model("clientId displayName siteUrl createdAt updatedAt",
                "", "", "enabled");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("redirectUris", Map.of("type", "array", "items", type("string")));
        return schema;
    }

    static Map<String, Object> createdClient() {
        return object(fields("client", client(), "clientSecret", type("string")), "client", "clientSecret");
    }

    static Map<String, Object> roleMapping() {
        return model("name centerRole localRole", "sort", "", "enabled");
    }

    static Map<String, Object> binding() {
        return model("subject email localUsername displayName avatar boundAt lastLoginAt", "", "", "");
    }

    static Map<String, Object> auditLog() {
        return model("eventType outcome clientId subject email message ipAddress createdAt", "", "", "");
    }

    static Map<String, Object> auditLogPage() {
        return object(fields("page", type("integer"), "size", type("integer"), "total", type("integer"),
                "totalPages", type("integer"), "hasNext", type("boolean"), "hasPrevious", type("boolean"),
                "items", Map.of("type", "array", "items", auditLog())),
                "page", "size", "total", "totalPages", "hasNext", "hasPrevious", "items");
    }

    static Map<String, Object> failure() {
        var schema = model("message lastOccurredAt", "count", "", "");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("clientIds", Map.of("type", "array", "items", type("string")));
        return schema;
    }

    static Map<String, Object> cleanupResult() {
        return model("cutoffAt", "retentionDays scanned matched deleted retained", "", "dryRun");
    }

    static Map<String, Object> cleanupStatus() {
        return object(fields("trigger", type("string"), "success", type("boolean"), "startedAt", type("string"),
                "finishedAt", type("string"), "message", type("string"), "result", cleanupResult()));
    }

    static Map<String, Object> cleanupRecord() {
        return model("name trigger startedAt finishedAt message cutoffAt",
                "retentionDays scanned matched deleted retained", "", "success dryRun");
    }

    static Map<String, Object> arrayOf(Map<String, Object> item) {
        return Map.of("type", "array", "items", item);
    }
}
