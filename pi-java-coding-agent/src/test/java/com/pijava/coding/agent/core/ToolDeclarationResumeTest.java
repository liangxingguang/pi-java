package com.pijava.coding.agent.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.pijava.agent.harness.AgentHarness;
import com.pijava.agent.tool.DefaultFileSystem;
import com.pijava.agent.tool.DefaultShellExecutor;
import com.pijava.agent.tool.ToolContext;
import com.pijava.ai.provider.FauxProvider;
import com.pijava.ai.provider.ProviderRegistry;
import com.pijava.coding.agent.cli.ArgsParser;

/**
 * B312 L1（docs/34 §4.1/§5.1）：段补丁在落盘前合并工具声明后，
 * resume 重放能恢复默认工具集；会话中途的增删同样落盘、同样恢复。
 *
 * <p>修复前落盘的 system 补丁只有 {@code sections.tools}、没有 {@code toolsAdded}，
 * {@code restoreToolsFromTranscript} 重放出空集 ⇒ 恢复后 {@code <tools>(none)</tools>}。
 * 本类走真实 prompt 轮（faux provider），断言的是**磁盘 JSONL**与 resume 后的激活集。</p>
 */
class ToolDeclarationResumeTest {

    @TempDir Path tmp;

    private static String[] args(Path dir, String... extra) {
        var all = new java.util.ArrayList<String>();
        all.add("--provider");
        all.add("faux");
        all.add("--model");
        all.add("hello");
        all.add("--session-dir");
        all.add(dir.toString());
        all.addAll(List.of(extra));
        return all.toArray(String[]::new);
    }

    private static String[] resumeArgs(Path dir, String... extra) {
        var all = new java.util.ArrayList<String>();
        all.add("-c");
        all.addAll(List.of(args(dir, extra)));
        return all.toArray(String[]::new);
    }

    private AgentSession createWeb(String[] argv) {
        var providers = ProviderRegistry.create();
        providers.register(FauxProvider.text("ok"));
        return AgentSession.createWeb(ArgsParser.parse(argv), providers,
            new ToolContext(tmp.toString(), Map.of(),
                new DefaultShellExecutor(), new DefaultFileSystem()));
    }

    private static List<String> active(AgentSession session) {
        return session.getActiveToolNames().stream().sorted().toList();
    }

    /** 会话目录下全部 JSONL 的拼接内容。 */
    private static String sessionJson(Path dir) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(p -> p.toString().endsWith(".jsonl"))
                .map(p -> {
                    try {
                        return Files.readString(p);
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                })
                .collect(java.util.stream.Collectors.joining("\n"));
        }
    }

    @Test
    void firstRunPersistsDeclarationsAndResumeRestoresDefaultTools() throws Exception {
        Path dir = Files.createTempDirectory("pi-b312-resume");
        try (var session = createWeb(args(dir))) {
            session.harness().prompt(AgentHarness.DEFAULT_LANE, "hi", List.of());
        }

        assertThat(sessionJson(dir))
            .as("B312 L1：落盘 system 补丁必须带 toolsAdded")
            .contains("toolsAdded");

        try (var resumed = createWeb(resumeArgs(dir))) {
            assertThat(active(resumed))
                .as("resume 重放后恰为默认工具集，不再为空")
                .containsExactly("bash", "edit", "read", "write");
        }
    }

    @Test
    void resumePromptDoesNotEmitNoneToolsPatch() throws Exception {
        Path dir = Files.createTempDirectory("pi-b312-none-patch");
        try (var session = createWeb(args(dir))) {
            session.harness().prompt(AgentHarness.DEFAULT_LANE, "hi", List.of());
        }

        try (var resumed = createWeb(resumeArgs(dir))) {
            resumed.harness().prompt(AgentHarness.DEFAULT_LANE, "again", List.of());

            assertThat(sessionJson(dir))
                .as("恢复后的轮次不得再出现 (none) 工具段")
                .doesNotContain("(none)\n\nAdditional tools may be available");
        }
    }

    @Test
    void midSessionToolChangeSurvivesResume() throws Exception {
        Path dir = Files.createTempDirectory("pi-b312-mid-change");
        try (var session = createWeb(args(dir))) {
            session.harness().prompt(AgentHarness.DEFAULT_LANE, "hi", List.of());
            session.setActiveToolsByName(List.of("read", "bash", "edit"));
            session.harness().prompt(AgentHarness.DEFAULT_LANE, "again", List.of());
        }

        assertThat(sessionJson(dir))
            .as("中途减员同样以声明落盘")
            .contains("toolsRemoved");

        try (var resumed = createWeb(resumeArgs(dir))) {
            assertThat(active(resumed))
                .as("重放 增(4)＋减(write) 后为 read/bash/edit")
                .containsExactly("bash", "edit", "read");
        }
    }

    @Test
    void zeroToolSessionResumesEmpty() throws Exception {
        Path dir = Files.createTempDirectory("pi-b312-zero-tools");
        try (var session = createWeb(args(dir, "--no-tools"))) {
            session.harness().prompt(AgentHarness.DEFAULT_LANE, "hi", List.of());
            assertThat(session.getActiveToolNames()).isEmpty();
        }

        try (var resumed = createWeb(resumeArgs(dir, "--no-tools"))) {
            assertThat(active(resumed))
                .as("合法零工具会话恢复后仍为零（不误加兜底）")
                .isEmpty();
        }
    }
}
