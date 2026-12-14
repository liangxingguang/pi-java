package com.pijava.ai.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.stream.StreamEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A10（候选锚点 {@code fa1dfe547}）：streamed {@code reasoning_details} 的归一化与增量合并。 */
class A10ReasoningDetailsReanchorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void signatureOnlyTextDeltaIsNormalizedAndMerged() throws Exception {
        var first = json("{\"type\":\"reasoning.text\",\"text\":\"A\",\"index\":0,\"id\":\"r1\"}");
        var signatureOnly = json("{\"type\":\"reasoning.text\",\"signature\":\"sig\",\"index\":0}");

        var parsed = CompletionReasoningDetails.parseStreamed(signatureOnly);
        assertThat(parsed).isNotNull();
        assertThat(parsed.path("text").asText()).isEmpty();

        var details = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(details, first);
        CompletionReasoningDetails.append(details, parsed);

        assertThat(details).hasSize(1);
        assertThat(details.get(0).path("text").asText()).isEqualTo("A");
        assertThat(details.get(0).path("signature").asText()).isEqualTo("sig");
    }

    @Test
    void differentIndexTextDeltasStayDiscrete() throws Exception {
        var details = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"A\",\"index\":0}"));
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"B\",\"index\":1}"));

        assertThat(details).hasSize(2);
        assertThat(details.get(0).path("text").asText()).isEqualTo("A");
        assertThat(details.get(1).path("text").asText()).isEqualTo("B");

        // JS number 0 === 0.0，两端的 index 必须按数值比较而不是节点对象比较。
        var numericEquivalent = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(numericEquivalent,
            json("{\"type\":\"reasoning.text\",\"text\":\"A\",\"index\":0}"));
        CompletionReasoningDetails.append(numericEquivalent,
            json("{\"type\":\"reasoning.text\",\"text\":\"B\",\"index\":0.0}"));
        assertThat(numericEquivalent).hasSize(1);
        assertThat(numericEquivalent.get(0).path("text").asText()).isEqualTo("AB");
    }

    @Test
    void differentIndexSummaryDeltasStayDiscrete() throws Exception {
        var details = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.summary\",\"summary\":\"A\",\"index\":0}"));
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.summary\",\"summary\":\"B\",\"index\":1}"));

        assertThat(details).hasSize(2);
        assertThat(details.get(0).path("summary").asText()).isEqualTo("A");
        assertThat(details.get(1).path("summary").asText()).isEqualTo("B");
    }

    @Test
    void nullIdIsFilledFromLaterDelta() throws Exception {
        var details = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"A\",\"id\":null,\"index\":0}"));
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"B\",\"id\":\"r2\",\"index\":0}"));

        assertThat(details).hasSize(1);
        assertThat(details.get(0).path("id").asText()).isEqualTo("r2");
    }

    @Test
    void emptySignatureDoesNotReplaceExistingSignature() throws Exception {
        var details = new ArrayList<JsonNode>();
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"A\",\"signature\":\"sig1\",\"index\":0}"));
        CompletionReasoningDetails.append(details,
            json("{\"type\":\"reasoning.text\",\"text\":\"B\",\"signature\":\"\",\"index\":0}"));

        assertThat(details).hasSize(1);
        assertThat(details.get(0).path("text").asText()).isEqualTo("AB");
        assertThat(details.get(0).path("signature").asText()).isEqualTo("sig1");
    }

    @Test
    void streamPathAcceptsSignatureOnlyDelta() throws Exception {
        var events = collect(
            chunk("\"reasoning_details\":[{\"type\":\"reasoning.text\","
                + "\"text\":\"A\",\"index\":0}]"),
            chunk("\"reasoning_details\":[{\"type\":\"reasoning.text\","
                + "\"signature\":\"sig\",\"index\":0}]"),
            finishChunk());

        var done = last(events, StreamEvent.StreamDone.class);
        var block = (ContentBlock.ThinkingContent) done.partial().content().get(0);
        var stored = JSON.readTree(block.signature());

        assertThat(stored).hasSize(1);
        assertThat(stored.get(0).path("text").asText()).isEqualTo("A");
        assertThat(stored.get(0).path("signature").asText()).isEqualTo("sig");
    }

    private static JsonNode json(String raw) throws Exception {
        return JSON.readTree(raw);
    }

    private List<StreamEvent> collect(String... dataLines) throws Exception {
        String sse = String.join("", dataLines) + "data: [DONE]\n\n";
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] body = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        var api = new OpenAICompletionsApi(new ApiOptions(
            "http://localhost:" + server.getAddress().getPort() + "/v1",
            "test-key", Duration.ofSeconds(5), 0, Map.of()));
        var request = StreamRequest.of(ModelId.of("openrouter", "openrouter/auto"),
            List.of(new Message.UserMessage(List.of(new ContentBlock.TextContent("hi")))));

        var events = new CopyOnWriteArrayList<StreamEvent>();
        var finished = new CountDownLatch(1);
        api.stream(request, ApiOptions.defaults()).subscribe(new Flow.Subscriber<>() {
            @Override public void onSubscribe(Flow.Subscription s) {
                s.request(Long.MAX_VALUE);
            }
            @Override public void onNext(StreamEvent e) {
                events.add(e);
            }
            @Override public void onError(Throwable t) {
                finished.countDown();
            }
            @Override public void onComplete() {
                finished.countDown();
            }
        });
        assertThat(finished.await(10, TimeUnit.SECONDS)).as("流未在 10s 内结束").isTrue();
        return List.copyOf(events);
    }

    private static String chunk(String deltaFields) {
        return "data: {\"id\":\"chatcmpl-1\",\"choices\":[{\"index\":0,"
            + "\"delta\":{" + deltaFields + "}}]}\n\n";
    }

    private static String finishChunk() {
        return "data: {\"id\":\"chatcmpl-1\",\"choices\":[{\"index\":0,"
            + "\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n";
    }

    private static <T extends StreamEvent> T last(List<StreamEvent> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast)
            .reduce((a, b) -> b).orElseThrow();
    }
}
