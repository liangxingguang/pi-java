package com.pijava.tui.component;

import static org.assertj.core.api.Assertions.assertThat;

import com.pijava.coding.agent.extension.MarkdownTransformContext;
import com.pijava.coding.agent.extension.MarkdownTransformContext.MarkdownMessageType;
import com.pijava.coding.agent.theme.ThemeToken;
import com.pijava.coding.agent.theme.Themes;
import com.pijava.tui.theme.TuiThemeBridge;
import com.pijava.tui.util.TerminalCapabilities;
import com.pijava.tui.util.TerminalCapabilityOverrides;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** B296：`packages/coding-agent/test/mermaid.test.ts:30-166` 的 Java 侧对拍。 */
class MermaidMarkdownTransformerTest {

    @BeforeEach
    void initTheme() {
        Themes.initTheme("dark", false);
        TerminalCapabilities.resetForTest();
    }

    @AfterEach
    void resetTheme() {
        Themes.resetForTests();
        TerminalCapabilities.resetForTest();
    }

    @Test
    void replacesMermaidFenceWithUnicodeDiagram() {
        var markdown = "Before\n\n```mermaid\nflowchart LR\n  A[Start] --> B[Done]\n```\nAfter";
        var rendered = transform(markdown);

        assertThat(rendered).contains("Before", "After");
        assertThat(visible(rendered)).contains("┌───────┐");
        assertThat(visible(rendered)).contains("│ Start ├───▶│ Done │");
        assertThat(visible(rendered)).contains("└───────┘    └──────┘");
        assertThat(rendered).doesNotContain("```mermaid\n");
    }

    @Test
    void leavesUnsupportedAndOversizedDiagramsUnchanged() {
        var unsupported = "```mermaid\ngantt\n  title Plan\n```";
        var oversized = "```mermaid\nflowchart LR\n  A[Start] --> B[Done]\n```";

        assertThat(transform(unsupported)).isEqualTo(unsupported);
        assertThat(transform(oversized, 100, false, "streaming", MarkdownMessageType.ASSISTANT, 10))
            .isEqualTo(oversized);
    }

    @Test
    void rendersPieDiagram() {
        var rendered = transform("```mermaid\npie\n  title Pets\n  \"Dogs\" : 4\n```");

        assertThat(visible(rendered)).contains("Pets", "Dogs", "████████████████████");
        assertThat(rendered).doesNotContain("```mermaid\n");
    }

    @Test
    void mapsSemanticRolesThroughTheme() {
        var rendered = transform("```mermaid\nflowchart LR\n  A --> B\n```");
        var border = "[" + MarkdownTheme.toHex(TuiThemeBridge.tokenColor(ThemeToken.BORDER_MUTED)) + "]";
        var accent = "[" + MarkdownTheme.toHex(TuiThemeBridge.tokenColor(ThemeToken.ACCENT)) + "]";

        assertThat(rendered).contains(border, accent);
    }

    @Test
    void appliesAuthorClassStylesOverTheme() {
        var rendered = transform("```mermaid\nflowchart LR\n"
            + "  A[Hot]:::highlight --> B[Plain]\n"
            + "  classDef highlight fill:#f96,stroke:#333,color:#000,font-weight:bold\n```");

        assertThat(rendered).contains("[bold]", "[333333]", "[000000]");
        assertThat(rendered).doesNotContain("```mermaid\n");
    }

    @Test
    void linksOnlyLabelsWhenTerminalSupportsHyperlinks() {
        var markdown = "```mermaid\nflowchart TD\n  A[Docs] --> B[Done]\n"
            + "  click A \"https://example.com/docs\"\n```";

        TerminalCapabilities.setOverrides(
            new TerminalCapabilityOverrides(false, null, null, true));
        var linked = transform(markdown);
        assertThat(linked).contains("[link=https://example.com/docs]");
        assertThat(linked).doesNotContain("```mermaid\n");

        TerminalCapabilities.setOverrides(
            new TerminalCapabilityOverrides(false, null, null, false));
        var unlinked = transform(markdown);
        assertThat(unlinked).doesNotContain("[link=", "https://example.com/docs", "```mermaid\n");
    }

    @Test
    void rendersIncompleteBlockDuringStreaming() {
        var partial = "```mermaid\nflowchart LR\n  A --> B";

        var rendered = transform(partial, 100, true, "streaming",
            MarkdownMessageType.ASSISTANT, 100);

        assertThat(visible(rendered)).contains("───▶");
        assertThat(rendered).doesNotContain("Mermaid diagram not rendered");
    }

    @Test
    void rendersDiagramWithClassAssignments() {
        var rendered = transform("```mermaid\nflowchart LR\n"
            + "  A[Foo]:::highlight --> B[Bar]\n```");

        assertThat(rendered).doesNotContain("```mermaid\n", "Mermaid diagram not rendered");
        assertThat(visible(rendered)).contains("│ Foo ├───▶│ Bar │");
    }

    @Test
    void fallsBackWithWarningAfterStreaming() {
        var markdown = "```mermaid\nflowchart LR\n  A --> B\n  broken !\n```";

        var finalRender = transform(markdown);
        var streaming = transform(markdown, 100, true, "streaming",
            MarkdownMessageType.ASSISTANT, 100);

        assertThat(finalRender).contains(markdown, "Mermaid diagram not rendered",
            "dropped, expected a link: \"!\"");
        assertThat(finalRender).doesNotContain("more)");
        assertThat(streaming).doesNotContain("Mermaid diagram not rendered", "```mermaid\n");
        assertThat(visible(streaming)).contains("│ broken │");
    }

    @Test
    void summarizesAdditionalWarnings() {
        var rendered = transform("```mermaid\nflowchart LR\n  A --> B\n  broken !\n  other ?\n```");

        assertThat(rendered).contains("(+1 more)", "dropped, expected a link: \"!\"");
        assertThat(rendered).doesNotContain("dropped, expected a link: \"?\"");
    }

    @Test
    void respectsModesAndMessageTypes() {
        var markdown = "```mermaid\nflowchart LR\n  A --> B\n```";

        assertThat(transform(markdown, 100, false, "off", MarkdownMessageType.ASSISTANT, 100))
            .isEqualTo(markdown);
        assertThat(transform(markdown, 100, true, "final", MarkdownMessageType.ASSISTANT, 100))
            .isEqualTo(markdown);
        assertThat(transform(markdown, 100, false, "final", MarkdownMessageType.ASSISTANT, 100))
            .doesNotContain("```mermaid\n");
        assertThat(transform(markdown, 100, false, "streaming",
            MarkdownMessageType.ASSISTANT_THINKING, 100)).isEqualTo(markdown);
        assertThat(transform(markdown, 100, false, "streaming", MarkdownMessageType.USER, 100))
            .doesNotContain("```mermaid\n");
        assertThat(transform(markdown, 100, false, "streaming", MarkdownMessageType.SUMMARY, 100))
            .doesNotContain("```mermaid\n");
        assertThat(transform(markdown, 100, false, "streaming", MarkdownMessageType.CUSTOM, 100))
            .isEqualTo(markdown);
        assertThat(transform(markdown, 100, false, "streaming", MarkdownMessageType.CHANGELOG, 100))
            .isEqualTo(markdown);
    }

    private static String visible(String markup) {
        return markup.replaceAll("\\[[^\\]]*\\]", "");
    }

    private static String transform(String markdown) {
        return transform(markdown, 100, false, "streaming", MarkdownMessageType.ASSISTANT, 100);
    }

    private static String transform(String markdown, int modeWidth, boolean streaming,
                                    String mode, MarkdownMessageType type, int availableWidth) {
        var transformer = new MermaidMarkdownTransformer(
            () -> mode, () -> availableWidth, () -> streaming);
        return transformer.transform(markdown,
            new MarkdownTransformContext(type, streaming, modeWidth));
    }
}
