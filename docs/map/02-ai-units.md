# L1 单元登记表（AI / Provider，冻结快照）

> **来源**：`9bfb15c2^:docs/map/02-ai.md`（`map/02` 被压缩为“只留差异”前的最后一次完整单元表）。
> **用途**：P13 换锚复测的**单元编号与权重真源**；[02-ai.md](02-ai.md) 只保留差异行，不再承载完整清单。
> **冻结点**：基础表锚点 `56cae782`；文末「新锚点 `a00a5048d` 重测」记录 P12 的 14 个重开＋14 个新增，L1 定格 `246/246＝100%`。
> **当前锚点 `31f506b8b`**：读数 **`246/246＝100%`**（B304 七项已收口，见 [`../04` §1.4](../04-open-items-register.md)）；本表「判定」列是历史快照，不回写。
> **使用规则**：单元编号与权重以本表为准；「判定」列是历史快照，换锚复测时另起判定，不回写本表。
> **编号规则**：来源文档各节自 1 起编号，跨节引用必须带节名（Wire `A1`、Provider `B21`、横切 `#73`、新增 `#114`）；表内 `#` 列保留原文，不改号。
> **已知缺口**：`a00a5048d` 新增的 14 个单元在文末只有叙述（#113–#118 有编号与权重），其余未逐行列表；需要时按 `9bfb15c2^:docs/14`、`docs/15`、`docs/16` 回补。

> 【历史背景】L1 已按固定新锚点重测全部旧计分单元、排除项和新增主流行为。旧 95.1% 不继承；当前账面是重测基线叠加 B264、docs/11、docs/12、docs/13、docs/14、docs/15（B267 第一批）、docs/16（B267 第二批存疑复核）、docs/17（B267 第三批 provider wire）、docs/18（B267 第四批 retry／overflow）、docs/19（B267 第五批 OAuth／device／env＋CLI 权限）与 docs/20（B267 第六批 Faux／deferred）的实施结果。B267 已全闭环，L1 账面 232/232＝100%。docs/16 将 6 个 Java 扩展转作废，分母由 240 缩至 232；跨包百分比不可直接比较。
>
> **状态：B264 已按 [`../10-l1-ai-streaming-rebaseline-design.md`](../10-l1-ai-streaming-rebaseline-design.md) 实施并闭环（2026-11-02）；B265 行为面（#31/#61/#83/#84）已按 [`../11-l1-ai-behavior-rebaseline-design.md`](../11-l1-ai-behavior-rebaseline-design.md) 闭环（2026-11-02）；B265b 目录数据与运行时（#16/#21/#33/#34）已按 [`../12-l1-ai-catalog-data-runtime-design.md`](../12-l1-ai-catalog-data-runtime-design.md) 闭环（2026-11-02）；B263 请求遥测（#106）已按 [`../13-l1-ai-request-telemetry-design.md`](../13-l1-ai-request-telemetry-design.md) 闭环（2026-11-03）；B266 Client Identity（#105）已按 [`../14-l1-ai-client-identity-design.md`](../14-l1-ai-client-identity-design.md) 闭环（2026-11-03）；B267 第一批 usage 与 OpenRouter 账单（#53／#59／#107）已按 [`../15-l1-ai-usage-billing-design.md`](../15-l1-ai-usage-billing-design.md) 闭环（2026-11-03）；B267 第二批（15 个存疑行）已按 [`../16-l1-ai-uncertain-review-design.md`](../16-l1-ai-uncertain-review-design.md) 裁决并闭环（2026-11-03）；B267 第三批 provider wire（#1／#2／#108／#101／#110／#111）已按 [`../17-l1-ai-provider-wire-design.md`](../17-l1-ai-provider-wire-design.md) 实施并闭环，前置 `openai-java 4.96.0` 升级（2026-11-03）；B267 第四批 retry／overflow（#70／#71）已按 [`../18-l1-ai-retry-overflow-design.md`](../18-l1-ai-retry-overflow-design.md) 实施并闭环（2026-11-03）；B267 第五批 OAuth／device／env＋CLI 权限（#43／#44／#45／#50／#112）已按 [`../19-l1-ai-oauth-env-permissions-design.md`](../19-l1-ai-oauth-env-permissions-design.md) 实施并闭环（2026-11-03）；B267 第六批 Faux／deferred（#80）已按 [`../20-l1-ai-faux-deferred-design.md`](../20-l1-ai-faux-deferred-design.md) 实施并闭环（2026-11-04）；B267 全闭环，L1 232/232＝100%。**

## 基准、证据与口径

- `PI_PIN=56cae782341c339d3bb820081f0f9425d8c5b1ec`。
- pi-java B264 实施 HEAD：`d47c9551`；闭合验证由后续文档提交记录。
- B264 终态实跑：`mvn test -pl pi-java-ai -am`，telemetry 80＋AI 1811＝1891 测试，0 失败／0 错误／0 跳过。
- pi 证据列的路径均位于固定提交的 `packages/ai/`；只使用固定 SHA 的 `git show/grep/diff`。Java 证据以 `AI/` 表示 `pi-java-ai/src/main/java/com/pijava/ai/`；其他模块写完整模块名。
- 判定：对齐 1.0／存疑 0.5／缺失 0／作废 0。权重 3＝每轮或默认路径，2＝每会话或常用，1＝低频或内部，0＝排除。
- R2 是已批准的 Provider 范围裁决，不等于“不可达”。R5 排除 codemode、Durable、Chord 等面外子系统；共享主流行为仍计分。
- 粗 wire/provider 行不重复承接已有细行的缺口。A1、A2、B16、B21 只保留表中明确写出的独特责任；streaming、identity、effort、usage 等其余差异只扣细行。

### 规模

| 侧 | 主源码 | 测试 |
|---|---:|---:|
| pi 固定锚点 | 204 文件／28565 行 | 192 文件／47691 行 |
| pi-java 当前工作树 | 262 文件／31551 行 | 224 文件／40354 行 |

旧..新 `packages/ai` 为 258 文件、12347 插入、6366 删除。生成目录和测试不按行数折算缺口。

## A. Wire 适配器

| # | wire adapter | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 责任／备注 |
|---|---|---|---|---|---:|---|
| 1 | `anthropic-messages` | `src/api/anthropic-messages.ts:1197-1214,1270-1285` | `AI/protocol/AnthropicThinking.java`（`thinkingDisabled`／`outputConfigLow`）；`AnthropicRequestBuilder.java`（managed 门）；`AnthropicMessagesApi.java`（盖章排除） | 对齐 | 3 | docs/17 已闭环：managed 顶层固定 low；off 可表达时发 `{type:"disabled"}` 并抑制全部 marker；D 不适用 |
| 2 | `openai-completions` | `src/api/openai-completions.ts:576-598` | `AI/protocol/OpenAICompletionsApi.java`（delta 处理序 reasoning→reasoning_details→content） | 对齐 | 3 | docs/17 已闭环：同 chunk reasoning 先于 content，thinking 块先建；D 不适用 |
| 3 | `openai-responses` | `src/api/openai-responses.ts:1`＋`openai-responses-shared.ts` | `AI/protocol/OpenAIResponsesApi.java`＋`ResponsesStreamProcessor.java` | 对齐 | 3 | 基础车道；行为缺口归 #84/#103/#108/#37 |
| 4 | `azure-openai-responses` | `src/api/azure-openai-responses.ts:181-193` | `AI/protocol/AzureOpenAIResponsesApi.java:87-104` | 对齐 | 1 | 共享 Responses；不另开 Foundry/R2 面 |
| 5 | `google-generative-ai` | `src/api/google-generative-ai.ts`＋`google-shared.ts` | `AI/protocol/GoogleGenerativeAiApi.java`＋`GoogleMessageConverter.java` | 对齐 | 3 | 基础车道；缺口归 #9/#37/#103/#111 |
| 6 | `mistral-conversations` | `src/api/mistral-conversations.ts` | `AI/protocol/MistralConversationsApi.java` | 对齐 | 2 | 基础车道；缺口归 #103/#37 |
| 7 | `pi-messages` | `src/api/pi-messages.ts` | `AI/protocol/PiMessagesApi.java` | 对齐 | 1 | D211：同一 `POST /messages` SSE 协议；细差归 #103/#110；B18 已销号 |
| 8 | `openrouter-images` | `src/api/openrouter-images.ts` | `AI/protocol/OpenRouterImagesApi.java` | 对齐 | 1 | 基础车道；identity 已按 docs/14 闭环 |
| 9 | `bedrock-converse-stream` | `src/api/bedrock-converse-stream.ts:138` | `AI/provider/Protocol.java:16-30` 无 | 缺失 | 0 | R2 |
| 10 | `google-vertex` | `src/api/google-vertex.ts:68` | `AI/provider/Protocol.java:16-30` 无 | 缺失 | 0 | R2 |
| 11 | `openai-codex-responses` | `src/api/openai-codex-responses.ts:242` | `AI/provider/Protocol.java:16-30` 无 | 缺失 | 0 | R2；responseId 不再随本行排除 |
| 12 | `cloudflare-ai-binding` | 固定生产检索仅自身测试 | Java 无 | 作废 | 0 | R1／死代码 |

## B. Provider 端点

| # | provider | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 责任／备注 |
|---|---|---|---|---|---:|---|
| 1 | `anthropic` | `src/providers/anthropic.ts:74-88` | `AI/provider/AnthropicProvider.java:10-15` | 对齐 | 3 | wire/目录另行 |
| 2 | `openai` | `src/providers/openai.ts:9-30` | `AI/provider/OpenAIProvider.java:21-27` | 对齐 | 3 | 双方默认 Responses；B58 等用户确认销号 |
| 3 | `google` | `src/providers/google.ts:6-13` | `AI/provider/GoogleProvider.java:14-17` | 对齐 | 3 | — |
| 4 | `deepseek` | `src/providers/deepseek.ts:6-13` | `AI/provider/DeepSeekProvider.java:14-20` | 对齐 | 3 | — |
| 5 | `mistral` | `src/providers/mistral.ts:6-13` | `AI/provider/MistralProvider.java:14-17` | 对齐 | 3 | — |
| 6 | `moonshotai` | `src/providers/moonshotai.ts:6-13` | `AI/provider/builtin/MoonshotAiProvider.java:15-20` | 对齐 | 2 | 数据归 #34 |
| 7 | `moonshotai-cn` | `src/providers/moonshotai-cn.ts:6-13` | `AI/provider/builtin/MoonshotAiCnProvider.java:15-20` | 对齐 | 2 | — |
| 8 | `zai` | `src/providers/zai.ts:6-13` | `AI/provider/builtin/ZaiProvider.java:15-20` | 对齐 | 2 | — |
| 9 | `zai-coding-cn` | `src/providers/zai-coding-cn.ts:6-13` | `AI/provider/builtin/ZaiCodingCnProvider.java:15-20` | 对齐 | 2 | — |
| 10 | `minimax` | `src/providers/minimax.ts:6-13` | `AI/provider/builtin/MiniMaxProvider.java:15-20` | 对齐 | 1 | M3.1 数据归 #34 |
| 11 | `minimax-cn` | `src/providers/minimax-cn.ts:6-13` | `AI/provider/builtin/MiniMaxCnProvider.java:15-20` | 对齐 | 1 | — |
| 12 | `ant-ling` | `src/providers/ant-ling.ts:6-13` | `AI/provider/builtin/AntLingProvider.java:15-20` | 对齐 | 1 | — |
| 13 | `qwen-token-plan` | `src/providers/qwen-token-plan.ts:8-17` | `AI/provider/builtin/QwenTokenPlanProvider.java:16-23` | 对齐 | 1 | docs/11：密钥链 团队专属→共享 |
| 14 | `qwen-token-plan-cn` | `src/providers/qwen-token-plan-cn.ts:8-17` | `AI/provider/builtin/QwenTokenPlanCnProvider.java:16-23` | 对齐 | 1 | docs/11：显示名／中国端点／密钥链更新 |
| 15 | `qwen-token-plan-individual` | `src/providers/qwen-token-plan-individual.ts:8-17` | `AI/provider/builtin/QwenTokenPlanIndividualProvider.java:16-23` | 对齐 | 1 | docs/11：13 条白名单目录 |
| 16 | `qwen-token-plan-individual-cn` | `src/providers/qwen-token-plan-individual-cn.ts:8-17` | `AI/provider/builtin/QwenTokenPlanIndividualCnProvider.java:15-22` | 对齐 | 1 | docs/11：中国端点＋同一白名单 |
| 17 | `xiaomi` | `src/providers/xiaomi.ts:6-13` | `AI/provider/builtin/XiaomiProvider.java:15-20` | 对齐 | 1 | — |
| 18 | `xiaomi-token-plan-cn` | `src/providers/xiaomi-token-plan-cn.ts:6-13` | `AI/provider/builtin/XiaomiTokenPlanCnProvider.java:15-20` | 对齐 | 1 | — |
| 19 | `xiaomi-token-plan-ams` | `src/providers/xiaomi-token-plan-ams.ts:6-14` | `AI/provider/builtin/XiaomiTokenPlanAmsProvider.java:11-15` | 对齐 | 1 | docs/11：AMS 区域端点 |
| 20 | `xiaomi-token-plan-sgp` | `src/providers/xiaomi-token-plan-sgp.ts:6-14` | `AI/provider/builtin/XiaomiTokenPlanSgpProvider.java:11-15` | 对齐 | 1 | docs/11：SGP 区域端点 |
| 21 | `openrouter` chat | `src/providers/openrouter.ts:13-59` | `AI/provider/builtin/OpenRouterPersonalization.java`；`AI/catalog/RefreshModelsContext.java`；`coding-agent/.../PersonalizedCatalogProvider.java` | 对齐 | 3 | docs/12 已闭环：`/models/user` 收窄、per-key 替换缓存、credential/baseUrl/signal 传播 |
| 22 | `openrouter-images` | `src/providers/images/register-builtins.ts:37-57` | `AI/provider/builtin/OpenRouterImagesProvider.java:25-33` | 对齐 | 1 | — |
| 23 | `ollama` | 固定 `src/models.generated.ts:47-91` 无 | `AI/provider/builtin/OllamaProvider.java:10-17` | 作废 | 0 | Java 扩展；pi 固定锚点无 ollama 分片 |
| 24 | `xai` | `src/providers/xai.ts:7-22` | `AI/provider/builtin/XaiProvider.java:26-32` | 对齐 | 2 | 数据归 #34 |
| 25 | `meta` | `src/providers/meta.ts:7-22` | Java 注册表无 | 缺失 | 0 | R2 |
| 26 | `radius` | `src/providers/radius.ts:26-85`；`catalog/providers/radius.ts:3-6` | `AI/provider/builtin/RadiusProvider.java`；`AI/provider/RadiusLegacyCatalog.java` | 对齐 | 2 | docs/12 已闭环：默认网关 public baseline（28 条）与无 stored 时 legacy `gatewayConfig` 导入 |
| 27 | `typesafe` | `src/providers/typesafe.ts:6-16` | Java 无 | 缺失 | 0 | R2＋R5 分类器 |
| 28 | 其余 18 个长尾（含 `kimi-coding`） | `src/models.generated.ts:47-91`；`src/providers/kimi-coding.ts:7-22` | Java 注册表无 | 缺失 | 0 | R2；Kimi 改协议不自动扩面 |

## ContentBlock 变体

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 1 | `TextContent` 收发 | ContentBlock | `src/types.ts:422-426` | `AI/message/ContentBlock.java:37-42` | 对齐 | 3 | — |
| 2 | `ThinkingContent`／signature | ContentBlock | `src/types.ts:428-436` | `AI/message/ContentBlock.java:63-77` | 对齐 | 3 | 跨模型重放归 #61 |
| 3 | `ImageContent` 收发 | ContentBlock | `src/types.ts:438-442` | `AI/message/ContentBlock.java:86`；`AI/protocol/AnthropicMessageConverter.java:68-94` | 对齐 | 2 | 错误结果图片归 #109 |
| 4 | `UrlImageContent` | ContentBlock | 固定类型无 | `AI/message/ContentBlock.java:97` | 作废 | 0 | Java 扩展；pi 只有 base64 `ImageContent` |
| 5 | `DiffContent` | ContentBlock | 固定类型无 | `AI/message/ContentBlock.java:151-160` | 作废 | 0 | Java/UI 扩展；provider 投影丢弃 |
| 6 | `ToolUseContent` 形状 | ContentBlock | `src/types.ts:444-456` | `AI/message/ContentBlock.java:116-142` | 对齐 | 3 | B264 已闭环；解析行为归 #103/#104 |
| 7 | `ToolUseContent.thoughtSignature` | ContentBlock | `src/types.ts:449` | `AI/message/ContentBlock.java:115-127`；`AI/api/TransformMessages.java:281-305` | 对齐 | 1 | 新错误字段复制随 B264 |
| 8 | `ToolUseContent.namespace` | ContentBlock | `src/types.ts:450-451` | `AI/stream/StreamEvent.java:221-233`；`AI/protocol/ResponseItemHandlers.java:54-70,153-169` | 对齐 | 1 | — |
| 9 | `ToolResultContent` 收发 | ContentBlock | `src/api/openai-completions.ts:1402-1416`；`google-shared.ts:286-316` | `AI/protocol/OpenAICompletionsMessageConverter.java:448-460`；`ResponsesMessageItems.java:143-177`；`GoogleMessageConverter.java:213-257` | 对齐 | 3 | B264 已闭环；错误图片归 #109 |
| 10 | 孤儿 toolCall 合成结果 | ContentBlock | `src/api/transform-messages.ts:179-255` | `AI/api/OrphanToolResults.java:32-120` | 对齐 | 2 | — |
| 11 | `TextContent.textSignature` | ContentBlock | `src/types.ts:416-426` | `AI/message/ContentBlock.java:37-42` | 对齐 | 1 | 跨模型剔除归 #61 |
| 12 | 空 text 块丢弃 | ContentBlock | `src/api/openai-completions.ts:1257-1274` | `AI/protocol/OpenAICompletionsMessageConverter.java:421-441` | 对齐 | 1 | B264 已闭环；多模态数组只滤精确 `""`，不扩成 trim |
| 13 | 跨模型 toolCall id 归一 | ContentBlock | `src/api/transform-messages.ts:148-165` | `AI/api/TransformMessages.java:281-305` | 对齐 | 1 | — |
| 14 | 图片降级占位文本 | ContentBlock | `src/api/transform-messages.ts:62-84` | `AI/api/TransformMessages.java:121-176` | 对齐 | 1 | — |

## StreamEvent 类型

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 15 | `start` | StreamEvent | `src/types.ts:821-823` | `AI/stream/StreamEvent.java:138-139` | 对齐 | 3 | — |
| 16 | `text_start/delta/end` | StreamEvent | `src/types.ts:823-825` | `AI/stream/StreamEvent.java:145-163` | 对齐 | 3 | — |
| 17 | `thinking_start/delta/end` | StreamEvent | `src/types.ts:826-828` | `AI/stream/StreamEvent.java:169-188` | 对齐 | 3 | — |
| 18 | `toolcall_start/delta/end` 形状 | StreamEvent | `src/types.ts:829-831`＋`444-456` | `AI/stream/StreamEvent.java:208-245` | 对齐 | 3 | B264 已闭环；end 携带完整 ToolCall／`argumentsError`；增量解析归 #103 |
| 19 | `done` 载荷 | StreamEvent | `src/types.ts:832-836` | `AI/stream/StreamEvent.java:292-308` | 对齐 | 3 | B116 内部方言继续复核 |
| 20 | `error` 载荷 | StreamEvent | `src/types.ts:837` | `AI/stream/StreamEvent.java:328-369` | 对齐 | 2 | D206：线可见错误体同为 AssistantMessage；`Throwable` 仅内部，投影走 `textOf` |
| 21 | `UsageInfo` 事件 | StreamEvent | 固定类型无独立事件 | `AI/stream/StreamEvent.java:246-269` | 作废 | 0 | Java 扩展；pi 无独立 usage 事件 |
| 22 | `partial.stopReason="pending"` | StreamEvent | `src/types.ts:805-819` | `AI/stream/StreamPartialBuilder.java:31-45` | 对齐 | 1 | — |
| 23 | signature 只改块不增发 delta | StreamEvent | `src/api/anthropic-messages.ts:803-807` | `AI/protocol/AnthropicEventMapper.java:141-151` | 对齐 | 1 | — |

## 模型目录 / 元数据

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 24 | `Model.input` | 元数据 | `src/types.ts:840-850` | `AI/provider/BuiltinModelCatalogs.java:181-190`；`AI/catalog/ModelInfo.java:223-240` | 对齐 | 1 | D207：目录 `input` 逐项映射能力位 |
| 25 | `Model.cost`／tiers | 元数据 | `src/types.ts:849`；`catalog/sources/models-dev.ts:111-151` | `AI/model/PricingInfo.java:25-50` | 对齐 | 2 | 数据刷新归 #34 |
| 26 | `Model.compat` | 元数据 | `src/providers/compat-schema.ts:399-407` | `AI/catalog/ModelCompat.java:311-315,362` | 对齐 | 2 | Responses consumer 归 #108；B156 重建点约束保留 |
| 27 | `Model.baseUrl` | 元数据 | `src/types.ts:840-846` | `AI/catalog/ModelInfo.java:36-38,56-58` | 对齐 | 1 | — |
| 28 | `Model.reasoning` | 元数据 | `src/types.ts:854-862` | `AI/provider/BuiltinModelCatalogs.java:181-187` | 对齐 | 2 | D207：`reasoning`→`THINKING` 一一映射 |
| 29 | `thinkingLevelMap` | 元数据 | `src/types.ts:862-866` | `AI/catalog/ModelInfo.java:51-52,63-67` | 对齐 | 2 | — |
| 30 | `ThinkingLevel` 六档 | 元数据 | `src/providers/model-schema.ts:3-10` | `AI/thinking/ThinkingLevel.java:19-25,37-40` | 对齐 | 1 | — |
| 31 | `ModelsStore` CRUD | 元数据 | `src/models-store.ts:17-44` | `AI/catalog/ModelsStore.java:13-22`；`ModelsStoreOperationOptions.java`；`AbortSignal.java:41-47` | 对齐 | 2 | docs/11 已闭环：operation `signal`、`AbortedException` |
| 32 | store etag／lastModified／checkedAt | 元数据 | `src/models-store.ts:3-15` | `AI/catalog/ModelsStoreEntry.java:13-29` | 对齐 | 1 | — |
| 33 | 图像模型目录 | 元数据 | `src/types.ts:660-680`；`packages/coding-agent/src/core/extensions/types.ts:1980` | `AI/provider/BuiltinModelCatalogs.java#imageCatalog`；`AI/provider/builtin/OpenRouterImagesProvider.java` | 对齐 | 1 | docs/12 已闭环：64 条生成图像目录；扩展 API 仍另行设计 |
| 34 | 内置模型目录数据 | 元数据 | `catalog/sources/models-dev.ts:1-8,224-242`；`catalog/build.ts:80-153` | `pi-java-ai/catalog-generator/`；`AI/provider/BuiltinModelCatalogs.java`；`src/main/resources/catalog/.manifest.json` | 对齐 | 2 | docs/12 已闭环：vendor 锚点生成器＋提交快照，18 分片 600 chat |
| 35 | `samplingParams`／headers | 元数据 | `src/types.ts:850,871-872` | `AI/catalog/ModelInfo.java:52-54` | 对齐 | 1 | — |
| 36 | contextWindow／maxTokens | 元数据 | `src/types.ts:869-870` | `AI/catalog/ModelInfo.java:48-49` | 对齐 | 3 | — |
| 37 | responseModel／diagnostics／duration／responseId（含 AssistantImages） | 元数据 | `src/types.ts:585-615,675`；`src/telemetry.ts:190`；`src/api/openrouter-images.ts:87` | `AI/message/Message.java:165-226`；`AI/api/ImageResult.java:17-30` | 对齐 | 1 | B264 已闭环：六条 chat 车道＋OpenRouter Images；endTurn 仍 Codex/w0 |
| 38 | ToolResult usage／details／duration | 元数据 | `src/types.ts:640-655` | `AI/message/Message.java:386-403` | 对齐 | 1 | D208：三字段同形；`usage`／`details` 取宽类型防模块反向依赖 |
| 81 | `addedToolNames` | 元数据 | 固定 ToolResult 无此键 | `AI/message/Message.java:386-388` 仍有 | 作废 | 0 | R1 清理 |
| 86 | `Model.promptCache` | 元数据 | `src/types.ts:867-868` | `AI/catalog/PromptCacheLifetimes.java:15-31` | 对齐 | 1 | — |
| 87 | Mistral compat | 元数据 | `src/providers/compat-schema.ts:513-521` | `AI/api/Transcripts.java:199-212` | 对齐 | 1 | — |
| 90 | `Model.inputLimits` | 元数据 | `src/types.ts:846-848` | `AI/catalog/InputLimits.java:12-30`；`AI/provider/BuiltinModelCatalogs.java:206-210` | 对齐 | 1 | 数据刷新归 #34 |
| 91 | `samplingParamsByThinkingLevel` | 元数据 | `src/types.ts:873-874` | `AI/catalog/ModelInfo.java:59-60`；`AI/protocol/SamplingParamsWriter.java:43-61` | 对齐 | 1 | — |
| 92 | 统一模型类型系统 | 类型设施 | 非 chat 消费仍为 codemode／扩展 | Java chat/image 分面 | R5 | 0 | B307 补齐图片选项／`imageOutput` 用量；B308 补齐 Radius 图片目录（均出分母） |
| 93 | `nestedCalls` | 元数据 | `src/types.ts:618-650`；`packages/coding-agent/src/core/agent-session.ts:1128`；`core/compaction/utils.ts:33` | `AI/message/NestedToolCalls.java:13-18`；`pi-java-coding-agent/.../NestedCallRecorder.java:134-145`；session/compaction 均有消费 | 对齐 | 1 | 扩展工具与压缩/HTML 是主流消费链；不再按 R5 排除 |
| 94 | 分类器 API／4 适配器 | 分类器 | 固定消费为 codemode／llama 扩展 | Java 无 | R5 | 0 | 新增图片能力不扩主流分母；B307 落地 pi-image 图片协议、B308 落地 Radius 图片目录（均出分母） |

## 鉴权 / base-url / 环境变量

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 39 | env API key 映射 | 鉴权 | `src/env-api-keys.ts:73-127` | `AI/auth/EnvApiKeyResolver.java:84-95` | 对齐 | 3 | 已注册 provider 口径 |
| 40 | `ANTHROPIC_AUTH_TOKEN` | 鉴权 | `src/providers/anthropic.ts:34-40` | `AI/auth/Credentials.java:53-56,115-119` | 对齐 | 2 | — |
| 41 | `ANTHROPIC_OAUTH_TOKEN` | 鉴权 | `src/providers/anthropic.ts:43-47` | `AI/auth/Credentials.java:53-56` | 对齐 | 1 | — |
| 42 | 凭证优先级链 | 鉴权 | `src/providers/anthropic.ts:28-69` | `AI/auth/Credentials.java:98-125` | 对齐 | 2 | — |
| 43 | 七个 OAuth 流 | 鉴权 | `src/auth/oauth/trusted-url.ts:6-9`；`github-copilot.ts:243` | `AI/auth/TrustedHttpUrl.java`；`DeviceCodeFlow.java`（策略选择）；`DeviceCodeConfig.java`（`UriPolicy`／`CompleteUriMode`）；`OAuthProviders.java`（xAI/Kimi） | 对齐 | 2 | docs/19 已闭环（2026-11-03）：HTTP(S) 归一／白名单；xAI `HTTPS_ONLY`、Kimi complete `REQUIRE`；D 不适用 |
| 44 | Radius OAuth | 鉴权 | `src/auth/oauth/radius.ts:55-60,215-221` | `AI/auth/RadiusOAuthHttp.java`（discovery／device 校验） | 对齐 | 2 | docs/19 已闭环（2026-11-03）：discovery 与 device URL 过白名单；四字段真值判据；D 不适用 |
| 45 | device-code＋PKCE | 鉴权 | `src/auth/types.ts:140-150` | `AI/auth/OAuthEvent.java`；`OAuthInteraction.java`（default 降级）；`DeviceCodeFlow.java`／`RadiusOAuthFlow.java`（结构化事件）；`tui/.../LoginDialogScreen.java`（一次性确认） | 对齐 | 2 | docs/19 已闭环（2026-11-03）：结构化 `DeviceCode`，两开关默认 true，TUI 确认只消费一次；D 不适用 |
| 46 | 多 profile 凭证 | 鉴权 | pi 无 | `AI/auth/AuthProfileManager.java` | 作废 | 0 | Java 扩展；pi 无 profile 管理器 |
| 47 | 自定义 provider | 鉴权 | `src/models-store.ts`＋`createProvider` | `AI/provider/ModelsJsonProvider.java` | 对齐 | 2 | D209：静态协议注册表按模型 `api` 派发；不可动态加载 JS 模块 |
| 48 | Vertex ADC | 鉴权 | `src/env-api-keys.ts:160-172` | Java 无 | 缺失 | 0 | R2 |
| 49 | Bedrock 多凭证 | 鉴权 | `src/env-api-keys.ts:174-191` | Java 无 | 缺失 | 0 | R2 |
| 50 | request-scoped `ProviderEnv` | 鉴权 | `src/types.ts:150,160-176`；`src/utils/provider-env.ts:45-51` | `AI/api/ApiOptions.java`（`env`／`withEnv`）；`AI/utils/ProviderEnv.java`；各车道读取点；`coding-agent/.../DefaultProviders.java`（credential env 投影） | 对齐 | 1 | docs/19 已闭环（2026-11-03）：请求覆盖先于进程 env；15 个重建点保真；不移植 Bun 兜底；D 不适用 |
| 89 | Meta OAuth | 鉴权 | `src/auth/oauth/meta.ts` | Java 无 | 缺失 | 0 | R2 |
| 95 | ChatGPT OAuth | 鉴权 | `src/auth/oauth/openai-chatgpt.ts:15-29,162-297` | `AI/auth/ChatGptOAuthFlow.java:39-52,154-161,222-298` | 对齐 | 1 | — |
| 96 | Anthropic copy-code | 鉴权 | `src/auth/oauth/anthropic.ts:23-25,140-306` | `AI/auth/AnthropicOAuthFlow.java:82-292` | 对齐 | 1 | — |
| 97 | 共享 callback server／pages | 鉴权 | `src/auth/oauth/callback-server.ts:78-182` | `AI/auth/LoopbackCallbackServer.java:132-181,226-254` | 对齐 | 1 | 旧“存疑”逐行纠正为对齐 |
| 98 | Anthropic federation | 鉴权 | `src/providers/anthropic.ts:49-69` | `AI/auth/Credentials.java:128-157`；`AI/protocol/AnthropicFederationSupport.java:129-172` | 对齐 | 1 | — |

## token 计量 / usage

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 51 | usage input／output | usage | `src/api/anthropic-messages.ts:719-727,852-880` | `AI/Usage.java:24-32`＋五车道 emitter | 对齐 | 3 | — |
| 52 | usage cacheRead | usage | 四车道现有来源 | `AI/protocol/AnthropicUsageState.java:69-114` 等 | 对齐 | 3 | — |
| 53 | cacheWrite／cacheWrite1h | usage | `src/api/anthropic-messages.ts:864-870` | `AI/protocol/AnthropicEventMapper.java:225-236,249-269`；`AnthropicUsageState.java:102-126` | 对齐 | 3 | docs/15 已闭环（2026-11-03）：delta 覆盖 `cache_creation.ephemeral_1h_input_tokens`，`0` 值合法 |
| 54 | usage reasoning | usage | `src/api/anthropic-messages.ts:872-875` | `AI/Usage.java:29-30`；`AnthropicUsageState.java:85-100` | 对齐 | 2 | — |
| 55 | totalTokens 分量合成 | usage | `src/api/anthropic-messages.ts:725-727,878-880` | `AI/protocol/AnthropicUsageState.java:104-114` | 对齐 | 2 | — |
| 56 | 目录 `calculateCost` | usage | `src/models.ts:1200` 旧能力；新 `1236-1255` | `AI/model/CostCalculator.java:45-75` | 对齐 | 3 | 只评 tiers／1h×2 估算；供应商账单归 #107 |
| 57 | choice.usage 回退 | usage | `src/api/openai-completions.ts:553-563` | `AI/protocol/OpenAICompletionsUsage.java:78-99` | 对齐 | 1 | — |
| 58 | parseChunkUsage 归一 | usage | `src/api/openai-completions.ts:1508-1549` | `AI/protocol/OpenAICompletionsUsage.java:57-75,153-168` | 对齐 | 2 | — |
| 59 | message_start＋逐字段 delta 覆盖 | usage | `src/api/anthropic-messages.ts:849-880` | `AI/protocol/AnthropicUsageState.java:102-126` | 对齐 | 2 | docs/15 已闭环（2026-11-03）：五字段逐字段覆盖；`totalTokens` 重算与计价在 `if (event.usage)` 块外 |

## 横切能力

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 60 | `sanitizeSurrogates` | 横切 | `src/utils/sanitize-unicode.ts:21-24` | `AI/utils/SanitizeUnicode.java:28-55` | 对齐 | 1 | 非法 JSON escape 归 #103/#104 |
| 61 | `transformMessages` 跨模型重放 | 横切 | `src/api/transform-messages.ts:127-177` | `AI/api/TransformMessages.java:278-323` | 对齐 | 3 | docs/11 已闭环：跨模型 thinking 丢弃、textSignature 剥离 |
| 62 | Anthropic cache_control | 横切 | `src/api/anthropic-messages.ts:1526-1539` | `AI/protocol/AnthropicRequestBuilder.java:152-186` | 对齐 | 3 | — |
| 63 | PiMessages thinking 线格 | 横切 | `src/api/pi-messages.ts:245-262` | `AI/protocol/PiMessagesApi.java:166-174` | 对齐 | 1 | D211：`thinking_end` 签名/redacted 装配同形；细差归 #110 |
| 64 | constrained sampling／grammar | 横切 | `src/api/constrained-sampling.ts:173-235` | `AI/protocol/GrammarInputBuffer.java:29-102`；`ResponsesCustomCalls.java:15-111` | 对齐 | 1 | B264 已闭环：append 吃 delta，close 收 authoritative full；initial unsent |
| 65 | 请求 `compat.thinkingFormat` | 横切 | `src/api/openai-completions.ts:865-963` | `AI/protocol/ThinkingFormatWriter.java:56` | 对齐 | 2 | — |
| 66 | stop reason 映射 | 横切 | `src/api/openai-completions.ts:682-692` | `AI/protocol/AnthropicStopReasons.java:22` 等 | 对齐 | 3 | — |
| 67 | `supportsFinishReason` | 横切 | `src/api/openai-completions.ts:682-690` | `AI/protocol/OpenAICompletionsApi.java:383-404` | 对齐 | 2 | — |
| 68 | `assistant-message-frame` | 横切 | 固定文件、导出和引用均删除 | Java 仅残留旧注释 | 作废 | 0 | R1；不再计跨模块存疑 |
| 69 | `simple-options` | 横切 | `src/api/simple-options.ts:18-66` | `AI/api/SimpleOptions.java:106-144` | 对齐 | 2 | — |
| 70 | `ContextOverflow` | 横切 | `src/utils/overflow.ts:39-68` | `AI/utils/ContextOverflow.java:39-69` | 对齐 | 2 | docs/18 已闭环（2026-11-03）：补 LiteLLM `context window exceeded` 与通用 HTTP 413；D 不适用 |
| 71 | `RetryableError` | 横切 | `src/utils/retry.ts:7-125` | `AI/utils/RetryableError.java:38-162` | 对齐 | 2 | docs/18 已闭环（2026-11-03）：补 ChatGPT 工作区限额／z.ai 1308 排除项、7 条瞬断词、状态码独立边界；D 不适用 |
| 72 | `RetryBackoff` | 横切 | `src/utils/retry.ts:144-149` | `AI/utils/RetryBackoff.java:32-36` | 对齐 | 2 | — |
| 73 | `provider-retry` | 横切 | `src/utils/provider-retry.ts:24-68,107-126` | `AI/http/ProviderRetry.java:157-216` | 对齐 | 3 | `noRetryStatuses` 唯一消费者仍 classifier/R5 |
| 74 | Codex transport | 横切 | 唯一读点 Codex | Java 无 | R5 | 0 | R2＋R5 |
| 75 | `DeferredHandle` | 横切 | `src/types.ts:539-548`；Faux 有测试生产 | `AI/message/DeferredHandle.java:28-40` | 对齐 | 1 | D212：类型同形；真实生产入口两侧休眠，挂 D203／#80 |
| 76 | `lazyApi`／`lazyStream` | 横切 | `src/api/lazy.ts:60-122` | `AI/provider/ProviderFactory.java:13-19`；`ProviderRegistry.java:80-86` | 对齐 | 1 | D210：无动态模块加载；同步 setup 失败由宿主转 assistant error |
| 77 | images 入口 | 横切 | `src/images.ts:19-25`；`images-api-registry.ts:38-52` | `AI/api/ImageApi.java:9-18` | 对齐 | 1 | — |
| 78 | Codex session resources | 横切 | 唯一注册者 Codex WS | Java 自有销毁生命周期 | R5 | 0 | — |
| 79 | `validateToolArguments` | 横切 | `src/utils/validation.ts:302-320` | `pi-java-agent-core/.../ToolArgumentsValidator.java:38-78`；`PiToolRunner.java:148-172` | 对齐 | 3 | B264 已闭环：`argumentsError` 先于 schema，禁止 `_raw` 绕过执行 |
| 80 | `FauxProvider` | 测试设施 | `src/providers/faux.ts:265-272,427-443,591-665` | `AI/provider/faux/`（`FauxCore`／`FauxUsageEstimator`／`FauxStreamSynthesis`／`FauxProgrammable`）；`AI/provider/FauxProvider.java`（`programmable` 入口）；`AI/api/StreamApi.java`（deferred 三入口）；`AI/message/AssistantMessage.java:70-86`（`deferred` 组件） | 对齐 | 1 | docs/20 已闭环（2026-11-04）：usage／prompt-cache 估算、增量工具参数分块、deferred 提交／取回／取消；D214–D216 |
| 82 | `SystemMessage` | 横切 | `src/types.ts:551-577` | `AI/message/Message.java:67-79` | 对齐 | 3 | — |
| 83 | `normalizeContext` | 横切 | `src/utils/transcript.ts:6-34` | `AI/api/ContextNormalizer.java:24-44`；`coding-agent/.../DefaultProviders.java:400-410` | 对齐 | 3 | docs/11 已闭环：无条件前置；生产守卫下移 |
| 84 | 工具状态增量／transcript tools | 横切 | `src/utils/transcript.ts:199-263` | `AI/api/TranscriptToolSupport.java`；`TranscriptTools.java`；`Transcripts.java:351-390`；`ResponsesToolChanges.java` | 对齐 | 2 | docs/11 已闭环：三态＋foldedSystemMessages＋changes 通知 |
| 85 | 提示 sections 渲染 | 横切 | `src/utils/text.ts:15-40` | `AI/message/MessageTexts.java:58-90` | 对齐 | 2 | — |
| 88 | `JsonObject` 静态约束 | 横切 | `src/types.ts:491-537` | Java Map＋Jackson | 作废 | 0 | 类型系统材质；pi 编译期约束不参与分母 |
| 99 | Anthropic inline tools | 横切 | `src/api/anthropic-messages.ts:1171-1207,1381-1394` | `AI/protocol/AnthropicToolWire.java:64-89` | 对齐 | 2 | 空 assistant 前 pending-system 位置归 A1 |
| 100 | provider stream events | 横切 | `src/types.ts:220-231`；`packages/coding-agent/src/core/sdk.ts:388-426` | `AI/api/ProviderHooks.java:35-36,67-90`：同一 per-request raw event observer | 对齐 | 1 | 扩展 SDK 是主流面；修正旧 R5 与“Java 零命中”证据 |
| 101 | strict 默认＋Anthropic fallback | 横切 | `src/api/constrained-sampling.ts:141-159`；`anthropic-messages.ts:649-689` | `AI/api/StrictSampling.java`（`prefersJsonSchemaStrictSampling`）；`AI/protocol/AnthropicStrictFallback.java`；`AnthropicToolWire.java`／`AnthropicMessagesApi.java`（请求循环） | 对齐 | 1 | docs/17 已闭环：仅 prefer 工具 400 一次性降级＋diagnostic；`emitStart` 移到请求成功后；D 不适用 |
| 102 | Provider 错误体透传 | 横切 | `src/utils/error-body.ts:130-141` | `AI/utils/ProviderErrors.java:63-110` | 对齐 | 3 | ownedSlice 是 V8 内存细节，不登记 Java D |

## 新锚点新增计分单元

| # | 能力单元 | 类别 | pi 新锚点证据 | Java 证据 | 判定 | 权重 | 台账 |
|---|---|---|---|---|---|---:|---|
| 103 | 增量流式工具参数 | streaming | `src/utils/streaming-json.ts:109-139,447-499`；`src/index.ts:44` | `AI/stream/StreamingJsonParser.java`；`JsonChange.java`；`ToolCallArgumentsStream.java`；`ToolCallSlotKey.java` | 对齐 | 3 | B264 已闭环：每槽独立增量解析；raw/index 不进 ContentBlock |
| 104 | 终局 malformed arguments 报告 | streaming | `src/utils/json-parse.ts:98-120`；`src/types.ts:452-456` | `AI/stream/FinalToolArguments.java:10-45` | 对齐 | 1 | B264 已闭环：完整 parse 失败→`{}`＋raw-text error，不留合法前缀 |
| 105 | Client Identity 与请求头 | identity | `src/utils/identity.ts:4-193`；`src/models.ts:877-896` | `AI/identity/`（`ClientIdentity`／`IdentityHeaders`／`AttributionSetting`）；`AI/api/ApiOptions.java` 含 `identity`；`AI/provider/ConfigurableProvider.java` 预计算 `extra["identityHeaders"]`；8 条车道应用；agent-core／coding-agent 身份来源 | 对齐 | 3 | docs/14 已闭环（2026-11-03）：tri-state merge、三种 UA、四类归因/session 头、`null` 删除；D204（无 `Models` 包装器）、D205（UA 品牌/runtime token 差异） |
| 106 | AI request／poll telemetry | telemetry | `src/telemetry.ts:14-205`；`src/api/lazy.ts:32-85`；`src/models.ts:901-975` | `AI/telemetry/AiTelemetrySchema.java`；`AI/protocol/AiRequestTelemetry.java`；`AI/api/ApiOptions.java` | 对齐 | 1 | docs/13 已闭环：content-free、metrics、500 UTF-16、abort ok；`pi.ai.poll` 观察者已实现，生产入口缺席登记 D203 |
| 107 | OpenRouter provider-reported billing | usage | `src/utils/openrouter-cost.ts:20-54`；`src/types.ts:485` | `AI/Usage.java:37-52`；`AI/utils/OpenRouterBilling.java:66-107`；`OpenAICompletionsUsage.java:76-81` | 对齐 | 2 | docs/15 已闭环（2026-11-03）：BYOK／非 BYOK；键缺席≠显式 null；provider 侧预计算 `extra["openRouterModel"]`；目录估算 #56 不重复扣 |
| 108 | Responses mid-conversation effort | provider wire | `src/api/openai-responses.ts:103-116`；`openai-responses-shared.ts:267-272,401-430` | `AI/protocol/ResponsesMessageConverter.java`（`configurationUpdateEffort`）；`ResponsesMessageItems.java`（历史/队尾 update）；`OpenAIResponsesApi.java`（盖章） | 对齐 | 2 | docs/17 已闭环：顶层固定 medium＋历史/队尾 update；ChatGPT 登录排除；D 不适用 |
| 109 | 错误 tool-result 图片重排 | message shape | `src/api/transform-messages.ts:16-40`；`anthropic-messages.ts:1497-1520` | `AI/protocol/AnthropicMessageConverter.java:164-212`；`AnthropicRequestBuilder.java:282-305` | 对齐 | 1 | B264 已闭环：图片说明与图片移到本轮全部 tool results 之后 |
| 110 | pi-messages `contentIndex` 安全 | provider wire | `src/api/pi-messages.ts:195-205` | `AI/protocol/PiMessagesEvent.java`（`Integer`）；`PiMessagesApi.java`（`validateContentIndex`） | 对齐 | 1 | docs/17 已闭环：start 可等当前块数、其他事件须落已有块；D213（缺键严于 pi） |
| 111 | Gemini JSON-Schema `const` | provider wire | `src/api/google-shared.ts:372-428,455` | `AI/protocol/GoogleJsonSchema.java`；`GoogleMessageConverter.java`（转换后统一改写） | 对齐 | 1 | docs/17 已闭环：string/number const→单值 enum，不改属性名；D 不适用 |
| 112 | pi-ai CLI 凭证文件权限 | auth storage | `src/cli.ts:27-32` | `AI/auth/CredentialFilePermissions.java`；`FileCredentialStore.java`／`OAuthCredentialStore.java`（锁内 body 前收紧） | 对齐 | 1 | docs/19 已闭环（2026-11-03）：新文件与旧文件覆写前 0600；非 POSIX no-op；D 不适用 |

## 差异分类与开放工作包

| 类别 | 结论 |
|---|---|
| 新增主流 | #103–#112；responseId 的 w0 旧排除撤销并归 #37 |
| 修改主流 | A1/A2、#6/#9/#12/#37/#80；#80 已按 docs/20 闭环；#43–#45/#50/#112 已按 docs/19 闭环；#1/#2/#101/#108/#110/#111 已按 docs/17 闭环；#70/#71 已按 docs/18 闭环；#31/#61/#83/#84 已按 docs/11 闭环；B16/B21/#33/#34 已按 docs/12 闭环；#106 已按 docs/13 闭环；#53/#59/#107 已按 docs/15 闭环；docs/16 存疑复核已闭环（6 作废／9 对齐＋D206–D212） |
| 删除／R1 | #68 assistant-message-frame；#81 addedToolNames 与 A12 维持作废 |
| R2/R5 继续 | A9–A11、B20/B22/B23、#48/#49/#74/#78/#89/#92/#94；Kimi 不自动扩面 |
| 回到分母 | #93 nestedCalls 对齐 w1；#100 provider stream events 对齐 w1。扩展/API 消费不自动等于 R5 |
| 继续有效 | 其他逐行“对齐／存疑”项；#97 只纠正旧证据，不制造新缺口 |

| 工单 | 范围 | 当前门 |
|---|---|---|
| B264 | 流式参数、malformed final、grammar、responseId、消息形状、错误传播与执行前校验 | 已按 docs/10 实施并闭环（2026-11-02） |
| B265a | 跨模型 transform、transcript tools、ModelsStore 输入裁决 | 已按 docs/11 实施并闭环（2026-11-02） |
| B265b | v2 目录数据、图像目录、OpenRouter/Radius 运行时目录 | 已按 docs/12 阶段 A/B 实施并闭环（2026-11-02） |
| B266 | ClientIdentity、UA/归因头、Models wrapper 与上层 identity 输入 | 已按 docs/14 实施并闭环（2026-11-03）；D204/D205 登记 |
| B263 | AI request/poll spans、events、metrics、content-free、错误与 abort | 已按 docs/13 实施并闭环（2026-11-03）；D203 登记 poll 无生产入口 |
| B267 | Provider wire、usage、retry/overflow、OAuth/device/env、CLI 权限与 Faux 余量 | 全闭环：usage／billing 按 docs/15；存疑复核按 docs/16；provider wire 按 docs/17；retry/overflow 按 docs/18；OAuth/device/env＋CLI 权限按 docs/19；Faux／deferred 按 docs/20（2026-11-04） |

B58 的事实已纠正为“双侧默认 Responses”，但仍等用户确认销号。B116 的内部 usage 方言和 B156 的 record 重建点约束继续保留。

## 加权汇总

> 以下数值由逐行解析复算；聚合的 w0 长尾 provider 只占一个表行，未加权完成度只使用 125 个计分单位。

| 口径 | 结果 |
|---|---:|
| 计分单位 | **125**：对齐 125／存疑 0／缺失 0 |
| 权重 0 | 43 个计名单位（含 6 个 docs/16 转作废行，其中长尾 provider 聚合展示） |
| 加权 | **232.0/232＝100%** |
| 未加权 | **125/125＝100%** |
| 权重 1 | **53/53＝100%** |
| 权重 2 | **74/74＝100%**（原汇总行的 72/74 与「仅 #80 缺失」矛盾，按逐行复算更正） |
| 权重 3 | **105/105＝100%** |

| 域 | 得分／权重 | 完成度 |
|---|---:|---:|
| Wire 适配器 | 17/17 | 100% |
| Provider 端点 | 37/37 | 100% |
| ContentBlock | 22/22 | 100% |
| StreamEvent | 19/19 | 100% |
| 模型目录／元数据 | 28/28 | 100% |
| 鉴权／env | 21/21 | 100% |
| usage | 21/21 | 100% |
| 横切 | 51/51 | 100% |
| 新增单元 | 16/16 | 100% |

旧账面实际逐行复算为 212/223＝95.1%。其 ContentBlock 域汇总、鉴权域汇总和存疑数量与逐行不一致；本图不继承这些旧汇总错账。

## 黑盒与证据限制

- 固定提交不包含生成后的 `src/providers/data/*.json`。docs/12 起目录内容由 `catalog-generator/`（vendor 锚点规则）对 2026-11-02 提交快照生成；快照哈希与抓取时刻记录在 `snapshots/SOURCES.json`，不虚构锚点内条数。
- pi 测试作为场景文档逐件阅读，未在锚点执行；Java 基线和复跑已实跑。具体行为修复仍须按各设计 RED-first。
- provider SDK 内部、上层 agent/coding-agent/TUI、MCP 与 Chord 是本次支线。只记录公开接口和消费关系，不以静态阅读推断其全部生命周期。

## 新锚点 `a00a5048d` 重测（2026-11-21 预审计 → 2026-11-24 P12 正式）

> 本节保留预审计过程；最终发布读数见本图「加权汇总」段（2026-11-24 P12）。

- **L1 当前读数：246/246＝100%**（2026-11-22 收口后；预审计投影初值 237.5/246 ≈ 96.5%）。旧锚点正式读数 232/232＝100%，在新锚点下不可继承。
- **既有单元重开 14 个（32 权重）**：27 权重仍满分，4 部分（#101 strict 关键字/节点判据、#102 错误文本无 `withCauseDetail`），1 缺失（#76 lazy 初始化取消映射）。**#101／#102／#76 均已于 2026-11-22 补齐**（见下方拆解表 #1–#3）。
- **新增 14 个单元（w14）**：9 已实现（#114 非 strict 根 schema 归一化 3（2026-11-22 复验补齐根白名单，见 [`../15`](../15-l1-residual-audit-followup-design.md)）、#115 空 tools 省略 3、#116 `openai_input_transformations` 2 等；cache policy 0.5 已于 2026-11-22 迁入 ai，见 [`../16`](../16-l1-cache-warming-policy-design.md)），5 缺失中 **#113 Anthropic message threads（w3）与 #118 `refreshModelsAuth`（w2）均已补（2026-11-22）**。
- **8.5 分差额逐项拆解**（旧单元重开 −3.0 ＋ 新增单元 −5.5，可复算）：

| 序 | 缺口 | 权重 | 扣分 | 状态 | 归属 |
|---|---|---:|---:|---|---|
| 1 | #102 错误体透传缺 `withCauseDetail` | 3 | −1.5 | **已补（2026-11-22）** | B289 |
| 2 | #101 strict 逐节点判据／会话级超限记忆 | 1 | −0.5 | **已补（2026-11-22，含无类型节点判据）** | B290 |
| 3 | #76 `lazyApi` 初始化期取消未映射 `aborted` | 1 | −1.0 | **已补（2026-11-22）** | B291 |
| 4 | #118 `refreshModelsAuth` 缺 `configured` 相 | 2 | −2.0 | **已补（2026-11-22）** | B292 |
| 5 | #113 Anthropic message threads | 3 | −3.0 | **已补（2026-11-22，S6–S9）** | `docs/12` 线程包 |
| 6 | cache 策略单元「部分」 | 1 | 0（对齐） | **对齐（2026-11-22）：策略/数字/行为与模块归属均对位**（[`../16`](../16-l1-cache-warming-policy-design.md)） | `docs/16`（迁入 ai） |

> 合计扣分 **8.5 → 0（#6 已迁，`docs/16`）** ⇒ **246/246＝100%（当前）**。#1–#3 属旧单元重开（5 权重、−3.0），#4–#6 属新增单元（6 权重、−5.5）。
> **补全阶梯**：96.5% → 补 #1（+1.5）⇒ 239.0/246＝97.2% → 补 #2（+0.5）⇒ 239.5/246＝97.4% → 补 #3（+1.0）⇒ 240.5/246＝97.8% → 补 #4（+2.0）⇒ 242.5/246＝98.6% → 补 #5（+3.0）⇒ 245.5/246＝99.8% → 核 #6（+0.5）⇒ **246/246＝100%（旧锚点）**。
> #5 的落地面（2026-11-22）：`AnthropicThreadState`（单次消费／`off`／10k／清理）、`AnthropicThreadHash.ofRows`
> （断点前逐行指纹 ＋ 设置签名，绕开「SDK 参数不可序列化」与「`cache_control` 搬移」两个坑）、
> `AnthropicConversationWire`（会话→行→消息，continue 省略 system／tools 且只写尾部行）、
> `AnthropicThreadRequests`（prepare／record）、`AnthropicThreadFallback` ＋ `AnthropicRequestSender`
> （四码重开新线程／去字段置 `off`／诊断 `anthropic_thread_fallback`）、`message-threads-2026-08-12` beta、
> `disableContinuation` 开关。**窄差**：`supportsMessageThreads` 不进 `ModelCompat`，explicit 值走
> `ApiOptions.extra["messageThreads"]`；端点推导比 pi 严一层（需命中 `api.anthropic.com`）。
> **真机冒烟（`api.anthropic.com` 一轮 create ＋ 一轮 continue）经用户裁决豁免（2026-11-22）**：
> 按「代码落地 ＋ `mvn test -pl pi-java-ai` 2241 全绿」收口，不以未跑的冒烟压分。
> #6 的核查结论（S5，2026-11-22）：pi 把缓存预热策略放在 **ai** 并导出（`packages/ai/src/cache-warming.ts`，
> `index.ts` 有 `export * from "./cache-warming.ts"`：`getCacheWarmingDelayMs`／`getPromptCacheTtlMs`／
> `calculateCacheWarmingDecision` 与五个常量）；Java 的同一套数字落在 **coding-agent**
> （`CacheWarmingEconomics`／`CacheWarming`／`CacheWarmer`），ai 侧无对应面。**数字与行为已对位**
> （暖请求 `disableContinuation: true` 于 2026-11-22 复验补入 `DefaultProviders.warmStreamFnFor`，
> 见 [`../14`](../14-l1-residual-alignment-design.md)），差的是**库作者可见的模块归属** ⇒ 0.5 分不虚报、
> 也不因模块归属动代码。迁移已按 [`../16`](../16-l1-cache-warming-policy-design.md) 于 2026-11-22 落地：
> `com.pijava.ai.api.CacheWarmingPolicy` 承载四个常量、`Action`／`Phase`／`Decision` 类型与四个纯函数，
> coding-agent 的 `CacheWarmer`／`CacheWarmingEconomics` 改为消费者；#6 由此改判**对齐**。
> #4 的落地面：`Provider.refreshModelsAuth()`（default 方法，扩展无须改）＋ `RefreshModelsAuth.CONFIGURED`
> 由 `RemoteCatalogProvider` 覆写（pi `remote-catalog-provider.ts:127`）；`Credentials.isConfigured`
> 只判存在、不刷新 OAuth；`ModelCatalogRefresh` 在 `configured` 相下「未配置即跳过网络相、且不解析凭证」
> （pi `models.ts:648-651`）。
> #3 的落地面：`StreamFailures.reasonFor`（`AbortedException`／`InterruptedException`／
> 线程中断位 ⇒ `ABORTED`，否则 `ERROR`）＋ `AbstractChatApi` 的 `streamBlocking` onError 出口。
> **口径**：Java 无 lazy 车道（每请求 eager 构造），只对齐 pi 的可观察终局，不移植 lazy 状态机。
> #2 的落地面：`StrictToolLimitMemory`（会话级 Set、上限 10,000 丢最旧、无会话号不记账、`clear` 释放）＋
> `AnthropicMessagesApi` 的初值（pi `:890`）与命中文案后的记账（pi `:932`）。**逐节点判据**：
> `StrictJsonSchema.makeNodeStrict` 于 2026-11-22 复验补入 pi `constrained-sampling.ts:73-76`
> 的无类型节点拒绝（裸 `enum` 仍算 typed，裸 `const` 不算），见 [`../14`](../14-l1-residual-alignment-design.md)；
> provider 专有谓词仍走 `AnthropicStrictKeywords`／`AnthropicToolWire`／`StrictSampling`（docs/17 已闭环）。
> Codex 三个专属形状（developer item／`max_output_tokens`／`configuration_update`）按 R2 记 w0/N-A，缺失不影响分数，**不阻挡 L1 达 100%**。
> #1 的落地面：`ProviderErrors.withCauseDetail`（cause 链 ≤5 层、最深 message、已含去重、`: ` 拼接）＋
> `fromOpenAi` 的无 status/body 分支、Anthropic 车道的 catch（pi `:1170`）、Google 车道非 `ApiException`
> 分支；`detailed()` 只在文案确有变化时换载体，异常身份保留为 cause。**方言**：Java 异常链无统一 `code`
> 字段，pi 的 `(ECONNREFUSED)` 尾巴不虚构。
- **2026-11-22 复验补记**：#101 的无类型节点判据与暖请求 `disableContinuation` 已在同日晚间补齐
  （见 [`../14`](../14-l1-residual-alignment-design.md)）。**第二次复验**补 #114 的根 schema 白名单、
  pi 公开面 `session-resources` 的清理注册表（含两处状态登记与宿主 `dispose` 接线）以及线程
  「先记账再发终局」的顺序（见 [`../15`](../15-l1-residual-audit-followup-design.md)）。
  L1 其后按 [`../16`](../16-l1-cache-warming-policy-design.md) 迁入缓存策略（#6 改判对齐）⇒ **246/246＝100%**；
  `session-resources` 的单元编号／权重归 P12。
  `mvn test -pl pi-java-ai -am` **2253 测**全绿；`-pl pi-java-coding-agent -am` 全链全绿。
- 已核实 P1（pi-schema coercion/错误文本/悬空 `$ref`）、P2/P2b/P2c（重试、`session-id`、developer 角色、三个 compat 键、Mistral strict、Google `CONTINUATION`、15% 余量）与 P3（目录/默认值）均为真；Codex 专属形状仍按 R2/N/A。
- 新缺口编号 B289–B292（⚠️ 实际未进 [`../04`](../04-open-items-register.md) §1 台账，四项已在 2026-11-22 的 L1 收口里直接落地：`49336f70`／`6d393725`／`c8df0315`／`083d3552`）；正式行级重判与总分发布归 P12。口径见 [`../05-module-alignment-map.md` §1.2](../05-module-alignment-map.md)。
