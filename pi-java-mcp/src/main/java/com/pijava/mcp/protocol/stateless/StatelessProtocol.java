package com.pijava.mcp.protocol.stateless;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.pijava.mcp.McpJson;
import com.pijava.mcp.protocol.ClientCapabilities;
import com.pijava.mcp.protocol.Implementation;
import com.pijava.mcp.protocol.InitializeResult;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.ServerCapabilities;

/**
 * Stateless revision helpers (pi {@code protocol/stateless.ts:32-130}).
 */
public final class StatelessProtocol {

    private StatelessProtocol() {
    }

    /** Inject the four {@code io.modelcontextprotocol/*} keys into request params. */
    public static Object enrichParams(Object rawParams, Implementation clientInfo,
                                      ClientCapabilities capabilities) {
        @SuppressWarnings("unchecked")
        var params = rawParams instanceof Map<?, ?> old
                ? new LinkedHashMap<String, Object>((Map<String, Object>) old)
                : new LinkedHashMap<String, Object>();
        var meta = params.get("_meta") instanceof Map<?, ?> old
                ? new LinkedHashMap<String, Object>(cast(old))
                : new LinkedHashMap<String, Object>();
        meta.put("io.modelcontextprotocol/protocolVersion", McpVersion.STATELESS);
        meta.put("io.modelcontextprotocol/clientInfo",
                McpJson.mapper().convertValue(clientInfo, Map.class));
        meta.put("io.modelcontextprotocol/clientCapabilities",
                McpJson.mapper().convertValue(capabilities == null
                        ? new ClientCapabilities(null, null, null, null) : capabilities, Map.class));
        meta.put("io.modelcontextprotocol/logLevel", "info");
        params.put("_meta", meta);
        return params;
    }

    /** Validate {@code server/discover} and synthesize an initialize result. */
    public static InitializeResult validateDiscoverResult(Object raw) {
        if (!(raw instanceof Map<?, ?> value)
                || !(value.get("supportedVersions") instanceof List<?> versions)
                || !(value.get("capabilities") instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Invalid MCP server/discover result");
        }
        var supported = new ArrayList<String>();
        for (var version : versions) {
            if (version instanceof String text) {
                supported.add(text);
            }
        }
        if (!supported.contains(McpVersion.STATELESS)) {
            throw new IllegalStateException(
                "MCP server supports none of this client's protocol versions: "
                    + String.join(", ", supported));
        }
        var capabilities = McpJson.mapper().convertValue(value.get("capabilities"),
                ServerCapabilities.class);
        var serverInfo = value.get("serverInfo") instanceof Map<?, ?>
                ? McpJson.mapper().convertValue(value.get("serverInfo"), Implementation.class)
                : new Implementation("stateless-server", McpVersion.STATELESS, null);
        return new InitializeResult(McpVersion.STATELESS, capabilities, serverInfo, null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> value) {
        return (Map<String, Object>) value;
    }
}
