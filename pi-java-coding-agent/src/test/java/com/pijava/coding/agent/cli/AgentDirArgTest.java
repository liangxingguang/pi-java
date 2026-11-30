package com.pijava.coding.agent.cli;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.pijava.coding.agent.Main;
import com.pijava.coding.agent.core.FileSettingsStorage;

import static org.assertj.core.api.Assertions.assertThat;

/** B305：{@code --agent-dir} 抽取与优先级（pi dd71a6fc7）。 */
class AgentDirArgTest {

    @AfterEach
    void clearProperty() {
        System.clearProperty(FileSettingsStorage.AGENT_DIR_PROPERTY);
    }

    @Test
    void extractsAnywhereAndLastWins() {
        var result = ArgsParser.resolveAgentDir(new String[] {
            "--print", "--agent-dir", "first", "--agent-dir", "second"});

        assertThat(result.error()).isNull();
        assertThat(result.remaining()).containsExactly("--print");
        assertThat(System.getProperty(FileSettingsStorage.AGENT_DIR_PROPERTY))
            .endsWith("second");
    }

    @Test
    void stopsAtDoubleDash() {
        var result = ArgsParser.resolveAgentDir(new String[] {
            "--agent-dir", "only", "--", "--agent-dir", "ignored"});

        assertThat(result.path()).isEqualTo("only");
        assertThat(result.remaining()).containsExactly("--", "--agent-dir", "ignored");
        assertThat(System.getProperty(FileSettingsStorage.AGENT_DIR_PROPERTY))
            .endsWith("only");
    }

    @Test
    void missingValueIsAnErrorAndSetsNothing() {
        var result = ArgsParser.resolveAgentDir(new String[] {"--agent-dir"});

        assertThat(result.error()).isEqualTo("--agent-dir requires a directory");
        assertThat(System.getProperty(FileSettingsStorage.AGENT_DIR_PROPERTY)).isNull();
        assertThat(Main.run(new String[] {"--agent-dir"})).isEqualTo(1);
    }

    @Test
    void tildeExpandsToHome() {
        ArgsParser.resolveAgentDir(new String[] {"--agent-dir", "~/cfg"});

        assertThat(System.getProperty(FileSettingsStorage.AGENT_DIR_PROPERTY))
            .isEqualTo(Path.of(System.getProperty("user.home"), "cfg")
                .toAbsolutePath().normalize().toString());
    }
}
