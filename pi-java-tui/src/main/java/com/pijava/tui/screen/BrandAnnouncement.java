package com.pijava.tui.screen;

import com.pijava.tui.brand.PiJavaBrand;

/**
 * B301：隐藏命令触发的自有品牌公告卡（纯文本 System 消息，全屏/inline 同形）。
 */
public final class BrandAnnouncement {

    private final String text;

    /**
     * 构建公告卡文本。
     *
     * @param version 当前版本
     * @param modules 模块数
     */
    public BrandAnnouncement(String version, int modules) {
        this.text = String.join("\n", PiJavaBrand.announcementLines(version, modules));
    }

    /**
     * 完整卡片文本。
     *
     * @return 多行文本
     */
    public String text() {
        return text;
    }
}
