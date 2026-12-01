package com.pijava.tui.screen.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.pijava.coding.agent.core.AgentSession;
import com.pijava.coding.agent.core.KeybindingsManager;
import com.pijava.tui.component.KeybindingHints;
import com.pijava.tui.component.SelectList;
import com.pijava.tui.screen.ScreenOverlay;
import com.pijava.tui.util.TamboUIAdapter;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.event.KeyEvent;

/**
 * 设置页 Notices 子菜单（pi {@code settings-selector.ts:160-185,637-655} 对位，
 * B305）：四类转录通知的独立开关，默认全 {@code false}。
 */
public final class NoticeSettingsScreen implements ScreenOverlay {

    /** pi {@code NOTICE_TOGGLES}：顺序、label、description 逐字。 */
    private static final List<Row> ROWS = List.of(
        new Row("cacheMisses", "Cache miss notices",
            "Show a notice when a response re-bills a significant part of the prompt cache."),
        new Row("cacheWarming", "Cache warming notices",
            "Show the cost of cache-warming requests."),
        new Row("compactionCosts", "Compaction cost notices",
            "Show the cost of compaction and branch-summary requests."),
        new Row("reasoningDrops", "Reasoning drop notices",
            "Show a notice when the provider drops reasoning content."));

    private final AgentSession session;
    private final KeybindingsManager keys;
    private final List<Row> rows;
    private final SelectList<Row> list;
    private boolean done;
    private boolean changed;

    /** Bind the notices submenu to the current session. */
    public NoticeSettingsScreen(AgentSession session) {
        this(session, new KeybindingsManager());
    }

    /** Bind the notices submenu with configured keybinding hints (L7 W6/K18). */
    public NoticeSettingsScreen(AgentSession session, KeybindingsManager keys) {
        this.session = session;
        this.keys = keys == null ? new KeybindingsManager() : keys;
        var notices = session.services().settings().getNotices();
        this.rows = new ArrayList<>();
        for (var row : ROWS) {
            row.enabled = notices.value(row.key);
            rows.add(row);
        }
        this.list = new SelectList<>(List.copyOf(rows), Row::label, rows.size());
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event.isCancel() || event.isCtrlC()) {
            done = true;
            return true;
        }
        var consumed = list.onKeyEvent(event);
        if (list.confirmed() && list.selected().isPresent()) {
            toggle(list.selected().get().key);
        }
        return consumed;
    }

    private void toggle(String key) {
        var settings = session.services().settings();
        var next = !settings.getNotices().value(key);
        settings.setNotice(key, next);
        settings.flush();
        rows.stream().filter(row -> row.key.equals(key))
            .forEach(row -> row.enabled = next);
        changed = true;
    }

    @Override
    public boolean isDone() {
        return done;
    }

    /** Whether any notice key changed while the submenu was open. */
    public boolean changed() {
        return changed;
    }

    @Override
    public void apply(AgentSession session, Consumer<AgentSession> switcher) {
        // Changes are written on Enter, exactly like the other settings rows.
    }

    @Override
    public Element render() {
        String hint = KeybindingHints.actionKeys(keys, KeybindingsManager.SELECT_CONFIRM)
            + " to change · "
            + KeybindingHints.actionKeys(keys, KeybindingsManager.SELECT_CANCEL) + " to go back";
        return TamboUIAdapter.panel("Notices",
            TamboUIAdapter.column(List.of(
                list.render(),
                TamboUIAdapter.text(hint).dim()))).fill();
    }

    /** One toggle row; {@code enabled} is refreshed on every toggle. */
    private static final class Row {
        private final String key;
        private final String label;
        private final String description;
        private boolean enabled;

        Row(String key, String label, String description) {
            this.key = key;
            this.label = label;
            this.description = description;
        }

        String label() {
            return (enabled ? "✓ " : "  ") + label;
        }
    }
}
