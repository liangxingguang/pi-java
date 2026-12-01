package com.pijava.tui.screen.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.pijava.coding.agent.core.KeybindingsManager;
import com.pijava.tui.util.ElementRenderSupport;

import dev.tamboui.buffer.Buffer;
import dev.tamboui.tui.event.MouseButton;
import dev.tamboui.tui.event.MouseEvent;

/** L7 W6（C3）：设置列表对齐/截断/描述/滚动/鼠标。 */
class SettingsListElementTest {

    private static SettingsListModel model(int maxVisible) {
        return new SettingsListModel(List.of(
            SettingsItem.cycle("a", "alpha", "first setting", "on", List.of("on", "off")),
            SettingsItem.cycle("b", "very-long-label", "second setting description",
                "value", List.of("value", "other"))), maxVisible);
    }

    private static String row(Buffer buffer, int y) {
        var sb = new StringBuilder();
        for (int x = 0; x < buffer.width(); x++) {
            sb.append(buffer.get(x, y).symbol());
        }
        return sb.toString();
    }

    private static String hintRow(Buffer buffer) {
        for (int y = 0; y < buffer.height(); y++) {
            String row = row(buffer, y);
            if (row.contains("to change")) {
                return row;
            }
        }
        return "";
    }

    @Test
    void namesTheConfiguredSelectKeysInTheHint() throws Exception {
        var buffer = ElementRenderSupport.render(
            new SettingsListElement(model(10), null), 70, 14);
        assertThat(hintRow(buffer).strip())
            .isEqualTo("enter/space to change · escape/ctrl+c to cancel");

        var searching = model(10);
        searching.search("a");
        buffer = ElementRenderSupport.render(
            new SettingsListElement(searching, null), 80, 14);
        assertThat(hintRow(buffer).strip()).isEqualTo(
            "Type to search · enter/space to change · escape/ctrl+c to cancel");
    }

    @Test
    void readsRemappedSelectKeys(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("keybindings.json"),
            "{\"tui.select.confirm\":\"ctrl+y\",\"tui.select.cancel\":\"ctrl+q\"}");
        var buffer = ElementRenderSupport.render(
            new SettingsListElement(model(10), null, keybindings(dir)), 70, 14);
        assertThat(hintRow(buffer).strip())
            .isEqualTo("ctrl+y/space to change · ctrl+q to cancel");
    }

    private static KeybindingsManager keybindings(Path dir) throws Exception {
        var method = KeybindingsManager.class.getDeclaredMethod("create", Path.class);
        method.setAccessible(true);
        return (KeybindingsManager) method.invoke(null, dir);
    }

    @Test
    void alignsLabelsAndMarksSelection() throws Exception {
        var model = model(10);
        var element = new SettingsListElement(model, null);
        var buffer = ElementRenderSupport.render(element, 40, 12);
        assertThat(row(buffer, 0)).startsWith("> ");
        assertThat(row(buffer, 2)).startsWith("→ alpha");
        assertThat(row(buffer, 2).substring(2, 17)).isEqualTo("alpha          ");
        assertThat(row(buffer, 3)).startsWith("  very-long-label");
        model.move(1);
        buffer = ElementRenderSupport.render(element, 40, 12);
        assertThat(row(buffer, 3).startsWith("→ very-long-label  ")).isTrue();
    }

    @Test
    void showsScrollIndicatorAndWrappedDescription() throws Exception {
        var model = model(1);
        model.move(1);
        var buffer = ElementRenderSupport.render(
            new SettingsListElement(model, null), 24, 12);
        assertThat(row(buffer, 2).startsWith("→ very-long-label")).isTrue();
        assertThat(row(buffer, 3)).contains("(2/2)");
        assertThat(buffer.height()).isGreaterThan(3);
    }

    @Test
    void showsEmptyMessagesForBothModes() throws Exception {
        var empty = new SettingsListModel(List.of(), 10);
        var buffer = ElementRenderSupport.render(
            new SettingsListElement(empty, null), 30, 8);
        assertThat(row(buffer, 2)).contains("No settings available");

        var model = model(10);
        model.search("zzz");
        buffer = ElementRenderSupport.render(new SettingsListElement(model, null), 30, 8);
        assertThat(row(buffer, 2)).contains("No matching settings");
        assertThat(row(buffer, 4)).contains("Type to search");
    }

    @Test
    void mouseWheelMovesSelection() throws Exception {
        var model = model(10);
        var element = new SettingsListElement(model, null);
        ElementRenderSupport.render(element, 40, 12);
        element.handleMouseEvent(MouseEvent.scrollDown(1, 3));
        assertThat(model.selectedIndex()).isEqualTo(1);
        element.handleMouseEvent(MouseEvent.scrollUp(1, 3));
        assertThat(model.selectedIndex()).isZero();
    }

    @Test
    void mouseClickSelectsThenActivates() throws Exception {
        var model = model(10);
        var activations = new AtomicInteger();
        var element = new SettingsListElement(model, activations::incrementAndGet);
        ElementRenderSupport.render(element, 40, 12);
        element.handleMouseEvent(MouseEvent.press(MouseButton.LEFT, 3, 3));
        assertThat(model.selectedIndex()).isEqualTo(1);
        assertThat(activations.get()).isZero();
        element.handleMouseEvent(MouseEvent.press(MouseButton.LEFT, 3, 3));
        assertThat(activations.get()).isEqualTo(1);
    }
}
