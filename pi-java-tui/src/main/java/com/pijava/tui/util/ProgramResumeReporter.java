package com.pijava.tui.util;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.pijava.tui.util.ProgramResumeProtocol.Command;

/**
 * OSC 7577 报告器（L7 W6，pi
 * {@code interactive/program-resume-reporter.ts} 对位）：告诉终端如何在重启
 * 后恢复当前会话。命令变化（新/恢复/fork 会话、首条消息落盘）才重发；用户
 * 退出时清除，终端信号退出则保留。
 */
public final class ProgramResumeReporter {

    private final String token;
    private final Consumer<String> sink;
    private final Supplier<Command> commandSupplier;
    /** 终端当前为该进程持有的命令；{@code null} ＝ 未持有。 */
    private Command reported;

    /**
     * @param token           终端 token（取自 {@link ProgramResumeProtocol#takeToken()}）
     * @param sink            OSC 序列输出
     * @param commandSupplier 当前恢复命令（无会话文件 ⇒ {@code null}）
     */
    public ProgramResumeReporter(String token, Consumer<String> sink,
                                 Supplier<Command> commandSupplier) {
        this.token = token;
        this.sink = sink;
        this.commandSupplier = commandSupplier;
    }

    /** 命令变化时报告。 */
    public void report() {
        var command = commandSupplier.get();
        if (!Objects.equals(command, reported)) {
            send(command);
        }
    }

    /** 仅在尚未报告过时报告（会话首次拿到可恢复文件）。 */
    public void reportIfNone() {
        if (reported == null) {
            report();
        }
    }

    /** 强制重发当前命令（挂起恢复后，其他程序可能覆盖过终端的命令）。 */
    public void reportAgain() {
        var command = commandSupplier.get();
        if (command != null || reported != null) {
            send(command);
        }
    }

    /** 用户退出：移除终端持有的命令。 */
    public void clear() {
        if (reported != null) {
            send(null);
        }
    }

    private void send(Command command) {
        var sender = ProgramResumeProtocol.sender(token);
        String sequence = command == null ? null : ProgramResumeProtocol.format(command, sender);
        if (sequence == null) {
            sequence = ProgramResumeProtocol.formatClear(sender);
        }
        reported = command;
        sink.accept(sequence);
    }
}
