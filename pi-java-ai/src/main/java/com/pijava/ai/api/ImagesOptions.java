package com.pijava.ai.api;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request-level image generation options（pi {@code ImagesOptions}，
 * {@code types.ts}）——`aspectRatio`／`size` 原样发给 provider，支持值由模型决定。
 *
 * <p>pi-java 的图片车道签名保持 {@code generate(ImageRequest, ApiOptions)}，本记录是
 * {@link ApiOptions#extra()} 的类型化视图：键名与 pi 一致
 * （{@code aspectRatio}／{@code size}／{@code metadata}）。空白字符串视同缺席。</p>
 *
 * @param aspectRatio 宽高比（如 {@code "1:1"／"16:9"}），可为 {@code null}
 * @param size        分辨率档位（如 {@code "1K"／"2K"}），可为 {@code null}
 * @param metadata    随请求透传的元数据，可为 {@code null}
 */
public record ImagesOptions(String aspectRatio, String size, Map<String, Object> metadata) {

    /** Empty options —— pi 的 {@code options === undefined}。 */
    public static ImagesOptions empty() {
        return new ImagesOptions(null, null, null);
    }

    /** Convenience for {@code aspectRatio} + {@code size}. */
    public static ImagesOptions of(String aspectRatio, String size) {
        return new ImagesOptions(blankToNull(aspectRatio), blankToNull(size), null);
    }

    /** Defensively copies {@code metadata}（{@code null} 保持缺席）。 */
    public ImagesOptions {
        aspectRatio = blankToNull(aspectRatio);
        size = blankToNull(size);
        metadata = metadata == null ? null
            : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    /** Reads the typed options from {@link ApiOptions#extra()} (absent ⇒ empty). */
    public static ImagesOptions from(ApiOptions options) {
        if (options == null || options.extra() == null || options.extra().isEmpty()) {
            return empty();
        }
        var extra = options.extra();
        Object rawMetadata = extra.get("metadata");
        return new ImagesOptions(
            stringValue(extra.get("aspectRatio")),
            stringValue(extra.get("size")),
            rawMetadata instanceof Map<?, ?> map ? copyMetadata(map) : null);
    }

    /** Writes the non-null fields back to an {@code extra} map (for hosts/CLI). */
    public Map<String, Object> toExtra() {
        var extra = new LinkedHashMap<String, Object>();
        if (aspectRatio != null) {
            extra.put("aspectRatio", aspectRatio);
        }
        if (size != null) {
            extra.put("size", size);
        }
        if (metadata != null) {
            extra.put("metadata", metadata);
        }
        return extra;
    }

    private static Map<String, Object> copyMetadata(Map<?, ?> map) {
        var copy = new LinkedHashMap<String, Object>();
        map.forEach((key, value) -> {
            if (key != null) {
                copy.put(key.toString(), value);
            }
        });
        return copy;
    }

    private static String stringValue(Object value) {
        return value instanceof String text ? blankToNull(text) : null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
