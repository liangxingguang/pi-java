package com.pijava.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

/** B307：{@code Usage.imageOutput} 缺席不写 0（pi {@code json-request.ts} 同门）。 */
class UsageImageOutputTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void imageOutputIsSerializedOnlyWhenPresent() throws Exception {
        var with = new Usage(1, 2, 0, 0, null, null, 3.0, 5, Usage.Cost.zero());
        String withJson = JSON.writeValueAsString(with);
        assertThat(withJson).contains("\"imageOutput\":3.0");

        var without = new Usage(1, 2, 0, 0, null, null, null, 3, Usage.Cost.zero());
        assertThat(JSON.writeValueAsString(without)).doesNotContain("imageOutput");
    }

    @Test
    void legacyJsonWithoutImageOutputStillDeserializes() throws Exception {
        var usage = JSON.readValue("""
            {"input":1.0,"output":2.0,"cacheRead":0.0,"cacheWrite":0.0,
             "totalTokens":3.0,"cost":{"input":0.0,"output":0.0,"cacheRead":0.0,
             "cacheWrite":0.0,"total":0.0,"totalFromProvider":false}}
            """, Usage.class);

        assertThat(usage.imageOutput()).isNull();
        assertThat(usage.withCost(Usage.Cost.zero()).imageOutput()).isNull();
    }
}
