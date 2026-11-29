package com.pijava.evals.cli;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.pijava.evals.plan.DocumentationVariant;
import com.pijava.evals.report.CaseStatus;
import com.pijava.evals.report.ComparisonReport;
import com.pijava.evals.report.EvalObservation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** B300 变异探针 9–11：eval 入口的显式 opt-in、参数配对与判分语义保持。 */
class EvalGateInvocationTest {

    @Test
    void requiresExplicitOptInBeforeInvokingMaven() throws Exception {
        var env = baseEnv();
        env.put("PI_EVAL_GATE", "0");

        var run = evalGate(env, "--host", "--provider", "p", "--model", "m");

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.stderr()).contains("PI_EVAL_GATE=1");
        assertThat(Files.exists(argsLog(env))).isFalse();
    }

    @Test
    void rejectsUnpairedProviderBeforeInvokingMaven() throws Exception {
        var env = baseEnv();
        env.put("PI_EVAL_GATE", "1");

        var run = evalGate(env, "--host", "--provider", "p");

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.stderr()).contains("provider/model");
        assertThat(Files.exists(argsLog(env))).isFalse();
    }

    @Test
    void forwardsHostArgumentsToEvalCli() throws Exception {
        var env = baseEnv();
        env.put("PI_EVAL_GATE", "1");

        var run = evalGate(env, "--host", "--provider", "p", "--model", "m",
            "--runs-per-variant", "5");

        assertThat(run.exitCode()).as(run.stderr()).isZero();
        assertThat(Files.readString(argsLog(env), StandardCharsets.UTF_8))
            .contains("exec:exec")
            .contains("com.pijava.evals.cli.EvalCli")
            .contains("-Dexec.args=--host --provider p --model m --runs-per-variant 5");
    }

    @Test
    void blockedPairsWithholdHeadlineButLowScoresAloneDoNot() {
        var blocked = ComparisonReport.summarize(List.of(
            obs(DocumentationVariant.WITHOUT_DOCS, CaseStatus.PASSED, 1.0)));
        assertThat(blocked.blocked()).isTrue();
        assertThat(blocked.withheld()).isTrue();

        var lowScore = ComparisonReport.summarize(List.of(
            obs(DocumentationVariant.WITHOUT_DOCS, CaseStatus.PASSED, 0.1),
            obs(DocumentationVariant.WITH_DOCS, CaseStatus.PASSED, 0.2)));
        assertThat(lowScore.blocked()).isFalse();
        assertThat(lowScore.withheld()).isFalse();
    }

    private Map<String, String> baseEnv() throws Exception {
        var repo = repoRoot();
        var testRoot = repo.resolve("target/b300-eval-tests/" + UUID.randomUUID());
        Files.createDirectories(testRoot);
        var stub = testRoot.resolve("mvnw.sh");
        var stubBody = String.join("\n",
            "#!/usr/bin/env bash",
            "printf '%s\\n' \"$@\" >> \"$PI_TEST_ARGS_LOG\"",
            "exit 0");
        Files.writeString(stub, stubBody + "\n", StandardCharsets.UTF_8);
        var env = new HashMap<String, String>();
        env.put("B300_TEST_ROOT", relative(repo, testRoot));
        env.put("PI_TEST_ARGS_LOG", relative(repo, testRoot.resolve("eval-args.log")));
        env.put("MVNW", "bash " + relative(repo, stub));
        return env;
    }

    private Path argsLog(Map<String, String> env) {
        return repoRoot().resolve(env.get("PI_TEST_ARGS_LOG"));
    }

    private GateResult evalGate(Map<String, String> env, String... args) throws Exception {
        var repo = repoRoot();
        var runner = writeRunner(repo.resolve(env.get("B300_TEST_ROOT")), env);
        var command = new java.util.ArrayList<String>();
        command.add("bash");
        command.add(relative(repo, runner));
        command.addAll(List.of(args));
        var builder = new ProcessBuilder(command).directory(repo.toFile());
        var stdout = repo.resolve(env.get("PI_TEST_ARGS_LOG") + ".stdout");
        var stderr = repo.resolve(env.get("PI_TEST_ARGS_LOG") + ".stderr");
        builder.redirectOutput(stdout.toFile()).redirectError(stderr.toFile());
        var process = builder.start();
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).isTrue();
        return new GateResult(process.exitValue(),
            Files.readString(stdout, StandardCharsets.UTF_8),
            Files.readString(stderr, StandardCharsets.UTF_8));
    }

    private static Path writeRunner(Path testRoot, Map<String, String> env) throws Exception {
        var lines = new java.util.ArrayList<String>();
        lines.add("#!/usr/bin/env bash");
        env.forEach((key, value) -> lines.add(
            "export " + key + "='" + value.replace("'", "'\\''") + "'"));
        lines.add("exec bash eval-gate.sh \"$@\"");
        var runner = testRoot.resolve("eval-runner.sh");
        Files.writeString(runner, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        return runner;
    }

    private static Path repoRoot() {
        var current = Path.of("").toAbsolutePath().normalize();
        while (current != null) {
            if (Files.isRegularFile(current.resolve("eval-gate.sh"))) {
                return current;
            }
            current = current.getParent();
        }
        return Path.of("").toAbsolutePath().normalize().getParent();
    }

    private static String relative(Path base, Path path) {
        return base.toAbsolutePath().normalize()
            .relativize(path.toAbsolutePath().normalize())
            .toString().replace('\\', '/');
    }

    private static EvalObservation obs(DocumentationVariant variant, CaseStatus status,
                                       Double score) {
        return new EvalObservation("set", "case", variant, 1, status, score, "", null, 10L,
            null, Map.of());
    }

    private record GateResult(int exitCode, String stdout, String stderr) {
    }
}
