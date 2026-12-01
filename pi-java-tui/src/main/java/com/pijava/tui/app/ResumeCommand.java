package com.pijava.tui.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.pijava.coding.agent.cli.Args;
import com.pijava.coding.agent.core.AgentSession;
import com.pijava.coding.agent.core.FileSettingsStorage;
import com.pijava.tui.util.ProgramResumeProtocol;

/**
 * 会话恢复命令（L7 W6，pi {@code formatResumeCommand} 对位）：退出提示与
 * OSC 7577 报告共用——{@code pi-java [--agent-dir <abs>] [--session-dir <dir>]
 * --session <id>}，附会话 cwd。
 */
final class ResumeCommand {

    private ResumeCommand() {}

    /**
     * 当前会话的恢复命令；无会话文件或文件不存在 ⇒ {@code null}。
     *
     * @param session 会话
     * @param args    启动参数（可为 {@code null}：不补 CLI 专属 session-dir）
     * @return 恢复命令或 {@code null}
     */
    static ProgramResumeProtocol.Command commandFor(AgentSession session, Args args) {
        String file = session.sessionFile();
        if (file == null || !Files.isRegularFile(Path.of(file))) {
            return null;
        }
        var argv = new ArrayList<String>();
        argv.add("pi-java");
        if (!FileSettingsStorage.usesDefaultAgentDir()) {
            argv.add("--agent-dir");
            argv.add(FileSettingsStorage.defaultAgentDir().toAbsolutePath().normalize().toString());
        }
        String explicitSessionDir = args != null && args.sessionDir() != null
            ? args.sessionDir() : session.services().settings().effective().sessionDir;
        if (explicitSessionDir != null) {
            argv.add("--session-dir");
            argv.add(Path.of(expandTilde(explicitSessionDir)).toAbsolutePath().normalize().toString());
        }
        argv.add("--session");
        argv.add(session.sessionId());
        String cwd = Path.of(session.cwd()).toAbsolutePath().normalize().toString();
        return new ProgramResumeProtocol.Command(List.copyOf(argv), cwd);
    }

    /** 打印「To resume this session:」提示行（命令独立成行，便于三击选中复制）。 */
    static void print(AgentSession session, Args args, java.io.PrintStream out) {
        var command = commandFor(session, args);
        if (command == null) {
            return;
        }
        out.println("To resume this session:");
        out.println(command.argv().stream().map(ResumeCommand::quoteIfNeeded)
            .reduce((a, b) -> a + " " + b).orElse(""));
        out.flush();
    }

    /** pi {@code normalizePath} 的 {@code ~} 展开。 */
    private static String expandTilde(String path) {
        String home = System.getProperty("user.home");
        if (path.equals("~")) {
            return home;
        }
        if (path.startsWith("~/")
                || (java.io.File.separatorChar == '\\' && path.startsWith("~\\"))) {
            return home + path.substring(1);
        }
        return path;
    }

    /** pi {@code quoteIfNeeded}：安全字符原样、其余单引号包裹。 */
    private static String quoteIfNeeded(String value) {
        if (!value.isEmpty() && !value.matches(".*[^a-zA-Z0-9_\\-./~:@].*")) {
            return value;
        }
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
