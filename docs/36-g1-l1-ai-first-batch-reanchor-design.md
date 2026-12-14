# 36 - G1 L1 AI 首批单元重锚详细设计（A01–A06）

> 【背景摘要】本稿补齐 `docs/00` 步骤 2 要求的包级设计稿，覆盖候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00` 下 G1 L1 AI 首批单元 A01/A02/A03/A04/A05/A06。实现、RED-first 测试与模块验证已完成并通过；本稿为**事后补档**，不是事前审核记录。后续对齐包必须按 `docs/00` 先出设计稿、经步骤 3 审核后再写代码。
>
> 【编号说明】按项目约定取当前工作树现存最大编号 + 1：现存最大为 `docs/35-pi-reanchor-design.md`，故本稿编号 **36**。
>
> 【审核关口】本稿尚未经人审核。若审核要求把 A01–A06 拆成六个独立设计稿，可按本稿 §2–§7 拆分；本稿先按 `docs/00` 的“对齐包”口径合订。

## 1. 结论先行

| 问题 | 结论 |
|---|---|
| 本包范围 | A01/A02/A03/A04/A05/A06 六个 L1 主流候选单元；A07/A08/A12 继续沿用出分母裁决。 |
| 是否需要改外部依赖 | 否。只重 vendor pi 源码与快照，不改 Maven 依赖版本。 |
| 是否扩 R2 | 是。A06 按用户裁决把 `google-ai-ultra` 纳入 R2，内置 provider 数 26→27；但 pi 自身并未把该 provider 放进 `builtinProviders()`。 |
| 当前代码状态 | 已实现并通过验证：`pi-java-ai` 2334 tests、`pi-java-coding-agent` 2139 tests、`pi-java-tui` 1056 tests，0 failure/error。 |
| 未含范围 | A06 只含 provider + `google-interactions` 车道；pi 的逐 app OAuth/DPoP 登录流未实现，拆为后续单元（任务 #64）。 |
| G6 同步 | `docs/map/02` 的 R2 读数按 `docs/35` §14 待 G6 切锚生效后更新；本包不改当前锚点 `31f506b8b` 的正式读数。 |

## 2. pi 事实清单（候选锚点 `fa1dfe547`）

证据来自本地 pi 仓库（HEAD 已核对为 `fa1dfe547`）与 `docs/35-pi-reanchor-design.md:568-584` 的候选单元表。路径均相对 `packages/`。

### 2.1 A01/A02 — GPT-6.3 Astra 目录与 reasoning effort

| 位置 | 事实 / 原文 |
|---|---|
| `ai/catalog/families/openai.ts:125` | `"gpt-6.3-astra"` 在 `GPT_6_MODEL_IDS` 中，进入 OpenAI 族规则。 |
| `ai/catalog/families/openai.ts:129-135` | `GPT_6_NO_NONE_EFFORT_MODEL_IDS` 包含 `"gpt-6.3-astra"`。 |
| `ai/catalog/families/openai.ts:142-151` | `if (GPT_6_MODEL_IDS.has(model.id) && isResponsesApi(model)) mergeThinking(model, { off: GPT_6_NO_NONE_EFFORT_MODEL_IDS.has(model.id) ? null : "none", minimal: null, low: "low", ... })`；即 Astra 的 `off` 被夹成不可用。 |
| `ai/catalog/providers/openai.ts:41,81` / `openai-codex.ts:19,44,69` | 三个 provider 目录均新增/消费该模型（详见 `docs/35:572`）。 |

### 2.2 A03 — Anthropic `claudeCodeToolNames`

| 位置 | 事实 / 原文 |
|---|---|
| `ai/src/api/anthropic-messages.ts:534-539` | `claudeCodeToolNames?: boolean;`；注释说明 OAuth token 下工具以 Claude Code 名（`Bash`/`Read`）发给模型并映射回原名；默认 true。 |
| `ai/src/api/anthropic-messages.ts:543` | `AnthropicMessagesSettings = Pick<AnthropicOptions, "claudeCodeToolNames">`。 |
| `ai/src/providers/anthropic.ts:75-91` | `anthropicProvider(settings?: AnthropicMessagesSettings)` 把 settings 传入 `anthropicMessagesApi(settings)`。 |

### 2.3 A04 — 模型 `rank` / `label`

| 位置 | 事实 / 原文 |
|---|---|
| `ai/src/types.ts:890-897` | `rank?: number;`（小者靠前，跨 provider 同一尺度，未设置为 0）；`label?: string;`（模型列表与搜索旁显示的短注）。 |
| `coding-agent/src/core/model-resolver.ts:292-298` | `bestFuzzyMatch()` 先按 `model.rank ?? 0` 取最小 rank，再在并列者中优先 alias 并按 id 倒序。 |
| `coding-agent/src/modes/interactive/components/model-selector.ts:284-298,344-347` | 选择器按 rank/label 显示与排序（详见 `docs/35:575`）。 |

### 2.4 A05 — Qwen Token Plan thinking

| 位置 | 事实 / 原文 |
|---|---|
| `ai/catalog/providers/qwen-token-plan.ts:41-47` | `// The qwen format turns thinking off with enable_thinking: false, not with a reasoning_effort value, so a model with the toggle supports off even when its effort values lack "none" (#12996).`；随后 `off === null && options.some(toggle) ? { ...effortLevels, off: undefined }`。 |
| `ai/catalog/providers/qwen-token-plan.ts:49-58` | toggle-only 模型用 `thinking_budget` 封顶；仅当 `budget_tokens` 有 `max` 时写 `thinkingTokenBudgetField: "thinking_budget"`，并与 `supportsReasoningEffort: false` 同发。 |

### 2.5 A06 — Google AI Ultra / `google-interactions`

| 位置 | 事实 / 原文 |
|---|---|
| `ai/src/providers/google-ai-ultra.ts:10-14` | 注释：`Not part of builtinProviders(): Google approves each app's client separately, so an app must register its own and add this provider itself.` |
| `ai/src/providers/google-ai-ultra.ts:14-30` | `googleAiUltraProvider(client)` 返回 `id: "google-ai-ultra"`、`baseUrl: https://generativelanguage.googleapis.com/v1beta`、`auth.oauth = lazyOAuth(... loadGoogleAiUltraOAuth(client))`、`models: GOOGLE_AI_ULTRA_MODELS`、`api: googleInteractionsApi()`。 |
| `ai/src/api/google-interactions.ts:46-50` | `GoogleInteractionsOptions.toolChoice` 与 `thinkingLevel` 写入 `generation_config.thinking_level`；缺席表示模型默认。 |
| `ai/src/api/google-interactions.ts:80-184` | `stream()`：凭证门（无 authorization 报 `No credentials for provider: ...`）→ `retryProviderRequest` → SSE step 流 → `interaction.completed` 收尾；提前关闭报 `Google stream ended before interaction.completed`。 |
| `ai/src/api/google-interactions.ts:197-207` | `streamSimple()` 对 Gemini 4 把 `off` 夹到最近可用级别，夹不掉才发 `thinking_level`。 |
| `ai/src/api/google-interactions.ts:364-419` | `StepConverter` 用 wire `index` 管理 `blocks`/`toolArguments`；`function_call` 也登记进 `blocks`，`arguments_delta` 逐段追加，`step.stop` 再解析参数。 |
| `ai/src/api/google-interactions-errors.ts:5-7,78-101` | 429 三分类：每分钟可重试；月度配额与 plan 外模型终态失败。 |

## 3. pi-java 现状与差距（实现前）

| 单元 | 实现前差距 |
|---|---|
| A01/A02 | 目录快照旧，`gpt-6.3-astra` 缺席；OpenAI 族 reasoning 规则未含该模型的 `off=null`。 |
| A03 | `AnthropicMessagesApi` 无 `claudeCodeToolNames` 设置面，OAuth 下工具名没有 Claude Code 改写。 |
| A04 | `ModelInfo` 无 `rank`/`label`；模型目录 DTO、models.json merge、CLI/TUI 选择器均无法表达次级排序与展示短注。 |
| A05 | qwen-token-plan 生成器把 `off` 夹到 `low`；toggle-only 模型缺 `thinking_budget`。 |
| A06 | 无 `google-interactions` 协议、无 Google AI Ultra provider、无对应目录分片与错误分类；`Protocol.fromWire` 的闭集不含该 api。 |

## 4. 改动方案（关键签名与落点）

### 4.1 A01/A02/A05 — vendor 数据与生成器

- `pi-java-ai/catalog-generator/VENDOR.json`：anchor 更新为 `fa1dfe547`，逐文件 sha256 重算；新增 `catalog/providers/google-ai-ultra.ts`。
- `pi-java-ai/catalog-generator/generate-java-catalog.ts`：
  - `catalogSources()` 适配新 `RadiusCatalog`（chat/images/classifiers；R5 下 images/classifiers 传空）；
  - `MODELS_DEV_PROVIDER_KEYS` 增加 `bailing`，修复 ant-ling 空 chat；
  - 注册 `googleAiUltra` provider，`PROVIDER_IDS` 从 23 增至 24；
  - ATTRIBUTION 锚点号更新。
- 产物：`src/main/resources/catalog/*.json` 与 `.manifest.json` 重新生成；chat 665→669，image 77 不变；A06 新分片 `google-ai-ultra.json` 含 4 个 chat 模型。

### 4.2 A03 — Anthropic OAuth 工具名

- `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicStreamSupport.java`：新增 `claudeCodeToolNamesOf()`，缺席/非法值 ⇒ `true`。
- `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicMessagesApi.java`：构造期读入设置并传给 `AnthropicRequestBuilder`。
- `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicRequestBuilder.java`：仅当 `oauth && claudeCodeToolNames` 时改写请求工具名与历史 `tool_use` 名；native tool change 路径同步。

### 4.3 A04 — rank/label 全链

- `pi-java-ai/src/main/java/com/pijava/ai/catalog/ModelInfo.java`：规范构造器末尾增 `Integer rank`、`String label`；保留 16 参便捷构造，旧调用点零改签。
- `CatalogModel`（wire DTO）、`ModelsJsonSchema.ModelDef` / `ModelOverrideDef`：双向保真；`ModelJsonMerge.rebuild` / `mergeOverride` 支持 override 覆盖。
- `pi-java-coding-agent/.../ListModelsCommand.java`、`pi-java-tui/.../ModelSelectorScreen.java`：按 provider/model → rank 排序，label 优先于 displayName。

### 4.4 A06 — Google AI Ultra provider 与车道

- 协议：`Protocol.GOOGLE_INTERACTIONS` 加入闭集，`Protocol.fromWire("google-interactions")` 可解析。
- 新类（均在 `com.pijava.ai.protocol`）：
  - `GoogleInteractionsApi`：POST `<baseUrl>/interactions:createPerUserQuota`；`Authorization: Bearer <apiKey>`；`store:false`、`stream:true`；`ProviderRetry` 承接共享重试；`StatusCapture` 观察终态响应。
  - `GoogleInteractionsBody`：`buildBody(StreamRequest, String)`；transcript → typed steps；同模型带签名 thought 保留，未签名 function call 补 `skip_thought_signature_validator`。
  - `GoogleInteractionsEvents`：`handle(JsonNode)`；wire step index → blocks；`step.start/delta/stop` → pi 事件；`interaction.completed` → usage/status；终态映射 `completed→STOP`、`requires_action→TOOL_USE`、`incomplete→LENGTH`、其余→`ERROR`。
  - `GoogleInteractionsErrors`：`classify(status, headers, body, modelId)`；429 三分类；文案拼接容忍 null 提示。
- 新 provider：`pi-java-ai/src/main/java/com/pijava/ai/provider/GoogleAiUltraProvider.java`，注册进 `ProviderCatalog` 与 `BuiltinModelCatalogs.SHARD_IDS`。
- 凭证边界：本包不含 OAuth/DPoP 登录流；access token 由宿主经 `ApiOptions.apiKey` 注入。缺少凭证时显式报错 `No credentials for provider: google-ai-ultra`。

## 5. 测试计划（RED-first 与变异探针）

### 5.1 RED-first 夹具

- A03：三个 RED 用例（顶层工具表、历史 `tool_use`、native tool change）先落，确认失败后再实现。
- A04：新增 `CatalogModelRankLabelTest`、`ModelsJsonRankLabelTest`、`ListModelsRankTest`，先钉 rank/label 的目录/覆盖/排序行为。
- A06：新增 `GoogleInteractionsWireTest`，9 个用例覆盖请求体、历史转换、SSE 事件、终态、提前关闭、凭证门、429 三分类。

### 5.2 变异探针（必须能杀死）

| 变异 | 预期被哪个测试杀死 |
|---|---|
| 请求体去掉 `store:false` 或改 `stream:false` | `requestPinsStoreFalseStreamTrueStepsToolsAndThinkingLevel` |
| 把 `step.stop` 的 `contentIndex` 门去掉，或 `function_call` 不登记 blocks | `sseStepsBecomeThinkingTextToolcallAndUsage`（tool args 变 `{}`） |
| 429 分类器把 `Boolean quotaAllowance` 直接拆箱 | `perMinute429GoesThroughTheSharedRetryRules`（NPE） |
| 文案拼接用 `List.of(null, ...)` | `perMinute429GoesThroughTheSharedRetryRules`（NPE） |
| `classify()` 传空 `modelId` | `aModelOutsideThePlanFailsAtOnceWithTheSwitchHint`（缺模型名） |
| 月度配额错误也进共享重试 | `monthlyAllowance429IsFinalAndAnnotated`（请求次数 > 1） |
| 历史 assistant 缺模型身份 | `assistantHistoryBecomesThoughtModelOutputAndFunctionSteps`（签名 thought 被剥） |

### 5.3 验收标准

1. `node generate-java-catalog.ts --verify-vendor`：全部 vendored 文件匹配 `VENDOR.json`。
2. `node generate-java-catalog.ts --check`：生成资源匹配提交快照。
3. `mvn -q -o -pl pi-java-ai test`、`mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test`：0 failure / 0 error。
4. `git diff --check`：0 错误（LF/CRLF 提示可接受）。

## 6. 实测结果

| 检查 | 结果 |
|---|---|
| `GoogleInteractionsWireTest` | 9/9 通过 |
| `pi-java-ai` | 2334 tests，0 failures，0 errors，4 skipped |
| `pi-java-coding-agent` | 2139 tests，0 failures，0 errors |
| `pi-java-tui` | 1056 tests，0 failures，0 errors，1 skipped |
| catalog vendor / check | 42 files match `fa1dfe547`；resources match snapshots |
| `git diff --check` | exit 0，仅 LF/CRLF 提示 |
| 目录计数 | 24 shard / 669 chat / 77 image；provider 27；aggregate models 750 |

## 7. 范围边界与后续

- A06b（任务 #64）：pi 的 `auth/oauth/google-ai-ultra.ts` 逐 app OAuth client 登录、DPoP 与 token 注入不在本包。当前车道只消费已注入的 `apiKey`。
- G6：切锚生效后再同步 `docs/map/02` 的 R2 读数；当前锚点 `31f506b8b` 的正式读数不变。
- 文档同步：本包执行记录见 `docs/35-pi-reanchor-design.md:673`；本稿作为包级设计依据，后续 diff 审核按 `docs/00` 步骤 7 回填 `docs/04`。

## 8. 审核清单（步骤 3）

- [ ] pi 事实是否取准（§2 的 file:line 可核）？
- [ ] 方案是否覆盖 A01–A06 台账条目、有无明显设计缺陷？
- [ ] 外部依赖是否变更？（本稿结论：未变更）
- [ ] 是否接受本稿作为事后补档，并要求后续包先审后写？
