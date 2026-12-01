package com.pijava.ai.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionContentPart;
import com.openai.models.chat.completions.ChatCompletionContentPartImage;
import com.openai.models.chat.completions.ChatCompletionContentPartText;
import com.openai.models.chat.completions.ChatCompletionCreateParams;

import com.pijava.ai.AbortSignal;
import com.pijava.ai.Usage;
import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.ImageApi;
import com.pijava.ai.api.ImageRequest;
import com.pijava.ai.api.ImageResult;
import com.pijava.ai.api.ImageStopReason;
import com.pijava.ai.api.ImagesOptions;
import com.pijava.ai.http.ProviderRetry;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.utils.SanitizeUnicode;

/**
 * OpenRouter 图片生成适配器（P6-28）—— 对齐 pi {@code openrouter-images.ts}：
 * chat completions + {@code modalities: ["image","text"]} 返回图片，图片在响应
 * {@code message.images}（OpenRouter 扩展，落在 additionalProperties）里以
 * data URI 给出。
 */
public final class OpenRouterImagesApi implements ImageApi {

    private static final Pattern DATA_URL = Pattern.compile("^data:([^;]+);base64,(.+)$");

    private final OpenAIClient client;
    private final String apiKey;

    /** @param options       API options（apiKey 或 {@code OPENROUTER_API_KEY}）
     *  @param apiKeyEnvVar  环境变量名（通常 "OPENROUTER_API_KEY"） */
    public OpenRouterImagesApi(ApiOptions options, String apiKeyEnvVar) {
        this.apiKey = resolveApiKey(options, apiKeyEnvVar);
        var baseUrl = options.baseUrl() != null && !options.baseUrl().isBlank()
            ? options.baseUrl() : "https://openrouter.ai/api/v1";
        // A-14（G1）：SDK 内置重试关到 0，初始请求由 ProviderRetry 独占。
        // docs/14 B266：pi openrouter-images.ts:125-132 的
        // providerHeadersToRecord(identity, model.headers, optionsHeaders) 同序。
        var clientBuilder = OpenAIOkHttpClient.builder()
            .apiKey(apiKey).baseUrl(baseUrl).maxRetries(0);
        AbstractChatApi.putRequestHeaders(options, clientBuilder::putHeader);
        this.client = clientBuilder.build();
        this.providerRetry = ProviderRetry.optionsOf(options);
    }

    /** A-14：构造期选项（调用期未再传 options 时使用）。 */
    private final ProviderRetry.Options providerRetry;

    @Override
    public ImageResult generate(ImageRequest request, ApiOptions options) {
        long timestamp = System.currentTimeMillis();
        try {
            var params = buildParams(request, ImagesOptions.from(options));
            // A-14：非流式同样只包初始请求获取；调用期 options 优先于构造期。
            var retryOptions = options != null
                ? ProviderRetry.optionsOf(options) : providerRetry;
            var response = ProviderRetry.retry(
                () -> client.chat().completions().create(params),
                ProviderRetry::ofOpenAi, retryOptions);
            var output = new ArrayList<ContentBlock>();
            if (!response.choices().isEmpty()) {
                var message = response.choices().get(0).message();
                message.content().ifPresent(text -> {
                    if (!text.isEmpty()) {
                        output.add(new ContentBlock.TextContent(text));
                    }
                });
                output.addAll(parseImages(
                    message._additionalProperties().get("images")));
            }
            return new ImageResult(request.model().provider(), request.model().modelName(),
                output, ImageStopReason.STOP, null, timestamp, response.id(),
                usageOf(response));
        } catch (Exception e) {
            var aborted = options != null && isAborted(options);
            // pi openrouter-images.ts:113-115 同样过 normalize/format（无 metadata 追加）。
            String message =
                com.pijava.ai.utils.ProviderErrors.format(
                    com.pijava.ai.utils.ProviderErrors.fromOpenAi(e));
            return new ImageResult(request.model().provider(), request.model().modelName(),
                List.of(),
                aborted ? ImageStopReason.ABORTED : ImageStopReason.ERROR,
                message, timestamp);
        }
    }

    /** 构建 chat completions 请求（无尺寸选项；既有测试入口）。 */
    ChatCompletionCreateParams buildParams(ImageRequest request) {
        return buildParams(request, ImagesOptions.empty());
    }

    /**
     * 构建 chat completions 请求：user 消息 content parts + modalities +
     * 可选的 {@code image_config}（pi {@code openrouter-images.ts:209-232}）。
     */
    ChatCompletionCreateParams buildParams(ImageRequest request, ImagesOptions options) {
        var content = request.input().stream()
            .map(this::toContentPart)
            .toList();
        var builder = ChatCompletionCreateParams.builder()
            .model(request.model().modelName())
            .addUserMessageOfArrayOfContentParts(content)
            .modalities(List.of(
                ChatCompletionCreateParams.Modality.Companion.of("image"),
                ChatCompletionCreateParams.Modality.TEXT));
        var imageConfig = new java.util.LinkedHashMap<String, Object>();
        if (options != null && options.aspectRatio() != null) {
            imageConfig.put("aspect_ratio", options.aspectRatio());
        }
        if (options != null && options.size() != null) {
            imageConfig.put("image_size", options.size());
        }
        if (!imageConfig.isEmpty()) {
            builder.putAdditionalBodyProperty("image_config", JsonValue.from(imageConfig));
        }
        return builder.build();
    }

    /**
     * OpenRouter 图片用量（pi {@code parseUsage}）：input 扣除缓存读写，
     * {@code image_tokens} 缺席时 {@code imageOutput} 保持 {@code null}。
     */
    static Usage usageOf(ChatCompletion response) {
        return response.usage().map(OpenRouterImagesApi::usageOf).orElse(null);
    }

    static Usage usageOf(com.openai.models.completions.CompletionUsage raw) {
        double promptTokens = raw.promptTokens();
        double reportedCached = raw.promptTokensDetails()
            .flatMap(details -> details.cachedTokens()).orElse(0L);
        double cacheWrite = additionalNumber(raw.promptTokensDetails().orElse(null),
            "cache_write_tokens");
        double cacheRead = cacheWrite > 0
            ? Math.max(0, reportedCached - cacheWrite) : reportedCached;
        double input = Math.max(0, promptTokens - cacheRead - cacheWrite);
        double output = raw.completionTokens();
        Double reasoning = raw.completionTokensDetails()
            .flatMap(details -> details.reasoningTokens())
            .map(Long::doubleValue).orElse(null);
        Double imageOutput = additionalNullableNumber(
            raw.completionTokensDetails().orElse(null), "image_tokens");
        return new Usage(input, output, cacheRead, cacheWrite, null, reasoning,
            imageOutput, input + output + cacheRead + cacheWrite, Usage.Cost.zero());
    }

    private static double additionalNumber(Object details, String key) {
        Double value = additionalNullableNumber(details, key);
        return value == null ? 0 : value;
    }

    private static Double additionalNullableNumber(Object details, String key) {
        if (details == null) {
            return null;
        }
        JsonValue raw;
        if (details instanceof com.openai.models.completions.CompletionUsage.PromptTokensDetails p) {
            raw = p._additionalProperties().get(key);
        } else if (details instanceof com.openai.models.completions.CompletionUsage.CompletionTokensDetails c) {
            raw = c._additionalProperties().get(key);
        } else {
            return null;
        }
        if (raw == null) {
            return null;
        }
        JsonNode node = raw.convert(JsonNode.class);
        return node != null && node.isNumber() && node.asDouble() >= 0
            ? node.asDouble() : null;
    }

    /** ContentBlock → ChatCompletionContentPart（text / image_url data URI）。 */
    private ChatCompletionContentPart toContentPart(ContentBlock block) {
        if (block instanceof ContentBlock.TextContent t) {
            // pi openrouter-images.ts:141 —— prompt 文本项净化（图片项不净化，pi 侧同理）。
            return ChatCompletionContentPart.ofText(
                ChatCompletionContentPartText.builder()
                    .text(SanitizeUnicode.surrogates(t.text())).build());
        }
        if (block instanceof ContentBlock.ImageContent img) {
            var url = "data:" + img.mediaType() + ";base64," + img.data();
            return ChatCompletionContentPart.ofImageUrl(
                ChatCompletionContentPartImage.builder()
                    .imageUrl(ChatCompletionContentPartImage.ImageUrl.builder().url(url).build())
                    .build());
        }
        throw new IllegalArgumentException(
            "Unsupported image input block: " + block);
    }

    /** 解析 {@code message.images}：[{image_url:{url:"data:...;base64,..."}}] → ImageContent
     *  （包私有供测试）。 */
    static List<ContentBlock> parseImages(JsonValue images) {
        if (images == null) {
            return List.of();
        }
        var out = new ArrayList<ContentBlock>();
        try {
            List<Map<String, Object>> items = images.convert(
                new TypeReference<List<Map<String, Object>>>() { });
            if (items != null) {
                for (var item : items) {
                    Object raw = item.get("image_url");
                    String url;
                    if (raw instanceof String s) {
                        url = s;
                    } else if (raw instanceof Map<?, ?> m && m.get("url") instanceof String s2) {
                        url = s2;
                    } else {
                        continue;
                    }
                    if (!url.startsWith("data:")) {
                        continue;
                    }
                    var m = DATA_URL.matcher(url);
                    if (m.matches()) {
                        out.add(new ContentBlock.ImageContent(m.group(1), m.group(2)));
                    }
                }
            }
        } catch (Exception e) {
            // 畸形 images 字段忽略
        }
        return out;
    }

    private static boolean isAborted(ApiOptions options) {
        return options.extra().get("signal") instanceof AbortSignal signal
            && signal.isAborted();
    }

    /** 解析 API key：优先 options.apiKey，否则回落环境变量（同 AbstractChatApi）。 */
    private static String resolveApiKey(ApiOptions options, String envVar) {
        if (options.apiKey() != null && !options.apiKey().isBlank()) {
            return options.apiKey();
        }
        if (envVar != null && !envVar.isBlank()) {
            var env = com.pijava.ai.utils.ProviderEnv.value(envVar, options.env());
            if (env != null && !env.isBlank()) {
                return env;
            }
        }
        throw new IllegalStateException(
            "No API key. Set " + envVar + " or pass apiKey.");
    }
}
