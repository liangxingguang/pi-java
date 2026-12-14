# 37 - A09 DeepSeek / Groq 兼容重锚设计稿

> 【背景摘要】本稿按 `docs/00` 步骤 2 为 A09（候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00`）出独立设计稿。步骤 3 已审核通过；RED 测试、实现与验收均已完成，详见 §9。
>
> 【编号说明】当前工作树最大编号为 `docs/36-g1-l1-ai-first-batch-reanchor-design.md`，故本稿编号 **37**。
>
> 【台账位置】`docs/35-pi-reanchor-design.md:580`：A09 `DeepSeek Flash system 消息、Groq strict tools 兼容修复`，初判入分母（L1 内置 provider wire 行为）。

## 1. 结论先行

| 问题 | 结论 |
|---|---|
| A09 是否仍有 Java 行为缺口？ | 有，但只剩 Groq 的自定义端点探测；DeepSeek Flash 的目录标志已随首批重锚生成。 |
| 是否新增 provider / shard？ | 否。Java 内置 provider 仍为 27，目录仍为 24 shard；Groq 不在 R2 内置范围。 |
| 是否改外部依赖？ | 否。 |
| 改动面 | `CompatResolver` 的 completions strict 探测 + 一组 RED 回归测试。 |
| 审核后实现量 | 小：一个判据行 + 3 个测试；无新类、无接口签名变更。 |

## 2. pi 事实清单（候选锚点 `fa1dfe547`）

本地 pi 仓库 HEAD 已核对为 `fa1dfe547`。

### 2.1 DeepSeek Flash 的中途 system 消息

`packages/ai/catalog/providers/deepseek.ts:50-56`：

```ts
finalize: (model) => {
    // DeepSeek's /models reports system_prompt_update "in-history" for Flash and
    // "leading-only" for V4 Pro. Live probes agree: Flash keeps a later system message
    // in place with its cached prefix, while V4 Pro moves it into the leading prompt.
    if (model.id === "deepseek-flash") {
        mergeCompat(model as Model<"openai-completions">, { supportsMidConvoSystemMessages: true });
    }
},
```

要点：这是 `finalize` 阶段的**按模型 id**覆盖，只给 `deepseek-flash`；`deepseek-v4-pro` 保持目录缺省（迁移到 leading prompt）。

### 2.2 Groq 的 strict tools

`packages/ai/catalog/providers/groq.ts:13-15`：

```ts
// Groq enforces strict schemas only for response_format, not for tool calls: it validates generated tool arguments
// against the schema without constraining them, so strict tools turn omitted optional arguments into 400 errors.
compat: { "openai-completions": { supportsStrictMode: false } },
```

要点：Groq 的 strict 关闭是 **provider 级目录 compat**，作用于 `openai-completions` 车道的工具调用；不是 detectCompat 的五否定缺省之一。

## 3. pi-java 现状与差距

### 3.1 DeepSeek Flash：数据已到位，缺钉子

`pi-java-ai/src/main/resources/catalog/deepseek.json` 中（已由首批重锚生成）：

- `chat:deepseek-flash`：`compat.supportsMidConvoSystemMessages = true`，且 `supportsStrictMode = true`、`thinkingFormat = "deepseek"`；
- `chat:deepseek-v4-pro`：无 `supportsMidConvoSystemMessages` 键（Java 侧为 `null`）。

`CompatResolver.java:389` 用 `pick(c.supportsMidConvoSystemMessages(), midConvoSystemMessages)`，显式目录值优先于 completions 探测值 `FALSE`（`CompatResolver.java:120`），所以运行时行为已经对齐。**缺口只是没有回归测试钉住这个数据契约**，后续重生成目录可能把它悄悄丢掉。

### 3.2 Groq：自定义端点探测未覆盖

`pi-java-ai/src/main/java/com/pijava/ai/catalog/CompatResolver.java:76-88` 现行判据：

```java
var isDeepSeek = provider.equals("deepseek") || url.toLowerCase(Locale.ROOT).contains("deepseek.com");
var detectedStrictMode = !isMoonshot && !isTogether && !isCloudflareAiGateway
    && !isNvidia && !isCerebras;
```

`detectedStrictMode` 经 `CompatResolver.java:127` 进入 `resolved(...)`，再在 `CompatResolver.java:397` 落到 `supportsStrictMode`。Java 没有内置 `groq` provider/shard，内置模型无法被 pi 的 provider 级 compat 覆盖；但用户可通过 `models.json` 自定义 `provider: "groq"` 或 `baseUrl: https://api.groq.com/...` 的模型。当前这类模型会得到 `supportsStrictMode = true`，与 pi 的 Groq provider 行为相反，可能把省略可选参数的 strict 工具调用发出去并收到 400。

## 4. 改动方案（关键签名）

### 4.1 `CompatResolver` 判据

在 `forCompletions` 的探测段增加 Groq 识别，并并入 strict 否定合取：

```java
var isGroq = provider.equals("groq") || url.contains("api.groq.com");
var detectedStrictMode = !isGroq && !isMoonshot && !isTogether
    && !isCloudflareAiGateway && !isNvidia && !isCerebras;
```

保持不变的部分：

- `resolved()` 签名不动，`withCompletions()` 不动，`ModelCompat` 字段不动；
- `pick(c.supportsStrictMode(), strictMode)` 的显式优先语义不动 —— models.json 显式写 `supportsStrictMode: true` 仍能覆盖探测；
- 不新增 `groq` provider 或 shard，不扩 R2；内置 provider 数维持 27。

### 4.2 RED 测试（新增 `A09CompatReanchorTest`）

| 用例 | 断言 |
|---|---|
| `deepSeekFlashKeepsMidConversationSystemMessages` | `BuiltinModelCatalogs.catalog("deepseek").find(ModelId.of("deepseek","deepseek-flash"))` 的 `compat().supportsMidConvoSystemMessages()` 为 `true`；`deepseek-v4-pro` 为 `null`。 |
| `customGroqEndpointDisablesStrictMode` | 构造 provider=`groq`、baseUrl=`https://api.groq.com/openai/v1` 的 `ModelInfo`，`CompatResolver.forCompletions(model)` 的 `supportsStrictMode()` 为 `false`。 |
| `explicitStrictModeStillWinsForGroq` | 同一 Groq 模型上显式 `supportsStrictMode=true` 时解析结果仍为 `true`，证明只改探测缺省、不覆盖用户显式配置。 |

夹具优先落在 RED：先跑上述测试确认失败/缺钉，再改 `CompatResolver`。DeepSeek 用例在首批重锚后已会绿，作为锁数据契约的守卫；Groq 两例应红。

## 5. 变异探针

| 变异 | 预期杀死它的测试 |
|---|---|
| 生成目录删掉 `deepseek-flash` 的 `supportsMidConvoSystemMessages` | `deepSeekFlashKeepsMidConversationSystemMessages` |
| 把 `supportsMidConvoSystemMessages` 错加给 `deepseek-v4-pro` | 同上（第二断言） |
| `CompatResolver` 不加 `isGroq` | `customGroqEndpointDisablesStrictMode` |
| 把 `pick` 改成探测覆盖显式值 | `explicitStrictModeStillWinsForGroq` |
| 把 strict 关闭误判施加到普通 OpenAI 兼容 provider | 现有 `CompatResolverTest` 的 strict 缺省用例 |

## 6. 验收标准

1. 新增测试类 3 个用例全绿；`mvn -q -o -pl pi-java-ai test` 0 failure / 0 error。
2. `mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` 0 failure / 0 error。
3. 不重新生成目录（本包不改 vendor/snapshot）；`node generate-java-catalog.ts --check` 仍通过。
4. `git diff --check` exit 0。
5. `docs/35` §15.2 增加 A09 完成记录；`docs/04`、`docs/05`、`docs/map/02` 的读数变化按 G6 切锚节奏处理，本包不改当前锚点读数。

## 7. 范围边界

- 不新增 Groq 内置 provider（R2 未批准；pi 自身也要求应用自行注册 provider）。
- 不改 pi 的 `provider.compat` 生成管线；Groq 没有 vendor 文件，本包只修 Java 自定义端点探测。
- 不触碰 A10/A11；它们按 L1 顺序在 A09 闭环后单独出设计稿。

## 8. 审核清单（步骤 3）

- [x] §2 的 pi `file:line` 与原文是否准确？
- [x] 是否同意“Groq 只修自定义端点探测、不新增内置 provider”的范围？
- [x] 是否同意 DeepSeek 部分只补回归钉子、不再改生成目录？
- [x] 外部依赖是否变更？（结论：未变更）

审核结论：通过；随后按本稿进入 RED → GREEN 实施。

## 9. 实施与验证记录

### 9.1 RED → GREEN

| 阶段 | 证据 |
|---|---|
| RED | `mvn -q -o -pl pi-java-ai -Dtest=A09CompatReanchorTest test`：3 tests、1 failure；`customGroqEndpointDisablesStrictMode` 报 `Expecting value to be false but was true`。DeepSeek 数据契约与“显式值优先”两个用例当时已绿。 |
| GREEN | 同一命令修复后通过。`CompatResolver.forCompletions` 增加 `isGroq = provider.equals("groq") || url.contains("api.groq.com")`，并入 `detectedStrictMode` 六否定；`resolved(...)` / `pick(...)` 签名与显式值优先语义未变。 |

### 9.2 收口验证（JDK 25 / Maven offline）

| 验证项 | 结果 |
|---|---|
| `mvn -q -o -pl pi-java-ai test` | 2337 tests，0 failures，0 errors，4 skipped |
| `mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` | coding-agent 2139 tests / 0 failures / 0 errors；TUI 1056 tests / 0 failures / 0 errors / 1 skipped |
| `node generate-java-catalog.ts --check` / `--verify-vendor` | `42 vendored files match VENDOR.json (fa1dfe547).`；`Catalog resources match the committed snapshots.` |
| `git diff --check` | exit 0；仅有 LF/CRLF 自动转换提示 |

### 9.3 范围确认

A09 未改 vendor、snapshot 或生成目录；目录仍为 24 shard / 669 chat / 77 image。Groq 未新增内置 provider 或 shard，DeepSeek 数据随首批重锚已生成，本包只补运行时探测判据与回归钉子。未提交、未推送。
