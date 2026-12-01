package com.pijava.ai.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.ImageRequest;
import com.pijava.ai.api.ImageStopReason;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.model.ModelId;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;

/** B307：pi-image wire（POST /image、options、output/usage/responseId、错误信封）。 */
class PiImageApiTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static ApiOptions options(String baseUrl) {
        return new ApiOptions(baseUrl, "test-key", Duration.ofSeconds(5), 0, Map.of());
    }

    @Test
    void postsImageRequestAndParsesOutputUsageAndResponseId() throws Exception {
        var seenPath = new AtomicReference<String>();
        var seenAuth = new AtomicReference<String>();
        var seenBody = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/image", exchange -> {
            seenPath.set(exchange.getRequestURI().getPath());
            seenAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8));
            var body = ("{\"output\":[{\"type\":\"text\",\"text\":\"done\"},"
                + "{\"type\":\"image\",\"data\":\"QUJD\",\"mimeType\":\"image/png\"}],"
                + "\"usage\":{\"input\":10,\"output\":5,\"cacheRead\":2,\"cacheWrite\":1,"
                + "\"totalTokens\":18,\"reasoning\":1,\"imageOutput\":4},"
                + "\"responseId\":\"resp-1\"}")
                .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            var extra = new java.util.LinkedHashMap<String, Object>();
            extra.put("aspectRatio", "16:9");
            extra.put("size", "2K");
            var options = new ApiOptions(
                "http://localhost:" + server.getAddress().getPort() + "/v1",
                "test-key", Duration.ofSeconds(5), 0, extra);
            var api = new PiImageApi(options, "RADIUS_API_KEY");
            var result = api.generate(new ImageRequest(
                ModelId.of("radius", "image-model"),
                List.of(new ContentBlock.TextContent("draw a panda"))), options);

            assertThat(result.stopReason()).isEqualTo(ImageStopReason.STOP);
            assertThat(result.responseId()).isEqualTo("resp-1");
            assertThat(result.output()).containsExactly(
                new ContentBlock.TextContent("done"),
                new ContentBlock.ImageContent("image/png", "QUJD"));
            assertThat(result.usage()).isNotNull();
            assertThat(result.usage().input()).isEqualTo(10);
            assertThat(result.usage().imageOutput()).isEqualTo(4);

            assertThat(seenPath.get()).isEqualTo("/v1/image");
            assertThat(seenAuth.get()).isEqualTo("Bearer test-key");
            var body = JSON.readTree(seenBody.get());
            assertThat(body.path("model").asText()).isEqualTo("image-model");
            assertThat(body.path("context").path("input").get(0).path("type").asText())
                .isEqualTo("text");
            assertThat(body.path("options").path("aspectRatio").asText()).isEqualTo("16:9");
            assertThat(body.path("options").path("size").asText()).isEqualTo("2K");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void omitsOptionsWhenUnset() {
        var request = new ImageRequest(ModelId.of("radius", "image-model"),
            List.of(new ContentBlock.TextContent("draw")));
        var body = new PiImageApi(options("http://localhost:1/v1"), "KEY")
            .buildBody(request, options("http://localhost:1/v1"));
        assertThat(body).doesNotContainKey("options");
    }

    @Test
    void formatsProviderErrorEnvelope() throws Exception {
        var server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/image", exchange -> {
            var body = "{\"error\":{\"message\":\"bad request\",\"code\":\"invalid\"}}"
                .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            var options = new ApiOptions(
                "http://localhost:" + server.getAddress().getPort() + "/v1",
                "test-key", Duration.ofSeconds(5), 0, Map.of());
            var result = new PiImageApi(options, "KEY").generate(new ImageRequest(
                ModelId.of("radius", "image-model"),
                List.of(new ContentBlock.TextContent("draw"))), options);
            assertThat(result.stopReason()).isEqualTo(ImageStopReason.ERROR);
            assertThat(result.errorMessage()).contains("bad request");
        } finally {
            server.stop(0);
        }
    }
}
