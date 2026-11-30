package com.pijava.mcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.jspecify.annotations.Nullable;

import com.pijava.mcp.protocol.McpTool;
import com.pijava.mcp.protocol.ReadResourceResult;
import com.pijava.mcp.protocol.http.McpHttpHeaders;
import com.pijava.mcp.protocol.jsonrpc.McpError;
import com.pijava.mcp.protocol.Resource;
import com.pijava.mcp.protocol.ResourceTemplate;
import com.pijava.mcp.protocol.content.CallToolResult;

/**
 * Typed request shortcuts of {@link McpClient} (client.ts:290-384).
 */
final class McpClientShortcuts {

    private McpClientShortcuts() {
    }

    /** Configured roots (fixed or supplied), or an empty list (client.ts:175). */
    static List<com.pijava.mcp.protocol.Root> roots(McpClientOptions options) {
        var roots = options.roots();
        if (roots == null) {
            return List.of();
        }
        return switch (roots) {
            case McpClientOptions.Roots.Fixed fixed -> fixed.roots();
            case McpClientOptions.Roots.Supplied supplied -> supplied.supplier().get();
        };
    }

    /** Ping the server (client.ts:290-292). */
    static CompletableFuture<Void> ping(McpClient client, McpRequestOptions options) {
        return client.request("ping", null, options).thenApply(ignore -> null);
    }

    /** List every tool, through all pages (client.ts:294-296,495-511). */
    static CompletableFuture<List<McpTool>> listTools(
            McpClient client, McpRequestOptions options) {
        return McpClientPages.listAll(client, "tools/list", "tools",
                        McpClientValidators::isTool, options)
                .thenApply(items -> {
                    var tools = items.stream()
                            .map(raw -> McpJson.mapper().convertValue(raw, McpTool.class))
                            .toList();
                    if (!sendsHeaders(client)) {
                        return tools;
                    }
                    var kept = new ArrayList<McpTool>();
                    var bindingsByTool =
                            new LinkedHashMap<String, List<McpHttpHeaders.ToolHeaderBinding>>();
                    for (var tool : tools) {
                        var bindings = McpHttpHeaders.toolHeaderBindings(tool.inputSchema());
                        if (!bindings.valid()) {
                            client.reportError(new IllegalArgumentException(
                                    "Excluded MCP tool \"" + tool.name() + "\": " + bindings.reason()));
                            continue;
                        }
                        if (!bindings.bindings().isEmpty()) {
                            bindingsByTool.put(tool.name(), bindings.bindings());
                        }
                        kept.add(tool);
                    }
                    client.toolHeaders.clear();
                    client.toolHeaders.putAll(bindingsByTool);
                    return kept;
                });
    }

    /** Every resource (client.ts:298-301). */
    static CompletableFuture<List<Resource>> listResources(
            McpClient client, McpRequestOptions options) {
        return McpClientPages.listAll(client, "resources/list", "resources",
                        McpClientValidators::isResource, options)
                .thenApply(items -> items.stream().map(McpClientWires::toResource).toList());
    }

    /** One page of resources (client.ts:303-308). */
    static CompletableFuture<com.pijava.mcp.protocol.ListResourcesResult> listResourcesPage(
            McpClient client, @Nullable String cursor, McpRequestOptions options) {
        return client.request("resources/list",
                        cursor == null ? null : Map.of("cursor", cursor), options)
                .thenApply(raw -> {
                    var page = McpClientValidators.validateListPage(
                            "resources/list", "resources", raw, McpClientValidators::isResource);
                    var resources = page.items().stream().map(McpClientWires::toResource).toList();
                    return new com.pijava.mcp.protocol.ListResourcesResult(
                            resources, page.nextCursor(), null);
                });
    }

    /** Every resource template (client.ts:309-318). */
    static CompletableFuture<List<ResourceTemplate>> listResourceTemplates(
            McpClient client, McpRequestOptions options) {
        return McpClientPages.listAll(client, "resources/templates/list", "resourceTemplates",
                        McpClientValidators::isResourceTemplate, options)
                .thenApply(items -> items.stream().map(McpClientWires::toResourceTemplate).toList());
    }

    /** One page of resource templates (client.ts:320-333). */
    static CompletableFuture<com.pijava.mcp.protocol.ListResourceTemplatesResult>
            listResourceTemplatesPage(McpClient client, @Nullable String cursor,
                                      McpRequestOptions options) {
        return client.request("resources/templates/list",
                        cursor == null ? null : Map.of("cursor", cursor), options)
                .thenApply(raw -> {
                    var page = McpClientValidators.validateListPage(
                            "resources/templates/list", "resourceTemplates", raw,
                            McpClientValidators::isResourceTemplate);
                    var templates = page.items().stream()
                            .map(McpClientWires::toResourceTemplate).toList();
                    return new com.pijava.mcp.protocol.ListResourceTemplatesResult(
                            templates, page.nextCursor(), null);
                });
    }

    /** Read one resource (client.ts:335-337). */
    static CompletableFuture<ReadResourceResult> readResource(
            McpClient client, String uri, McpRequestOptions options) {
        return client.request("resources/read", Map.of("uri", uri), options)
                .thenApply(McpClientValidators::validateReadResourceResult);
    }

    /** Call one tool (client.ts:376-384,591-614). */
    static CompletableFuture<CallToolResult> callTool(
            McpClient client, String name, @Nullable Map<String, Object> args,
            McpRequestOptions options) {
        return call(client, name, args, options, true);
    }

    private static CompletableFuture<CallToolResult> call(
            McpClient client, String name, @Nullable Map<String, Object> args,
            McpRequestOptions options, boolean retryHeaders) {
        var params = new LinkedHashMap<String, Object>();
        params.put("name", name);
        if (args != null) {
            params.put("arguments", args);
        }
        var headers = toolHeaders(client, name, args);
        return client.request("tools/call", params, withHeaders(options, headers))
                .handle((raw, error) -> {
                    if (retryHeaders && sendsHeaders(client) && isHeaderMismatch(error)) {
                        return client.listTools(withoutHeaders(options))
                                .thenCompose(ignored -> call(client, name, args, options, false));
                    }
                    if (error != null) {
                        throw new CompletionException(unwrap(error));
                    }
                    return CompletableFuture.completedFuture(
                            McpClientValidators.validateCallToolResult(raw));
                })
                .thenCompose(future -> future);
    }

    private static boolean sendsHeaders(McpClient client) {
        return client.stateless && client.transport != null && client.transport.sendsHeaders();
    }

    private static @Nullable Map<String, String> toolHeaders(
            McpClient client, String name, @Nullable Map<String, Object> args) {
        var bindings = client.toolHeaders.get(name);
        return bindings == null ? null : McpHttpHeaders.toolParamHeaders(bindings, args);
    }

    private static McpRequestOptions withHeaders(
            McpRequestOptions options, @Nullable Map<String, String> headers) {
        return headers == null ? options
                : new McpRequestOptions(options.signal(), options.timeoutMs(),
                        options.onProgress(), headers);
    }

    private static McpRequestOptions withoutHeaders(McpRequestOptions options) {
        return new McpRequestOptions(options.signal(), options.timeoutMs(),
                options.onProgress(), null);
    }

    private static boolean isHeaderMismatch(Throwable error) {
        return error != null && unwrap(error) instanceof McpError mcp
                && mcp.code() == -32020;
    }

    private static Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException
                || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
