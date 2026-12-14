package com.pijava.ai.protocol;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.api.ToolDefinition;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.catalog.ModelCompat;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.thinking.ModelThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevelMap;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A06（google-interactions 车道）的线格钉子，对齐 pi {@code api/google-interactions.ts}：
 * 请求体（store:false ＋ typed steps）、SSE step 事件 → pi 流事件、usage 映射、
 * 终态映射与 {@code :createPerUserQuota} 错误分类。观测面为真出站体（RecordingHttpServer）。
 */
class GoogleInteractionsWireTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final ToolDefinition TOOL = new ToolDefinition(
        "run", "Run a command", Map.of("type", "object",
            "properties", Map.of("command", Map.of("type", "string"))));

    /** Gemini 4 形状的档位表：off/minimal 不可用，xhigh 可用，max 无键（opt-in 不满足）。 */
    private static ThinkingLevelMap gemini4Levels() {
        return ThinkingLevelMap.of(Map.of(
            ModelThinkingLevel.off(), Optional.empty(),
            ModelThinkingLevel.of(new ThinkingLevel.Minimal()), Optional.empty(),
            ModelThinkingLevel.of(new ThinkingLevel.Low()), Optional.of("low"),
            ModelThinkingLevel.of(new ThinkingLevel.Medium()), Optional.of("medium"),
            ModelThinkingLevel.of(new ThinkingLevel.High()), Optional.of("high"),
            ModelThinkingLevel.of(new ThinkingLevel.XHigh()), Optional.of("xhigh")));
    }

    private static ModelInfo model(String baseUrl) {
        return new ModelInfo(
            ModelId.of("google-ai-ultra", "gemini-4-neon"), "Gemini 4 Neon",
            Set.of(ModelCapability.TEXT, ModelCapability.IMAGE_INPUT, ModelCapability.THINKING),
            1_000_000, 65_536, false, PricingInfo.UNKNOWN,
            gemini4Levels(), Map.of(), Map.of(), ModelCompat.NONE,
            "google-interactions", baseUrl);
    }

    private static StreamRequest request(ModelInfo model, List<Message> messages) {
        return new StreamRequest(model, null, messages, List.of(TOOL), -1, -1);
    }

    /** 抽干事件流，返回事件列表（异常照常落成 StreamError）。 */
    private static List<StreamEvent> drain(GoogleInteractionsApi api, StreamRequest request) {
        var events = new ArrayList<StreamEvent>();
        try (var iter = api.streamBlocking(request, ApiOptions.defaults())) {
            while (iter.hasNext() && events.size() < 500) {
                events.add(iter.next());
            }
        } catch (Exception ignored) {
            // 终局异常已以 StreamError 事件落地
        }
        return events;
    }

    private static Message.AssistantMessage assistant(List<ContentBlock> blocks) {
        // model 显式写在历史上：TransformMessages 只保留同一模型的签名 thought step。
        return new Message.AssistantMessage(
            blocks, null, null, "google-interactions", "google-ai-ultra", "gemini-4-neon",
            null, null, null, null, null, null, null, null, null);
    }

    // ── 请求体 ─────────────────────────────────────────────────────────

    @Test
    void requestPinsStoreFalseStreamTrueStepsToolsAndThinkingLevel() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"step.start","index":0,"step":{"type":"model_output"}}

                data: {"event_type":"step.delta","index":0,"delta":{"type":"text","text":"ok"}}

                data: {"event_type":"step.stop","index":0}

                data: {"event_type":"interaction.completed","interaction":{"id":"int_1","status":"completed","usage":{"total_input_tokens":100,"total_cached_tokens":20,"total_output_tokens":30,"total_thought_tokens":5,"total_tokens":135}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 0, Map.of()));
            var user = new Message.UserMessage(List.of(
                new ContentBlock.TextContent("hi"),
                new ContentBlock.ImageContent("image/png", "aGk=")));
            drain(api, request(model(server.baseUrl()), List.of(user)));

            var body = MAPPER.readTree(server.body());
            assertThat(body.path("model").asString()).isEqualTo("gemini-4-neon");
            assertThat(body.path("store").asBoolean()).isFalse();
            assertThat(body.path("stream").asBoolean()).isTrue();
            // 系统提示缺席 ⇒ 无 system_instruction；工具来自系统消息表（这里经 legacy 载体注入）。
            assertThat(body.path("system_instruction").isMissingNode()).isTrue();
            var tools = body.path("tools");
            assertThat(tools.get(0).path("type").asString()).isEqualTo("function");
            assertThat(tools.get(0).path("name").asString()).isEqualTo("run");
            assertThat(tools.get(0).path("parameters").path("type").asString()).isEqualTo("object");
            // reasoning 缺席 ⇒ 按 "off" 夹取 ⇒ Gemini 4 夹不掉 ⇒ thinking_level=LOW ＋ summaries。
            var config = body.path("generation_config");
            assertThat(config.path("thinking_level").asString()).isEqualTo("LOW");
            assertThat(config.path("thinking_summaries").asString()).isEqualTo("auto");
            var input = body.path("input");
            assertThat(input).hasSize(1);
            assertThat(input.get(0).path("type").asString()).isEqualTo("user_input");
            assertThat(input.get(0).path("content").get(0).path("type").asString()).isEqualTo("text");
            assertThat(input.get(0).path("content").get(0).path("text").asString()).isEqualTo("hi");
            assertThat(input.get(0).path("content").get(1).path("type").asString()).isEqualTo("image");
            assertThat(input.get(0).path("content").get(1).path("mime_type").asString()).isEqualTo("image/png");
            assertThat(input.get(0).path("content").get(1).path("data").asString()).isEqualTo("aGk=");
        }
    }

    @Test
    void assistantHistoryBecomesThoughtModelOutputAndFunctionSteps() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"step.start","index":0,"step":{"type":"model_output"}}

                data: {"event_type":"step.delta","index":0,"delta":{"type":"text","text":"done"}}

                data: {"event_type":"step.stop","index":0}

                data: {"event_type":"interaction.completed","interaction":{"id":"int_2","status":"completed","usage":{"total_input_tokens":10,"total_output_tokens":2,"total_tokens":12}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 0, Map.of()));
            var history = List.<Message>of(
                assistant(List.of(
                    new ContentBlock.ThinkingContent("pondering", "sig-1", false),
                    new ContentBlock.TextContent("half"),
                    new ContentBlock.TextContent("way"),
                    new ContentBlock.ToolUseContent("call-1", "run", Map.of("command", "ls")))),
                new Message.ToolResultMessage("call-1", "run",
                    List.of(new ContentBlock.TextContent("out")), false));
            drain(api, request(model(server.baseUrl()), history));

            var input = MAPPER.readTree(server.body()).path("input");
            // 同模型的带签名 thought 保留，工具调用前不再补 Google 哨兵。
            assertThat(input).hasSize(4);
            assertThat(input.get(0).path("type").asString()).isEqualTo("thought");
            assertThat(input.get(0).path("signature").asString()).isEqualTo("sig-1");
            assertThat(input.get(0).path("summary").get(0).path("text").asString()).isEqualTo("pondering");
            // 相邻文本并入同一个 model_output。
            assertThat(input.get(1).path("type").asString()).isEqualTo("model_output");
            assertThat(input.get(1).path("content").get(0).path("text").asString()).isEqualTo("half");
            assertThat(input.get(1).path("content").get(1).path("text").asString()).isEqualTo("way");
            assertThat(input.get(2).path("type").asString()).isEqualTo("function_call");
            assertThat(input.get(2).path("id").asString()).isEqualTo("call-1");
            assertThat(input.get(2).path("arguments").path("command").asString()).isEqualTo("ls");
            assertThat(input.get(3).path("type").asString()).isEqualTo("function_result");
            assertThat(input.get(3).path("call_id").asString()).isEqualTo("call-1");
            assertThat(input.get(3).path("name").asString()).isEqualTo("run");
            assertThat(input.get(3).path("result").asString()).isEqualTo("out");
            assertThat(input.get(3).has("is_error")).isFalse();
        }
    }

    // ── SSE → pi 事件 ────────────────────────────────────────────────

    @Test
    void sseStepsBecomeThinkingTextToolcallAndUsage() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"step.start","index":0,"step":{"type":"thought","signature":"s0"}}

                data: {"event_type":"step.delta","index":0,"delta":{"type":"thought_summary","content":{"type":"text","text":"thin"}}}

                data: {"event_type":"step.delta","index":0,"delta":{"type":"thought_signature","signature":"k"}}

                data: {"event_type":"step.stop","index":0}

                data: {"event_type":"step.start","index":1,"step":{"type":"model_output"}}

                data: {"event_type":"step.delta","index":1,"delta":{"type":"text","text":"he"}}

                data: {"event_type":"step.delta","index":1,"delta":{"type":"text","text":"llo"}}

                data: {"event_type":"step.stop","index":1}

                data: {"event_type":"step.start","index":2,"step":{"type":"function_call","id":"c1","name":"run"}}

                data: {"event_type":"step.delta","index":2,"delta":{"type":"arguments_delta","arguments":"{\\"cmd\\":"}}

                data: {"event_type":"step.delta","index":2,"delta":{"type":"arguments_delta","arguments":"\\"ls\\"}"}}

                data: {"event_type":"step.stop","index":2}

                data: {"event_type":"interaction.completed","interaction":{"id":"int_3","status":"completed","usage":{"total_input_tokens":100,"total_cached_tokens":20,"total_output_tokens":30,"total_thought_tokens":5,"total_tokens":135}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 0, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var done = events.stream()
                .filter(StreamEvent.StreamDone.class::isInstance)
                .map(StreamEvent.StreamDone.class::cast)
                .findFirst().orElseThrow();
            assertThat(done.reason()).isEqualTo(StopReason.STOP);
            var message = done.partial();
            assertThat(message.content()).hasSize(3);
            assertThat(message.content().get(0)).isInstanceOf(ContentBlock.ThinkingContent.class);
            var thinking = (ContentBlock.ThinkingContent) message.content().get(0);
            assertThat(thinking.text()).isEqualTo("thin");
            assertThat(thinking.signature()).isEqualTo("s0k");
            assertThat(message.content().get(1)).isInstanceOf(ContentBlock.TextContent.class);
            assertThat(((ContentBlock.TextContent) message.content().get(1)).text()).isEqualTo("hello");
            var toolCall = (ContentBlock.ToolUseContent) message.content().get(2);
            assertThat(toolCall.id()).isEqualTo("c1");
            assertThat(toolCall.name()).isEqualTo("run");
            assertThat(toolCall.arguments()).isEqualTo(Map.of("cmd", "ls"));
            // usage：input = total_input − cached；output = total_output ＋ thought。
            assertThat(message.usage()).isNotNull();
            assertThat(message.usage().usage().input()).isEqualTo(80);
            assertThat(message.usage().usage().output()).isEqualTo(35);
            assertThat(message.usage().usage().cacheRead()).isEqualTo(20);
            assertThat(message.responseId()).isEqualTo("int_3");
        }
    }

    @Test
    void requiresActionMapsToToolUseAndIncompleteToLength() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"interaction.completed","interaction":{"id":"int_4","status":"requires_action","usage":{"total_input_tokens":1,"total_output_tokens":1,"total_tokens":2}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"interaction.completed","interaction":{"id":"int_5","status":"incomplete","usage":{"total_input_tokens":1,"total_output_tokens":1,"total_tokens":2}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 0, Map.of()));
            var user = List.<Message>of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))));

            var first = drain(api, request(model(server.baseUrl()), user));
            assertThat(((StreamEvent.StreamDone) first.getLast()).reason()).isEqualTo(StopReason.TOOL_USE);

            var second = drain(api, request(model(server.baseUrl()), user));
            assertThat(((StreamEvent.StreamDone) second.getLast()).reason()).isEqualTo(StopReason.LENGTH);
        }
    }

    @Test
    void aStreamClosingBeforeInteractionCompletedIsAnInterruptedTurn() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"step.start","index":0,"step":{"type":"model_output"}}

                data: {"event_type":"step.delta","index":0,"delta":{"type":"text","text":"partial"}}

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 0, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var error = events.stream()
                .filter(StreamEvent.StreamError.class::isInstance)
                .map(StreamEvent.StreamError.class::cast)
                .findFirst().orElseThrow();
            assertThat(error.error()).hasMessage("Google stream ended before interaction.completed");
        }
    }

    // ── 凭证门与错误分类 ────────────────────────────────────────────────

    @Test
    void missingCredentialsAreALoudError() throws Exception {
        try (var server = new RecordingHttpServer()) {
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "", Duration.ofSeconds(5), 0, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var error = events.stream()
                .filter(StreamEvent.StreamError.class::isInstance)
                .map(StreamEvent.StreamError.class::cast)
                .findFirst().orElseThrow();
            assertThat(error.error()).hasMessage("No credentials for provider: google-ai-ultra");
            assertThat(server.requestCount()).isZero();
        }
    }

    @Test
    void monthlyAllowance429IsFinalAndAnnotated() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(429,
                Map.of("Retry-After", "86400"),
                """
                {"error":{"message":"You've reached your monthly Google AI Ultra allowance in third-party apps.","details":[{"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[{"quotaId":"GeneratePerUserQuotaPerMonth","quotaValue":"0"}]}]}}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 1, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var error = events.stream()
                .filter(StreamEvent.StreamError.class::isInstance)
                .map(StreamEvent.StreamError.class::cast)
                .findFirst().orElseThrow();
            assertThat(error.error().getMessage())
                .contains("429")
                .contains("You've reached your monthly Google AI Ultra allowance")
                .contains("Resets in 1d 0h")
                .contains("Learn more: https://ai.dev/connect");
            // 终态错误不重试：恰好一次请求。
            assertThat(server.requestCount()).isEqualTo(1);
        }
    }

    @Test
    void perMinute429GoesThroughTheSharedRetryRules() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(429,
                Map.of("Retry-After", "30"),
                """
                {"error":{"message":"Rate limit exceeded for model gemini-4-neon (limit: 100 requests per minute)"}}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            server.enqueue(new RecordingHttpServer.Response(200,
                Map.of("Content-Type", "text/event-stream"),
                """

                data: {"event_type":"interaction.completed","interaction":{"id":"int_6","status":"completed","usage":{"total_input_tokens":1,"total_output_tokens":1,"total_tokens":2}}}

                data: [DONE]

                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 1, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var done = events.stream()
                .filter(StreamEvent.StreamDone.class::isInstance)
                .map(StreamEvent.StreamDone.class::cast)
                .findFirst().orElseThrow();
            assertThat(done.reason()).isEqualTo(StopReason.STOP);
            assertThat(server.requestCount()).isEqualTo(2);
        }
    }

    @Test
    void aModelOutsideThePlanFailsAtOnceWithTheSwitchHint() throws Exception {
        try (var server = new RecordingHttpServer()) {
            server.enqueue(new RecordingHttpServer.Response(429, Map.of(),
                """
                {"error":{"message":"Rate limit exceeded (limit: 0 tokens per month)"}}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            var api = new GoogleInteractionsApi(
                new ApiOptions(server.baseUrl(), "test-token", Duration.ofSeconds(5), 1, Map.of()));
            var events = drain(api, request(model(server.baseUrl()),
                List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi"))))));

            var error = events.stream()
                .filter(StreamEvent.StreamError.class::isInstance)
                .map(StreamEvent.StreamError.class::cast)
                .findFirst().orElseThrow();
            assertThat(error.error().getMessage())
                .contains("gemini-4-neon is not available on the Google AI Ultra plan. Choose another model.");
            assertThat(server.requestCount()).isEqualTo(1);
        }
    }
}
