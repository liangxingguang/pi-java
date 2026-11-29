package com.pijava.tui.brand;

import java.util.ArrayList;
import java.util.List;

import com.pijava.tui.util.TextLayout;

/**
 * B301：pi-java 自有品牌资产的唯一来源。
 *
 * <p>字形与文案均为 pi-java 自身设计，不复制 pi 的 logo/公告品牌；只借鉴其
 * 「两行 header logo + 带边框公告卡」的机制形状。</p>
 */
public final class PiJavaBrand {

    /** 产品名。 */
    public static final String NAME = "pi-java";

    /** 品牌 tagline。 */
    public static final String TAGLINE = "Pure Java · JDK 25";

    /** Maven 子模块数（对齐 AGENTS.md 的模块清单）。 */
    public static final int MODULES = 12;

    private static final int CARD_INNER_WIDTH = 46;

    private PiJavaBrand() {
    }

    /**
     * 两行 header logo（自有块字符标记 + 产品名/版本 + tagline）。
     *
     * @param version 当前版本
     * @return 恰好两行
     */
    public static List<String> logoLines(String version) {
        return List.of(
            " ▟▀▙  " + NAME + "  v" + version,
            " ▜▄▛  " + TAGLINE);
    }

    /**
     * 带边框的启动公告卡。
     *
     * @param version 当前版本
     * @param modules 模块数
     * @return 四行等宽文本
     */
    public static List<String> announcementLines(String version, int modules) {
        var lines = new ArrayList<String>(4);
        lines.add("╭" + "─".repeat(CARD_INNER_WIDTH) + "╮");
        lines.add(cardLine(NAME + " · Pure Java coding agent"));
        lines.add(cardLine("v" + version + " · " + modules + " modules · JDK 25"));
        lines.add("╰" + "─".repeat(CARD_INNER_WIDTH) + "╯");
        return List.copyOf(lines);
    }

    /**
     * 窄终端回落（无块字符）。
     *
     * @param version 当前版本
     * @return 单行 wordmark
     */
    public static String fallbackWordmark(String version) {
        return NAME + " v" + version;
    }

    private static String cardLine(String text) {
        var clipped = text.length() <= CARD_INNER_WIDTH
            ? text : text.substring(0, CARD_INNER_WIDTH);
        var padding = Math.max(0, CARD_INNER_WIDTH - TextLayout.displayWidth(clipped));
        return "│" + clipped + " ".repeat(padding) + "│";
    }
}
