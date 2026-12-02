package com.pijava.dist.gate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.pijava.dist.gate.GateScriptFixture.Result;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** B300 变异探针 1–6：release-gate 的串行门禁、dist 安装检查与 native 可选项。 */
class ReleaseGateScriptTest {

    @Test
    void dirtyWorktreeStopsBeforeVerify() throws Exception {
        var env = baseEnv();
        env.put("GIT_STATUS_OUTPUT", " M pom.xml");
        installGitStub(env, "printf '%s\\n' \"${GIT_STATUS_OUTPUT:-}\"");
        installJavaStub(env, "25");
        installMvnStub(env, 0);

        var run = gate(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(Files.exists(resolve(env, "MVNW_STUB_LOG"))).isFalse();
    }

    @Test
    void nonJdk25StopsBeforeVerify() throws Exception {
        var env = baseEnv();
        installGitStub(env, "true");
        installJavaStub(env, "26");
        installMvnStub(env, 0);

        var run = gate(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.stderr()).contains("JDK 25");
        assertThat(Files.exists(resolve(env, "MVNW_STUB_LOG"))).isFalse();
    }

    @Test
    void verifyFailureStopsAndReportsFailedStep() throws Exception {
        var env = baseEnv();
        installGitStub(env, "true");
        installJavaStub(env, "25");
        installMvnStub(env, 1);
        installNativeStub(env);

        var run = gate(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(Files.exists(resolve(env, "NATIVE_STUB_LOG"))).isFalse();
        assertThat(report(env)).contains("\"name\":\"verify\"").contains("\"status\":\"failed\"");
    }

    @Test
    void missingDistArchiveFailsInstallCheck() throws Exception {
        var env = baseEnv();
        env.put("DIST_TAR", relative(env, resolve(env, "B300_TEST_ROOT").resolve("missing.tar.gz")));
        installGitStub(env, "true");
        installJavaStub(env, "25");
        installMvnStub(env, 0);
        installNativeStub(env);

        var run = gate(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(Files.exists(resolve(env, "NATIVE_STUB_LOG"))).isFalse();
        assertThat(report(env)).contains("\"name\":\"dist_install\"").contains("\"status\":\"failed\"");
    }

    @Test
    void invalidRpcResponseFailsInstallCheck() throws Exception {
        var env = baseEnv();
        var archive = GateScriptFixture.launcherTar(resolve(env, "B300_TEST_ROOT"), "not-json");
        env.put("DIST_TAR", relative(env, archive));
        installGitStub(env, "true");
        installJavaStub(env, "25");
        installMvnStub(env, 0);

        var run = gate(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.stderr()).contains("RPC");
        assertThat(report(env)).contains("\"name\":\"dist_install\"");
    }

    @Test
    void missingNativeIsSkippedUnlessRequired() throws Exception {
        var env = baseEnv();
        var archive = GateScriptFixture.launcherTar(resolve(env, "B300_TEST_ROOT"), validRpc());
        env.put("DIST_TAR", relative(env, archive));
        installGitStub(env, "true");
        installJavaStub(env, "25");
        installMvnStub(env, 0);

        var skipped = gate(env);
        assertThat(skipped.exitCode()).as(skipped.stderr()).isZero();
        assertThat(report(env)).contains("\"name\":\"native\"").contains("\"status\":\"skipped\"");

        var required = gate(env, "--require-native");
        assertThat(required.exitCode()).isNotZero();
        assertThat(report(env)).contains("\"name\":\"native\"").contains("\"status\":\"failed\"");
    }

    @Test
    void nativeGateSmokeCoversSqliteAndJsonl() throws Exception {
        var env = baseEnv();
        var archive = GateScriptFixture.launcherTar(resolve(env, "B300_TEST_ROOT"), validRpc());
        env.put("DIST_TAR", relative(env, archive));
        installGitStub(env, "true");
        installJavaStub(env, "25");
        installMvnStub(env, 0);
        installNativeStub(env);

        var run = gate(env, "--require-native");

        assertThat(run.exitCode()).as(run.stderr()).isZero();
        var nativeArgs = Files.readString(resolve(env, "NATIVE_STUB_LOG"), StandardCharsets.UTF_8);
        assertThat(nativeArgs).contains("--session-dir").contains("--agent-dir").contains("sqlite");
    }

    private Map<String, String> baseEnv() throws Exception {
        var repo = GateScriptFixture.repoRoot(Path.of(""));
        var testRoot = repo.resolve("target/b300-gate-tests/" + UUID.randomUUID());
        Files.createDirectories(testRoot);
        var env = new HashMap<String, String>();
        env.put("B300_TEST_ROOT", GateScriptFixture.relative(repo, testRoot));
        env.put("GATE_REPORT_DIR", GateScriptFixture.relative(repo, testRoot.resolve("report")));
        env.put("GATE_TMP_ROOT", GateScriptFixture.relative(repo, testRoot.resolve("gate-tmp")));
        env.put("MVNW_STUB_LOG", GateScriptFixture.relative(repo, testRoot.resolve("mvnw.log")));
        env.put("GIT_STUB_LOG", GateScriptFixture.relative(repo, testRoot.resolve("git.log")));
        env.put("NATIVE_STUB_LOG", GateScriptFixture.relative(repo, testRoot.resolve("native.log")));
        return env;
    }

    private void installGitStub(Map<String, String> env, String body) throws Exception {
        var stub = stub(env, "git", "printf '%s\\n' \"$@\" >> \"$GIT_STUB_LOG\"\n" + body);
        env.put("GIT", relativeBashCommand(env, stub));
    }

    private void installJavaStub(Map<String, String> env, String major) throws Exception {
        var stub = stub(env, "java",
            "echo 'openjdk version \"" + major + ".0.1\" 2026-01-01' >&2");
        env.put("JAVA_BIN", relativeBashCommand(env, stub));
    }

    private void installMvnStub(Map<String, String> env, int exitCode) throws Exception {
        var stub = stub(env, "mvnw",
            "printf '%s\\n' \"$@\" >> \"$MVNW_STUB_LOG\"\nexit " + exitCode);
        env.put("MVNW", relativeBashCommand(env, stub));
    }

    private void installNativeStub(Map<String, String> env) throws Exception {
        var stub = stub(env, "native", String.join("\n",
            "printf '%s\\n' \"$@\" >> \"$NATIVE_STUB_LOG\"",
            "if [[ \" $* \" == *\" --mode rpc \"* ]]; then",
            "  printf '%s\\n' '{\"success\":true}'",
            "fi"));
        env.put("NATIVE_BIN", relativeBashCommand(env, stub));
    }

    private Path stub(Map<String, String> env, String name, String body) throws Exception {
        return GateScriptFixture.stub(resolve(env, "B300_TEST_ROOT").resolve("stubs"), name, body);
    }

    private Result gate(Map<String, String> env, String... extra) throws Exception {
        var runner = GateScriptFixture.runner(resolve(env, "B300_TEST_ROOT"),
            "gate-runner", env, "release-gate.sh");
        var command = new ArrayList<String>();
        command.add("bash");
        command.add(relative(env, runner));
        command.addAll(List.of(extra));
        return GateScriptFixture.run(repoRoot(), Map.of(), command.toArray(String[]::new));
    }

    private Path resolve(Map<String, String> env, String key) {
        return repoRoot().resolve(env.get(key));
    }

    private String relative(Map<String, String> env, Path path) {
        return GateScriptFixture.relative(repoRoot(), path);
    }

    private String relativeBashCommand(Map<String, String> env, Path path) {
        return GateScriptFixture.relativeBashCommand(repoRoot(), path);
    }

    private String report(Map<String, String> env) throws Exception {
        return Files.readString(resolve(env, "GATE_REPORT_DIR").resolve("report.json"),
            StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        return GateScriptFixture.repoRoot(Path.of(""));
    }

    private static String validRpc() {
        return "{\"type\":\"response\",\"command\":\"get_state\",\"success\":true}";
    }
}
