package com.pijava.coding.agent.extension.dsml;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;

/**
 * B312 L3（docs/34 §5.3）：DSML 解析与 assistant 消息恢复。
 */
class DsmlToolCallRecoveryTest {

    private static final String CANONICAL = """
        I'll check the project setup first.

        <｜DSML｜tool_calls>
        <｜DSML｜invoke name="bash">
        <｜DSML｜parameter name="command" string="true">ls -la</｜DSML｜parameter>
        <｜DSML｜parameter name="timeout" string="false">30</｜DSML｜parameter>
        </｜DSML｜invoke>
        </｜DSML｜tool_calls>
        """;

    private static final String MANGLED = """
        <｜｜DSML｜｜ calls>
        <｜｜DSML｜｜ invoke name="bash">
        <｜｜DSML｜｜ parameter name="command" string="true">ls -la</｜｜DSML｜｜ parameter>
        </｜｜DSML｜｜ invoke>
        </｜｜DSML｜｜ calls>
        """;

    @Test
    void canonicalWrapperBecomesAToolCall() {
        var parsed = DsmlToolCallParser.parse(CANONICAL);

        assertThat(parsed.calls()).hasSize(1);
        var call = parsed.calls().get(0);
        assertThat(call.name()).isEqualTo("bash");
        assertThat(call.arguments().get("command")).isEqualTo("ls -la");
        assertThat(call.arguments().get("timeout")).as("string=false 解析成 JSON number")
            .isInstanceOf(Integer.class);
        assertThat(parsed.text()).contains("project setup").doesNotContain("DSML");
        assertThat(parsed.changed()).isTrue();
    }

    @Test
    void mangledWrapperBecomesAToolCall() {
        var parsed = DsmlToolCallParser.parse(MANGLED);

        assertThat(parsed.calls()).hasSize(1);
        assertThat(parsed.calls().get(0).name()).isEqualTo("bash");
        assertThat(parsed.calls().get(0).arguments()).containsEntry("command", "ls -la");
        assertThat(parsed.text()).doesNotContain("DSML");
    }

    @Test
    void fencedCodeIsNeverTouched() {
        String text = "example:\n```\n" + CANONICAL + "```\n";

        var parsed = DsmlToolCallParser.parse(text);

        assertThat(parsed.calls()).isEmpty();
        assertThat(parsed.changed()).isFalse();
        assertThat(parsed.text()).isEqualTo(text);
    }

    @Test
    void truncatedWrapperStillYieldsTheCompleteCall() {
        String text = "<｜DSML｜tool_calls>\n"
            + "<｜DSML｜invoke name=\"bash\">\n"
            + "<｜DSML｜parameter name=\"command\" string=\"true\">echo hi</｜DSML｜parameter>\n"
            + "</｜DSML｜invoke>\n"
            + "<｜DSML｜invoke name=\"read\"";

        var parsed = DsmlToolCallParser.parse(text);

        assertThat(parsed.calls()).hasSize(1);
        assertThat(parsed.calls().get(0).name()).isEqualTo("bash");
        assertThat(parsed.text()).doesNotContain("DSML");
    }

    @Test
    void unknownToolNamesAreRecoveredAsIs() {
        String text = "<｜DSML｜tool_calls>\n"
            + "<｜DSML｜invoke name=\"read_file\">\n"
            + "<｜DSML｜parameter name=\"path\" string=\"true\">a.txt</｜DSML｜parameter>\n"
            + "</｜DSML｜invoke>\n"
            + "</｜DSML｜tool_calls>";

        var parsed = DsmlToolCallParser.parse(text);

        assertThat(parsed.calls()).as("臆造名原样保留，交给执行层 not found 反馈").hasSize(1);
        assertThat(parsed.calls().get(0).name()).isEqualTo("read_file");
        assertThat(parsed.calls().get(0).arguments()).containsEntry("path", "a.txt");
    }

    @Test
    void maskHidesTheLeakForStreaming() {
        var masked = DsmlToolCallParser.mask(CANONICAL);

        assertThat(masked).contains("project setup").contains(DsmlToolCallParser.PLACEHOLDER)
            .doesNotContain("DSML");
    }

    @Test
    void stopReasonBecomesToolUseAndTheTextIsCleaned() {
        var original = assistant(List.of(new ContentBlock.TextContent(CANONICAL)),
            StopReason.STOP);

        var recovered = (Message.AssistantMessage) DsmlToolCallRecovery.recover(original);

        assertThat(recovered.stopReason()).isEqualTo(StopReason.TOOL_USE);
        assertThat(recovered.content()).anyMatch(ContentBlock.ToolUseContent.class::isInstance);
        assertThat(recovered.content()).noneMatch(block ->
            block instanceof ContentBlock.TextContent text && text.text().contains("DSML"));
    }

    @Test
    void lengthResponsesKeepTheirStopReason() {
        var original = assistant(List.of(new ContentBlock.TextContent(CANONICAL)),
            StopReason.LENGTH);

        var recovered = (Message.AssistantMessage) DsmlToolCallRecovery.recover(original);

        assertThat(recovered.stopReason()).isEqualTo(StopReason.LENGTH);
        assertThat(recovered.content()).anyMatch(ContentBlock.ToolUseContent.class::isInstance);
    }

    @Test
    void nativeToolCallsAreNeverDuplicated() {
        var original = assistant(List.of(
            new ContentBlock.ToolUseContent("native", "bash", Map.of()),
            new ContentBlock.TextContent(CANONICAL)), StopReason.TOOL_USE);

        var recovered = (Message.AssistantMessage) DsmlToolCallRecovery.recover(original);

        assertThat(recovered.content())
            .filteredOn(ContentBlock.ToolUseContent.class::isInstance).hasSize(1);
        assertThat(recovered.content()).noneMatch(block ->
            block instanceof ContentBlock.TextContent text && text.text().contains("DSML"));
    }

    @Test
    void thinkingBlocksAreCleanedToo() {
        var original = assistant(List.of(new ContentBlock.ThinkingContent(CANONICAL, null, false)),
            StopReason.STOP);

        var recovered = (Message.AssistantMessage) DsmlToolCallRecovery.recover(original);

        assertThat(recovered.stopReason()).isEqualTo(StopReason.TOOL_USE);
        assertThat(recovered.content()).noneMatch(block ->
            block instanceof ContentBlock.ThinkingContent thinking
                && thinking.text().contains("DSML"));
    }

    @Test
    void messagesWithoutDsmlKeepTheirIdentity() {
        var original = assistant(List.of(new ContentBlock.TextContent("plain")), StopReason.STOP);

        assertThat(DsmlToolCallRecovery.recover(original)).isSameAs(original);
    }

    private static Message.AssistantMessage assistant(List<ContentBlock> content,
                                                      StopReason stopReason) {
        return new Message.AssistantMessage(content, stopReason, null);
    }
}
