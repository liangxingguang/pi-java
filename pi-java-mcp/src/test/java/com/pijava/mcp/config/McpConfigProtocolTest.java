package com.pijava.mcp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.pijava.mcp.McpJson;

/** B303 #100：{@code protocol} 配置校验与写回（config.ts:29-34,152-163）。 */
class McpConfigProtocolTest {

    @TempDir
    Path root;

    private static McpConfigValidation validate(String json) throws Exception {
        return McpServerConfigs.validate("srv", McpJson.mapper().readTree(json));
    }

    private static String errorOf(String json) throws Exception {
        assertThat(validate(json)).isInstanceOf(McpConfigValidation.Invalid.class);
        return ((McpConfigValidation.Invalid) validate(json)).message();
    }

    @Test
    void acceptsAutoAndStatelessProtocol() throws Exception {
        assertThat(((McpConfigValidation.Valid) validate(
            "{\"command\":\"x\",\"protocol\":\"auto\"}")).config().protocol())
            .isEqualTo("auto");
        assertThat(((McpConfigValidation.Valid) validate(
            "{\"command\":\"x\",\"protocol\":\"2026-07-28\"}")).config().protocol())
            .isEqualTo("2026-07-28");
    }

    @Test
    void rejectsAnyOtherProtocolWithPiMessage() throws Exception {
        assertThat(errorOf("{\"command\":\"x\",\"protocol\":\"2025-11-25\"}"))
            .isEqualTo("server \"srv\": protocol must be \"auto\" or \"2026-07-28\"");
    }

    @Test
    void writesProtocolOnlyWhenExplicitlyConfigured() throws Exception {
        var file = root.resolve("mcp.json");
        var explicit = new McpServerConfig.Stdio(null, null, null, null, null, null,
            "x", null, null, null, "2026-07-28");
        McpConfig.add(file, "explicit", explicit);
        assertThat(Files.readString(file)).contains("\"protocol\": \"2026-07-28\"");

        var implicit = new McpServerConfig.Stdio(null, null, null, null, null, null,
            "x", null, null, null);
        McpConfig.add(file, "implicit", implicit);
        assertThat(Files.readString(file)).doesNotContain("\"protocol\": \"auto\"");
    }
}
