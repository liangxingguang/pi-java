package com.pijava.dist.gate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Process-level helpers for the B300 shell gate tests. */
final class GateScriptFixture {

    private GateScriptFixture() {
    }

    record Result(int exitCode, String stdout, String stderr) {
    }

    static Result run(Path workingDir, Map<String, String> env, String... command)
            throws Exception {
        var stdout = Files.createTempFile("b300-stdout-", ".txt");
        var stderr = Files.createTempFile("b300-stderr-", ".txt");
        var builder = new ProcessBuilder(List.of(command)).directory(workingDir.toFile());
        var effective = new HashMap<>(System.getenv());
        effective.putAll(env);
        builder.environment().putAll(effective);
        builder.redirectOutput(stdout.toFile()).redirectError(stderr.toFile());
        var process = builder.start();
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).isTrue();
        return new Result(process.exitValue(),
            Files.readString(stdout, StandardCharsets.UTF_8),
            Files.readString(stderr, StandardCharsets.UTF_8));
    }

    static String bashCommand(Path script) {
        return "bash " + bashPath(script);
    }

    static String relative(Path base, Path path) {
        return base.toAbsolutePath().normalize()
            .relativize(path.toAbsolutePath().normalize())
            .toString().replace('\\', '/');
    }

    static String relativeBashCommand(Path base, Path script) {
        return "bash " + relative(base, script);
    }

    static Path stub(Path dir, String name, String body) throws IOException {
        Files.createDirectories(dir);
        var script = dir.resolve(name + ".sh");
        Files.writeString(script, "#!/usr/bin/env bash\n" + body + "\n", StandardCharsets.UTF_8);
        return script;
    }

    static Path runner(Path dir, String name, Map<String, String> env, String script)
            throws IOException {
        Files.createDirectories(dir);
        var lines = new ArrayList<String>();
        lines.add("#!/usr/bin/env bash");
        env.forEach((key, value) -> lines.add(
            "export " + key + "='" + value.replace("'", "'\\''") + "'"));
        lines.add("exec bash " + script + " \"$@\"");
        var runner = dir.resolve(name + ".sh");
        Files.writeString(runner, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        return runner;
    }

    static Path launcherTar(Path tempDir, String rpcOutput) throws Exception {
        var root = Files.createDirectories(tempDir.resolve("dist-root"));
        var packageDir = Files.createDirectories(root.resolve("pi-java-gate"));
        var bin = Files.createDirectories(packageDir.resolve("bin"));
        Files.writeString(packageDir.resolve("pi-java.jar"), "stub\n", StandardCharsets.UTF_8);
        var launcher = bin.resolve("pi-java");
        var launcherBody = String.join("\n",
            "#!/usr/bin/env bash",
            "if [[ \" $* \" == *\" --version \"* ]]; then",
            "  echo 0.1.0-SNAPSHOT",
            "fi",
            "if [[ \" $* \" == *\" --mode rpc \"* ]]; then",
            "  printf '%s\\n' '" + rpcOutput + "'",
            "fi",
            "exit 0");
        Files.writeString(launcher, launcherBody + "\n", StandardCharsets.UTF_8);
        var archive = tempDir.resolve("pi-java-gate.tar.gz");
        var tarScript = stub(tempDir, "make-tar",
            "tar -czf pi-java-gate.tar.gz -C dist-root pi-java-gate");
        var result = run(tempDir, Map.of(), "bash",
            relative(tempDir, tarScript));
        assertThat(result.exitCode).as(result.stderr).isZero();
        return archive;
    }

    static Path repoRoot(Path startingDir) {
        var current = startingDir.toAbsolutePath().normalize();
        while (current != null) {
            if (Files.isRegularFile(current.resolve("release-gate.sh"))) {
                return current;
            }
            current = current.getParent();
        }
        return startingDir.toAbsolutePath().normalize().getParent();
    }

    static String normalize(Path path) {
        return path.toAbsolutePath().normalize().toString().replace('\\', '/');
    }

    static String bashPath(Path path) {
        var value = normalize(path);
        if (value.length() >= 3 && value.charAt(1) == ':') {
            return "/" + Character.toLowerCase(value.charAt(0)) + value.substring(2);
        }
        return value;
    }
}
