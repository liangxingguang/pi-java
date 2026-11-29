package com.pijava.coding.agent.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 3 §16: app.* keybinding resolution.
 */
class KeybindingsManagerTest {

    private final KeybindingsManager keys = new KeybindingsManager(false);

    @Test
    void resolvesCoreBindings() {
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "esc", false, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "c", true, false, false)))
            .isEqualTo(KeybindingsManager.CLEAR);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "d", true, false, false)))
            .isEqualTo(KeybindingsManager.EXIT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "enter", false, true, false)))
            .isEqualTo(KeybindingsManager.FOLLOW_UP);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "tab", false, false, true)))
            .isEqualTo(KeybindingsManager.THINKING_CYCLE);
    }

    @Test
    void unboundStrokeReturnsNull() {
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of(
            "x", false, false, false))).isNull();
    }

    @Test
    void exposesAllActionIds() {
        // 11 实键全局＋4 空绑定 session＋12 tree/copy＋6 选择器 session
        // ＋5 扩展对话框＋6 scoped-models（批 31）＋1 thinking-save（批 34）
        // ＋2 选择器翻页（docs/22）＋4 转录搜索（L7 W6，均 overlay 表）
        // ＋pasteImage（L7 W7）；copy 在两表各注册一次 ⇒ 并集 54 项（B297 增 suspend）。
        assertThat(keys.actionIds()).hasSize(54);
        assertThat(keys.actionIds()).contains(KeybindingsManager.INTERRUPT);
    }

    /** docs/22（pi tui keybindings 默认 pageUp/pageDown）：翻页键只在 overlay 表。 */
    @Test
    void selectPageKeysLiveInTheOverlayTable() {
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("pageup", false, false, false)))
            .as("PageUp 不进全局表（主屏翻页由 GlobalKeyRouter 直管）").isNull();
        assertThat(keys.matches(KeybindingsManager.SELECT_PAGE_UP,
            KeybindingsManager.KeyStroke.of("pageup", false, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SELECT_PAGE_DOWN,
            KeybindingsManager.KeyStroke.of("pagedown", false, false, false))).isTrue();
    }

    /** 批 17（T4）：扩展对话框五键在 overlay 表——enter/esc 等主屏键全局 resolve 零污染。 */
    @Test
    void extensionDialogKeysLiveInTheOverlayTable() {
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("enter", false, false, false)))
            .as("enter 不洩全局（主屏提交由应用壳直管）").isNull();
        assertThat(keys.matches(KeybindingsManager.SELECT_CONFIRM,
            KeybindingsManager.KeyStroke.of("enter", false, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SELECT_CANCEL,
            KeybindingsManager.KeyStroke.of("esc", false, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SELECT_CANCEL,
            KeybindingsManager.KeyStroke.of("c", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.INPUT_NEW_LINE,
            KeybindingsManager.KeyStroke.of("enter", false, false, true))).isTrue();
        assertThat(keys.matches(KeybindingsManager.INPUT_NEW_LINE,
            KeybindingsManager.KeyStroke.of("j", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SELECT_UP,
            KeybindingsManager.KeyStroke.of("up", false, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SELECT_DOWN,
            KeybindingsManager.KeyStroke.of("down", false, false, false))).isTrue();
    }

    /** 批 14（docs/25 T3）：选择器六键在 overlay 表，全局 resolve 零污染（批 9 C1 同构）。 */
    @Test
    void sessionSelectorKeysLiveInTheOverlayTable() {
        // 撞名核查：ctrl+p/ctrl+d 全局仍解 MODEL_CYCLE/EXIT
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("p", true, false, false)))
            .isEqualTo(KeybindingsManager.MODEL_CYCLE);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("d", true, false, false)))
            .isEqualTo(KeybindingsManager.EXIT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("s", true, false, false))).isNull();
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("n", true, false, false))).isNull();
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("r", true, false, false))).isNull();
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("backspace", true, false, false))).isNull();
        // overlay 语境按动作 matches 可解
        assertThat(keys.matches(KeybindingsManager.SESSION_TOGGLE_PATH,
            KeybindingsManager.KeyStroke.of("p", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SESSION_DELETE,
            KeybindingsManager.KeyStroke.of("d", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SESSION_TOGGLE_SORT,
            KeybindingsManager.KeyStroke.of("s", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SESSION_TOGGLE_NAMED_FILTER,
            KeybindingsManager.KeyStroke.of("n", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SESSION_RENAME,
            KeybindingsManager.KeyStroke.of("r", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.SESSION_DELETE_NONINVASIVE,
            KeybindingsManager.KeyStroke.of("backspace", true, false, false))).isTrue();
    }

    /** 批 14（docs/25 T3）：app.session.new/tree/fork/resume 空绑定（pi defaultKeys: []）。 */
    @Test
    void sessionEmptyBindingsAreRegisteredButNeverResolve() {
        for (var action : List.of(KeybindingsManager.SESSION_NEW, KeybindingsManager.SESSION_TREE,
                KeybindingsManager.SESSION_FORK, KeybindingsManager.SESSION_RESUME)) {
            assertThat(keys.actionIds()).contains(action);
            assertThat(keys.strokeFor(action)).isNull();
            assertThat(keys.matches(action,
                KeybindingsManager.KeyStroke.of("n", true, false, false))).isFalse();
        }
    }

    @Test
    void treeActionsNeverLeakIntoGlobalResolve() {
        // 批 9 评审 C1：tree 键与全局同键（ctrl+d/t/o/l）或新占（ctrl+u/a/x）——
        // 全局 resolve 只能见 11 个全局动作；漏进 tree 动作会让主屏按键被
        // handleAction 的 default 臂静默吞掉（ctrl+l 选模型/ctrl+u 删行头失效）。
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("l", true, false, false)))
            .isEqualTo(KeybindingsManager.MODEL_SELECT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("d", true, false, false)))
            .isEqualTo(KeybindingsManager.EXIT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("t", true, false, false)))
            .isEqualTo(KeybindingsManager.THINKING_TOGGLE);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("o", true, false, false)))
            .isEqualTo(KeybindingsManager.TOOLS_EXPAND);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("u", true, false, false)))
            .isNull();
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("a", true, false, false)))
            .isNull();
        // L7 W7（K13）：ctrl+x 已是全局复制动作（tree 过滤仍按 overlay matches 各解各的）。
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("x", true, false, false)))
            .isEqualTo(KeybindingsManager.MESSAGE_COPY);
        // tree 动作仍按 pi matches 形可查（overlay 语境）。
        assertThat(keys.matches(KeybindingsManager.TREE_FILTER_LABELED,
            KeybindingsManager.KeyStroke.of("l", true, false, false))).isTrue();
    }

    /** docs/21（§3.8，裁决③）：pi useWindowsKeybindings 四态（keybindings.ts:16-20）。 */
    @Test
    void windowsKeybindingsDetectionFollowsThePiRule() {
        assertThat(KeybindingsManager.useWindowsKeybindings("Windows 11", Map.of())).isTrue();
        assertThat(KeybindingsManager.useWindowsKeybindings("Linux",
            Map.of("WSL_DISTRO_NAME", "Ubuntu"))).isTrue();
        assertThat(KeybindingsManager.useWindowsKeybindings("Linux",
            Map.of("WSL_INTEROP", "/run/WSL"))).isTrue();
        assertThat(KeybindingsManager.useWindowsKeybindings("Linux", Map.of())).isFalse();
        assertThat(KeybindingsManager.useWindowsKeybindings("Mac OS X", Map.of())).isFalse();
    }

    /** docs/21（§3.8）：dequeue 键平台分叉——Windows/WSL ⇒ alt+q，其余 alt+up（单键不双绑）。 */
    @Test
    void dequeueBindingFollowsThePlatform() {
        var win = new KeybindingsManager(true);
        assertThat(win.matches(KeybindingsManager.DEQUEUE,
            KeybindingsManager.KeyStroke.of("q", false, true, false))).isTrue();
        assertThat(win.matches(KeybindingsManager.DEQUEUE,
            KeybindingsManager.KeyStroke.of("up", false, true, false))).isFalse();
        assertThat(win.strokeFor(KeybindingsManager.DEQUEUE))
            .isEqualTo(KeybindingsManager.KeyStroke.of("q", false, true, false));

        var nix = new KeybindingsManager(false);
        assertThat(nix.matches(KeybindingsManager.DEQUEUE,
            KeybindingsManager.KeyStroke.of("up", false, true, false))).isTrue();
        assertThat(nix.matches(KeybindingsManager.DEQUEUE,
            KeybindingsManager.KeyStroke.of("q", false, true, false))).isFalse();
    }

    /** K5：followUp 键平台分叉——Windows/WSL ⇒ ctrl+q，其余 alt+enter。 */
    @Test
    void followUpBindingFollowsThePlatform() {
        var win = new KeybindingsManager(true);
        assertThat(win.matches(KeybindingsManager.FOLLOW_UP,
            KeybindingsManager.KeyStroke.of("q", true, false, false))).isTrue();
        assertThat(win.matches(KeybindingsManager.FOLLOW_UP,
            KeybindingsManager.KeyStroke.of("enter", false, true, false))).isFalse();
        assertThat(win.strokeFor(KeybindingsManager.FOLLOW_UP))
            .isEqualTo(KeybindingsManager.KeyStroke.of("q", true, false, false));

        var nix = new KeybindingsManager(false);
        assertThat(nix.matches(KeybindingsManager.FOLLOW_UP,
            KeybindingsManager.KeyStroke.of("enter", false, true, false))).isTrue();
        assertThat(nix.matches(KeybindingsManager.FOLLOW_UP,
            KeybindingsManager.KeyStroke.of("q", true, false, false))).isFalse();
        assertThat(nix.strokeFor(KeybindingsManager.FOLLOW_UP))
            .isEqualTo(KeybindingsManager.KeyStroke.of("enter", false, true, false));
    }

    @Test
    void treeActionsResolveTheirDefaultStrokes() {
        // foldOrUp 双键（ctrl／alt）任一命中（pi keybindings.ts:83-167）。
        assertThat(keys.matches(KeybindingsManager.TREE_FOLD_OR_UP,
            KeybindingsManager.KeyStroke.of("left", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.TREE_FOLD_OR_UP,
            KeybindingsManager.KeyStroke.of("left", false, true, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.TREE_FOLD_OR_UP,
            KeybindingsManager.KeyStroke.of("left", false, false, false))).isFalse();
        // matches 按动作判定——同名键（ctrl+d＝EXIT/TREE_FILTER_DEFAULT）各解各的。
        assertThat(keys.matches(KeybindingsManager.TREE_FILTER_DEFAULT,
            KeybindingsManager.KeyStroke.of("d", true, false, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.EXIT,
            KeybindingsManager.KeyStroke.of("d", true, false, false))).isTrue();
        assertThat(keys.strokeFor(KeybindingsManager.TREE_FOLD_OR_UP))
            .isEqualTo(KeybindingsManager.KeyStroke.of("left", true, false, false));
    }

    // ── L7 W8（K17）：keybindings.json 用户覆盖 ─────────────────

    private static void writeBindings(Path dir, String json) throws IOException {
        Files.writeString(dir.resolve("keybindings.json"), json);
    }

    /** 单键覆盖替换默认；数组多键两键都命中；`$schema` 跳过。 */
    @Test
    void userOverridesReplaceDefaultsAndSupportKeyArrays(@TempDir Path dir) throws IOException {
        writeBindings(dir, """
            {"$schema": "https://example/keybindings.schema.json",
             "app.interrupt": "ctrl+k",
             "app.message.copy": ["ctrl+y", "alt+y"]}
            """);
        var keys = KeybindingsManager.create(dir);

        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("k", true, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("esc", false, false, false)))
            .as("默认 esc 被覆盖").isNull();
        // copy 在全局＋overlay 两表同有 ⇒ 两表都替换。
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("y", true, false, false)))
            .isEqualTo(KeybindingsManager.MESSAGE_COPY);
        assertThat(keys.matches(KeybindingsManager.MESSAGE_COPY,
            KeybindingsManager.KeyStroke.of("y", false, true, false))).isTrue();
        assertThat(keys.matches(KeybindingsManager.MESSAGE_COPY,
            KeybindingsManager.KeyStroke.of("x", true, false, false))).isFalse();
    }

    /** 空数组＝解绑（动作仍在，键表为空）。 */
    @Test
    void emptyArrayUnbindsTheAction(@TempDir Path dir) throws IOException {
        writeBindings(dir, "{\"app.interrupt\": []}");
        var keys = KeybindingsManager.create(dir);

        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("esc", false, false, false))).isNull();
        assertThat(keys.strokeFor(KeybindingsManager.INTERRUPT)).isNull();
        assertThat(keys.actionIds()).contains(KeybindingsManager.INTERRUPT);
    }

    /** B297（K12；pi keybindings.ts:29-32）：suspend 默认键只看 OS 原生 win32。 */
    @Test
    void suspendBindsCtrlZOnlyOutsideNativeWindows() {
        String previous = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Linux");
            var linux = new KeybindingsManager();
            assertThat(linux.resolve(KeybindingsManager.KeyStroke.of("z", true, false, false)))
                .isEqualTo(KeybindingsManager.SUSPEND);

            System.setProperty("os.name", "Windows 11");
            var windows = new KeybindingsManager();
            assertThat(windows.resolve(KeybindingsManager.KeyStroke.of("z", true, false, false)))
                .isNull();
            assertThat(windows.strokeFor(KeybindingsManager.SUSPEND)).isNull();

            // WSL 的 os.name 是 Linux，仍可挂起；平台门不复用 windowsKeybindings。
            assertThat(KeybindingsManager.isWindowsOs("Linux")).isFalse();
            assertThat(KeybindingsManager.isWindowsOs("Windows 11")).isTrue();
        } finally {
            if (previous == null) {
                System.clearProperty("os.name");
            } else {
                System.setProperty("os.name", previous);
            }
        }
    }

    /** B297：`suspend` 配置别名仍可绑定（KeybindingsNames 既有映射）。 */
    @Test
    void suspendAliasBindsThroughConfig(@TempDir Path dir) throws IOException {
        writeBindings(dir, "{\"suspend\": [\"ctrl+shift+z\"]}");
        var keys = KeybindingsManager.create(dir);

        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("z", true, false, true)))
            .isEqualTo(KeybindingsManager.SUSPEND);
    }

    /** 非法值/未知键名整项丢弃；文件损坏 ⇒ 零覆盖。 */
    @Test
    void invalidEntriesAreDropped(@TempDir Path dir) throws IOException {
        writeBindings(dir, """
            {"app.interrupt": 42, "app.clear": "ctrl+hyper+c", "app.exit": ["ctrl+d", 7]}
            """);
        var keys = KeybindingsManager.create(dir);

        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("esc", false, false, false)))
            .as("默认保留").isEqualTo(KeybindingsManager.INTERRUPT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("c", true, false, false)))
            .isEqualTo(KeybindingsManager.CLEAR);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("d", true, false, false)))
            .isEqualTo(KeybindingsManager.EXIT);

        writeBindings(dir, "{not json");
        var broken = KeybindingsManager.create(dir);
        assertThat(broken.resolve(KeybindingsManager.KeyStroke.of("esc", false, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);
    }

    /** legacy 名迁移；新旧同存 ⇒ 新名优先、legacy 丢弃。 */
    @Test
    void legacyNamesMigrateWithNewNameWinning(@TempDir Path dir) throws IOException {
        writeBindings(dir, "{\"interrupt\": \"ctrl+k\"}");
        var legacy = KeybindingsManager.create(dir);
        assertThat(legacy.resolve(KeybindingsManager.KeyStroke.of("k", true, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);

        writeBindings(dir, "{\"interrupt\": \"ctrl+k\", \"app.interrupt\": \"ctrl+j\"}");
        var both = KeybindingsManager.create(dir);
        assertThat(both.resolve(KeybindingsManager.KeyStroke.of("j", true, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);
        assertThat(both.resolve(KeybindingsManager.KeyStroke.of("k", true, false, false))).isNull();
    }

    /** reload 重读文件；未知动作忽略且不新增绑定。 */
    @Test
    void reloadRereadsTheFileAndUnknownActionsAreIgnored(@TempDir Path dir) throws IOException {
        writeBindings(dir, "{\"app.interrupt\": \"ctrl+k\", \"nope.action\": \"ctrl+n\"}");
        var keys = KeybindingsManager.create(dir);
        assertThat(keys.effectiveBindings()).doesNotContainKey("nope.action");

        writeBindings(dir, "{\"app.interrupt\": \"ctrl+m\"}");
        keys.reload();
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("m", true, false, false)))
            .isEqualTo(KeybindingsManager.INTERRUPT);
        assertThat(keys.resolve(KeybindingsManager.KeyStroke.of("k", true, false, false))).isNull();
    }

    /** pi KeyId 解析：escape 归一、修饰字与命名键。 */
    @Test
    void parsesKeyIdsLikePi() {
        assertThat(KeybindingsManager.parseStroke("escape"))
            .isEqualTo(KeybindingsManager.KeyStroke.of("esc", false, false, false));
        assertThat(KeybindingsManager.parseStroke("shift+ctrl+o"))
            .isEqualTo(KeybindingsManager.KeyStroke.of("o", true, false, true));
        assertThat(KeybindingsManager.parseStroke("alt+left"))
            .isEqualTo(KeybindingsManager.KeyStroke.of("left", false, true, false));
        assertThat(KeybindingsManager.parseStroke("ctrl+backspace"))
            .isEqualTo(KeybindingsManager.KeyStroke.of("backspace", true, false, false));
        assertThat(KeybindingsManager.parseStroke("meta+x")).isNull();
        assertThat(KeybindingsManager.parseStroke("ctrl+nope")).isNull();
    }
}
