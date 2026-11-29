package com.pijava.tui.screen;

import java.util.ArrayList;
import java.util.function.Consumer;

import com.pijava.coding.agent.cli.Version;
import com.pijava.coding.agent.core.AgentSession;
import com.pijava.tui.brand.PiJavaBrand;
import com.pijava.tui.util.TamboUIAdapter;

import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;

/**
 * B301：自有 logo 的轻量彩蛋 overlay（全屏专用；不移植 pi 的 3D 渲染器）。
 *
 * <p>仅在首次触发时实例化；Esc/Enter 关闭，apply 无副作用。</p>
 */
public final class BrandLogoOverlay implements ScreenOverlay {

    private boolean done;

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event.isKey(KeyCode.ESCAPE) || event.isKey(KeyCode.ENTER)) {
            done = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean isDone() {
        return done;
    }

    @Override
    public void apply(AgentSession session, Consumer<AgentSession> switcher) {
        // 纯展示，无结局状态。
    }

    @Override
    public Element render() {
        var lines = new ArrayList<String>(PiJavaBrand.logoLines(Version.VERSION));
        lines.add("  Esc to close");
        return TamboUIAdapter.column(
            lines.stream().map(TamboUIAdapter::markupText).toList());
    }
}
