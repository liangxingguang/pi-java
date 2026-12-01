package com.pijava.ai.provider;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.pijava.ai.model.ModelCapability;

/** B308：Radius /v1/config 的 {@code images} 目录（pi {@code radius-config.ts} 对位）。 */
class RadiusGatewayImageCatalogTest {

    private static final String CONFIG = """
        {
          "baseUrl": "https://radius.example.com",
          "models": [
            {"id":"chat-model","name":"Chat","reasoning":false,"input":["text"],
             "cost":{"input":1,"output":2,"cacheRead":0,"cacheWrite":0},
             "contextWindow":1000,"maxTokens":100}
          ],
          "images": [
            {"id":"image-model","name":"Image","input":["text","image"],
             "output":["image"],
             "cost":{"input":3,"output":15,"cacheRead":0,"cacheWrite":0,"imageOutput":60}},
            {"id":"text-to-image","name":"T2I","input":["text"],"output":["image"],
             "cost":{"input":1,"output":2,"cacheRead":0,"cacheWrite":0}}
          ]
        }
        """;

    @Test
    void parsesImageModelsSeparatelyFromChatModels() throws Exception {
        var config = RadiusGatewayConfig.parse("radius", CONFIG);

        assertThat(config.models()).extracting(m -> m.id().modelName())
            .containsExactly("chat-model");
        assertThat(config.imageModels()).extracting(m -> m.id().modelName())
            .containsExactly("image-model", "text-to-image");
    }

    @Test
    void mapsImageCapabilitiesAndPricing() throws Exception {
        var config = RadiusGatewayConfig.parse("radius", CONFIG);

        var multimodal = config.imageModels().get(0);
        assertThat(multimodal.id().provider()).isEqualTo("radius");
        assertThat(multimodal.capabilities())
            .containsExactlyInAnyOrder(ModelCapability.IMAGE_OUTPUT, ModelCapability.IMAGE_INPUT);
        assertThat(multimodal.pricing().inputPrice()).isEqualTo(3);
        assertThat(multimodal.pricing().outputPrice()).isEqualTo(15);
        assertThat(multimodal.pricing().imageOutputPrice()).isEqualTo(60);
        assertThat(multimodal.baseUrl()).isEqualTo("https://radius.example.com");
        assertThat(multimodal.api()).isNull();
        assertThat(multimodal.maxInputTokens()).isZero();
        assertThat(multimodal.maxOutputTokens()).isZero();

        var textOnly = config.imageModels().get(1);
        assertThat(textOnly.capabilities()).containsExactly(ModelCapability.IMAGE_OUTPUT);
        assertThat(textOnly.pricing().imageOutputPrice()).isEqualTo(-1);
    }

    @Test
    void filtersInvalidImageEntries() throws Exception {
        var config = RadiusGatewayConfig.parse("radius", """
            {"baseUrl":"https://radius.example.com","models":[],"images":[
              {"name":"no-id","input":["text"],"output":["image"],"cost":{}},
              {"id":"no-name","input":["text"],"output":["image"],"cost":{}},
              {"id":"no-input","name":"X","output":["image"],"cost":{}},
              {"id":"no-image-output","name":"X","input":["text"],"output":["text"],"cost":{}},
              {"id":"cost-array","name":"X","input":["text"],"output":["image"],"cost":[]},
              {"id":"ok","name":"OK","input":["text"],"output":["image"],"cost":{}}
            ]}
            """);

        assertThat(config.imageModels()).extracting(m -> m.id().modelName())
            .containsExactly("ok");
    }

    @Test
    void configWithoutImagesYieldsNoImageCatalog() throws Exception {
        var config = RadiusGatewayConfig.parse("radius", """
            {"baseUrl":"https://radius.example.com","models":[]}
            """);

        assertThat(config.imageModels()).isEmpty();
    }
}
