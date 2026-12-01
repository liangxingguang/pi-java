package com.pijava.ai.provider.builtin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.pijava.ai.auth.OAuthCredentialStore;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.catalog.ModelsPublication;
import com.pijava.ai.catalog.ModelsStoreEntry;
import com.pijava.ai.catalog.RefreshModelsContext;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.provider.RadiusGatewayClient;
import com.pijava.ai.provider.RadiusGatewayConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RadiusProviderTest {

    @TempDir
    Path tmp;

    @Test
    void refreshedEmptyCatalogReplacesInsteadOfUnion() {
        var rig = RadiusProviderTestRig.withCachedAndOnline(
            List.of(model("old")), List.of());
        var provider = rig.provider;
        provider.refreshModels(rig.offlineContext());
        assertThat(provider.getModels()).extracting(m -> m.id().modelName()).containsExactly("old");

        provider.refreshModels(rig.onlineContext());

        assertThat(provider.getModels()).isEmpty();
        assertThat(rig.persisted).isEmpty();
    }

    @Test
    void networkFailureKeepsRestoredCatalog() {
        var rig = RadiusProviderTestRig.withCachedAndOnline(List.of(model("cached")), List.of());
        rig.failure = new IOException("offline");
        var provider = rig.provider;
        provider.refreshModels(rig.offlineContext());

        assertThatThrownBy(() -> provider.refreshModels(rig.onlineContext()))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("offline");
        assertThat(provider.getModels()).extracting(m -> m.id().modelName()).containsExactly("cached");
    }

    @Test
    void defaultProviderStartsWithThePublicBaseline() {
        var provider = new RadiusProvider();

        assertThat(provider.getModels()).hasSize(39);
        assertThat(provider.providerConfig().apiKeyEnvVar()).isEqualTo("RADIUS_API_KEY");
        assertThat(provider.providerConfig().defaultBaseUrl()).isEqualTo(RadiusProvider.DEFAULT_GATEWAY);
    }

    @Test
    void importsTheLegacyGatewayConfigWhenNothingIsStored() {
        var rig = RadiusProviderTestRig.withStore(legacyStore("""
            {"radius":{"accessToken":"a","refreshToken":"r","expiresAtEpochSec":1800000000,
              "gatewayConfig":{"baseUrl":"https://legacy.radius.test/v1","models":[
                {"id":"legacy-model","name":"Legacy","reasoning":false,"input":["text"],
                 "cost":{"input":1,"output":2,"cacheRead":0,"cacheWrite":0},
                 "contextWindow":1000,"maxTokens":100}]}}}
            """));
        var provider = rig.provider;

        provider.refreshModels(rig.offlineWithoutStoredContext());

        assertThat(provider.getModels()).extracting(m -> m.id().modelName())
            .containsExactly("legacy-model");
        assertThat(rig.persisted).extracting(m -> m.id().modelName())
            .containsExactly("legacy-model");
    }

    @Test
    void storedCatalogWinsOverTheLegacyConfig() {
        var rig = RadiusProviderTestRig.withCachedStoreAndOnline(
            List.of(model("stored")), List.of(), legacyStore("""
                {"radius":{"accessToken":"a","refreshToken":"r","expiresAtEpochSec":1800000000,
                  "gatewayConfig":{"baseUrl":"https://legacy.radius.test/v1","models":[
                    {"id":"legacy-model","name":"Legacy","reasoning":false,"input":["text"],
                     "cost":{"input":1,"output":2,"cacheRead":0,"cacheWrite":0},
                     "contextWindow":1000,"maxTokens":100}]}}}
                """));
        var provider = rig.provider;

        provider.refreshModels(rig.offlineContext());

        assertThat(provider.getModels()).extracting(m -> m.id().modelName())
            .containsExactly("stored");
        assertThat(rig.persisted).isNull();
    }

    @Test
    void anApiKeyAccountHasNoLegacyGatewayConfig() {
        var rig = RadiusProviderTestRig.withStore(legacyStore("""
            {"radius":{"accessToken":"a","refreshToken":"r","expiresAtEpochSec":1800000000}}
            """));
        var provider = rig.provider;

        provider.refreshModels(rig.offlineWithoutStoredContext());

        assertThat(provider.getModels()).hasSize(39);
        assertThat(rig.persisted).isNull();
    }

    // ── B308：Radius 图片目录 ──────────────────────────────────────────

    @Test
    void networkCatalogExposesImageModelsSeparatelyFromChatModels() {
        var rig = RadiusProviderTestRig.withOnlineAndImages(
            List.of(model("chat-model")), List.of(imageModel("image-model")));
        var provider = rig.provider;

        provider.refreshModels(rig.offlineContext());
        provider.refreshModels(rig.onlineContext());

        assertThat(provider.getModels()).extracting(m -> m.id().modelName())
            .containsExactly("chat-model");
        assertThat(provider.getImageModels()).extracting(m -> m.id().modelName())
            .containsExactly("image-model");
        // 持久化目录同时含 chat 与 image（pi persist: getRadiusAllModelsFromConfig）。
        assertThat(rig.persisted).extracting(m -> m.id().modelName())
            .containsExactly("chat-model", "image-model");
    }

    @Test
    void storedCatalogRestoresImageModels() {
        var rig = RadiusProviderTestRig.withCachedAndOnline(
            List.of(model("chat-model"), imageModel("image-model")), List.of());
        var provider = rig.provider;

        provider.refreshModels(rig.offlineContext());

        assertThat(provider.getModels()).extracting(m -> m.id().modelName())
            .containsExactly("chat-model");
        assertThat(provider.getImageModels()).extracting(m -> m.id().modelName())
            .containsExactly("image-model");
    }

    @Test
    void imageGenerationUsesThePiImageProtocol() {
        var provider = RadiusProviderTestRig.withOnlineAndImages(
            List.of(), List.of(imageModel("image-model"))).provider;
        var options = new com.pijava.ai.api.ApiOptions(
            "", "key", java.time.Duration.ofSeconds(5), 0, java.util.Map.of());

        assertThat(provider.supportedApis())
            .contains(com.pijava.ai.api.ChatApi.class, com.pijava.ai.api.ImageApi.class);
        assertThat(provider.createApi(com.pijava.ai.api.ImageApi.class, options))
            .isInstanceOf(com.pijava.ai.protocol.PiImageApi.class);
    }

    @Test
    void defaultProviderHasNoImageBaseline() {
        // 分片 catalog/radius.json 只含 chat 条目；图片模型只来自 /v1/config#images。
        assertThat(new RadiusProvider().getImageModels()).isEmpty();
    }

    private OAuthCredentialStore legacyStore(String json) {
        try {
            var path = tmp.resolve("auth-oauth.json");
            Files.writeString(path, json);
            return new OAuthCredentialStore(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ModelInfo model(String id) {
        return ModelInfo.minimal(ModelId.of("radius", id));
    }

    private static ModelInfo imageModel(String id) {
        return new ModelInfo(
            ModelId.of("radius", id), id,
            java.util.Set.of(com.pijava.ai.model.ModelCapability.IMAGE_OUTPUT),
            0, 0, false, new com.pijava.ai.model.PricingInfo(1, 2, 0, 0, 60,
                java.util.List.of()));
    }

    /** Test-only fixture: production refreshModels runs against a fake gateway below it. */
    private static final class RadiusProviderTestRig {
        private final RadiusProvider provider;
        private final ModelsStoreEntry stored;
        private final RadiusGatewayConfig online;
        private List<ModelInfo> persisted;
        private IOException failure;

        private RadiusProviderTestRig(List<ModelInfo> cached, List<ModelInfo> onlineModels) {
            this(cached, onlineModels, null, "http://radius.test");
        }

        private RadiusProviderTestRig(List<ModelInfo> cached, List<ModelInfo> onlineModels,
                                      OAuthCredentialStore oauthStore) {
            this(cached, onlineModels, oauthStore, "http://radius.test");
        }

        private RadiusProviderTestRig(List<ModelInfo> cached, List<ModelInfo> onlineModels,
                                      OAuthCredentialStore oauthStore, String gatewayUrl) {
            this(cached, onlineModels, oauthStore, gatewayUrl, List.of());
        }

        private RadiusProviderTestRig(List<ModelInfo> cached, List<ModelInfo> onlineModels,
                                      OAuthCredentialStore oauthStore, String gatewayUrl,
                                      List<ModelInfo> onlineImages) {
            stored = ModelsStoreEntry.of(cached);
            online = new RadiusGatewayConfig("http://radius.test", onlineModels, onlineImages);
            var client = new RadiusGatewayClient(gatewayUrl, null) {
                @Override
                public RadiusGatewayConfig load(String bearer) throws IOException {
                    if (failure != null) {
                        throw failure;
                    }
                    return online;
                }
            };
            provider = new RadiusProvider(client, () -> Optional.of("token"), oauthStore);
        }

        private static RadiusProviderTestRig withCachedAndOnline(
                List<ModelInfo> cached, List<ModelInfo> online) {
            return new RadiusProviderTestRig(cached, online);
        }

        private static RadiusProviderTestRig withStore(OAuthCredentialStore store) {
            return new RadiusProviderTestRig(
                List.of(), List.of(), store, RadiusProvider.DEFAULT_GATEWAY);
        }

        private static RadiusProviderTestRig withCachedStoreAndOnline(
                List<ModelInfo> cached, List<ModelInfo> online, OAuthCredentialStore store) {
            return new RadiusProviderTestRig(cached, online, store);
        }

        /** B308：在线目录带图片条目（chat 与 image 分列）。 */
        private static RadiusProviderTestRig withOnlineAndImages(
                List<ModelInfo> onlineChat, List<ModelInfo> onlineImages) {
            return new RadiusProviderTestRig(List.of(), onlineChat, null,
                "http://radius.test", onlineImages);
        }

        private RefreshModelsContext offlineContext() {
            return RefreshModelsContext.offline(Optional.of(stored), this::publish);
        }

        private RefreshModelsContext offlineWithoutStoredContext() {
            return RefreshModelsContext.offline(Optional.empty(), this::publish);
        }

        private RefreshModelsContext onlineContext() {
            return RefreshModelsContext.online(Optional.of(stored), this::publish, true);
        }

        private boolean publish(ModelsPublication publication) {
            publication.persist().ifPresent(entry -> persisted = entry.models());
            publication.update().run();
            return true;
        }
    }
}
