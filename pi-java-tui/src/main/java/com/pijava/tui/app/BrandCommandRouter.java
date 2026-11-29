package com.pijava.tui.app;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.pijava.coding.agent.cli.Version;
import com.pijava.tui.brand.PiJavaBrand;
import com.pijava.tui.screen.BrandAnnouncement;

/**
 * B301：隐藏命令拦截（对位 pi {@code /arminsayshi} / {@code /dementedelves}）。
 *
 * <p>命中后清空输入、不进 slash 注册表与补全目录；彩蛋仅全屏可开，inline
 * 回落为文本。</p>
 */
public final class BrandCommandRouter {

    /** 公告卡隐藏命令。 */
    public static final String ANNOUNCE = "/pijavahi";

    /** logo 彩蛋隐藏命令。 */
    public static final String LOGO = "/pijavalogo";

    private BrandCommandRouter() {
    }

    /**
     * 尝试处理隐藏命令。
     *
     * @param text       原始输入
     * @param appender   系统消息追加口
     * @param openOverlay 全屏 overlay 打开口
     * @param fullscreen 当前是否全屏
     * @return true 表示已处理
     */
    public static boolean tryHandle(String text, Consumer<String> appender,
                                    Runnable openOverlay, BooleanSupplier fullscreen) {
        if (ANNOUNCE.equals(text)) {
            appender.accept(new BrandAnnouncement(
                Version.VERSION, PiJavaBrand.MODULES).text());
            return true;
        }
        if (LOGO.equals(text)) {
            if (fullscreen.getAsBoolean()) {
                openOverlay.run();
            } else {
                appender.accept(String.join("\n",
                    PiJavaBrand.logoLines(Version.VERSION)));
            }
            return true;
        }
        return false;
    }
}
