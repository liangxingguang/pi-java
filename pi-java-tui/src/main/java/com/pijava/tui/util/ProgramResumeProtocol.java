package com.pijava.tui.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OSC 7577 程序恢复协议（L7 W6，pi {@code tui/src/program-resume.ts} 对位）：
 * 程序告知终端「重启后用什么命令把我会话恢复回来」。报告用终端放进环境的
 * token 做 SHA-256 认证，避免只是流经终端的输出（{@code cat}/日志/ssh）
 * 注册命令。
 *
 * <p>序列形：{@code ESC ] 7577;pid=…:time=…:argv=<b64,b64>[:cwd=<b64>]:mac=<sha256> ESC \}；
 * 清除为 {@code clear=1}。上限 2048 字节 / 64 个 argv 项；控制字符、孤立
 * 代理、相对程序名/相对 cwd 一律不可携带（调用方改发 clear）。</p>
 */
public final class ProgramResumeProtocol {

    /** 终端交给首个进程 token 的环境变量。 */
    public static final String TOKEN_ENV = "OSC7577_TOKEN";

    /** 终端接受的最大序列字节数。 */
    static final int MAX_SEQUENCE_BYTES = 2048;

    /** 终端接受的最大 argv 项数。 */
    static final int MAX_ARGV_ELEMENTS = 64;

    /** 恢复命令：程序＋参数，可选绝对工作目录。 */
    public record Command(List<String> argv, String cwd) {}

    /** 报告者身份：token、进程 id、Unix 秒。 */
    public record Sender(String token, long pid, long time) {}

    private static final AtomicBoolean TOKEN_TAKEN = new AtomicBoolean();

    private ProgramResumeProtocol() {}

    /** 当前进程的报告者身份。 */
    public static Sender sender(String token) {
        return new Sender(token, ProcessHandle.current().pid(),
            System.currentTimeMillis() / 1000L);
    }

    /**
     * 读取并「删除」终端 token；缺省/空/已取过 ⇒ {@code null}（＝终端不支持）。
     *
     * <p>Java 不能删除进程环境变量（JEP 无 public API），故以进程级 once 标志
     * 阻断二次取用；子进程继承是登记窄差（见 docs/map/05）。</p>
     */
    public static String takeToken() {
        String token = System.getenv(TOKEN_ENV);
        if (token == null || token.isEmpty()) {
            return null;
        }
        return TOKEN_TAKEN.compareAndSet(false, true) ? token : null;
    }

    /**
     * 从可写 map 取 token 并删除（pi 同形，测试面）。
     *
     * @param env 环境变量表
     * @return token；缺失/空 ⇒ {@code null}
     */
    public static String takeToken(Map<String, String> env) {
        String token = env.remove(TOKEN_ENV);
        return token == null || token.isEmpty() ? null : token;
    }

    /**
     * 编码一条恢复报告；协议无法携带该命令时返回 {@code null}（调用方改发
     * {@link #formatClear(Sender)}）。
     *
     * @param command 恢复命令
     * @param sender  报告者身份
     * @return OSC 7577 序列或 {@code null}
     */
    public static String format(Command command, Sender sender) {
        if (!reportable(command)) {
            return null;
        }
        var pairs = new ArrayList<String>();
        pairs.add("argv=" + String.join(",", command.argv().stream()
            .map(ProgramResumeProtocol::encodeText).toList()));
        if (command.cwd() != null) {
            pairs.add("cwd=" + encodeText(command.cwd()));
        }
        String sequence = formatReport(pairs, sender);
        return sequence.getBytes(StandardCharsets.UTF_8).length <= MAX_SEQUENCE_BYTES
            ? sequence : null;
    }

    /** 编码一条清除报告（用户退出）。 */
    public static String formatClear(Sender sender) {
        return formatReport(List.of("clear=1"), sender);
    }

    private static String formatReport(List<String> pairs, Sender sender) {
        var body = new ArrayList<String>();
        body.add("pid=" + sender.pid());
        body.add("time=" + sender.time());
        body.addAll(pairs);
        String joined = String.join(":", body);
        String mac = sha256(joined + ":" + sender.token());
        return "\u001b]7577;" + joined + ":mac=" + mac + "\u001b\\";
    }

    private static boolean reportable(Command command) {
        if (command == null || command.argv() == null || command.argv().isEmpty()
                || command.argv().size() > MAX_ARGV_ELEMENTS) {
            return false;
        }
        String program = command.argv().get(0);
        boolean bareName = program != null && !program.isEmpty()
            && !program.startsWith("-") && program.indexOf('\\') < 0 && program.indexOf('/') < 0;
        if (program == null || (!bareName && !isAbsolute(program))) {
            return false;
        }
        if (command.cwd() != null
                && (!isAbsolute(command.cwd()) || !isReportableText(command.cwd()))) {
            return false;
        }
        for (String argument : command.argv()) {
            if (!isReportableText(argument)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isReportableText(String text) {
        if (text == null || !isWellFormed(text)) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (cp <= 0x1f || (cp >= 0x7f && cp <= 0x9f)) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }

    /** 孤立代理没有 UTF-8 编码（pi {@code text.isWellFormed()} 对位）。 */
    private static boolean isWellFormed(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
                    return false;
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAbsolute(String path) {
        if (path.startsWith("/") || path.startsWith("\\\\")) {
            return true;
        }
        return path.length() >= 3 && Character.isLetter(path.charAt(0))
            && path.charAt(1) == ':' && (path.charAt(2) == '/' || path.charAt(2) == '\\');
    }

    private static String encodeText(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8));
            var out = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                out.append(Character.forDigit((b >> 4) & 0xf, 16))
                    .append(Character.forDigit(b & 0xf, 16));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
