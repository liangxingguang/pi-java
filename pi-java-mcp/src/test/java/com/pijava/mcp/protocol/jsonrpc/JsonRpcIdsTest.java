package com.pijava.mcp.protocol.jsonrpc;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** B303 #14：pi {@code jsonrpc.ts:7-9} 的 own-request-id 归一化。 */
class JsonRpcIdsTest {

    @Test
    void normalizesCanonicalDecimalStringsToLongs() {
        assertThat(JsonRpcIds.normalizeOwnRequestId("0")).isEqualTo(0L);
        assertThat(JsonRpcIds.normalizeOwnRequestId("1")).isEqualTo(1L);
        assertThat(JsonRpcIds.normalizeOwnRequestId("123456789")).isEqualTo(123_456_789L);
    }

    @Test
    void leavesOtherIdsUntouched() {
        assertThat(JsonRpcIds.normalizeOwnRequestId("007")).isEqualTo("007");
        assertThat(JsonRpcIds.normalizeOwnRequestId("-1")).isEqualTo("-1");
        assertThat(JsonRpcIds.normalizeOwnRequestId("1.0")).isEqualTo("1.0");
        assertThat(JsonRpcIds.normalizeOwnRequestId("")).isEqualTo("");
        assertThat(JsonRpcIds.normalizeOwnRequestId("abc")).isEqualTo("abc");
        assertThat(JsonRpcIds.normalizeOwnRequestId(42L)).isEqualTo(42L);
        assertThat(JsonRpcIds.normalizeOwnRequestId(42)).isEqualTo(42);
        assertThat(JsonRpcIds.normalizeOwnRequestId(null)).isNull();
    }
}
