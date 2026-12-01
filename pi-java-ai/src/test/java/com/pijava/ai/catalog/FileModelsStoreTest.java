package com.pijava.ai.catalog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P6-8: FileModelsStore — 读写删 round-trip、ETag 含引号原样存储。
 */
class FileModelsStoreTest {

    @TempDir
    Path tmp;

    private static final ModelInfo MODEL = new ModelInfo(
        ModelId.of("anthropic", "claude-fable-5"),
        "Claude Fable 5",
        Set.of(ModelCapability.TEXT, ModelCapability.THINKING),
        200_000, 64_000, false,
        new PricingInfo(5.0, 15.0));

    @Test
    void writeReadRoundTripsModelInfo() {
        var store = new FileModelsStore(tmp);
        store.write("anthropic", new ModelsStoreEntry(
            List.of(MODEL), Instant.parse("2026-08-19T00:00:00Z"),
            Instant.parse("2026-08-19T01:00:00Z"), "\"abc123\""));

        var entry = store.read("anthropic").orElseThrow();
        assertThat(entry.models()).hasSize(1);
        var model = entry.models().get(0);
        assertThat(model.id().provider()).isEqualTo("anthropic");
        assertThat(model.id().modelName()).isEqualTo("claude-fable-5");
        assertThat(model.displayName()).isEqualTo("Claude Fable 5");
        assertThat(model.capabilities()).contains(ModelCapability.THINKING);
        assertThat(model.maxInputTokens()).isEqualTo(200_000);
        assertThat(model.pricing().inputPrice()).isEqualTo(5.0);
        // ETag 原样存储（含引号）
        assertThat(entry.etag()).isEqualTo("\"abc123\"");
        assertThat(entry.lastModified()).isEqualTo(Instant.parse("2026-08-19T00:00:00Z"));
    }

    @Test
    void missingFileReturnsEmpty() {
        assertThat(new FileModelsStore(tmp).read("nope")).isEmpty();
    }

    /** B308：图片模型（IMAGE_OUTPUT + 图片单价）经文件持久化后仍可识别。 */
    @Test
    void imageModelSurvivesTheFileRoundTrip() {
        var imageModel = new ModelInfo(
            ModelId.of("radius", "image-model"), "Image",
            Set.of(ModelCapability.IMAGE_OUTPUT),
            0, 0, false,
            new PricingInfo(3.0, 15.0, 0, 0, 60.0, List.of()));
        var store = new FileModelsStore(tmp);
        store.write("radius", ModelsStoreEntry.of(List.of(imageModel)));

        var restored = store.read("radius").orElseThrow().models().get(0);
        assertThat(restored.capabilities()).containsExactly(ModelCapability.IMAGE_OUTPUT);
        assertThat(restored.pricing().imageOutputPrice()).isEqualTo(60.0);
    }

    @Test
    void deleteRemovesEntry() {
        var store = new FileModelsStore(tmp);
        store.write("p", ModelsStoreEntry.of(List.of(MODEL)));
        assertThat(store.read("p")).isPresent();
        store.delete("p");
        assertThat(store.read("p")).isEmpty();
    }

    @Test
    void twoProvidersShareOneStoreFile() throws java.io.IOException {
        var store = new FileModelsStore(tmp);
        store.write("anthropic", ModelsStoreEntry.of(List.of(MODEL)));
        store.write("openai", ModelsStoreEntry.of(List.of(MODEL)));

        // 单文件 models-store.json（不再是每 provider 一文件）。
        assertThat(tmp.resolve(FileModelsStore.FILE_NAME)).exists();
        assertThat(Files.list(tmp).filter(Files::isRegularFile).count())
            .as("catalog 目录下只有一个 models-store.json").isEqualTo(1L);
        assertThat(store.read("anthropic")).isPresent();
        assertThat(store.read("openai")).isPresent();
    }

    @Test
    void persistSurvivesNewInstance() {
        new FileModelsStore(tmp).write("q", ModelsStoreEntry.of(List.of(MODEL)));
        var fresh = new FileModelsStore(tmp).read("q").orElseThrow();
        assertThat(fresh.models()).hasSize(1);
    }

    /** pi {@code models-store.ts:120-146}：已中止的信号让读写删在入口失败且不落盘。 */
    @Test
    void abortedSignalFailsEveryOperationWithoutChangingTheStore() {
        var store = new FileModelsStore(tmp);
        store.write("p", ModelsStoreEntry.of(List.of(MODEL)));

        var signal = com.pijava.ai.AbortSignal.create();
        signal.abort();
        var options = new ModelsStoreOperationOptions(signal);

        assertThatThrownBy(() -> store.read("p", options))
            .isInstanceOf(com.pijava.ai.AbortedException.class);
        assertThatThrownBy(() -> store.write("q", ModelsStoreEntry.of(List.of(MODEL)), options))
            .isInstanceOf(com.pijava.ai.AbortedException.class);
        assertThatThrownBy(() -> store.delete("p", options))
            .isInstanceOf(com.pijava.ai.AbortedException.class);

        assertThat(store.read("p")).isPresent();
        assertThat(store.read("q")).isEmpty();
    }
}
