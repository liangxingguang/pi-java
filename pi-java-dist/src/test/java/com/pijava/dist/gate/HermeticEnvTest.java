package com.pijava.dist.gate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** B300 变异探针 7–8：白名单环境与临时根所有权哨兵。 */
class HermeticEnvTest {

    @Test
    void whitelistsOnlyHermeticEnvironment() throws Exception {
        var repo = repoRoot();
        var env = baseEnv(repo);
        env.put("ANTHROPIC_API_KEY", "leak");

        var run = hermetic(env);

        assertThat(run.exitCode()).as(run.stderr()).isZero();
        var dump = Files.readString(repo.resolve(env.get("PI_TEST_ENV_DUMP")), StandardCharsets.UTF_8);
        assertThat(dump).contains("TZ=UTC")
            .contains("JAVA_HOME=" + env.get("JAVA_HOME"))
            .doesNotContain("ANTHROPIC_API_KEY=leak");
        assertThat(Files.readString(repo.resolve(env.get("PI_TEST_ARGS_LOG")),
            StandardCharsets.UTF_8))
            .contains("clean").contains("verify").contains("--batch-mode")
            .doesNotContain("-DskipTests");
        assertThat(Files.exists(repo.resolve(env.get("GATE_TMP_ROOT")))).isFalse();
    }

    @Test
    void refusesCleanupWhenOwnershipSentinelIsMissing() throws Exception {
        var repo = repoRoot();
        var env = baseEnv(repo);
        env.put("PI_TEST_DROP_SENTINEL", "1");

        var run = hermetic(env);

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.stderr()).contains("sentinel");
        assertThat(Files.exists(repo.resolve(env.get("GATE_TMP_ROOT")))).isTrue();
    }

    private Map<String, String> baseEnv(Path repo) throws Exception {
        var testRoot = repo.resolve("target/b300-hermetic-tests/" + UUID.randomUUID());
        Files.createDirectories(testRoot);
        var stub = GateScriptFixture.stub(testRoot.resolve("stubs"), "mvnw", """
            printf '%s\\n' "$@" >> "$PI_TEST_ARGS_LOG"
            env | sort > "$PI_TEST_ENV_DUMP"
            exit "${STUB_EXIT:-0}"
            """);
        var env = new HashMap<String, String>();
        env.put("B300_TEST_ROOT", GateScriptFixture.relative(repo, testRoot));
        env.put("MVNW", GateScriptFixture.relativeBashCommand(repo, stub));
        env.put("GATE_TMP_ROOT", GateScriptFixture.relative(repo, testRoot.resolve("tmp-root")));
        env.put("PI_TEST_ENV_DUMP", GateScriptFixture.relative(repo, testRoot.resolve("env.txt")));
        env.put("PI_TEST_ARGS_LOG", GateScriptFixture.relative(repo, testRoot.resolve("args.txt")));
        env.put("JAVA_HOME", GateScriptFixture.relative(repo, testRoot.resolve("jdk-25")));
        return env;
    }

    private GateScriptFixture.Result hermetic(Map<String, String> env) throws Exception {
        var repo = repoRoot();
        var testRoot = repo.resolve(env.get("B300_TEST_ROOT"));
        var runner = GateScriptFixture.runner(testRoot, "hermetic-runner", env,
            "test-hermetic.sh");
        return GateScriptFixture.run(repo, Map.of(), "bash",
            GateScriptFixture.relative(repo, runner));
    }

    private static Path repoRoot() {
        return GateScriptFixture.repoRoot(Path.of(""));
    }
}
