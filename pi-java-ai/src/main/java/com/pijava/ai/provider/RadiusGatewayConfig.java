package com.pijava.ai.provider;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.ai.catalog.ModelCompat;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.thinking.ModelThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevelMap;

/**
 * Validated Radius /v1/config response mapped to provider models
 * （pi {@code radius-config.ts} {@code RadiusGatewayConfig}）。
 *
 * <p>{@code images} 对应 pi 的可选 {@code images?: RadiusGatewayImageModel[]}
 * （{@code type:"image"}，api {@code "pi-image"}）；非法条目逐条过滤。</p>
 */
public record RadiusGatewayConfig(String baseUrl, List<ModelInfo> models,
                                  List<ModelInfo> imageModels) {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Defensively copy the model lists. */
    public RadiusGatewayConfig {
        models = List.copyOf(models);
        imageModels = List.copyOf(imageModels);
    }

    /** 旧形状（无图片目录）。 */
    public RadiusGatewayConfig(String baseUrl, List<ModelInfo> models) {
        this(baseUrl, models, List.of());
    }

    /** Parse and validate a gateway response; invalid models are filtered individually. */
    public static RadiusGatewayConfig parse(String providerId, String json) throws IOException {
        JsonNode root = JSON.readTree(json);
        try {
            return fromNode(providerId, root);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid Radius config", e);
        }
    }

    /** 一个节点是否具备 Radius 配置的最小形状（{@code baseUrl} 文本 ＋ {@code models} 数组）。 */
    public static boolean isValidConfigNode(JsonNode root) {
        return root != null && root.isObject() && root.path("baseUrl").isTextual()
            && root.path("models").isArray();
    }

    /**
     * 从已解析的节点构建配置（/v1/config 与 legacy {@code gatewayConfig} 共用）；
     * 非法模型逐条过滤。
     *
     * @throws IllegalArgumentException 节点不是合法配置形状
     */
    public static RadiusGatewayConfig fromNode(String providerId, JsonNode root) {
        if (!isValidConfigNode(root)) {
            throw new IllegalArgumentException("Invalid Radius config");
        }
        var baseUrl = root.path("baseUrl").textValue();
        var models = new ArrayList<ModelInfo>();
        for (var node : root.path("models")) {
            if (validModel(node)) {
                models.add(toModel(providerId, baseUrl, node));
            }
        }
        var imageModels = new ArrayList<ModelInfo>();
        var images = root.path("images");
        if (images.isArray()) {
            for (var node : images) {
                if (validImageModel(node)) {
                    imageModels.add(toImageModel(providerId, baseUrl, node));
                }
            }
        }
        return new RadiusGatewayConfig(baseUrl, models, imageModels);
    }

    /** pi {@code isRadiusGatewayImageModel}：id/name 文本、input/output 数组且 output 含 image、cost 对象。 */
    private static boolean validImageModel(JsonNode model) {
        if (model == null || !model.isObject()) {
            return false;
        }
        var output = model.path("output");
        return model.path("id").isTextual()
            && model.path("name").isTextual()
            && model.path("input").isArray()
            && output.isArray()
            && containsImage(output)
            && model.path("cost").isObject()
            && !model.path("cost").isArray();
    }

    private static boolean containsImage(JsonNode modalities) {
        for (var value : modalities) {
            if ("image".equals(value.textValue())) {
                return true;
            }
        }
        return false;
    }

    /**
     * pi {@code getRadiusImageModelsFromConfig}：图片模型只有图片输出能力
     * （输入含 image 时再加 {@code IMAGE_INPUT}），没有 contextWindow/maxTokens；
     * api 与内置图片目录同口径留空（图片面按 provider 分发）。
     */
    private static ModelInfo toImageModel(String providerId, String baseUrl, JsonNode node) {
        var capabilities = new java.util.LinkedHashSet<ModelCapability>();
        capabilities.add(ModelCapability.IMAGE_OUTPUT);
        if (containsImage(node.path("input"))) {
            capabilities.add(ModelCapability.IMAGE_INPUT);
        }
        var cost = node.path("cost");
        var pricing = new PricingInfo(cost.path("input").asDouble(-1),
            cost.path("output").asDouble(-1), cost.path("cacheRead").asDouble(-1),
            cost.path("cacheWrite").asDouble(-1), cost.path("imageOutput").asDouble(-1),
            List.of());
        return new ModelInfo(
            ModelId.of(providerId, node.path("id").textValue()),
            node.path("name").textValue(), capabilities, 0, 0, false,
            pricing, ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE,
            null, baseUrl);
    }

    private static boolean validModel(JsonNode model) {
        return model != null && model.isObject()
            && model.path("id").isTextual()
            && model.path("name").isTextual()
            && model.path("reasoning").isBoolean()
            && model.path("input").isArray()
            && model.path("cost").isObject()
            && model.path("contextWindow").isNumber()
            && model.path("maxTokens").isNumber();
    }

    private static ModelInfo toModel(String providerId, String baseUrl, JsonNode node) {
        var capabilities = new java.util.LinkedHashSet<ModelCapability>();
        capabilities.add(ModelCapability.TEXT);
        capabilities.add(ModelCapability.TOOL_USE);
        capabilities.add(ModelCapability.STREAMING);
        if (node.path("reasoning").booleanValue()) {
            capabilities.add(ModelCapability.THINKING);
        }
        for (var input : node.path("input")) {
            if ("image".equals(input.textValue())) {
                capabilities.add(ModelCapability.IMAGE_INPUT);
            }
        }
        var cost = node.path("cost");
        var pricing = new PricingInfo(cost.path("input").asDouble(-1), cost.path("output").asDouble(-1),
            cost.path("cacheRead").asDouble(-1), cost.path("cacheWrite").asDouble(-1), List.of());
        return new ModelInfo(
            ModelId.of(providerId, node.path("id").textValue()),
            node.path("name").textValue(), capabilities,
            node.path("contextWindow").asInt(), node.path("maxTokens").asInt(), false,
            pricing, thinkingMap(node.path("thinkingLevelMap")), Map.of(), Map.of(), ModelCompat.NONE,
            "pi-messages", baseUrl);
    }

    private static ThinkingLevelMap thinkingMap(JsonNode node) {
        if (!node.isObject()) {
            return ThinkingLevelMap.empty();
        }
        Map<ModelThinkingLevel, Optional<String>> entries = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> ModelThinkingLevel.parse(entry.getKey())
            .ifPresent(level -> entries.put(level,
                entry.getValue().isTextual() ? Optional.of(entry.getValue().textValue()) : Optional.empty())));
        return ThinkingLevelMap.of(entries);
    }
}
