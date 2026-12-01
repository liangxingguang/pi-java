package com.pijava.tui.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/**
 * L7 W6（OSC 7577）：报告器去重/重发/清除语义（pi
 * {@code program-resume-reporter.test.ts} 对位）。
 */
class ProgramResumeReporterTest {

    private final List<String> sent = new ArrayList<>();
    private final AtomicReference<ProgramResumeProtocol.Command> command =
        new AtomicReference<>();

    private ProgramResumeReporter reporter() {
        return new ProgramResumeReporter("token", sent::add, command::get);
    }

    private static ProgramResumeProtocol.Command command(String id) {
        return new ProgramResumeProtocol.Command(List.of("pi-java", "--session", id), "/tmp");
    }

    @Test
    void reportsOnlyWhenTheCommandChanges() {
        var reporter = reporter();
        command.set(command("s1"));
        reporter.report();
        assertThat(sent).hasSize(1);

        reporter.report();
        assertThat(sent).hasSize(1);

        command.set(command("s2"));
        reporter.report();
        assertThat(sent).hasSize(2);
    }

    @Test
    void reportIfNoneOnlyFillsAnEmptySlot() {
        var reporter = reporter();
        command.set(command("s1"));
        reporter.reportIfNone();
        assertThat(sent).hasSize(1);

        command.set(command("s2"));
        reporter.reportIfNone();
        assertThat(sent).hasSize(1);
    }

    @Test
    void reportAgainResendsTheCurrentCommand() {
        var reporter = reporter();
        command.set(command("s1"));
        reporter.report();
        reporter.reportAgain();
        assertThat(sent).hasSize(2);

        // 未报告过且当前无命令 ⇒ 不发。
        var empty = reporter();
        command.set(null);
        empty.reportAgain();
        assertThat(sent).hasSize(2);
    }

    @Test
    void clearRemovesTheHeldCommandOnce() {
        var reporter = reporter();
        command.set(command("s1"));
        reporter.report();
        command.set(null);
        reporter.clear();
        assertThat(sent).hasSize(2);
        assertThat(sent.get(1)).contains(":clear=1:");

        reporter.clear();
        assertThat(sent).hasSize(2);
    }

    @Test
    void noSessionFileReportsNothing() {
        var reporter = reporter();
        command.set(null);
        reporter.report();
        reporter.clear();
        assertThat(sent).isEmpty();
    }

    @Test
    void unreportableCommandFallsBackToClear() {
        var reporter = reporter();
        command.set(new ProgramResumeProtocol.Command(List.of("pi-java"), "relative/path"));
        reporter.report();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0)).contains(":clear=1:");
    }
}
