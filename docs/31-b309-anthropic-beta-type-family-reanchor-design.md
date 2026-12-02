# 31 - B309 Anthropic beta 类型族重锚设计稿（结构性可选）

> 【背景摘要】本稿评估把 Anthropic 车道从 stable 类型族＋raw JSON 逃生通道，迁到 `anthropic-java 3.15.0` 的 beta 类型族。这是**结构性可选项**，不是对齐缺口：当前 `docs/05` 读数为 `1,397/1,397＝100%`，`docs/04` §1.3 无未结项。本稿只做设计，未写代码、未 push。
>
> 【编号说明】按项目约定取“当前工作树现存最大编号 + 1”：现存最大为 `docs/30-claude-style-ui-design.md`，故本稿编号 **31**；旧对话里提到的 `docs/12` 是当时基线下的占位说法，不再沿用。
>
> 【审核结论（2026-12-02）】用户选择**方案 A：维持现状**。B309 不实施 beta 类型族重锚；§8 的线格与线程项不适用。本稿作为结构性可选项的评估记录保留，不改代码、不改读数。
>
> 【审核关口】步骤 3 是硬性闸门。原方案选择已完成；若以后重启该可选项，需重新审核 §1 与 §8 后再进入 RED-first 实现。外部依赖版本**不变**，仍为 `anthropic-java 3.15.0`。

## 1. 结论先行

| 问题 | 结论 |
|---|---|
| beta 类型族能否表达 `tool_addition` / `tool_removal` / `tool_definition`？ | **能**，且是声明变体，不再需要未知 JSON 变体直通。 |
| beta 类型族能否表达 system role 消息与消息级 `output_config`？ | **能**，`BetaSystemMessageParam.outputConfig()` 与 `BetaSystemMessageOutputConfig.Effort` 都是声明字段。 |
| beta 类型族能否表达 `temperature`？ | **不能**。stable 与 beta 的 `MessageCreateParams` 都没有 `temperature`；仍只能 `putAdditionalBodyProperty("temperature", JsonValue.from(...))`。 |
| beta 类型族能否无损替换当前 raw 承载点？ | **不能**。SDK 序列化键序由 SDK 决定，现有逐字节断言钉的是 pi 键序；整族迁移还会改变 `rowKeys` / `settingsKey` 的取值，造成线程前缀跨版本不兼容。 |
| 推荐做法 | 若目标是“零线格风险”，**不做**，维持 `docs/04` §2 已记录的 raw 承载点；若目标是“类型纯度”并接受破坏性变更，走方案 B。 |

**三个候选：**

- **方案 A（维持现状，默认推荐）**：不迁移。`docs/04` §2 已明确这些 raw 点是线格承载点、不是功能缺口，且已有 7 类回归测试守住。
- **方案 B（整族重锚，本稿的实施候选）**：切到 `client.beta().messages()`，请求/工具/消息/事件全走 beta 类型族；接受线格语义等价但逐字节可能变化、线程指纹需版本化处理。
- **方案 C（局部类型化）**：在内部用 beta 类型做构造与校验，最终仍由现有 raw writer 按 pi 键序输出。类型安全收益有限、代码量增加，不推荐单独实施。

> 本稿以下按**方案 B**写实施路径；若你选择 A，则本稿归档、不改任何代码。

## 2. pi / SDK 事实清单

### 2.1 当前 raw 承载点（源码证据）

| 承载点 | 位置 | 事实 |
|---|---|---|
| 消息整条 raw 回读 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicConversationWire.java:218-233` | `Row.toParam()` 手工造 `{role, content[], output_config?}` ObjectNode，再 `mapper.convertValue(node, MessageParam.class)`。 |
| 工具增删块 raw 构造 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicToolWire.java:257-266`、`:276-290` | `toolReferenceBlock` 与 `toolDefinitionBlock` 构造 LinkedHashMap 后走 `rawContentBlock`。 |
| raw 逃生通道本体 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicToolWire.java:301-308` | `mapper.treeToValue(mapper.valueToTree(block), ContentBlockParam.class)`；注释明确只因这些块“只存在于 `com.anthropic.models.beta.messages.*`”。 |
| temperature / fallbacks raw 属性 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicRequestBuilder.java:243-261` | 四重门后 `putAdditionalBodyProperty("temperature", ...)`；`fallbacks` 亦为 raw body property。 |
| 指纹从 extras 取回 temperature | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicRequestBuilder.java:298-311` | `settingsKey()` 从 `_additionalBodyProperties()` 移除 `temperature` 并保留第 8 槽；缺席为空串。 |
| API_KEY 直写头 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicMessagesApi.java:123-126` | `builder.putHeader("x-api-key", auth.value())`，因为 3.15 的 `apiKey(...)` 改发 Bearer。 |
| 入站事件族 | `pi-java-ai/src/main/java/com/pijava/ai/protocol/AnthropicMessagesApi.java:272` | `HttpResponseFor<StreamResponse<RawMessageStreamEvent>>`，stable 事件族。 |
| 台账约束 | `docs/04-open-items-register.md:85` | 三处 raw 承载点被登记为“线格承载点，不是功能缺口”，并列明必须回归的 7 个测试类。 |

### 2.2 beta 类型族（本地 jar 字节码证据）

jar：`C:/Users/11959/.m2/repository/com/anthropic/anthropic-java-core/3.15.0/anthropic-java-core-3.15.0.jar`。聚合包 `anthropic-java-3.15.0.jar` 不含模型类。

| 需求 | beta 类型 | 关键签名 |
|---|---|---|
| 服务入口 | `com.anthropic.client.AnthropicClient` / `com.anthropic.services.blocking.BetaService` | `beta()` → `messages()` → `createStreaming(com.anthropic.models.beta.messages.MessageCreateParams)` |
| 消息联合 | `com.anthropic.models.beta.messages.BetaMessageParam` | `ofUser` / `ofAssistant` / `ofSystem(BetaSystemMessageParam)`，`Role` 含 `SYSTEM` |
| system 消息 | `BetaSystemMessageParam` | `ofBlocks(List<SystemMessageContentBlock>)`、`outputConfig()` |
| system 内容块 | `BetaSystemMessageParam.Content.SystemMessageContentBlock` | `ofToolAddition(...)` / `ofToolRemoval(...)`，含 `BetaToolChangeToolDefinitionParam` / `BetaToolChangeToolReference` 重载 |
| 消息级 effort | `BetaSystemMessageOutputConfig` | `builder().effort(BetaSystemMessageOutputConfig.Effort)` |
| 工具增删 | `BetaRequestToolAdditionBlock`、`BetaRequestToolRemovalBlock` | `Tool.ofReference(...)` / `Tool.ofDefinition(...)`，`cacheControl()` |
| 工具定义 | `BetaToolChangeToolDefinitionParam`、`BetaTool`、`BetaToolUnion` | `definition()`；`BetaTool.Builder` 有 `name` / `description` / `inputSchema` / `strict` / `eagerInputStreaming` / `deferLoading` / `cacheControl` |
| 请求参数 | `com.anthropic.models.beta.messages.MessageCreateParams` | `addMessage(BetaSystemMessageParam)`、`systemOfBetaTextBlockParams(...)`、`outputConfig(BetaOutputConfig)`、`tools(List<BetaToolUnion>)`、`betas(...)`、`putAdditionalBodyProperty(...)` |
| 入站事件 | `BetaRawMessageStreamEvent` | 与 stable `RawMessageStreamEvent` 不同族 |

### 2.3 三个“不能”

1. `temperature`：beta 参数族同样未建模，必须保留 raw body property 与 `settingsKey()` 的第 8 槽。
2. 逐字节线格：beta SDK 的序列化键序由 SDK 控制，`SdkJsonEscapeHatchTest` 中 `{content, role, output_config}` 和块内 `{text, type}` 的 pi 顺序不能假定保持。
3. 跨版本线程前缀：`AnthropicConversationWire.Row.key()` 与 `AnthropicRequestBuilder.settingsKey()` 依赖 stable SDK 的 `toString()`；换 beta 后取值改变，已持久化的前缀哈希与新算法不兼容。

## 3. 现状差距

当前没有“能力缺口”：pi 的可观察行为由 7 个测试类守住，`docs/04` §2 已把 raw 承载点定性为线格约束。所谓“结构性可选”仅指实现形态：stable 参数族以 raw 逃生通道承载 beta 形状，而 beta 类型族原生建模这些形状。

差距不在行为，而在**类型表达力、维护成本与破坏性边界**：

- 类型表达力：beta 有声明变体，stable 没有；
- 维护成本：raw writer 要自己保证键序、转义、未知变体直通；
- 破坏性边界：迁移会同时触碰请求构造、出站服务入口、入站事件映射与线程指纹。

## 4. 方案 B 改动方案（关键签名）

| 文件 | 改动 |
|---|---|
| `AnthropicRequestBuilder` | `buildParams(...)` 返回 beta `MessageCreateParams`；`Builder` 改用 `com.anthropic.models.beta.messages.MessageCreateParams.builder()`；`settingsKey(MessageCreateParams params, List<String> betas)` 改接 beta 参数，temperature 仍从 extras 取，槽序不变。 |
| `AnthropicConversationWire` | `Row.toParam()` 返回 `BetaMessageParam`；system 行用 `BetaMessageParam.ofSystem(BetaSystemMessageParam.builder().content(ofBlocks(...)).outputConfig(...).build())`；`key()` 改走显式规范投影，不再依赖 SDK `toString()`。 |
| `AnthropicToolWire` | `toolReferenceBlock` / `toolDefinitionBlock` 返回 beta 内容块；`rawContentBlock(...)` 删除；`toDefinitionJson(...)` 改产出 `BetaTool` 并用 `BetaToolUnion.ofBetaTool(...)`。 |
| `AnthropicCacheBreakpoint` | 拆出 beta 块包装：`withCacheControl(BetaContentBlockParam, ...)`；stable 版仅在方案 A/C 保留。 |
| `AnthropicMessagesApi` | client 入口改为 `client.beta().messages().createStreaming(...)`；事件类型改为 `BetaRawMessageStreamEvent`；API_KEY 仍直写 `x-api-key`，不调用 `apiKey(...)`。 |
| `AnthropicRequestSender` / `AnthropicEventMapper` | 请求/事件泛型改为 beta 类型；`mapEvent(...)` 签名改接 `BetaRawMessageStreamEvent`。测试若反射取签名，同步更新。 |
| `AnthropicThreadWire` / 线程指纹 | 新增指纹版本：新会话 `v2|...`，旧会话保留 legacy 判定路径；具体兼容策略见 §8。 |
| 新增类（必要时） | 按 Checkstyle 单文件 500 行上限拆分 beta 工具适配与指纹投影，避免续写长文件。 |

**明确不改**：`temperature` / `fallbacks` 的 raw body property；API_KEY 的头策略；`docs/05` 与 `docs/09` 的 100% 读数（本项为结构重构、非对齐缺口）。

## 5. RED 测试计划与变异探针

先落夹具、确认红，再改实现：

1. `BetaTypeFamilyWireTest`（新增）：出站体断言 system 块数组、`tool_removal` / `tool_addition` 引用与内联定义、消息级 `output_config.effort`；用树级断言，不钉 SDK 键序。
2. `SdkJsonEscapeHatchTest`：保留 temperature raw 属性与 additional-body null 用例；把 pi 逐字节断言改为“语义树 + pi 兼容写入器”两层，若最终选择不保留 pi 字节序则删除对应逐字节用例并在设计里留痕。
3. `AnthropicToolChangesWireTest` / `AnthropicCacheControlWireTest`：夹具切到 beta 事件与 beta 块；保留重复 `type` 键回归、断点落点与 beta 头协商断言。
4. `AnthropicEffortMarkerWireTest`：历史/active marker 改断言 beta 声明字段；保持顶层 effort 与消息级 effort 分离。
5. `AnthropicThreadFingerprintTest` + 新增迁移用例：相对断言保留；新增 `v2` 版本前缀、旧会话 legacy 路径、temperature 第 8 槽不变三项。
6. `AnthropicAuthKindTest` / `AnthropicFederationTest` / 事件映射测试：SSE 夹具改 beta 反序列化；BEARER/OAUTH/API_KEY 三分支与 federation token 交换不变。
7. **变异探针**：
   - 把 `ofToolRemoval(...)` 换成 `ofToolAddition(...)`，应让工具变更用例失败；
   - 把 `BetaSystemMessageOutputConfig.Effort.HIGH` 改成 `LOW`，应让 effort marker 用例失败；
   - 删掉 temperature raw property，应让 `AnthropicThreadFingerprintTest` 第 8 槽用例失败。

## 6. 验收标准

- JDK 25：`mvn -o -q clean verify -Dfrontend.skip=true` 全仓通过（15/15 reactor 条目），Checkstyle 0 违规、SpotBugs 0 finding。
- 定向测试：上述 7 个原测试类 + `BetaTypeFamilyWireTest` 全绿；三个变异探针均按预期失败，恢复后全绿。
- 文档：`docs/04` §2 改写 Anthropic 3.15 约束（beta 承载点、temperature 仍需 raw、线程指纹版本）；`docs/05` / `docs/09` 读数维持 100% 并注明结构性重构不出分母。
- 提交粒度：每个可独立编译步骤一次本地 commit；**不 push**，直到用户再次明确指示。

## 7. 风险与待拍板

| 风险 | 影响 | 待拍板 |
|---|---|---|
| 逐字节键序变化 | pi 兼容线格从“字节相同”降为“语义相同”；`SdkJsonEscapeHatchTest` 需重写 | 是否接受？若不接受，选方案 A/C |
| 线程前缀跨版本不兼容 | 升级前已持久化的 Anthropic 线程可能重新判前缀 | 选 `v2` 版本前缀双读，还是接受一次性断线程？ |
| beta 事件反序列化 | SSE 夹具需验证与 beta 事件族兼容 | 通过 RED 阶段实测决定，不预设结论 |
| `thinking` raw 树 / `fallbacks` | beta 有声明类型，但本仓最小形状是否等价未实证 | 本稿标为“保留 raw，后续独立探针”，不纳入本次迁移 |

## 8. 审核清单

请只回答三类问题：

1. 选 **A（维持现状）**、**B（整族重锚）** 还是 **C（局部类型化）**？本稿推荐 A；若选 B，继续回答下面两项。
2. 是否接受逐字节线格改为语义等价（§7 第 1 项）？
3. 线程前缀采用 `v2` 双读兼容，还是接受一次性断线程（§7 第 2 项）？

通过后回复“可以开始实现”，我再按 RED-first 进入实现；否则按评论改稿。
