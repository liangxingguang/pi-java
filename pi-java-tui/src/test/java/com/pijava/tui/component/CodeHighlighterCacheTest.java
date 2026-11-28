package com.pijava.tui.component;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** B295：pi CodeHighlighter 的四元组缓存契约。 */
class CodeHighlighterCacheTest {

    @Test
    void reusesResultForSameQuadruple() {
        CodeHighlighterCache cache = new CodeHighlighterCache();
        var first = cache.get("const value = 1", "typescript");
        var second = cache.get("const value = 1", "typescript");
        assertThat(second).isSameAs(first);
    }

    @Test
    void invalidatesOnCodeOrLanguageChange() {
        CodeHighlighterCache cache = new CodeHighlighterCache();
        var first = cache.get("const value = 1", "typescript");
        assertThat(cache.get("const value = 2", "typescript")).isNotSameAs(first);
        assertThat(cache.get("const value = 1", "javascript")).isNotSameAs(first);
    }
}
