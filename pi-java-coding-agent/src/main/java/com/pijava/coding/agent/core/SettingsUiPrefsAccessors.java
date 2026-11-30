package com.pijava.coding.agent.core;

/**
 * UI 偏好面设置访问器（批 11 裁决⑧的 {@link SettingsAccessors} 拆分）：
 * {@code showCacheMissNotices}/{@code warnings}/{@code showHardwareCursor}/
 * {@code fullscreen}×4，批 12 追加 {@code editorPaddingX}/
 * {@code autocompleteMaxVisible}/{@code outputPad}（消费点同在 TUI 域）。
 */
public final class SettingsUiPrefsAccessors {

    private final SettingsManager manager;

    SettingsUiPrefsAccessors(SettingsManager manager) {
        this.manager = manager;
    }

    /** pi {@code getShowCacheMissNotices}（settings-manager.ts:942-944）：{@code ?? false}。
     *  B305 起为 {@code notices.cacheMisses} 的兼容别名。 */
    public boolean getShowCacheMissNotices() {
        return manager.getNotices().value("cacheMisses");
    }

    /** pi {@code setShowCacheMissNotices}（:964-967）：B305 起写 {@code notices.cacheMisses}。 */
    public void setShowCacheMissNotices(boolean show) {
        manager.setNotice("cacheMisses", show);
    }

    /** pi {@code getNotices}（:1453-1457）：四键默认 false 补齐。 */
    public Settings.Notices getNotices() {
        return manager.getNotices();
    }

    /** 单键现读（缺省 false）。 */
    public boolean getNotice(String key) {
        return manager.getNotices().value(key);
    }

    /** pi {@code setNotice}（:1459-1462）：只写全局的单个键。 */
    public void setNotice(String key, boolean shown) {
        manager.setNotice(key, shown);
    }

    /**
     * pi {@code getWarnings}（:1419-1421）：浅拷贝 {@code {...(warnings ?? {})}}——
     * java record 不可变即拷贝语义；缺席 ⇒ 全 null 的空形。
     */
    public Settings.Warnings getWarnings() {
        var warnings = manager.effective().warnings;
        return warnings == null ? new Settings.Warnings(null) : warnings;
    }

    /** pi {@code setWarnings}（:1423-1428）：写全局＋markModified。 */
    public void setWarnings(Settings.Warnings warnings) {
        manager.global().warnings = warnings;
        manager.markModified("warnings");
    }

    /** pi {@code getShowHardwareCursor}（:1363-1365）：
     *  {@code ?? process.env.PI_HARDWARE_CURSOR === "1"}。 */
    public boolean getShowHardwareCursor() {
        var value = manager.effective().showHardwareCursor;
        return value != null ? value : "1".equals(System.getenv("PI_HARDWARE_CURSOR"));
    }

    /** pi {@code setShowHardwareCursor}（:1367-1371）。 */
    public void setShowHardwareCursor(boolean show) {
        manager.global().showHardwareCursor = show;
        manager.markModified("showHardwareCursor");
    }

    /** pi {@code getShowImages}（settings-manager.ts:1180-1182）：缺省 true。 */
    public boolean getShowImages() {
        var terminal = manager.effective().terminal;
        return terminal == null || terminal.showImages() == null || terminal.showImages();
    }

    /** 写全局 terminal.showImages，保留其它终端键。 */
    public void setShowImages(boolean show) {
        updateTerminal(new Settings.Terminal(show, null, null, null, null, null, null));
        manager.markModified("terminal");
    }

    /** pi {@code getImageWidthCells}（:1193-1199）：非法/缺席 ⇒ 60，最小 1。 */
    public int getImageWidthCells() {
        var terminal = manager.effective().terminal;
        var value = terminal == null ? null : terminal.imageWidthCells();
        return value == null ? 60 : Math.max(1, value);
    }

    /** 写全局 terminal.imageWidthCells，最小 1。 */
    public void setImageWidthCells(int width) {
        updateTerminal(new Settings.Terminal(null, Math.max(1, width), null, null, null, null, null));
        manager.markModified("terminal");
    }

    /** pi {@code getClearOnShrink}（:1210-1217）：设置＞环境＞false。 */
    public boolean getClearOnShrink() {
        var terminal = manager.effective().terminal;
        if (terminal != null && terminal.clearOnShrink() != null) {
            return terminal.clearOnShrink();
        }
        return "1".equals(System.getenv("PI_CLEAR_ON_SHRINK"));
    }

    /** 写全局 terminal.clearOnShrink。 */
    public void setClearOnShrink(boolean enabled) {
        updateTerminal(new Settings.Terminal(null, null, enabled, null, null, null, null));
        manager.markModified("terminal");
    }

    /** pi {@code getShowTerminalProgress}（:1228-1230）：缺省 false。 */
    public boolean getShowTerminalProgress() {
        var terminal = manager.effective().terminal;
        return terminal != null && Boolean.TRUE.equals(terminal.showTerminalProgress());
    }

    /** 写全局 terminal.showTerminalProgress。 */
    public void setShowTerminalProgress(boolean enabled) {
        updateTerminal(new Settings.Terminal(null, null, null, enabled, null, null, null));
        manager.markModified("terminal");
    }

    /**
     * pi {@code getTerminalCapabilityOverrides}（settings-manager.ts:1198-1208）：
     * 只把 {@code images}/{@code trueColor}/{@code hyperlinks} 转成覆盖项；
     * {@code images:false} ⇒ {@code imagesSet=true}＋协议缺省（无图片），
     * {@code "auto"}/其它值不覆盖，{@code trueColor}/{@code hyperlinks} 只认布尔。
     */
    public TerminalCapabilityOverrides getTerminalCapabilityOverrides() {
        var terminal = manager.effective().terminal;
        Object images = terminal == null ? null : terminal.images();
        boolean imagesSet = false;
        String protocol = null;
        if (images instanceof String value) {
            if ("kitty".equals(value) || "iterm2".equals(value)) {
                imagesSet = true;
                protocol = value;
            }
        } else if (Boolean.FALSE.equals(images)) {
            imagesSet = true;
        }
        Boolean trueColor = terminal != null && terminal.trueColor() instanceof Boolean value
            ? value : null;
        Boolean hyperlinks = terminal != null && terminal.hyperlinks() instanceof Boolean value
            ? value : null;
        return new TerminalCapabilityOverrides(imagesSet, protocol, trueColor, hyperlinks);
    }

    /**
     * 设置侧终端能力覆盖（pi {@code getTerminalCapabilityOverrides} 的中间形）。
     *
     * @param imagesSet      是否覆盖图片协议
     * @param imagesProtocol {@code kitty}/{@code iterm2}；{@code imagesSet} 为真且为
     *                       {@code null} ⇒ 无图片
     * @param trueColor      truecolor 覆盖（可空）
     * @param hyperlinks     超链接覆盖（可空）
     */
    public record TerminalCapabilityOverrides(
        boolean imagesSet, String imagesProtocol, Boolean trueColor, Boolean hyperlinks) {}

    /** null 组件表示沿用旧值；七个组件完整重建，杜绝静默丢字段。 */
    private void updateTerminal(Settings.Terminal patch) {
        var old = manager.global().terminal;
        manager.global().terminal = new Settings.Terminal(
            patch.showImages() != null ? patch.showImages() : old == null ? null : old.showImages(),
            patch.imageWidthCells() != null ? patch.imageWidthCells()
                : old == null ? null : old.imageWidthCells(),
            patch.clearOnShrink() != null ? patch.clearOnShrink()
                : old == null ? null : old.clearOnShrink(),
            patch.showTerminalProgress() != null ? patch.showTerminalProgress()
                : old == null ? null : old.showTerminalProgress(),
            old == null ? null : old.hyperlinks(),
            old == null ? null : old.images(),
            old == null ? null : old.trueColor());
    }

    /** pi {@code getFullscreenExitOutput}（:1251-1253）：非法值吞掉回落
     *  {@code "transcript"}。 */
    public String getFullscreenExitOutput() {
        var value = manager.effective().fullscreenExitOutput;
        return "resume-hint".equals(value) ? "resume-hint" : "transcript";
    }

    /** pi {@code setFullscreenExitOutput}（:1255-1260）。 */
    public void setFullscreenExitOutput(String mode) {
        manager.global().fullscreenExitOutput = mode;
        manager.markModified("fullscreenExitOutput");
    }

    /** pi {@code getFullscreenScrollbar}（:1263-1265）：{@code "always"/"hidden"}
     *  否则回落 {@code "auto"}。 */
    public String getFullscreenScrollbar() {
        var value = manager.effective().fullscreenScrollbar;
        return "always".equals(value) || "hidden".equals(value) ? value : "auto";
    }

    /** pi {@code setFullscreenScrollbar}（:1267-1272）。 */
    public void setFullscreenScrollbar(String mode) {
        manager.global().fullscreenScrollbar = mode;
        manager.markModified("fullscreenScrollbar");
    }

    /** pi {@code getFullscreenCopyOnSelect}（:1274-1276）：{@code ?? true}。 */
    public boolean getFullscreenCopyOnSelect() {
        var value = manager.effective().fullscreenCopyOnSelect;
        return value == null || value;
    }

    /** pi {@code setFullscreenCopyOnSelect}（:1278-1282）。 */
    public void setFullscreenCopyOnSelect(boolean copy) {
        manager.global().fullscreenCopyOnSelect = copy;
        manager.markModified("fullscreenCopyOnSelect");
    }

    /**
     * pi {@code getFullscreenWheelScrollLines}（:1284-1289）：number 且 finite ⇒
     * clamp 1–100 后 floor；否则 {@code "auto"}。返回类型 {@code Object}
     * （{@code String "auto"} 或 {@code Integer}）。
     */
    public Object getFullscreenWheelScrollLines() {
        var value = manager.effective().fullscreenWheelScrollLines;
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) {
            return clampWheelLines(n.doubleValue());
        }
        return "auto";
    }

    /** pi {@code setFullscreenWheelScrollLines}（:1291-1296）：同 clamp。 */
    public void setFullscreenWheelScrollLines(Object value) {
        manager.global().fullscreenWheelScrollLines = value instanceof Number n
            ? clampWheelLines(n.doubleValue()) : "auto";
        manager.markModified("fullscreenWheelScrollLines");
    }

    private static int clampWheelLines(double value) {
        return (int) Math.min(100, Math.max(1, Math.floor(value)));
    }

    // ── 批 12（docs/23）：编辑器/补全/内容卡水平留白 ─────────────

    /** pi {@code getEditorPaddingX}（settings-manager.ts:1373-1375）：缺席 ⇒ 默认 0。 */
    public int getEditorPaddingX() {
        var value = manager.effective().editorPaddingX;
        return value == null ? 0 : Math.min(3, Math.max(0, value));
    }

    /** pi {@code setEditorPaddingX}（:1377-1380）：clamp 0..3，写全局＋markModified。 */
    public void setEditorPaddingX(int padding) {
        manager.global().editorPaddingX = Math.min(3, Math.max(0, padding));
        manager.markModified("editorPaddingX");
    }

    /**
     * pi {@code getAutocompleteMaxVisible}（:1393-1395 族）：缺席 ⇒ 默认
     * <b>5</b>（settings-defaults.ts:48；批 12 裁决④——java 旧硬编码 8 改齐 pi）。
     */
    public int getAutocompleteMaxVisible() {
        var value = manager.effective().autocompleteMaxVisible;
        return value == null ? 5 : Math.min(20, Math.max(3, value));
    }

    /** pi {@code setAutocompleteMaxVisible}（:1397-1399 族）：clamp 3..20。 */
    public void setAutocompleteMaxVisible(int max) {
        manager.global().autocompleteMaxVisible = Math.min(20, Math.max(3, max));
        manager.markModified("autocompleteMaxVisible");
    }

    /** pi {@code getOutputPad}（:1383-1385 逐字）：仅显式 0 ⇒ 0，否则默认 1。 */
    public int getOutputPad() {
        var value = manager.effective().outputPad;
        return value != null && value == 0 ? 0 : 1;
    }

    /** pi {@code setOutputPad}（:1387-1391 族）：0|1 字面量联合，写全局＋markModified。 */
    public void setOutputPad(int pad) {
        manager.global().outputPad = pad == 0 ? 0 : 1;
        manager.markModified("outputPad");
    }
}
