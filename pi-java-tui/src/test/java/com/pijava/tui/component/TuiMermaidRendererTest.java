package com.pijava.tui.component;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.junit.jupiter.api.Test;

/** B296：vendor `lovely-mermaid@0.3.3` 的 QuickJS 渲染器 golden。 */
class TuiMermaidRendererTest {

    @Test
    void rendersFlowchartWithUnicodeBoxDrawing() {
        var art = TuiMermaidRenderer.render("flowchart LR\n  A[Start] --> B[Done]");

        assertThat(art).isNotNull();
        assertThat(art.plain()).anyMatch(line -> line.contains("┌───────┐"));
        assertThat(art.plain()).anyMatch(line -> line.contains("│ Start ├───▶│ Done │"));
        assertThat(art.plain()).anyMatch(line -> line.contains("└───────┘    └──────┘"));
        assertThat(art.width()).isGreaterThan(0);
        assertThat(art.styled()).hasSameSizeAs(art.plain());
    }

    @Test
    void rendersPieAndAdditionalDiagramTypes() {
        var pie = TuiMermaidRenderer.render("pie\n  title Pets\n  \"Dogs\" : 4");
        assertThat(pie).isNotNull();
        assertThat(String.join("\n", pie.plain())).contains("Pets", "Dogs", "████████████████████");

        assertThat(TuiMermaidRenderer.render("stateDiagram-v2\n  A --> B")).isNotNull();
        assertThat(TuiMermaidRenderer.render("classDiagram\n  class A\n  A --> B")).isNotNull();
        assertThat(TuiMermaidRenderer.render("erDiagram\n  A ||--o{ B : has")).isNotNull();
    }

    @Test
    void returnsNullForEmptyAndUnsupportedSources() {
        assertThat(TuiMermaidRenderer.render("")).isNull();
        assertThat(TuiMermaidRenderer.render("gantt\n  title Plan")).isNull();
    }

    @Test
    void vendoredBundleLicenseAndNoticeArePresentAndPinned() throws Exception {
        String bundle = resource("tui/lovely-mermaid-0.3.3.js");
        int cursor = 0;
        for (int line = 0; line < 4; line++) {
            cursor = bundle.indexOf('\n', cursor) + 1;
        }
        String body = bundle.substring(cursor);
        var digest = MessageDigest.getInstance("SHA-256").digest(
            body.getBytes(StandardCharsets.UTF_8));
        var hash = new StringBuilder();
        for (byte value : digest) {
            hash.append(String.format("%02x", value & 0xff));
        }
        assertThat(bundle).contains("lovely-mermaid 0.3.3");
        assertThat(bundle).contains("sha256(body)=" + hash);
        assertThat(resource("tui/LICENSE.lovely-mermaid")).contains("Apache License");
        assertThat(resource("tui/NOTICE.lovely-mermaid")).contains("xai-org/grok-build");
    }

    private static String resource(String name) throws Exception {
        try (InputStream stream = TuiMermaidRendererTest.class.getClassLoader()
                .getResourceAsStream(name)) {
            assertThat(stream).as("missing resource: " + name).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
