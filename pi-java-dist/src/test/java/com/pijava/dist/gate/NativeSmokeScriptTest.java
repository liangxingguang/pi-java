package com.pijava.dist.gate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** B310 变异探针：native smoke 必须覆盖阶段 1 全部入口，不能退化成只跑 --version。 */
class NativeSmokeScriptTest {

    @Test
    void smokeCoversAllStageOneEntryPoints() throws Exception {
        var repo = GateScriptFixture.repoRoot(Path.of(""));
        var root = Files.createDirectories(
            repo.resolve("target/b310-smoke-tests/" + UUID.randomUUID()));
        var log = root.resolve("native-args.log");
        var stub = root.resolve("native-stub.sh");
        Files.writeString(stub, String.join("\n",
            "#!/usr/bin/env bash",
            "printf '%s\\n' \"$@\" >> '" + GateScriptFixture.relative(repo, log) + "'",
            "if [[ \" $* \" == *\" --mode rpc \"* ]]; then",
            "  printf '%s\\n' '{\"success\":true}'",
            "fi",
            "exit 0"), StandardCharsets.UTF_8);

        var work = root.resolve("native-work");
        var env = Map.of("NATIVE_SMOKE_WORK", GateScriptFixture.relative(repo, work));
        var run = GateScriptFixture.run(repo, env, "bash",
            GateScriptFixture.relative(repo, repo.resolve("native-smoke.sh")),
            "bash " + GateScriptFixture.relative(repo, stub));

        assertThat(run.exitCode()).as(run.stderr()).isZero();
        assertThat(run.stdout())
            .contains("[native-smoke] version")
            .contains("[native-smoke] sqlite_get_state")
            .contains("[native-smoke] sqlite_clone")
            .contains("[native-smoke] jsonl_get_state")
            .contains("[native-smoke] list_models");
        var args = Files.readString(log, StandardCharsets.UTF_8);
        assertThat(args)
            .contains("--session-dir")
            .contains("--agent-dir")
            .contains("--mode")
            .contains("rpc");
    }
}
