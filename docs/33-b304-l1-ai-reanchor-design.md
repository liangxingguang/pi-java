# 33 - B304 L1 AI 新锚点协议细节对齐包设计稿

> **状态：待用户审核（docs/00 §2 步骤 3 闸门）。审核通过前不写代码。**
>
> 目标锚点：pi `31f506b8b`（`CURRENT_PI_PIN`，完整 SHA `31f506b8b5748960c0974a505218a1f1845a57c2`）。拟登记工单 **B304**（关闭后回填 `docs/04`、`docs/05`、`docs/09`、`docs/map/02-ai-units.md`；本包不改锚点，故不动 `docs/map/ANCHOR.md`）。
>
> 本稿只覆盖 `docs/04` §1.4 的 7 项 L1 AI 缺口：`#73`、`#71`、`#37`、`#114`、Wire `A3`、Wire `A5`、Wire `A2`。不碰 L5 coding-agent、L7 TUI、MCP B303 已闭环面；不新增外部依赖；不改 R1/R2/R5 范围裁决。

## 1. 目标与计分影响

| 单元 | 权重 | 当前系数 | 目标 | 本包增量 |
|---|---:|---:|---|---:|
| 横切 `#73 provider-retry` | 3 | 0.5 | 失败尝试的 HTTP 状态/响应头也进 `onResponse` | +1.5 |
| 横切 `#71 RetryableError` | 2 | 0.5 | 补齐 `rate increased too quickly`、Mistral `provider stopped with: error`；OpenRouter 空 stop 由 `#37` 产出可重试文案 | +1.0 |
| 横切 `#37 diagnostics` | 1 | 0.5 | OpenRouter `native_finish_reason` 跨 chunk 保留、写入 `rawStopReason`/错误文案、空 stop 改判 | +0.5 |
| 新增 `#114` | 3 | 0.5 | Anthropic 非 strict 工具 schema 保留声明的 `$schema` | +1.5 |
| Wire `A3 openai-responses` | 3 | 0.5 | 回放工具调用带 `status:"completed"` | +1.5 |
| Wire `A5 google-generative-ai` | 3 | 0.5 | 非锚定 Gemini ID 识别、`xhigh`、无 finish reason 逐字错误文案 | +1.5 |
| Wire `A2 openai-completions` | 3 | 0.5 | `ant-ling` 归一为 `deepseek` 形状 | +1.5 |
| **合计** | **18** | — | 7 项全对齐 | **+9.0** |

- L1 AI：`237.0/246＝96.3%` → **`246/246＝100%`**。
- 全仓：`1,376.0/1,397＝98.5%` → **`1,385.0/1,397＝99.1%`**（分母不变）。
- L5 `98.6%`、L7 `97.8%`、MCP `100%`、L0/L2/L6/L8 不变；本包后仅剩 L5 四项与 L7 四项。

## 2. pi 事实清单（锚点 `31f506b8b`）

下面所有路径均相对 pi 仓库 `D:/workplaceForai/pi`，内容用 `git show 31f506b8b:<path>` 读取，不使用工作树当前内容。

### 2.1 `#73 provider-retry`：每个失败尝试都上报

- `packages/ai/src/utils/provider-retry.ts:115-132`

```ts
export async function retryProviderRequest<T>(
	request: () => Promise<T>,
	options: ProviderRetryOptions = {},
): Promise<T> {
	const maxRetries = options.maxRetries ?? 0;
	let retriesRemaining = maxRetries;

	for (;;) {
		try {
			// Each retry is a fresh SDK request, so X-Stainless-Retry-Count remains zero.
			return await request();
		} catch (error) {
			if (options.signal?.aborted) throw createAbortError();
			if (isProviderError(error) && error.status !== undefined) {
				const headers = error.headers ? headersToRecord(error.headers) : {};
				await options.onErrorResponse?.({ status: error.status, headers });
			}
			if (retriesRemaining <= 0 || !isProviderError(error) || !isRetryableProviderError(error)) throw error;
```

- `packages/ai/src/types.ts:186-191`：回调契约逐字为「invoked after each HTTP response is received, including error responses and responses to retried attempts」。
- 适配器把 `onErrorResponse` 直连 `options.onResponse`（如 `anthropic-messages.ts:770-776`、`openai-completions.ts:296-305`）；成功响应另在适配器出口上报。google 车道不接该回调（`google-generative-ai.ts` / `google-vertex.ts` 零命中）。
- 证据提交：`8a57d42a5`。

### 2.2 `#71 RetryableError`：三条判据

- `packages/ai/src/utils/retry.ts:47-50`

```ts
	"rate.?limit",
	"too many requests",
	// OpenAI 429 `slow_down` (Codex) and Alibaba Qwen throttle wording (#12240, #2952).
	"rate increased too quickly",
```

- `packages/ai/src/utils/retry.ts:126-135`

```ts
	// An OpenAI-compatible stream that ended with `finish_reason: "error"`, which OpenRouter
	// sends when its provider fails mid-stream; see `mapStopReason` in openai-completions.ts.
	"provider finish_reason: error",
	// Mistral's `finish_reason: "error"` for a transient server failure; see `mapChatStopReason`
	// in mistral-conversations.ts (#10487).
	"provider stopped with: error",
	// OpenRouter: "Provider returned an empty response", and its wrapper for a provider that
	// gave up, e.g. "Upstream error from Relace: The model stopped before completing the response."
	"returned an empty response",
	"stopped before completing the response",
```

- `packages/ai/src/utils/retry.ts:315-319`：`isRetryableAssistantError` 先跑不可重试排除表，再跑上述大小写不敏感白名单。
- OpenRouter 空 stop 的错误文案由 `openrouter-finish-reason.ts:70-77` 生成：`OpenRouter returned an empty response (native_finish_reason: ${nativeReason})`；`9b911b409` 的实现并没有新增 retry 正则，而是让空 stop 产出命中已有正则的错误文本。
- 证据提交：`0888fd79a`、`4f3d2be9a`、`9b911b409`。

### 2.3 `#37 diagnostics`：`native_finish_reason`

- `packages/ai/src/utils/openrouter-finish-reason.ts:7-10`

```ts
export function readOpenRouterNativeFinishReason(choice: object): string | undefined {
	// Wire input: an OpenRouter extension that the OpenAI SDK types do not declare.
	const native = (choice as { native_finish_reason?: unknown }).native_finish_reason;
	return typeof native === "string" && native.length > 0 ? native : undefined;
}
```

- `packages/ai/src/utils/openrouter-finish-reason.ts:24-29`

```ts
	if (nativeReason === finishReason) return;
	message.rawStopReason = `${finishReason}.${nativeReason}`;
	if (message.stopReason === "error" && message.errorMessage) {
		// Appended, not replaced: retry matching relies on the finish_reason message prefix.
		message.errorMessage += ` (native_finish_reason: ${nativeReason})`;
	}
```

- `packages/ai/src/utils/openrouter-finish-reason.ts:43-53`：clean-stop 白名单逐字为 `stop`、`end_turn`、`stop_sequence`、`eos`、`complete`、`completed`、`pause_turn`、`compaction`、`end_of_stream`（小写比较；`OTHER` 与 `insufficient_system_resource` 故意不在表内）。
- `packages/ai/src/utils/openrouter-finish-reason.ts:70-77`：无可见输出（text 非空白或 toolCall 才算可见；reasoning 不算）且 native reason 非 clean-stop 时，`stop` 改 `error`，`errorMessage` 写成 `OpenRouter returned an empty response (native_finish_reason: X)`。
- `packages/ai/src/api/openai-completions.ts:326-330`、`:485-499`：OpenRouter-only，跨 chunk 保留最后一个非空 native reason；在 `finish_reason` 分支读并应用。
- **口径裁决**：pi 所谓「recorded for diagnostics」落在 `rawStopReason` 与 `errorMessage`，不是 `AssistantMessage.diagnostics` 数组。本包按 pi 源码复刻可观察形状，不新增 diagnostics 条目。
- 证据提交：`ddf5868d2`（记录）、`9b911b409`（空 stop 改判）。

### 2.4 `#114`：Anthropic 非 strict 保留 `$schema`

- `packages/ai/src/api/anthropic-messages.ts:1791-1817`

```ts
		const schema = parameters as {
			properties?: unknown;
			required?: string[];
			additionalProperties?: unknown;
			$schema?: string;
			$defs?: unknown;
			definitions?: unknown;
		};
		// Keep the declared dialect so nested keywords (such as Draft 7 tuple items) are read correctly.
		const legacyInputSchema = {
			type: "object" as const,
			properties: schema.properties ?? {},
			required: schema.required ?? [],
			...(schema.additionalProperties === undefined ? {} : { additionalProperties: schema.additionalProperties }),
			...(schema.$schema === undefined ? {} : { $schema: schema.$schema }),
			...(schema.$defs === undefined ? {} : { $defs: schema.$defs }),
			...(schema.definitions === undefined ? {} : { definitions: schema.definitions }),
		};
		const inputSchema =
			strict === true ? { ...(parameters as Record<string, unknown>), ...legacyInputSchema } : legacyInputSchema;
```

- 契约：`$schema`、`$defs`、`definitions`、`additionalProperties` 用 `!== undefined`（键在即透传，显式 `null` 照发）；`properties` / `required` 用 `??` 补缺省；根级 `anyOf/oneOf/allOf` 仍不带（Anthropic 400）。
- 证据提交：`4245b07b4`。

### 2.5 Wire `A3`：回放工具调用带 `status:"completed"`

- `packages/ai/src/api/openai-responses-shared.ts:412-425`

```ts
					// OpenAI returns tool calls with status "completed", so replay them the same way. Over the Codex WebSocket,
					// OpenAI keeps the previous response's items itself, and later reasoning is generated after calls that have
					// the status. After 5 idle minutes the connection closes and pi sends the whole history again. If a call
					// lacks the status there, the history no longer matches, and from GPT-6.2 on OpenAI drops the reasoning
					// that follows it (`prefix_mismatch`, #12367).
					// Always "completed": a stream that ends with an unfinished tool call fails, and failed messages are not replayed.
					const replayedCall = {
						id: itemId,
						call_id: callId,
						name: toolCall.name,
						status: "completed" as const,
						...(isSameModel && toolCall.namespace !== undefined ? { namespace: toolCall.namespace } : {}),
					};
```

- 同一 `replayedCall` 同时用于 `custom_tool_call`（`:426-433`）与 `function_call`（`:435` 起）；`tool_search_call` / `tool_search_output` 也在 `:278-291` 带 `status:"completed"`（Java 侧已有，本次不动）。
- 证据提交：`69a699348`。

### 2.6 Wire `A5`：Google ID / `xhigh` / 错误文案

- `packages/ai/src/api/google-shared.ts:52-69`：`resolveGoogleThinkingLevel` 接收 `minimal|low|medium|high|xhigh`，说明 `xhigh` 已进入 resolved 类型。
- `packages/ai/src/api/google-shared.ts:77-89`

```ts
export function usesGoogleThinkingLevel<T extends GoogleApiType>(model: Model<T>): boolean {
	const id = model.id.toLowerCase();
	return (
		/gemini-3(?:\.\d+)?-(?:pro|flash)/.test(id) ||
		(getGeminiMajorVersion(id) ?? 0) >= 4 ||
		id === "gemini-flash-latest" ||
		id === "gemini-flash-lite-latest" ||
		/gemma-?4/.test(id)
	);
}
```

- `packages/ai/src/api/google-shared.ts:92-105`：`toGoogleThinkingLevel` 的 `xhigh → "XHIGH"`；`:113-114`：`getGoogleBudget` 把 `xhigh` 当 `high` 查表。
- `packages/ai/src/api/google-shared.ts:227-232`：`getGeminiMajorVersion` 用非锚定 `/gemini(?:-live)?-(\d+)/`，注释明确允许 `randomprefix-gemini-4-argon`。
- `packages/ai/src/api/google-generative-ai.ts:286-291`

```ts
			if (output.stopReason === "pending") {
				if (promptBlockError) throw new Error(promptBlockError);
				const chunkLabel = receivedChunkCount === 1 ? "chunk" : "chunks";
				throw new Error(
					`Google stream ended without a finish reason after receiving ${receivedChunkCount} ${chunkLabel}`,
				);
			}
```

- 契约：Gemini 3/4+、Gemma 4 走离散 `thinkingLevel`；`xhigh` 在离散线逐字发 `XHIGH`，在预算线用 `high` 预算；流结束仍 `pending` 且无 finish reason 时抛上述逐字文案（prompt block 优先）。
- 证据提交：`fe8a6f5dc`、`001ffff32`、`117eac3a0`。

### 2.7 Wire `A2`：`ant-ling → deepseek`

- `packages/ai/src/api/openai-completions.ts:1602-1605`（探测路径）

```ts
		thinkingFormat:
			isDeepSeek || isAntLing
				? "deepseek"
				: isZai
					? "zai"
```

- `packages/ai/src/api/openai-completions.ts:1662-1665`（显式 models.json 路径）

```ts
		thinkingFormat:
			model.compat.thinkingFormat === "ant-ling"
				? "deepseek"
				: (model.compat.thinkingFormat ?? detected.thinkingFormat),
```

- `packages/ai/src/providers/compat-schema.ts:281`：`"deepseek"` 的文档仍把 `"ant-ling"` 标为 deprecated alias。
- 契约：显式值与探测值都归一到 `deepseek`，随后走 `thinking:{type}` ＋（支持时）`reasoning_effort`；别名只是输入兼容，不再有自己的线格形状。
- 证据提交：`1e7bc7213`。

## 3. pi-java 现状与差距

| 项 | 当前实现 | 具体差距 |
|---|---|---|
| `#73` | `ProviderHooks.java:52-65` 定义 `ResponseHook`；Javadoc 明写 SDK 车道只在成功后发。`ProviderRetry.java:157-200` 无上报出口；四条 SDK 车道在 retry 外才发 hook。`PiHttpClient.java:175-193` 自备 HTTP 车道只对终态响应 fire 一次。 | 第一次 429 等失败尝试对 `onResponse` 不可见；`AnthropicProviderHooksWireTest.java:148-155` 还把「失败静默」钉成断言。 |
| `#71` | `RetryableError.java:73-193` 的大小写不敏感白名单。 | 缺 `rate increased too quickly` 与 `provider stopped with: error`。`returned an empty response` / `stopped before completing the response`（`:159-160`）**已在表内**，OpenRouter 空 stop 不必重复加正则，缺的是 `#37` 产出命中它的错误文本。 |
| `#37` | `OpenAICompletionsApi.java:281-291`、`:450-488` 只读 `choice.finishReason()`；`rawFinishReason` 与 `mapStopReason` 是纯函数。 | 不读 `choice._additionalProperties()["native_finish_reason"]`；无跨 chunk 保留、`stop.X` 合成文案、错误后缀与空 stop 改判。该文件与 `StreamPartialBuilder.java` 均 **500 行触线**，新逻辑必须外提。 |
| `#114` | `AnthropicToolWire.java:160-171` 白名单只有 `additionalProperties/$defs/definitions`；`mergeLegacyInputSchema`（`:179-183`）覆盖合并。 | `$schema` 被显式丢弃；`AnthropicLegacyInputSchemaWireTest.java:44-64` 特意断言 `has("$schema")).isFalse()`，旧行为被夹具钉死。 |
| `A3` | `ResponseToolWire.java:108-142` 构造 `function_call` / `custom_tool_call`；同文件 `:179/210/217` 已会给其他项设 `status(COMPLETED)`。 | 两类回放工具调用未设 `status`；SDK builder 支持该字段，无需新增依赖。 |
| `A5` | `GoogleThinking.java:42-49` 四级闭集（无 `XHIGH`）、`:63-69` 非锚定 Gemini3/Gemma4 匹配、`:75-89` resolve、`:126-164` 三张预算表；`GoogleGenerativeAiApi.java:163/183-186` 原样传 modelName、`:323-328` 抛旧文案。 | 缺 `gemini(?:-live)?-(\d+) >= 4` 识别；`xhigh` 被 resolve 拒绝；latest 别名的前缀形式漏判；错误文案缺 `after receiving N chunk(s)`。`SimpleOptions.clampedReasoningEffort` / `ModelThinkingLevels` 已保留 opt-in 的 `XHigh`，不需改。 |
| `A2` | `ThinkingFormat.java:25-57` 把 `ANT_LING` 当独立格式；`CompatResolver.java:98-105` 探测给 `ANT_LING`；`ThinkingFormatWriter.java:114-137` 两臂线格不同。 | 显式与探测的 `ant-ling` 都写 `reasoning:{effort}`，而 pi 要求写 `thinking:{type}`（＋支持时 `reasoning_effort`）。 |

## 4. 改动方案

### 4.1 `#73`：失败尝试上报

- 新增 `ProviderRetry.FailedResponse(int status, Map<String,String> headers)` record（包内可见），复用 `ProviderHooks.flattenHeaders` 归一响应头。
- 给 `ProviderRetry.retry` 增加包内重载：`retry(Supplier<T>, Function<? super Throwable, ? extends ProviderFailure>, Options, Sleeper, Consumer<FailedResponse> onFailedAttempt)`；保留原 3/4 参重载给未接钩的车道。
- 调整循环：先 `adapt`，若 `failure.status() != null` 且 reporter 非空则 **在重试判定与 `retriesRemaining <= 0` 之前**上报；再按 pi 顺序做不可重试/退避。这样末次失败也上报一次，成功响应仍由适配器在 retry 外侧上报一次。
- 四条 SDK 车道（Responses / Completions / Azure Responses / Anthropic）把 `ResponseHook` 适配成 reporter 传入；Google 车道**不接**（pi 零命中）。`PiHttpClient.executeWithRetrySse` 在 `:179` 重试分支、`:191` 终态分支各按实际响应 fire `observer.onResponse`。
- 同步改写 `ProviderHooks.ResponseHook` Javadoc（删掉「失败不发」），并更新把失败静默钉死的测试。

### 4.2 `#71`：判据补齐

- `RetryableError.RETRYABLE_PROVIDER_ERROR_PATTERN`（`RetryableError.java:73-193`）在 `too many requests` 后加 `rate increased too quickly`，在 `provider finish_reason: error` 后加 `provider stopped with: error`。
- 不为 OpenRouter 空 stop 重复加正则；其文案由 4.3 生成并命中 `:159-160`。
- 保留不可重试排除表先行的顺序，避免把配额/月限额误判为可重试。

### 4.3 `#37`：OpenRouter native finish reason

- 新建包内类 `OpenRouterFinishReason.java`，把 `rawFinishReason` / `mapStopReason` 等纯函数从 500 行的 `OpenAICompletionsApi.java` 迁入（净减行数），并承载：
  - `Optional<String> readNative(Choice choice)`：仅 OpenRouter 模型调用，读 `_additionalProperties()` 的字符串值；
  - `String composeRaw(String finishReason, String nativeReason)`：不同值才合成 `finish.native`，相同则原样；
  - `String appendToError(String errorMessage, String nativeReason)`：仅 ERROR 且已有文案时追加 ` (native_finish_reason: X)`；
  - `boolean isCleanStop(String nativeReason)`：9 项白名单，小写比较；
  - `boolean hasVisibleOutput(List<ContentBlock> blocks)`：text 去空白非空或 toolCall 才算。
- `OpenAICompletionsApi.streamInternal` 用局部变量跨 chunk 保留最后一个非空 native reason；在 finish 分支应用 raw/error 合并；流收尾时若 `stop == STOP && !isCleanStop(native) && !hasVisibleOutput(...)`，改 `ERROR` 并写逐字文案 `OpenRouter returned an empty response (native_finish_reason: X)`。
- 不新增 `AssistantMessage.diagnostics` 条目（见 §2.3 口径裁决）。`StreamPartialBuilder.java` 保持 500 行、不改。

### 4.4 `#114`：schema 方言

- `AnthropicToolWire.legacyInputSchema`（`:165`）的可选键列表改为 `List.of("additionalProperties", "$schema", "$defs", "definitions")`，`containsKey` 语义不变。
- strict 支沿用 `mergeLegacyInputSchema`：若 `StrictJsonSchema.convert` 输出含 `$schema` 则由新增白名单保留；若上游已丢弃则本包不擅自注入（pi 也只透传输入已有的方言）。
- 更新 `AnthropicLegacyInputSchemaWireTest` 的旧断言与类注释，并补 strict 支断言。

### 4.5 `A3`：回放 status

- `ResponseToolWire.historyItem`（`:108-118`）给 `ResponseFunctionToolCall.builder()` 加 `.status(ResponseFunctionToolCall.Status.COMPLETED)`。
- `ResponseToolWire.customHistoryItem`（`:132-142`）给 `ResponseCustomToolCall.builder()` 加同值 status；若 SDK builder 不暴露，则用 `putAdditionalBodyProperty` 兜底，但优先强类型。
- `tool_search_*` 与 output message 已有 status，不动。

### 4.6 `A5`：Google 三处

- 新建 `GoogleModelIds.java`（或并入现有 `GoogleThinking.java`，后者仅 165 行），提供：
  - `usesThinkingLevel(ModelInfo)`：在现有 Gemini3/Gemma4/latests 判据上补非锚定 `gemini(?:-live)?-(\d+)` 主版本 `>= 4`；latest 别名仍按模型名等值比较；
  - `String apiName()`：离散线把 `XHIGH` 输出为 `"XHIGH"`；
  - 预算线把 `xhigh` 映射到 `high` 后查现有三张表，custom budget 同样用 `high` 键。
- `GoogleThinking.Level` 扩为 `MINIMAL, LOW, MEDIUM, HIGH, XHIGH`；`resolve` 加 `case "xhigh"`；`budget` 的 `switch` 各支补 `XHIGH -> ...high值`。不改 `ThinkingLevel`、`ThinkingBudgets`、`SimpleOptions.clampedReasoningEffort`，opt-in 语义由 `ModelThinkingLevels` 保证。
- `GoogleGenerativeAiApi.java:327` 文案改为 `Google stream ended without a finish reason after receiving N chunk(s)`，`N` 取已收到的 response 数，单数用 `chunk`、其余用 `chunks`。prompt block 优先级保持现状。
- `GoogleGenerativeAiApi.java` 仅改两处字面量/调用，仍低于 500 行；若新增计数逻辑超过余量，则把计数助手放进 `GoogleModelIds.java` 或新 `GoogleStreamFinish.java`。

### 4.7 `A2`：ant-ling 归一

- `ThinkingFormat` 新增 `canonical()`：`ANT_LING -> DEEPSEEK`，其余返回自身；保留 `ANT_LING` 枚举与 `parse("ant-ling")`，保证旧 models.json 仍可解析。
- `CompatResolver` 在显式取值与探测取值两个出口都调用 `canonical()`，使 `detectedFormat` 与显式 `ant-ling` 都成为 `DEEPSEEK`；同步复核 `detectedEffort` 中的 `!isAntLing` 门（pi 的 `requiresReasoningContentOnAssistantMessages` 仍按 isDeepSeek/isAntLing 判定，不在本包改动）。
- `ThinkingFormatWriter` 把 `case ANT_LING` 与 `case DEEPSEEK` 合并到同一写入助手（或让 `ANT_LING` 复用该助手），保证即使测试直接调用 writer 也产出 `thinking:{type}` 形状。

### 4.8 提交粒度

按可独立编译的小步提交，顺序如下（均本地 main，不 push）：

1. `feat(ai): report failed provider attempts to onResponse (#73)`
2. `fix(ai): align retryable error criteria (#71)`
3. `feat(ai): record OpenRouter native finish reason (#37)`
4. `fix(ai): preserve Anthropic tool schema dialect (#114)`
5. `feat(ai): replay Responses tool calls as completed (A3)`
6. `feat(ai): align Google thinking and finish reason (A5)`
7. `fix(ai): normalize ant-ling thinking format (A2)`
8. 验证与文档收口（清空 `docs/04` §1.4、回写读数、删除本稿）。

## 5. 测试计划与验收

### 5.1 RED-first 夹具

| 项 | 新增/改写测试 | RED 断言 |
|---|---|---|
| `#73` | `ProviderRetryTest`、`OpenAiProviderHooksWireTest`、`AnthropicProviderHooksWireTest`、`PiHttpClientRetryLogTest` | 429 后 200 的 hook 状态序列为 `[429, 200]`；末次失败也上报一次；成功仍只上报一次。 |
| `#71` | `RetryableErrorTest` 参数表 | `rate increased too quickly`、`Provider stopped with: error` 命中；月限额排除项仍不命中。 |
| `#37` | 新 `OpenRouterFinishReasonWireTest` | `stop.MALFORMED_RESPONSE` 落 raw；错误后缀逐字；空 stop ⇒ ERROR + `OpenRouter returned an empty response (native_finish_reason: MALFORMED_RESPONSE)`；clean reason 仍 STOP。 |
| `#114` | `AnthropicLegacyInputSchemaWireTest` | 非 strict 与 strict 都保留 `$schema` 原值；根 union 仍不出现。 |
| `A3` | `ResponsesCompositeItemIdReplayTest` / 新 wire 测试 | `function_call`、`custom_tool_call` 回放项 `status == "completed"`。 |
| `A5` | `GoogleThinkingWireTest`、`GoogleGenerativeAiApiTest` | `randomprefix-gemini-4-argon` 走 thinkingLevel；`xhigh` 发 `XHIGH`，预算线用 high 值；错误文案含 `after receiving 1 chunk` / `2 chunks`。 |
| `A2` | `ThinkingFormatWireTest`、`CompatResolverTest`、`ModelsJsonThinkingLevelMapTest` | 显式与探测 `ant-ling` 都写 `thinking.type`，支持时写 `reasoning_effort`；不再写 `reasoning.effort`。 |

### 5.2 变异探针

| 变异 | 必须变红的测试 |
|---|---|
| 把 `#73` reporter 移到 `retriesRemaining <= 0` 判定之后 | `#73` 末次失败上报断言 |
| 删掉 `rate increased too quickly` 或 `provider stopped with: error` | `#71` 参数表对应行 |
| 把 `composeRaw` 改成始终覆盖为 native reason | `#37` rawStopReason 断言 |
| 把 clean-stop 白名单删空 | clean reason 用例误判为 ERROR |
| 从 `#114` 白名单删 `$schema` | schema 方言断言 |
| 删掉任一回放 status | `A3` status 断言 |
| 把 `XHIGH.apiName()` 改成 `HIGH` | `A5` 离散线断言 |
| 把错误文案的 `chunk(s)` 计数删掉 | `A5` 文案断言 |
| 把 `canonical()` 改为恒等 | `A2` 显式与探测两组断言 |

### 5.3 静态与全量验证

```powershell
$env:JAVA_HOME = "D:\soft\jdk\jdk-25"
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -o -pl pi-java-ai -am test
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -o -pl pi-java-ai checkstyle:check
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -o clean verify -Dfrontend.skip=true
```

验收门槛：JDK 25；单模块与全 reactor 全绿；Checkstyle 0 违规；所有 main Java 文件 ≤ 500 行（尤其 `OpenAICompletionsApi.java` 与 `StreamPartialBuilder.java`）；SpotBugs 0 finding；无 `System.out.println` 调试代码。

## 6. 风险与待拍板事项

| # | 决策点 | 建议 |
|---|---|---|
| D1 | `#73` 失败上报范围 | 上报所有带 status 的失败尝试（含末次、含不可重试），不只在「还会重试」时上报；与 pi `onErrorResponse` 位置一致。 |
| D2 | `#37` 的 diagnostics 口径 | 按 pi 源码落到 `rawStopReason` / `errorMessage`，不加 diagnostics 数组条目；`docs/04` 的标题只当用途标签。 |
| D3 | OpenRouter clean-stop 名单 | 逐字采用 9 项白名单并大小写不敏感；`OTHER` / `insufficient_system_resource` 故意保留在失败侧。 |
| D4 | `#114` strict 支 | 只透传输入已有的 `$schema`，不注入默认值；strict 分支由 `mergeLegacyInputSchema` 覆盖合并保证。 |
| D5 | `A5` `xhigh` 边界 | 扩 Google 内部 `Level`，不改全局 `ThinkingLevel` / clamp；`xhigh` 仍须目录显式 opt-in，预算线用 `high`。 |
| D6 | `A2` 枚举处理 | 保留 `ANT_LING` 作为解析兼容别名，在 resolver 与 writer 双处归一到 `DEEPSEEK`；不改 models.json 数据文件。 |
| D7 | 500 行约束 | `#37` 必须外提纯函数；`GoogleGenerativeAiApi.java` 若新增后逼近上限，继续外提助手，不得放宽 Checkstyle。 |
| D8 | 外部依赖 | 无新增 Maven 依赖；SDK builder 已支持所需 status/字段。 |

## 7. 台账回填（审核通过并实施后）

- `docs/map/02-ai-units.md`：当前锚点读数改为 `246/246＝100%`，7 项判定翻正；保留「判定列是历史快照」的说明方式。
- `docs/04-open-items-register.md`：§0 读数改 `1,385.0/1,397＝99.1%`，B304 标记闭环、新工单从 **B305** 起；§1.4 清空；验证状态段追加本包定向测试与全量 verify。
- `docs/05-module-alignment-map.md`：AI 行改 `246/246＝100%`，合计改 `1,385.0/1,397＝99.1%`；§2 剩余差距移除 AI 项。
- `docs/09-pi-latest-reanchor-plan.md`：§1 移除 L1 行，§2 清空；剩余 L5/L7 与合计同步。
- `docs/map/ANCHOR.md`：锚点未变，不改。
- 按 `docs/00` §8 删除本设计稿（历史在 git）；不 push，除非用户明确指示。
