# 39 - A11 OpenRouter `MALFORMED_RESPONSE` 重试收窄设计稿

> 【背景摘要】本稿按 `docs/00` 步骤 2 为 A11（候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00`）出独立设计稿。步骤 3 已审核通过；RED 测试、实现与验收均已完成，详见 §9。
>
> 【编号说明】当前工作树最大编号为 `docs/38-a10-reasoning-details-reanchor-design.md`，故本稿编号 **39**。
>
> 【台账位置】`docs/35-pi-reanchor-design.md:582`：A11 `OpenRouter MALFORMED_RESPONSE 重试收窄`，初判入分母（错误恢复行为，L1）。

## 1. 结论先行

| 问题 | 结论 |
|---|---|
| A11 是否仍有 Java 行为缺口？ | 有。Java 仍按旧锚点的 clean-stop 白名单做“凡非 clean 即错误”的宽判据。 |
| 缺口落在哪？ | `OpenRouterFinishReason.isCleanStop` 的语义与 `OpenAICompletionsApi` 的空 stop 改判条件。 |
| 是否改外部依赖？ | 否。 |
| 改动面 | 把白名单排除改为单点命中 `malformed_response`；`hasVisibleOutput` / 错误文案 / retry 匹配保持不动。 |
| 是否改 vendor / snapshot / 生成目录？ | 否。 |
| 审核后实现量 | 小：2 个生产位置 + 现有测试类新增用例；无新类、无签名外扩。 |

## 2. pi 事实清单（候选锚点 `fa1dfe547`）

锚点间 diff 命令：

```bash
git -C D:/workplaceForai/pi diff 31f506b8b..fa1dfe547 -- \
  packages/ai/src/utils/openrouter-finish-reason.ts
```

### 2.1 旧锚点：clean-stop 白名单 + 反向排除

旧锚点在 `flagOpenRouterEmptyStop` 上方维护：

```ts
const CLEAN_STOP_NATIVE_REASONS = new Set([
    "stop", "end_turn", "stop_sequence", "eos", "complete", "completed",
    "pause_turn", "compaction", "end_of_stream",
]);
...
if (message.stopReason !== "stop" || CLEAN_STOP_NATIVE_REASONS.has(nativeReason.toLowerCase())) return;
```

该写法刻意排除 `OTHER` 与 `insufficient_system_resource`，但会把任何**未知** native reason 也当成失败。

### 2.2 新锚点：只命中 `malformed_response`

`packages/ai/src/utils/openrouter-finish-reason.ts:32-50`：

```ts
/**
 * Turns an OpenRouter `stop` with `native_finish_reason: "MALFORMED_RESPONSE"` and no visible output
 * into a retryable error.
 *
 * OpenRouter reports Gemini's transient `MALFORMED_RESPONSE` as `finish_reason: "stop"` when
 * reasoning has already streamed, which would otherwise end the turn silently with only a thinking
 * block. Matching `malformed_response` directly avoids maintaining OpenRouter's unpublished
 * clean-stop mapping; other empty stops keep `stop` with `rawStopReason` recorded for diagnostics.
 * The message matches the retry pattern for OpenRouter's own "Provider returned an empty response".
 */
export function flagOpenRouterEmptyStop(message: AssistantMessage, nativeReason: string): void {
    if (message.stopReason !== "stop" || nativeReason.toLowerCase() !== "malformed_response") return;
    const hasVisibleOutput = message.content.some(
        (block) => block.type === "toolCall" || (block.type === "text" && block.text.trim().length > 0),
    );
    if (hasVisibleOutput) return;
    message.stopReason = "error";
    message.errorMessage = `OpenRouter returned an empty response (native_finish_reason: ${nativeReason})`;
}
```

要点：

- 判据从“非 clean stop”翻转为“命中 `malformed_response`”，大小写不敏感。
- 可见输出定义不变：toolCall 或非空白 text 算可见；reasoning/thinking 不算。
- 错误文案不变，仍命中 OpenRouter 既有 retry pattern。
- 其他空 stop 保持 `stop`，`rawStopReason` 仍由 `applyOpenRouterNativeFinishReason`（同文件 `:19-30`）记录为 `stop.<native>` 供诊断。

### 2.3 调用点不变

`packages/ai/src/api/openai-completions.ts:616-618`：

```ts
if (nativeFinishReason) {
    flagOpenRouterEmptyStop(output, nativeFinishReason);
}
```

随后仍是 `stopReason === "error"` 抛错、否则发 done 的同一控制流。

## 3. pi-java 现状与差距

### 3.1 仍使用旧白名单反向判据

`pi-java-ai/src/main/java/com/pijava/ai/protocol/OpenRouterFinishReason.java:23-26` 仍定义 `CLEAN_STOPS`，`:77-81` 的 `isCleanStop` 做小写白名单判断。

`pi-java-ai/src/main/java/com/pijava/ai/protocol/OpenAICompletionsApi.java:411-417`：

```java
if (openRouterModel && nativeFinishReason != null && stop.reason == StopReason.STOP
        && !OpenRouterFinishReason.isCleanStop(nativeFinishReason)
        && !OpenRouterFinishReason.hasVisibleOutput(
            OpenRouterFinishReason.contentOf(builder))) {
    stop.reason = StopReason.ERROR;
    stop.errorMessage = OpenRouterFinishReason.emptyStopError(nativeFinishReason);
}
```

这会把 `OTHER`、`insufficient_system_resource` 或任何新出现的 native reason 的空 stop 都改判为可重试错误，而新锚点要求它们保持 `stop`。这是本包的唯一行为缺口。

### 3.2 不需要改动的部分

- `OpenRouterFinishReason.hasVisibleOutput`（`:83-88`）已与 pi 的 text/toolCall 判据一致。
- `OpenRouterFinishReason.emptyStopError`（`:90-93`）逐字保留，仍命中 `RetryableError.java:161` 附近已有的 OpenRouter empty response 正则。
- `OpenRouterFinishReason.composeRaw` / `appendToError` / `readNative` 与 `rawStopReason` 记录链不变。
- `OpenAICompletionsApi` 的 error 抛错和 done 控制流不变，只改空 stop 改判条件。

### 3.3 既有测试覆盖

`pi-java-ai/src/test/java/com/pijava/ai/protocol/OpenAICompletionsApiTest.java:157-174` 已覆盖：

- `MALFORMED_RESPONSE` 空 stop → 可重试错误；
- clean stop（如 `end_turn`）空输出 → 正常 stop。

缺口是**非 clean 且非 malformed** 的 native reason 没有测试；旧实现会把它们误判为错误。

## 4. 改动方案（关键签名）

### 4.1 `OpenRouterFinishReason`

删除 `CLEAN_STOPS` 常量与 `isCleanStop(String)`，替换为：

```java
static boolean isMalformedResponse(String nativeReason);
```

语义：

```java
return nativeReason != null && nativeReason.equalsIgnoreCase("malformed_response");
```

- 大小写不敏感，与 pi `nativeReason.toLowerCase() !== "malformed_response"` 等价。
- `Locale` / `Set` import 随旧实现移除；`List` 仍由 `hasVisibleOutput` 使用。
- 类仍为包私纯函数集合，不新增职责。

### 4.2 `OpenAICompletionsApi`

仅把 `OpenAICompletionsApi.java:412` 的否定白名单判据改为正匹配：

```java
&& OpenRouterFinishReason.isMalformedResponse(nativeFinishReason)
```

其余条件（`openRouterModel`、`stop.reason == STOP`、`!hasVisibleOutput(...)`）与赋值文案不变。

### 4.3 RED 测试（扩展 `OpenAICompletionsApiTest`）

复用现有 `collectOpenRouter` / `nativeChunk` / `finishChunk` 脚手架，新增 4 个用例：

| 用例 | 断言 |
|---|---|
| `unknownNativeReasonEmptyStopStaysStop` | native `SOME_NEW_REASON`、无可见输出：仍是 `StreamDone`、`StopReason.STOP`，无 error。 |
| `otherNativeReasonEmptyStopStaysStop` | native `OTHER`：同上，保持 stop。 |
| `insufficientSystemResourceEmptyStopStaysStop` | native `insufficient_system_resource`：同上，保持 stop。 |
| `lowercaseMalformedResponseEmptyStopStillErrors` | native `malformed_response`：仍报 `OpenRouter returned an empty response (native_finish_reason: malformed_response)`。 |

另保留/补充两条守卫：

- 大写 `MALFORMED_RESPONSE` 命中（既有用例）。
- `MALFORMED_RESPONSE` 但有可见 text/toolCall 时保持 stop（既有 `hasVisibleOutput` 行为，若现测试未显式覆盖则补一条）。

RED 预期：前三条中至少两条失败（旧实现把它们改成 ERROR），其余守卫保持绿。

## 5. 变异探针

| 变异 | 预期杀死它的测试 |
|---|---|
| 保留 `!isCleanStop` 宽判据 | `unknownNativeReasonEmptyStopStaysStop`、`otherNativeReasonEmptyStopStaysStop`、`insufficientSystemResourceEmptyStopStaysStop` |
| 正匹配改成大小写敏感 | `lowercaseMalformedResponseEmptyStopStillErrors` |
| 去掉 `hasVisibleOutput` 门 | 可见 text/toolCall 的 `MALFORMED_RESPONSE` 守卫用例 |
| 改 `emptyStopError` 文案 | 既有 `openRouterEmptyStopBecomesRetryableError` 与 `RetryableErrorTest` 的 regex 用例 |
| 删除 `rawStopReason` 合成 | 既有 `openRouterNativeReasonIsKeptAcrossChunks` |

## 6. 验收标准

1. 新增用例 RED → GREEN：`mvn -q -o -pl pi-java-ai -Dtest=OpenAICompletionsApiTest test` 先红后绿。
2. `mvn -q -o -pl pi-java-ai test` 0 failure / 0 error；`mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` 0 failure / 0 error。
3. `node generate-java-catalog.ts --check` 仍通过（本包不碰 vendor/snapshot/生成目录）。
4. `git diff --check` exit 0。
5. `docs/35-pi-reanchor-design.md` §15.2 增加 A11 完成记录；G6 切锚前不发布新锚点读数。

## 7. 范围边界

- 不新增 provider / shard，不改 R2 范围。
- 不改 retry pattern、错误文案、`rawStopReason` 记录与 error/done 控制流。
- 不把 classifier/image（A07/A08/A12）或 A14 之后的 L5/L7 单元带入本包。
- 本包闭环后，A12 仍按既有出分母裁决；下一入分母单元需单独出设计稿。

## 8. 审核清单（步骤 3）

- [x] §2 的 pi `file:line` 与原文是否准确？
- [x] 是否同意“只命中 `malformed_response`、删除 clean-stop 白名单”的判据？
- [x] 是否同意错误文案与 retry pattern 完全不动？
- [x] 外部依赖是否变更？（结论：未变更）

审核结论：通过；随后按本稿进入 RED → GREEN 实施。

## 9. 实施与验证记录

### 9.1 RED → GREEN

| 阶段 | 证据 |
|---|---|
| RED | 在 `OpenAICompletionsApiTest` 新增 5 个用例（3 个收窄红测 + 2 个守卫），`mvn -q -o -pl pi-java-ai -Dtest=OpenAICompletionsApiTest test` 报 18 tests / 3 failures / 0 errors：`SOME_NEW_REASON`、`OTHER`、`insufficient_system_resource` 的空 stop 被旧实现改成 StreamError，没有 StreamDone。小写 `malformed_response` 与“有可见 text 保持 stop”两条守卫当时已绿。 |
| GREEN | `OpenRouterFinishReason` 删除 `CLEAN_STOPS` / `isCleanStop` 及 `Locale`/`Set` import，新增 `isMalformedResponse`（`equalsIgnoreCase("malformed_response")`）；`OpenAICompletionsApi.java:412` 改为正匹配。错误文案、`hasVisibleOutput`、`rawStopReason` 合成与 error/done 控制流未动。同一命令退出 0。 |

### 9.2 收口验证（JDK 25 / Maven offline）

| 验证项 | 结果 |
|---|---|
| `mvn -q -o -pl pi-java-ai test` | 2348 tests，0 failures，0 errors，4 skipped |
| `mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` | coding-agent 2139 tests / 0 failures / 0 errors；TUI 1056 tests / 0 failures / 0 errors / 1 skipped |
| `node generate-java-catalog.ts --check` / `--verify-vendor` | `42 vendored files match VENDOR.json (fa1dfe547).`；`Catalog resources match the committed snapshots.` |
| `git diff --check` | exit 0；仅有 LF/CRLF 自动转换提示 |

### 9.3 范围确认

A11 未改 vendor、snapshot 或生成目录；未新增 provider/shard，未改 R2 范围。retry pattern、错误文案、诊断字段与控制流均保持不变。已提交并推送到 `origin/main`。
