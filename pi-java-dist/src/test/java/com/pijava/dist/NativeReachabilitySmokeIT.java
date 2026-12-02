package com.pijava.dist;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B310：在 native 二进制上跑与 release-gate / CI 共用的阶段 1 smoke。
 *
 * <p>没有 native 产物时跳过（JVM 构建不需要它）；CI 的 {@code -Pnative} 构建
 * 在 {@code package} 阶段产出二进制，failsafe 在 {@code integration-test}
 * 阶段就会真正执行本测试。</p>
 */
class NativeReachabilitySmokeIT {

    @Test
    void nativeBinaryPassesStageOneSmoke() throws Exception {
        var binary = binary();
        Assumptions.assumeTrue(binary != null && Files.isRegularFile(binary),
            "native binary absent; JVM-only build skips this gate");

        var script = Path.of("..", "native-smoke.sh").toAbsolutePath().normalize();
        assertThat(Files.isRegularFile(script)).as("shared smoke script: %s", script).isTrue();

        var process = new ProcessBuilder(List.of("bash", script.toString(),
            binary.toAbsolutePath().toString()))
            .redirectErrorStream(true)
            .start();
        assertThat(process.waitFor(5, TimeUnit.MINUTES))
            .as("native smoke did not finish within 5 minutes")
            .isTrue();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(output).isZero();
        assertThat(output)
            .contains("[native-smoke] version")
            .contains("[native-smoke] sqlite_get_state")
            .contains("[native-smoke] jsonl_get_state")
            .contains("[native-smoke] list_models");
    }

    private static Path binary() {
        var configured = System.getProperty("pi.native.bin", System.getenv("PI_NATIVE_BIN"));
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        for (var name : List.of("pi-java", "pi-java.exe")) {
            var candidate = Path.of("target", name);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }
}
