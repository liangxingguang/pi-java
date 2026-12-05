# 33 - B311 Native Image 体积优化方案

> 【背景摘要】`pi-java.exe` 当前约 232 MiB，用户明确提出“每次构建 exe 太慢、每发现一个 native 运行时错误都要重新构建”。在 B310 已完成反射配置修复和 guard test 后，本稿给出后续体积优化方案：先做低风险打包优化，再逐步用轻量 HTTP 协议层替换官方 provider SDK。Native Image 属产物工程，不进 pi 对齐分母，文档读数维持 `docs/04` 当前值。
>
> 【编号说明】当前工作树最大编号为 `docs/32`，故本稿编号 **33**；B310 已用于 native image 重启与反射配置收口，新工单从 **B311** 起。
>
> 【状态】只做方案，不改代码、不 push。收到“可以开始实现”后才按阶段实施。

## 1. 目标与非目标

| 项 | 内容 |
|---|---|
| 目标 | 在保持单文件分发、同进程多 provider、CLI/Web 双模式的前提下，显著降低 native exe 体积。 |
| 根本问题 | GraalVM native image 把静态可达类和嵌入资源编译进二进制；provider SDK 的大量生成 model 类、反射配置和跨平台 native 库是主要来源。 |
| 顺序 | 先做低风险 packing 优化（A1/A2/A4），再按 Google → OpenAI Chat → OpenAI Responses/Azure → Anthropic 替换 SDK（B1–B4）。 |
| 不做项 | 不按 provider 拆默认 exe；不把 Web 资源外置成用户维护目录；不整体删除 provider SDK 反射配置；不做 UPX/激进 strip；不一次替换三家 SDK。 |
| 用户裁决 | 2026-12-05：Web 资源必须继续内嵌，不能因为省 5.7 MB 增加用户维护成本；同一 exe 必须继续支持 CLI 与 Web 两种模式。 |

## 2. 证据与量化

当前 `pi-java-dist/target/pi-java.jar` 为 174 MB，解压后约 442 MB / 8.3 万个条目。Java 类字节按包前缀统计：

| 包 | 解压后大小 | class 数 |
|---|---:|---:|
| `com/openai` | 185.2 MB | 37,695 |
| `com/anthropic` | 124.6 MB | 19,354 |
| `com/google` | 29.3 MB | 8,421 |
| `com/pijava` | 12.1 MB | 2,784 |
| Kotlin 相关 | 约 16.7 MB | — |

进一步拆分：

- `com/openai/models`：155.4 MB / 30,458 classes
- `com/anthropic/models`：103.4 MB / 16,034 classes
- `com/openai/services`：26.9 MB
- `com/anthropic/services`：18.8 MB

其他可量化项：

- SQLite 全平台 native 库：24.3 MB 未压缩
- Web assets：5.7 MB 未压缩
- native-image 元数据总计约 10 MB 未压缩
- 顶层 `META-INF/native-image/reflect-config.json`：5.4 MB / 17,870 条，主要来自 openai-java SDK，含 wiremock/mockito/junit/gradle 测试类噪音
- `com.anthropic/anthropic-java-core/reflect-config.json`：4.2 MB / 4,923 条
- google-genai + auto-value 配置约 0.78 MB

证据位置：

- SDK 依赖：`pi-java-ai/pom.xml:37-56`
- SDK 版本：`pi-java-bom/pom.xml:41-47`
- native buildArgs：`pi-java-dist/pom.xml:159-163`
- Web runtime 依赖：`pi-java-dist/pom.xml:36-41`
- 反射守卫：`pi-java-dist/src/test/java/com/pijava/dist/ReachabilityMetadataTest.java`
- native smoke：`native-smoke.sh`

### 2.1 官方 SDK 仓库已有优化（2026-12-05 查证）

- **openai-java**：issue [#522](https://github.com/openai/openai-java/issues/522) → PR [#534](https://github.com/openai/openai-java/pull/534)，从 `2.16.0` 起 `openai-java-core` 发布自带 reachability metadata；官方做法是在 release 流程中用 GraalVM agent + 每个 model 类的 JSON roundtrip 测试生成配置。README 同时说明发布 ProGuard/R8 keep rules。
- **anthropic-java**：issue [#406](https://github.com/anthropics/anthropic-sdk-java/issues/406) → PR [#405](https://github.com/anthropics/anthropic-sdk-java/pull/405) / [#407](https://github.com/anthropics/anthropic-sdk-java/pull/407)，`v3.1.0` 起提供 GraalVM native image 支持；已知需要覆盖 `MessageCreateParams$Body`、`JsonField$IsMissing`、`KnownValue` 等序列化模型层级。
- 当前 BOM 锁定的 `openai-java 4.115.0`、`anthropic-java 3.15.0` 已经包含上述元数据；fat jar 里的 5.4 MB / 4.2 MB reflect-config 正是这些官方配置的体现。
- 官方没有轻量 artifact：openai-java 的 models/services 源码分片（PR #1182）仍组装进同一个 `openai-java-core` 发布 JAR，作者明确说收益是编译隔离、未测体积；anthropic-java 按云后端拆模块，不按 model 粒度拆，也没有 Android 或 mobile artifact。
- 官方优化解决的是 **native 能跑通**，不是 **native 产物变小**；全量 reachability metadata 反而会把大量 model 类保持为可达。真正减重只能靠上层只引用实际 API 面后的 R8/native 裁剪，或本方案中的轻量 backend 并存策略。

结论：**SDK 类图是体积根源，反射配置是放大器**。原生 binary 不等于 jar 字节 1:1，但可达类越多，native image 越大、构建越慢。

## 3. 总体约束与共同原则

1. 保持单 exe 分发；Web assets 内嵌，不额外带 `web/` 目录。
2. 保持同进程多 provider；不做默认 provider 分拆 binary。
3. 每个阶段单独提交、单独验证、单独记录 exe 体积。
4. 不删除测试来让改动通过；协议替换必须先建立线格快照测试。
5. 不改 pi 对齐读数；本方案属产物工程与实现重构。
6. Maven 必须使用 JDK 25：`$env:JAVA_HOME="D:\soft\jdk\jdk-25"`；checkstyle 单文件上限 500 行。

### 3.1 抽象边界裁决（2026-12-05）

- **官方 SDK backend 与自定义轻量 HTTP backend 必须并存**。轻量实现不是“替换掉 SDK”，而是在同一 `Provider` / `ChatApi` SPI 下新增一个 backend。
- 业务层只依赖稳定抽象（`Provider`、`ChatApi`、`StreamEvent`、`Usage`、`StopReason` 等），不得感知底层是官方 SDK 还是轻量 HTTP。
- SDK 类型和裸 `JsonNode` 只允许存在于 backend 内部。对上层暴露的 hook/payload 必须是中立类型；若需要兼容旧 hook，由适配层负责转换，不能让 SDK 类型穿透到业务层。
- 迁移策略：每个 provider 增加 backend 选择（`lightweight` / `official`）。JVM full profile 两者都保留、可回退；native 默认 profile 只把 lightweight backend 编译进镜像，以兑现体积收益。
- 对复杂路径（Anthropic federation、Azure 兼容等）允许 official backend 暂时保留为默认；待轻量 backend 通过线格快照和 native smoke 后，再切换默认。
- 因此下文 B1–B4 中“替换 SDK”的表述统一按“**新增轻量 backend，并在 native profile 默认启用；official backend 保留并存**”理解。

## 4. 阶段 A：低风险 native 打包优化

### A1. 加 `--no-fallback`

在 `pi-java-dist/pom.xml` native profile 的 `buildArgs` 增加：

```xml
--no-fallback
```

保留现有：

```xml
--enable-url-protocols=https
--enable-native-access=ALL-UNNAMED
-H:+JNI
```

目的：禁止 native-image 在无法优化时生成 fallback image，避免产物夹带 JVM fallback，也让配置缺失在构建期暴露。

风险：原本可 fallback 成功的构建会直接失败；这是可接受的早失败。

验证：三平台 `./mvnw -Pnative clean package --batch-mode` + `native-smoke.sh`。

### A2. SQLite native 库按平台裁剪

当前 jar 携带全部 OS/架构 SQLite native 库，共 24.3 MB 未压缩。

方案：

- 用 Maven OS profile / property 在 shade 阶段只保留当前平台库：
  - Windows：`org/sqlite/native/Windows/x86_64/sqlitejdbc.dll`
  - Linux：`org/sqlite/native/Linux/x86_64/libsqlitejdbc.so`
  - macOS：`org/sqlite/native/Mac/aarch64/libsqlitejdbc.dylib`
- 同步 `reachability-metadata.json` 的 `sqlitejdbc` resource glob。
- 保留 `Multi-Release: true` 与 `SqliteJdbcFeature`。

风险：三平台都必须跑 smoke，否则某平台运行时找不到 native 库。

### A3. 已取消：Web 资源外置

原方案是把 Web assets 从 exe 移到 exe 同目录的 `web/`，以减少约 5.7 MB 体积。

用户裁决：取消。原因是 pi-java 支持 CLI/Web 两种模式，单文件交付比这点体积更重要；额外目录会增加用户维护成本。

最终决策：Web assets 继续内嵌，不改变现有分发形态。

### A4. 保守裁剪反射配置噪音

只裁明显安全的测试期噪音，不动 provider 运行时配置：

- 顶层 `reflect-config.json` 中 wiremock、mockito、junit、gradle、`ExistingCredentialVisitor*` 等测试类条目
- 顶层 `resource-config.json` 中对应测试资源 pattern
- 不动 `pi-java` 自己的 `reachability-metadata.json`，该文件已有 guard test 覆盖

真正的 SDK 反射配置瘦身，等 B1–B4 移除 SDK 后自然消失。

## 5. 阶段 B：共同前置工作

在 B1 之前先建立线格快照测试。

### 5.1 线格快照

在 `pi-java-ai/src/test/resources/wire/` 下按 provider 保存：

- 请求 URL、headers、body JSON
- SSE `data:` 帧原始 JSON
- 错误 body 与 status

动态字段（request id、时间戳）归一化；语义字段逐字保留。

### 5.2 JSON 构造工具

建议新增：

```text
pi-java-ai/src/main/java/com/pijava/ai/protocol/ProviderWireJson.java
```

用 Jackson 3 `ObjectNode` 构造请求，避免继续依赖 SDK 的 `JsonValue` 和 Jackson 2。

### 5.3 不删除测试

现有 `SdkJsonEscapeHatchTest`、`ResponsesStreamProcessorTimingTest`、`GoogleFunctionResponsePartsSdkTest` 等必须转成线格断言，不能删除。

## 6. B1：Google 轻量 HTTP backend（official SDK 并存）

### 6.1 为什么先做 Google

Google 不是收益最大，而是风险最低、最适合当架构探针：

- 仅 5 个 main 文件直接使用 SDK
- 13 个相关测试
- 无 `onResponse` hook
- 工具调用参数一次给全，不需要跨 chunk 聚合
- 无 federation / OAuth / threads 复杂面

先在这里验证：裸 HTTP 替换、hook 载荷变化、重试/错误投影、SDK 依赖移除、native 体积测量。若方法不成立，代价最小。

### 6.2 涉及文件

- `GoogleGenerativeAiApi.java`
- `GoogleMessageConverter.java`
- `GoogleThinking.java`
- `GooglePayload.java`
- `ProviderRetry.java`
- `ProviderErrors.java`
- `pi-java-ai/pom.xml`
- Google 相关测试、`ProviderRetryTest`、`ProviderErrorsTest`

### 6.3 设计

#### 传输层

把：

```java
client.models.generateContentStream(model, contents, config)
```

替换为 `PiHttpClient.postSse(...)`。

URL、header、query 形态先用快照固定当前 SDK 实际行为，再逐字复刻，不靠猜。

#### 请求构建

`GoogleMessageConverter` 返回 `ObjectNode`/`List<ObjectNode>`，不再返回 SDK `Content/Part`。

必须保留：

- `role:"user"` / `role:"model"` 三分支
- `toolResult` → `functionResponse`
- `functionResponse.parts`
- `thought:true` 和 `thoughtSignature`
- `systemInstruction` 去头逻辑
- explicit null 与未知字段直通

#### Payload hook

`GooglePayload` 保留类名，组件改为 JSON 载体：

```java
GooglePayload(String model, List<ObjectNode> contents, ObjectNode config)
```

保持 `{model, contents, config}` 三段结构，hook 可替换任一段。

这是破坏性 API 变更；外部扩展若依赖旧 SDK 类型需适配。

#### 流式处理

解析每个 SSE `data:` JSON：

- `promptFeedback.blockReason`
- `usageMetadata`
- `candidates[].content.parts[]`
- `part.thought`
- `part.text`
- `part.thoughtSignature`
- `part.functionCall`
- `candidate.finishReason`

逐 chunk 发 partial，不能先收集再发。

#### stop reason

从候选级 `finishReason` 原始字符串读取，保留：

- 未知值不被吞成 `FINISH_REASON_UNSPECIFIED`
- `mapStopReason` 的 18 个枚举值
- `NO_IMAGE` 等 SDK 词表缺项

#### usage

保留 pi 行为：

- `input = promptTokenCount - cachedContentTokenCount`
- 不做 `Math.max(0, ...)` 钳位
- 负 input 是既有测试钉住的行为
- `thoughts` 同时折进 output 和 reasoning

#### 重试与错误

`ProviderRetry` 把 `ofGoogle` 从 SDK 异常投影改为裸 HTTP 异常投影。

保留：

- 默认 0 重试
- 429 + Retry-After
- 指数退避
- Google 无 headers 的特殊路径
- 超 cap 文案逐字一致

`ProviderErrors` 新增 Google 裸 HTTP 错误格式归一。

### 6.4 验证

```bash
mvn -o -pl pi-java-ai -am test "-Dtest=Google*,ProviderRetryTest,ProviderErrorsTest" "-Dsurefire.failIfNoSpecifiedTests=false" -q
mvn -o -pl pi-java-ai test -q
```

然后跑 dist verify 和 native CI，测量体积变化。

### 6.5 预期收益

- google-genai 约 7.5 MB jar
- google-genai / auto-value 配置约 0.78 MB
- 部分 Kotlin 相关类

收益不大，但验证整套方法是否可行。

## 7. B2：OpenAI Chat Completions 轻量 HTTP backend

### 7.1 目标

替换 `openai-java` 中使用最广的 Chat Completions 路径。它是 `OpenAiCompatibleProvider` 的基石，影响 Moonshot、Qwen、Zhipu、Ollama 等大量内置 provider，但核心改动集中在 `OpenAICompletionsApi` 一条车道。

### 7.2 涉及文件

- `OpenAICompletionsApi.java`
- `OpenAICompletionsMessageConverter.java`
- `CompletionToolWire.java`
- `CompletionAssistantMessage.java`
- `CompletionImageWire.java`
- `CompletionsCacheControl.java`
- `CompletionReasoningFields.java`
- `CompletionsCustomChunks.java`
- `OpenAICompletionsUsage.java`
- `OpenRouterFinishReason.java`
- `ProviderRetry.java`
- `ProviderErrors.java`

### 7.3 设计

#### 传输层

改为 `POST {baseUrl}/v1/chat/completions`、`stream: true`，使用 `PiHttpClient.postSse`，保持惰性拉取。

#### 请求构建

用 `ProviderWireJson` 直接构造 body。

必须保留：

- `messages`
- `tools`
- `tool_choice`
- `parallel_tool_calls`
- `reasoning_effort`
- `store`
- developer/system 角色门
- `max_tokens` / `max_completion_tokens` 的 `maxTokensField` 探测
- Kimi 的 system 消息带 `tools` 但没有 `content`
- 显式 `null` 与未知字段直通

#### 流式处理

逐 chunk 读：

- `id`
- `model`
- `choices[].delta.content`
- `choices[].delta.tool_calls`
- `usage`
- `reasoning_content`
- `reasoning_details`
- OpenRouter native reasoning 字段

工具调用继续用现有 `ToolCallAccumulator` 聚合增量。

#### finish_reason

必须保留 `asString()` 语义：未知值落 error 事件，不能抛异常。

#### 重试与错误

保留：

- `x-should-retry`
- `429`
- `Retry-After`
- `retry-after-ms`
- 超 cap 文案逐字一致
- OpenRouter `metadata.raw` 追加
- bodyless 的 `"N status code (no body)"`

#### Hook

`onPayload` 载荷从 SDK `ChatCompletionCreateParams` 改为 `ObjectNode`。

`onProviderStreamEvent` 从 SDK chunk 对象改为原始 `JsonNode`。

这是外部扩展兼容性风险点，需单独记录。

### 7.4 验证

- OpenAI 相关 49 个测试类
- `SdkJsonEscapeHatchTest` 转成线格快照后必须通过
- Chat Completions 版流式惰性时序测试
- 所有内置 provider request wire 测试

注意：B2 单独完成不会明显减小 exe，因为 Responses、Azure、Images、Embedding 仍引用 `openai-java`。OpenAI 体积收益在 B3 完成后兑现。

## 8. B3：OpenAI Responses / Azure / Images / Embedding 轻量 HTTP backend

### 8.1 目标

清掉 `pi-java-ai` 中所有 `com.openai.*` 引用，正式移除 `openai-java` 依赖。

### 8.2 涉及文件

- `OpenAIResponsesApi.java`
- `ResponsesMessageConverter.java`
- `ResponseInputWire.java`
- `ResponsesMessageItems.java`
- `ResponseToolWire.java`
- `ResponsesInputTransformations.java`
- `ResponsesReasoningCapture.java`
- `ResponsesToolChanges.java`
- `ResponsesStreamProcessor.java`
- `AzureOpenAIResponsesApi.java`
- `OpenRouterImagesApi.java`
- `OpenAIEmbeddingApi.java`
- `pi-java-ai/pom.xml`

### 8.3 设计

#### Responses API

裸 HTTP `POST {baseUrl}/v1/responses`、`stream: true`。

`ResponsesStreamProcessor` 改为解析 JSON SSE 事件。

必须保留：

- 增量 text 的惰性发射时序
- reasoning 事件
- tool call 事件
- `response.completed`
- `response.failed`
- usage 双写
- ChatGPT sign-in 四字段裁剪

#### Azure

SDK 原本代劳的部分要自己实现：

- host 后缀识别
- api-version 注入
- deployment path 注入
- Azure 凭证 header

`AzureOpenAIResponsesApi.java:143-200` 已有相关方法雏形，但要补齐 SDK 隐式路径处理，并用快照测试钉死最终 URL。

#### Images / Embedding

`OpenRouterImagesApi`、`OpenAIEmbeddingApi` 改成普通非流式 JSON 请求。

#### 依赖移除

所有 `com.openai.*` import 清零后：

- 从 `pi-java-ai/pom.xml` 移除 `openai-java`
- 清理相关 Jackson 2 使用
- 顶层 `META-INF/native-image/reflect-config.json` 和 `resource-config.json` 随 SDK 一起消失

### 8.4 验证

- Responses 24+ 测试类
- Azure 2 个测试类
- Images / Embedding 相关测试
- `ResponsesStreamProcessorTimingTest`
- `pi-java-ai` 全模块测试
- native CI 测量 exe 体积

### 8.5 预期收益

这是最大收益点：

- `openai-java-core` 约 74 MB jar
- 顶层 `reflect-config.json` 5.4 MB / 17,870 条
- `com/openai/models` 155 MB 未压缩 class

## 9. B4：Anthropic 轻量 HTTP backend（official SDK 并存）

### 9.1 目标

清掉最后一个大 SDK，保留 Anthropic provider 全部语义。

### 9.2 涉及文件

- `AnthropicMessagesApi.java`
- `AnthropicRequestSender.java`
- `AnthropicRequestBuilder.java`
- `AnthropicConversationWire.java`
- `AnthropicToolWire.java`
- `AnthropicThreadWire.java`
- `AnthropicMessageConverter.java`
- `AnthropicCacheBreakpoint.java`
- `ThinkingFormatWriter.java`
- `SamplingParamsWriter.java`
- `AnthropicEventMapper.java`
- `AnthropicStopReasons.java`
- `AnthropicResponseExtras.java`
- `AnthropicThinking.java`
- `AnthropicFederationSupport.java`
- `AnthropicThreadFallback.java`
- `ProviderRetry.java`
- `ProviderErrors.java`
- `pi-java-ai/pom.xml`

### 9.3 设计

#### Messages API

裸 HTTP `POST {baseUrl}/v1/messages`、`stream: true`。

保留：

- `x-api-key` 头，不能改成 `Authorization: Bearer`
- beta 头合并
- system prompt 形态
- cache_control 三源合并
- tool_addition / tool_removal
- thinking adaptive / enabled / disabled

#### 流式事件

`AnthropicEventMapper` 改为解析 JSON 事件：

- `message_start`
- `content_block_start`
- `content_block_delta`
- `content_block_stop`
- `message_delta`
- `message_stop`

保留：

- 未知 stop reason 进 `asKnown()` 语义
- usage 从 `message_delta` 读取
- strict 400 降级判据：`INVALID_REQUEST_ERROR`

#### Threads

`AnthropicRequestSender` 的 threads 一次性重发逻辑必须保留。

#### Federation

`AnthropicFederationSupport` 当前把以下能力交给 SDK：

- RFC 7523 JWT bearer token 交换
- 三级刷新
- 401 invalidate
- 跨请求客户端缓存

建议拆成两个子步：

1. **B4a**：替换普通 API key / bearer 路径，保留 federation 暂用 SDK；
2. **B4b**：federation 测试覆盖足够后，替换 federation 并彻底移除 SDK。

如果 federation 路径不可放弃且风险过高，可保留一个极小的 anthropic federation SDK，但会牺牲部分体积收益。

#### 依赖移除

全部 Anthropic SDK 引用清零后：

- 从 `pi-java-ai/pom.xml` 移除 `anthropic-java`
- 清理 Jackson 2 收敛依赖
- 删除 anthropic 的 4.2 MB reflect-config

### 9.4 验证

- Anthropic 相关 36 个测试类
- federation 专项测试
- threads 专项测试
- strict 降级测试
- `pi-java-ai` 全模块测试
- native CI 三平台 smoke

### 9.5 预期收益

- `anthropic-java-core` 约 46 MB jar
- `com/anthropic/models` 103 MB 未压缩 class
- 4.2 MB 反射配置

## 10. 每阶段统一验收

每个阶段必须满足：

1. 相关模块测试全绿；
2. 不删除测试，只改断言表达形式；
3. 请求线格快照与替换前一致；
4. 流式惰性时序不退化；
5. 重试/错误文案逐字一致；
6. `pi-java-dist verify` 通过；
7. native CI 通过 smoke；
8. 记录 exe 体积变化。

若某阶段导致测试无法在不破坏语义的情况下通过，就停下，不继续下一阶段。

## 11. 风险与待确认项

| 风险/决策 | 说明 |
|---|---|
| hook API 兼容性 | 裸 HTTP 后 `onProviderStreamEvent` 从 SDK 对象改为 `JsonNode`；外部扩展可能受影响。 |
| GooglePayload | 组件类型从 SDK 类型改为 JSON 载体，属破坏性 API 变更。 |
| Azure URL 路径 | SDK 隐式处理 host/api-version/deployment path，需快照钉死。 |
| Anthropic federation | token 交换、缓存、401 invalidate 全部要重写；风险最高，放最后。 |
| Web 模式 | 用户裁决继续内嵌 Web assets，不采用外置目录。 |
| native 体积测量 | jar 字节不等于 exe 字节；每阶段必须实测。 |

## 12. 执行顺序

1. A1 `--no-fallback`
2. A2 SQLite 按平台裁剪
3. A4 反射配置测试噪音裁剪
4. B1 Google 裸 HTTP
5. 触发 native CI，测量体积并验证功能
6. B2 OpenAI Chat Completions
7. B3 OpenAI Responses / Azure / Images / Embedding
8. B4 Anthropic（必要时拆 B4a/B4b）

收到“可以开始实现”后才进入代码改动。
