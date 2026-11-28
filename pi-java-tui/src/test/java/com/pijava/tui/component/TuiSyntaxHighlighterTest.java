package com.pijava.tui.component;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.tamboui.style.Style;

/** B295：pi syntax-highlight.test.ts 的 Java 侧对拍。 */
class TuiSyntaxHighlighterTest {

    @Test
    void supportsOnlyEagerLanguages() {
        assertThat(TuiSyntaxHighlighter.supportsLanguage("typescript")).isTrue();
        assertThat(TuiSyntaxHighlighter.supportsLanguage("json")).isTrue();
        assertThat(TuiSyntaxHighlighter.supportsLanguage("ada")).isFalse();
        assertThat(TuiSyntaxHighlighter.languageCount()).isGreaterThanOrEqualTo(21);
    }

    @Test
    void mapsKeywordAndNumberScopes() {
        List<SyntaxHighlighter.Segment> segments =
            TuiSyntaxHighlighter.highlight("const value = 1", "typescript");
        assertThat(text(segments)).isEqualTo("const value = 1");
        assertThat(styleOf(segments, "const")).isEqualTo(CliHighlightTheme.styleFor("keyword"));
        assertThat(styleOf(segments, "1")).isEqualTo(CliHighlightTheme.styleFor("number"));
    }

    @Test
    void resolvesCompoundScopeToParent() {
        Style expected = CliHighlightTheme.styleFor("title");
        assertThat(CliHighlightTheme.styleFor("title.function_")).isEqualTo(expected);
        assertThat(CliHighlightTheme.styleFor("hljs-title.function_")).isEqualTo(expected);
    }

    @Test
    void decodesEntitiesInsideSegments() {
        List<SyntaxHighlighter.Segment> segments = TuiSyntaxHighlighter.highlight("a < b", "plaintext");
        assertThat(text(segments)).isEqualTo("a < b");
    }

    @Test
    void mapsDiffFenceScopes() {
        List<SyntaxHighlighter.Segment> segments = TuiSyntaxHighlighter.highlight("-old\n+new", "diff");
        assertThat(segments).anyMatch(s -> s.style().equals(CliHighlightTheme.styleFor("deletion")));
        assertThat(segments).anyMatch(s -> s.style().equals(CliHighlightTheme.styleFor("addition")));
    }

    @Test
    void preservesBlankLinesInMultilineCode() {
        String code = "\"\"\"\nline one\n\nline two\n\"\"\"";
        List<SyntaxHighlighter.Segment> segments = TuiSyntaxHighlighter.highlight(code, "python");
        assertThat(text(segments)).isEqualTo(code);
        assertThat(text(segments).split("\n", -1)).hasSize(5);
    }

    private static String text(List<SyntaxHighlighter.Segment> segments) {
        return segments.stream().map(SyntaxHighlighter.Segment::text).reduce("", String::concat);
    }

    private static Style styleOf(List<SyntaxHighlighter.Segment> segments, String needle) {
        return segments.stream()
            .filter(s -> needle.equals(s.text()))
            .map(SyntaxHighlighter.Segment::style)
            .findFirst()
            .orElseThrow(() -> new AssertionError("missing segment: " + needle));
    }
}
