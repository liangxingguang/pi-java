package com.pijava.ai.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.pijava.ai.Usage;
import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.stream.StreamEvent;

import org.junit.jupiter.api.Test;

/**
 * B302：pi {@code openai-reasoning-replay-e2e.test.ts} 的离线线格对照。
 *
 * <p>真 e2e 依赖真凭证与 GPT-6.2 的 {@code prefix_mismatch} 行为；本测试用两段 SSE
 * 桩响应覆盖同一可观察语义：编辑前序 toolResult 后，后续 reasoning 的移除项必须按
 * 原回放顺序落成精确诊断列表，噪声项不得混入。</p>
 */
class ResponsesReasoningReplayWireTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> IDS = List.of("rs_1", "rs_2", "rs_3");

    @Test
    void editedToolResultReportsOnlyFollowingReasoningRemovals() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(sseResponse(firstTurnSse()))
                  .enqueue(sseResponse(secondTurnSse()));

            var api = new OpenAIResponsesApi(
                new ApiOptions(server.baseUrl(), "test-key", Duration.ofSeconds(5), 0, Map.of()),
                "OPENAI_API_KEY");
            var model = com.pijava.ai.catalog.ModelInfo.minimal(ModelId.of("openai", "gpt-4o"));
            var capturedIds = reasoningIds(done(collect(api, new StreamRequest(model, null,
                List.of(user("lookup 42")), List.of(), -1, -1))).partial().content());

            assertThat(capturedIds).containsExactlyElementsOf(IDS);

            var thinking = new ArrayList<ContentBlock>();
            for (var id : capturedIds) {
                thinking.add(new ContentBlock.ThinkingContent("hmm-" + id, reasoningSignature(id)));
            }
            var history = List.<Message>of(
                user("lookup 42"),
                new Message.AssistantMessage(
                    List.copyOf(thinking), StopReason.TOOL_USE, null,
                    "openai-responses", "openai", "gpt-4o", zeroUsage(),
                    Instant.EPOCH, null, null),
                toolResult("call_1", "7907"),
                user("Say ok."));

            var secondDone = done(collect(api, new StreamRequest(model, null, history,
                List.of(), -1, -1)));
            var replayBody = server.bodies().get(1);

            assertThat(replayBody).as("编辑后的 toolResult 必须真的发到线格上").contains("7907");
            for (var id : IDS) {
                assertThat(replayBody).as("reasoning id %s 必须按签名回放", id)
                    .contains("\"id\":\"" + id + "\"");
            }

            var diagnostics = secondDone.partial().diagnostics();
            assertThat(diagnostics).hasSize(1);
            var diagnostic = diagnostics.get(0);
            assertThat(diagnostic.type()).isEqualTo("openai_input_transformations");
            var transformations = diagnostic.details().get("transformations");
            assertThat(transformations).hasSize(IDS.size());
            for (int i = 0; i < IDS.size(); i++) {
                var item = transformations.path(i);
                assertThat(item.path("type").asText()).isEqualTo("reasoning");
                assertThat(item.path("id").asText()).isEqualTo(IDS.get(i));
                assertThat(item.path("action").asText()).isEqualTo("removed");
                assertThat(item.path("reason").asText()).isEqualTo("prefix_mismatch");
            }
        }
    }

    // ── 夹具 ────────────────────────────────────────────────────────────

    private static List<StreamEvent> collect(OpenAIResponsesApi api, StreamRequest request)
            throws Exception {
        var events = new ArrayList<StreamEvent>();
        try (var iterator = api.streamBlocking(request, ApiOptions.defaults())) {
            while (iterator.hasNext()) {
                events.add(iterator.next());
            }
        }
        return List.copyOf(events);
    }

    private static StreamEvent.StreamDone done(List<StreamEvent> events) {
        return events.stream()
            .filter(StreamEvent.StreamDone.class::isInstance)
            .map(StreamEvent.StreamDone.class::cast)
            .reduce((a, b) -> b)
            .orElseThrow(() -> new AssertionError("流里没有 StreamDone：" + events));
    }

    private static List<String> reasoningIds(List<ContentBlock> content) throws Exception {
        var ids = new ArrayList<String>();
        for (var block : content) {
            if (block instanceof ContentBlock.ThinkingContent thinking) {
                ids.add(MAPPER.readTree(thinking.signature()).path("id").asText());
            }
        }
        return ids;
    }

    private static Message.UserMessage user(String text) {
        return new Message.UserMessage(List.of(new ContentBlock.TextContent(text)));
    }

    private static Message.ToolResultMessage toolResult(String callId, String text) {
        return new Message.ToolResultMessage(callId, "lookup",
            List.of(new ContentBlock.TextContent(text)), Map.of(), zeroUsage(),
            List.of(), false, null);
    }

    private static Usage zeroUsage() {
        return new Usage(0, 0, 0, 0, null, null, 0, Usage.Cost.zero());
    }

    private static String reasoningSignature(String id) {
        return "{\"id\":\"" + id + "\",\"type\":\"reasoning\","
            + "\"summary\":[{\"type\":\"summary_text\",\"text\":\"hmm\"}]}";
    }

    private static String reasoningItem(String id) {
        return "{\"id\":\"" + id + "\",\"type\":\"reasoning\",\"status\":\"completed\","
            + "\"summary\":[{\"type\":\"summary_text\",\"text\":\"hmm\"}],"
            + "\"encrypted_content\":\"ENC-" + id + "\"}";
    }

    private static String firstTurnSse() {
        var events = new StringBuilder(event("{\"type\":\"response.created\",\"response\":{\"id\":\"resp_1\","
            + "\"status\":\"in_progress\",\"model\":\"gpt-4o\",\"output\":[],"
            + "\"parallel_tool_calls\":true,\"tools\":[],\"usage\":null}}"));
        for (var id : IDS) {
            events.append(event("{\"type\":\"response.output_item.added\",\"output_index\":0,"
                + "\"item\":{\"id\":\"" + id + "\",\"type\":\"reasoning\","
                + "\"status\":\"in_progress\",\"summary\":[],\"content\":[]}}"));
            events.append(event("{\"type\":\"response.reasoning_summary_text.delta\",\"item_id\":\"" + id + "\","
                + "\"output_index\":0,\"delta\":\"hmm\"}"));
            events.append(event("{\"type\":\"response.output_item.done\",\"output_index\":0,"
                + "\"item\":" + reasoningItem(id) + "}"));
        }
        var output = new StringBuilder();
        for (int i = 0; i < IDS.size(); i++) {
            if (i > 0) {
                output.append(',');
            }
            output.append(reasoningItem(IDS.get(i)));
        }
        events.append(event("{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_1\","
            + "\"status\":\"completed\",\"model\":\"gpt-4o\",\"output\":[" + output + "],"
            + "\"parallel_tool_calls\":true,\"tools\":[],"
            + "\"usage\":{\"input_tokens\":1,\"output_tokens\":1,\"total_tokens\":2,"
            + "\"input_tokens_details\":{\"cached_tokens\":0},"
            + "\"output_tokens_details\":{\"reasoning_tokens\":0}}}}"));
        return events.append("data: [DONE]\n\n").toString();
    }

    private static String secondTurnSse() {
        var transformations = new StringBuilder("[");
        for (int i = 0; i < IDS.size(); i++) {
            if (i > 0) {
                transformations.append(',');
            }
            transformations.append("{\"type\":\"reasoning\",\"id\":\"").append(IDS.get(i))
                .append("\",\"action\":\"removed\",\"reason\":\"prefix_mismatch\"}");
        }
        transformations.append(",{\"type\":\"reasoning\",\"id\":\"rs_9\","
            + "\"action\":\"removed\",\"reason\":\"turn_boundary\"},"
            + "{\"type\":\"message\",\"id\":\"m_1\",\"action\":\"removed\","
            + "\"reason\":\"prefix_mismatch\"}]");

        return event("{\"type\":\"response.created\",\"response\":{\"id\":\"resp_2\","
            + "\"status\":\"in_progress\",\"model\":\"gpt-4o\",\"output\":[],"
            + "\"parallel_tool_calls\":true,\"tools\":[],\"usage\":null}}")
            + event("{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_2\","
            + "\"status\":\"completed\",\"model\":\"gpt-4o\",\"output\":[],"
            + "\"parallel_tool_calls\":true,\"tools\":[],"
            + "\"input_transformations\":" + transformations + "}}")
            + "data: [DONE]\n\n";
    }

    private static String event(String json) {
        return "data: " + json + "\n\n";
    }

    private static RecordingHttpServer.Response sseResponse(String body) {
        return new RecordingHttpServer.Response(200,
            Map.of("Content-Type", "text/event-stream"),
            body.getBytes(StandardCharsets.UTF_8));
    }
}
