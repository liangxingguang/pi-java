package com.pijava.tui.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * L7 W6（OSC 7577）：pi {@code program-resume.test.ts} 的 spec 向量逐字对位。
 */
class ProgramResumeProtocolTest {

    /** spec 示例的 token/pid/time（mac 为真实哈希）。 */
    private static final ProgramResumeProtocol.Sender SENDER =
        new ProgramResumeProtocol.Sender("dummy-token-replace-me", 74877, 1795543200L);

    private static ProgramResumeProtocol.Command command(String cwd, String... argv) {
        return new ProgramResumeProtocol.Command(List.of(argv), cwd);
    }

    @Test
    void matchesTheSpecsNeovimExample() {
        assertThat(ProgramResumeProtocol.format(command(null,
            "nvim", "-S", "/home/user/.local/state/nvim/sessions/8f2c1d.vim"), SENDER))
            .isEqualTo("\u001b]7577;pid=74877:time=1795543200:"
                + "argv=bnZpbQ==,LVM=,L2hvbWUvdXNlci8ubG9jYWwvc3RhdGUvbnZpbS9zZXNzaW9ucy84ZjJjMWQudmlt"
                + ":mac=9dbb99bfb856749a87563839d7ce9062818d78cf25909db93f309e0cd3b1909b\u001b\\");
    }

    @Test
    void matchesTheSpecsLazygitExampleWithCwd() {
        assertThat(ProgramResumeProtocol.format(
            command("/home/user/src/project", "lazygit"), SENDER))
            .isEqualTo("\u001b]7577;pid=74877:time=1795543200:"
                + "argv=bGF6eWdpdA==:cwd=L2hvbWUvdXNlci9zcmMvcHJvamVjdA=="
                + ":mac=35cb909805c380336efd3689a125acc774a9dec8422a1d21492ebec06ca758e1\u001b\\");
    }

    @Test
    void matchesTheSpecsWrapperExample() {
        var sender = new ProgramResumeProtocol.Sender(SENDER.token(), 90412, SENDER.time());
        assertThat(ProgramResumeProtocol.format(
            command(null, "resume-wrap", "ssh", "devbox"), sender))
            .isEqualTo("\u001b]7577;pid=90412:time=1795543200:"
                + "argv=cmVzdW1lLXdyYXA=,c3No,ZGV2Ym94"
                + ":mac=e76149d0ba54a83570ffab0583867dacdfa23928ba9d18604f0badea88b62b65\u001b\\");
    }

    @Test
    void keepsEmptyArgumentsAfterTheProgram() {
        assertThat(ProgramResumeProtocol.format(command(null, "pi", ""), SENDER))
            .contains(":argv=cGk=,:mac=");
    }

    @Test
    void rejectsCommandsTheProtocolCannotCarry() {
        var unreportable = List.of(
            command(null),
            command(null, ""),
            command(null, "./run.sh"),
            command(null, "bin/pi"),
            command(null, "-pi"),
            command(null, "pi", "line\nbreak"),
            command(null, "pi", "c1\u009bcontrol"),
            command(null, "pi", "lone \ud800 surrogate"),
            command("project", "pi"),
            command("/tmp/\u001b", "pi"),
            command(null, "pi", "x".repeat(2048)));
        for (var command : unreportable) {
            assertThat(ProgramResumeProtocol.format(command, SENDER)).isNull();
        }
        assertThat(ProgramResumeProtocol.format(
            command("/", "/usr/local/bin/pi"), SENDER)).isNotNull();
    }

    @Test
    void rejectsMoreThanSixtyFourArguments() {
        var argv = new java.util.ArrayList<String>();
        argv.add("pi");
        for (int i = 0; i < 64; i++) {
            argv.add("x");
        }
        assertThat(ProgramResumeProtocol.format(
            new ProgramResumeProtocol.Command(argv, null), SENDER)).isNull();
    }

    @Test
    void matchesTheSpecsClearExample() {
        assertThat(ProgramResumeProtocol.formatClear(SENDER))
            .isEqualTo("\u001b]7577;pid=74877:time=1795543200:clear=1"
                + ":mac=c30603369f98fef581a4098be889175b0c74f0641e49f8b25f4326cb38f97c93\u001b\\");
    }

    @Test
    void takesTokenAndRemovesItFromTheEnvironment() {
        Map<String, String> env = new HashMap<>(Map.of(
            ProgramResumeProtocol.TOKEN_ENV, "abc", "PATH", "/bin"));
        assertThat(ProgramResumeProtocol.takeToken(env)).isEqualTo("abc");
        assertThat(env).containsExactlyEntriesOf(Map.of("PATH", "/bin"));
    }

    @Test
    void treatsMissingOrEmptyTokenAsUnsupported() {
        Map<String, String> env = new HashMap<>();
        env.put(ProgramResumeProtocol.TOKEN_ENV, "");
        assertThat(ProgramResumeProtocol.takeToken(env)).isNull();
        assertThat(env).isEmpty();
        assertThat(ProgramResumeProtocol.takeToken(new HashMap<>())).isNull();
    }
}
