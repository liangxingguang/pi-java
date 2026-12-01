package com.pijava.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Token and cost usage reported by an LLM provider.
 *
 * <p>Aligned with pi's {@code Usage} from {@code @earendil-works/pi-ai}
 * (input/output/cacheRead/cacheWrite/totalTokens/cost.total). Optional
 * {@code cacheWrite1h}/{@code reasoning} fields are omitted from JSON when
 * absent. Phase 4 session stats ({@code SessionStats}) and usage-bearing
 * records ({@code UsageRecord}, compaction entries) consume this type.</p>
 *
 * @param input        input tokens
 * @param output       output tokens (includes reasoning, when reported)
 * @param cacheRead    cache-read tokens
 * @param cacheWrite   cache-write tokens
 * @param cacheWrite1h cache-write tokens with 1h retention (Anthropic only)
 * @param reasoning    reasoning/thinking tokens, a subset of {@code output}
 * @param imageOutput  image-output tokens, a subset of {@code output}; {@code null} when
 *                     the provider does not report the split (pi {@code Usage.imageOutput})
 * @param totalTokens  total tokens for the request
 * @param cost         cost breakdown (USD)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Usage(
    double input,
    double output,
    double cacheRead,
    double cacheWrite,
    Double cacheWrite1h,
    Double reasoning,
    Double imageOutput,
    double totalTokens,
    Cost cost
) {

    /** Eight-component form from before {@code imageOutput}；缺席 ≙ pi 的 {@code undefined}。 */
    public Usage(double input, double output, double cacheRead, double cacheWrite,
                 Double cacheWrite1h, Double reasoning, double totalTokens, Cost cost) {
        this(input, output, cacheRead, cacheWrite, cacheWrite1h, reasoning, null,
            totalTokens, cost);
    }

    /** Cost breakdown in USD. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Cost(
        double input,
        double output,
        double cacheRead,
        double cacheWrite,
        double total,
        /**
         * docs/15（B267）：{@code null} = 键缺席（旧会话兼容）；{@code false} =
         * 目录估算（{@code CostCalculator}）；{@code true} = provider 实报账单
         * （OpenRouter）。缺席与 {@code false} 语义等价，但保留缺席才不会改写旧文件。
         */
        Boolean totalFromProvider
    ) {
        /** 五参便捷构造：旧调用点零改签，缺席 ≙ pi 的 {@code undefined}。 */
        public Cost(double input, double output, double cacheRead, double cacheWrite, double total) {
            this(input, output, cacheRead, cacheWrite, total, null);
        }

        /** Zero cost. */
        public static Cost zero() {
            return new Cost(0, 0, 0, 0, 0);
        }
    }

    /**
     * Create a usage with only input/output token counts and zero cost.
     * Convenience for providers that do not report cache/cost breakdowns.
     */
    public static Usage of(double input, double output) {
        return new Usage(input, output, 0, 0, null, null,
            input + output, Cost.zero());
    }

    /** Create a usage with explicit totals and zero cost. */
    public static Usage of(double input, double output, double totalTokens) {
        return new Usage(input, output, 0, 0, null, null,
            totalTokens, Cost.zero());
    }

    /**
     * Return a copy of this usage with only {@code cost} replaced.
     *
     * <p>pi's {@code calculateCost} mutates {@code usage.cost} in place; this record is
     * immutable, so the calculator returns a fresh {@link Cost} and the caller attaches
     * it here ({@code 原 docs/42 §8.2}).</p>
     *
     * @param cost the new cost breakdown
     * @return a copy carrying {@code cost} and every token field unchanged
     */
    public Usage withCost(Cost cost) {
        return new Usage(input, output, cacheRead, cacheWrite, cacheWrite1h, reasoning,
            imageOutput, totalTokens, cost);
    }
}
