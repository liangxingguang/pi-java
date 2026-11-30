package com.pijava.mcp.protocol.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class McpHttpHeadersTest {

    @Test
    void standardHeadersNameTheMethodAndResourceToolOrPrompt() {
        assertThat(McpHttpHeaders.standardRequestHeaders("tools/call",
                Map.of("name", "my tool", "arguments", Map.of())))
                .containsEntry("Mcp-Method", "tools/call")
                .containsEntry("Mcp-Name", "my tool");
        assertThat(McpHttpHeaders.standardRequestHeaders("resources/read",
                Map.of("uri", "file:///a b")))
                .containsEntry("Mcp-Method", "resources/read")
                .containsEntry("Mcp-Name", "file:///a b");
        assertThat(McpHttpHeaders.standardRequestHeaders("prompts/get", Map.of("name", "hello")))
                .containsEntry("Mcp-Name", "hello");
        assertThat(McpHttpHeaders.standardRequestHeaders("ping", null))
                .containsEntry("Mcp-Method", "ping")
                .doesNotContainKey("Mcp-Name");
    }

    @Test
    void headerValuesAreEncodedOnlyWhenNeeded() {
        assertThat(McpHttpHeaders.encodeHeaderValue("plain-token")).isEqualTo("plain-token");
        var spaced = encode(" x ");
        assertThat(spaced).startsWith("=?base64?").endsWith("?=");
        assertThat(spaced).isNotEqualTo(" x ");
        var sentinel = "=?base64?eA==?=";
        assertThat(McpHttpHeaders.encodeHeaderValue(sentinel)).isNotEqualTo(sentinel);
    }

    @Test
    void bindingsFollowPropertiesPathsAndMirrorPrimitiveArguments() {
        var schema = Map.of("properties", Map.of(
                "outer", Map.of("type", "object", "properties", Map.of(
                        "id", Map.of("type", "string", "x-mcp-header", "Id"),
                        "flag", Map.of("type", "boolean", "x-mcp-header", "Flag")))));
        var bindings = McpHttpHeaders.toolHeaderBindings(schema);

        assertThat(bindings.valid()).isTrue();
        assertThat(bindings.bindings()).containsExactlyInAnyOrder(
                new McpHttpHeaders.ToolHeaderBinding(List.of("outer", "id"), "Id"),
                new McpHttpHeaders.ToolHeaderBinding(List.of("outer", "flag"), "Flag"));
        assertThat(McpHttpHeaders.toolParamHeaders(bindings.bindings(), Map.of(
                "outer", Map.of("id", 7, "flag", true))))
                .containsEntry("Mcp-Param-Id", "7")
                .containsEntry("Mcp-Param-Flag", "true")
                .doesNotContainKey("Mcp-Param-No");
    }

    @Test
    void annotationsOutsidePropertiesAreRejected() {
        assertThat(McpHttpHeaders.toolHeaderBindings(Map.of("x-mcp-header", "X")).reason())
                .isEqualTo("x-mcp-header on the schema root");
        assertThat(McpHttpHeaders.toolHeaderBindings(Map.of(
                "properties", Map.of("a", Map.of("allOf", List.of(
                        Map.of("type", "string", "x-mcp-header", "X")))))).reason())
                .isEqualTo("x-mcp-header outside of nested properties");
        assertThat(McpHttpHeaders.toolHeaderBindings(Map.of(
                "properties", Map.of("a", Map.of("type", "array", "x-mcp-header", "X")))).reason())
                .isEqualTo("x-mcp-header \"X\" must be on a string, integer, or boolean property");
    }

    @Test
    void annotationsMustBeTokensAndUniqueIgnoringCase() {
        assertThat(McpHttpHeaders.toolHeaderBindings(Map.of(
                "properties", Map.of("a", Map.of("type", "string", "x-mcp-header", "bad name")))).reason())
                .isEqualTo("x-mcp-header \"bad name\" is not a valid header name");
        var properties = new LinkedHashMap<String, Object>();
        properties.put("a", Map.of("type", "string", "x-mcp-header", "X"));
        properties.put("b", Map.of("type", "string", "x-mcp-header", "x"));
        assertThat(McpHttpHeaders.toolHeaderBindings(Map.of("properties", properties)).reason())
                .isEqualTo("x-mcp-header \"x\" is not unique");
    }

    private static String encode(String value) {
        return "=?base64?"
                + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8))
                + "?=";
    }
}
