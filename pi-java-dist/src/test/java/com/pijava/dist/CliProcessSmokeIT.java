package com.pijava.dist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 发布基线（docs/04 §0）：真正 spawn 已 shade 的 {@code pi-java.jar}，验证
 * 用户拿到的产物能启动、能分发各模式，而不是只测类路径上的方法。
 *
 * <p>由 failsafe 在 {@code package} 之后运行（fat jar 已存在）。每个用例把
 * {@code user.home}／日志/追踪目录指到临时目录，避免污染真实 {@code ~/.pi-java}。</p>
 */
class CliProcessSmokeIT {

    private static final Duration TIMEOUT = Duration.ofMinutes(2);

    @TempDir
    Path tempDir;

    @Test
    void versionFlagPrintsVersion() throws Exception {
        var run = run("", "--version");
        assertThat(run.exitCode).isZero();
        assertThat(run.stdout.trim()).isEqualTo("0.1.0-SNAPSHOT");
    }

    @Test
    void helpFlagPrintsUsage() throws Exception {
        var run = run("", "--help");
        assertThat(run.exitCode).isZero();
        assertThat(run.stdout).contains("Usage:").contains("--mode");
    }

    @Test
    void listModelsRunsOffline() throws Exception {
        var run = run("", "--list-models", "--offline");
        assertThat(run.exitCode).isZero();
        assertThat(run.stdout).contains("Provider").contains("Model ID");
    }

    /**
     * 最小 JSONL 往返：stdin 一条 {@code get_state}，stdout 回
     * {@code {"type":"response","command":"get_state","success":true,…}}。
     * 这条覆盖「主类分发 → RPC 循环 → 会话装配 → 响应信封」整链。
     */
    @Test
    void rpcGetStateRoundtrip() throws Exception {
        var run = run("{\"id\":\"1\",\"type\":\"get_state\"}\n",
            "--mode", "rpc", "--offline", "--no-session", "--no-extensions",
            "--no-mcp", "--no-tools", "--no-context-files");
        assertThat(run.exitCode).isZero();
        assertThat(run.stdout)
            .contains("\"type\":\"response\"")
            .contains("\"command\":\"get_state\"")
            .contains("\"success\":true");
    }

    private Run run(String stdin, String... args) throws Exception {
        var home = Files.createDirectories(tempDir.resolve("home"));
        var workspace = Files.createDirectories(tempDir.resolve("workspace"));
        var stdout = Files.createTempFile(tempDir, "stdout", ".txt");
        var stderr = Files.createTempFile(tempDir, "stderr", ".txt");
        var stdinFile = Files.createTempFile(tempDir, "stdin", ".txt");
        Files.writeString(stdinFile, stdin, StandardCharsets.UTF_8);

        var command = new ArrayList<String>();
        command.add(javaExecutable());
        // JDK 25 标准属性：固定子进程 stdout/stderr 编码，strict UTF-8 读取才跨平台确定。
        command.add("-Dstdout.encoding=UTF-8");
        command.add("-Dstderr.encoding=UTF-8");
        command.add("-Duser.home=" + home);
        command.add("-Dpi-java.traces.dir=" + tempDir.resolve("traces"));
        command.add("-DPI_JAVA_LOG_DIR=" + tempDir.resolve("logs"));
        command.add("-jar");
        command.add(jar().toString());
        command.addAll(List.of(args));

        var process = new ProcessBuilder(command)
            .directory(workspace.toFile())
            .redirectInput(stdinFile.toFile())
            .redirectOutput(stdout.toFile())
            .redirectError(stderr.toFile())
            .start();
        assertThat(process.waitFor(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
            .as("CLI did not finish within %s: %s", TIMEOUT, command)
            .isTrue();
        return new Run(process.exitValue(),
            Files.readString(stdout, StandardCharsets.UTF_8),
            Files.readString(stderr, StandardCharsets.UTF_8));
    }

    private static String javaExecutable() {
        var name = System.getProperty("os.name", "").toLowerCase().contains("win")
            ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", name).toString();
    }

    private static Path jar() throws IOException {
        var configured = System.getProperty("pi.dist.jar");
        var jar = configured != null && !configured.isBlank()
            ? Path.of(configured)
            : Path.of("target", "pi-java.jar");
        assertThat(Files.isRegularFile(jar))
            .as("shaded jar must exist before failsafe runs: %s", jar.toAbsolutePath())
            .isTrue();
        return jar;
    }

    /** Captured process result. */
    private record Run(int exitCode, String stdout, String stderr) {
    }
}
