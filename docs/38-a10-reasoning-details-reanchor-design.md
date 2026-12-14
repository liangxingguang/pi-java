# 38 - A10 OpenAI Completions reasoning_details 增量合并重锚设计稿

> 【背景摘要】本稿按 `docs/00` 步骤 2 为 A10（候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00`）出独立设计稿。步骤 3 已审核通过；RED 测试、实现与验收均已完成，详见 §9。
>
> 【编号说明】当前工作树最大编号为 `docs/37-a09-compat-reanchor-design.md`，故本稿编号 **38**。
>
> 【台账位置】`docs/35-pi-reanchor-design.md:581`：A10 `OpenAI completions reasoning_details 增量合并修复`，初判入分母（流式 wire 正确性，低权重，L1）。

## 1. 结论先行

| 问题 | 结论 |
|---|---|
| A10 是否仍有 Java 行为缺口？ | 有。Java 侧仍是旧锚点的“严格校验 + 无条件相邻合并”。 |
| 缺口落在哪？ | 流式 `reasoning_details` 的**入口校验**与**增量合并判据**，不是请求回放。 |
| 是否改外部依赖？ | 否。 |
| 改动面 | `CompletionReasoningDetails` 增加流式 parse、同 `index` 合并、公共字段补缺；`OpenAICompletionsApi` 采集点改调流式 parse；新增一组 RED 测试。 |
| 是否改 vendor / snapshot / 生成目录？ | 否。 |
| 审核后实现量 | 小：2 个生产文件 + 1 个测试类；无新类职责、无接口签名外扩。 |

## 2. pi 事实清单（候选锚点 `fa1dfe547`）

锚点间 diff 命令：

```bash
git -C D:/workplaceForai/pi diff 31f506b8b..fa1dfe547 -- \
  packages/ai/src/api/openai-completions-reasoning.ts
```

### 2.1 严格校验收窄为“存储值”校验，新增流式 parse

`packages/ai/src/api/openai-completions-reasoning.ts:113-147`：

```ts
/** Whether a stored value is a well-formed `reasoning_details` entry. */
function isOpenAIReasoningDetail(detail: unknown): detail is OpenAIReasoningDetail { ... }

/** Validates a streamed `reasoning_details` delta, normalizing signature-only `reasoning.text` deltas to `text: ""`. */
export function parseOpenAIReasoningDetail(detail: unknown): OpenAIReasoningDetail | undefined {
    if (isOpenAIReasoningDetail(detail)) return detail;
    if (
        isJsonObject(detail) &&
        hasValidCommonReasoningDetailFields(detail) &&
        detail.type === "reasoning.text" &&
        (detail.text === undefined || detail.text === null) &&
        typeof detail.signature === "string" &&
        detail.signature.length > 0
    ) {
        return { ...detail, text: "" } as OpenAIReasoningTextDetail;
    }
    return undefined;
}
```

要点：`reasoning.text` 增量可以只带 `signature`（OpenRouter 行为），流式入口必须接受并归一化为 `text: ""`；存储值解析仍走严格 `isOpenAIReasoningDetail`，不能放宽。

### 2.2 增量合并加入 `index` 边界

`packages/ai/src/api/openai-completions-reasoning.ts:157-188`：

```ts
export function appendOpenAIReasoningDetail(details, detail): void {
    const lastDetail = details[details.length - 1];
    const sameIndex =
        lastDetail !== undefined &&
        (detail.index === undefined || lastDetail.index === undefined || detail.index === lastDetail.index);
    if (sameIndex && detail.type === "reasoning.text" && lastDetail.type === "reasoning.text") {
        lastDetail.text += detail.text;
        if (detail.signature) lastDetail.signature ||= detail.signature;
        fillMissingCommonReasoningDetailFields(lastDetail, detail);
        return;
    }
    if (sameIndex && detail.type === "reasoning.summary" && lastDetail.type === "reasoning.summary") {
        lastDetail.summary += detail.summary;
        fillMissingCommonReasoningDetailFields(lastDetail, detail);
        return;
    }
    details.push({ ...detail });
}

function fillMissingCommonReasoningDetailFields(target, source): void {
    target.id ??= source.id;
    target.format ||= source.format;
    target.index ??= source.index;
}
```

要点：

- 只有 `sameIndex` 成立才合并 text/summary；不同 `index` 或 encrypted 条目必须离散。
- `index` 缺省视为同段（兼容旧流），两端都有值时按数值相等判断。
- `signature` 只在源值 truthy（非空字符串）且目标仍为空时补入。
- 公共字段用 `??=` / `||=`：目标为 `null`/`undefined`（format 还含空串）时才从源补齐。

### 2.3 流式采集点调用链

`packages/ai/src/api/openai-completions.ts:544-552`：

```ts
const reasoningDetails = (choice.delta as { reasoning_details?: unknown }).reasoning_details;
if (Array.isArray(reasoningDetails)) {
    for (const rawDetail of reasoningDetails) {
        const detail = parseOpenAIReasoningDetail(rawDetail);
        if (!detail) continue;
        ensureThinkingBlock("");
        streamedReasoningDetails ??= [];
        appendOpenAIReasoningDetail(streamedReasoningDetails, detail);
    }
}
```

## 3. pi-java 现状与差距

### 3.1 流式入口误用存储值校验

`pi-java-ai/src/main/java/com/pijava/ai/protocol/OpenAICompletionsApi.java:330-343` 对 delta 数组逐项调用 `CompletionReasoningDetails.isDetail(detailNode)`，通过后才 `append(...)`。

`CompletionReasoningDetails.java:41-48` 对 `reasoning.text` 要求 `text` 必须是字符串。因此只带 `signature` 的流式 delta 被直接 `continue`，签名丢失，后续请求回放时加密推理链不完整。

### 3.2 合并判据漏掉 `index`

`CompletionReasoningDetails.java:62-77` 只要相邻两项同为 `reasoning.text` 或同为 `reasoning.summary` 就合并，不比较 `index`。不同 `index` 的条目会被错误拼成一条，破坏 OpenRouter 分段增量语义。

### 3.3 签名与公共字段补齐不等价

- `CompletionReasoningDetails.java:83-89`：只要源 `signature` 非 null 就写入，空串会覆盖已有签名；pi 要求源值 truthy 且目标仍为空。
- `CompletionReasoningDetails.java:101-113`：`id` 只在键缺席时补，`index` 也只在键缺席时补；pi 的 `??=` 还覆盖 JSON `null`。`format` 当前“缺席或空串”判断已等价于 `||=`。

### 3.4 存储值解析必须保持严格

`CompletionsReasoningWire.java:83` 与 `:104` 用 `isDetail` 校验 thinking block 签名数组和 tool call 上的 legacy encrypted detail。pi 新锚点把 `isOpenAIReasoningDetail` 明确限定为 stored value，所以这两处**不改**，避免把不完整流片段写回请求。

## 4. 改动方案（关键签名）

### 4.1 `CompletionReasoningDetails`

新增包私有方法，保持类仍是纯函数、不增外部 API：

```java
static JsonNode parseStreamed(JsonNode candidate);
```

语义：

1. `isDetail(candidate)` 为真则原样返回（保持严格路径不变）。
2. 否则仅当对象通过公共字段校验、`type == "reasoning.text"`、`text` 缺席或为 `null`、`signature` 为非空字符串时，返回带 `text: ""` 的深拷贝。
3. 其余返回 `null`。

将 `isDetail` 内联的公共字段检查抽为 `hasValidCommonFields(JsonNode)`，供严格校验与流式 parse 复用，不改变 `isDetail` 语义。

`append(List<JsonNode>, JsonNode)` 签名不变，内部改为：

```java
boolean sameIndex = detailIndexMissing || lastIndexMissing || numericEquals(detailIndex, lastIndex);
```

- `numericEquals` 用 `decimalValue().compareTo(...) == 0`，与 JS number `===` 的数值等价一致（`0` 与 `0.0` 视为同值）。
- 仅 `sameIndex` 时进入 text/summary 合并；否则追加新条目。
- 签名补入条件收紧为：源 `signature` 是文本且非空、目标签名缺席 / `null` / 空串。
- `fillMissingCommon`：`id`/`index` 按 `??=` 处理（目标为缺席或 JSON null 才补；源缺席或 null 时移除目标键）；`format` 保持现有 `||=` 等价逻辑。

文件大小：当前 114 行，预计新增约 40 行，仍远低于 500 行上限。

### 4.2 `OpenAICompletionsApi`

仅把采集点 `OpenAICompletionsApi.java:332` 的校验改为：

```java
JsonNode parsed = CompletionReasoningDetails.parseStreamed(detailNode);
if (parsed == null) continue;
...
CompletionReasoningDetails.append(streamedDetails, parsed);
```

`emitThinkingStart` / `emitThinkingEnd` / 签名落盘链路不变。`CompletionsReasoningWire` 两处严格校验不动。

### 4.3 RED 测试（新增 `A10ReasoningDetailsReanchorTest`）

放在 `pi-java-ai/src/test/java/com/pijava/ai/protocol/`，与包私工具类同包，直接调 `parseStreamed` / `append`，另加一条端到端采集用例确认调用点已切换。

| 用例 | 断言 |
|---|---|
| `signatureOnlyTextDeltaIsNormalizedAndMerged` | `parseStreamed({"type":"reasoning.text","signature":"sig","index":0})` 得到 `text:""`；与同 index 的 text `"A"` 合并后仍为一条，text `"A"`、signature `"sig"`。 |
| `differentIndexTextDeltasStayDiscrete` | index 0 的 `"A"` 与 index 1 的 `"B"` 合并后为两条，text 分别 `"A"` / `"B"`。 |
| `differentIndexSummaryDeltasStayDiscrete` | summary 的 index 0/1 同样保持两条。 |
| `nullIdIsFilledFromLaterDelta` | 首条 `"id":null`、后续同段带 `"id":"r2"`：合并条目 id 为 `"r2"`，不保留 null。 |
| `emptySignatureDoesNotReplaceExistingSignature` | 首条 signature `"sig1"`，后续同段 signature `""`：合并后仍为 `"sig1"`。 |
| `streamPathAcceptsSignatureOnlyDelta` | 经 `OpenAICompletionsApi` 采集两帧后，thinking block 上序列化的 `reasoning_details` 为一条，含 `text:"A"` 与 `"sig"`。 |

RED 预期：修复前 6 条中至少 4 条失败（signature-only 归一化、两类 index 离散、null id、端到端采集）；修复后全绿。

## 5. 变异探针

| 变异 | 预期杀死它的测试 |
|---|---|
| 只改 `append` 不改流式入口 parse | `signatureOnlyTextDeltaIsNormalizedAndMerged`、`streamPathAcceptsSignatureOnlyDelta` |
| 恢复无条件相邻合并 | `differentIndexTextDeltasStayDiscrete`、`differentIndexSummaryDeltasStayDiscrete` |
| 把 `index` 比较改成节点对象相等 | 增加一条 `0` 与 `0.0` 的断言（并入 `differentIndex*` 用例：两者应合并，不应离散） |
| 签名补入去掉 truthy 判断 | `emptySignatureDoesNotReplaceExistingSignature` |
| `fillMissingCommon` 回退到“仅键缺席才补” | `nullIdIsFilledFromLaterDelta` |
| 放宽 `CompletionsReasoningWire.parseArray` 的严格校验 | 既有 `CompletionsReasoningDetailsReplayTest` 的非法签名数组用例 |

## 6. 验收标准

1. 新测试类 6 个用例 RED → GREEN：`mvn -q -o -pl pi-java-ai -Dtest=A10ReasoningDetailsReanchorTest test` 先红后绿。
2. `mvn -q -o -pl pi-java-ai test` 0 failure / 0 error；`mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` 0 failure / 0 error。
3. `node generate-java-catalog.ts --check` 仍通过（本包不碰 vendor/snapshot/生成目录）。
4. `git diff --check` exit 0。
5. `docs/35-pi-reanchor-design.md` §15.2 增加 A10 完成记录；G6 切锚前不发布新锚点读数，`docs/04` / `docs/05` / `docs/map/02` 读数按 G6 节奏处理。

## 7. 范围边界

- 不新增 provider / shard，不改 R2 范围。
- 不把流式归一化放进存储值解析：`CompletionsReasoningWire.parseArray` / `parseLegacy` 保持严格。
- 不改请求回放字段优先级（`reasoning_details` 仍与裸 `reasoning_content` 互斥）。
- 不触碰 A11；A11 需在本包闭环后单独出设计稿。

## 8. 审核清单（步骤 3）

- [x] §2 的 pi `file:line` 与原文是否准确？
- [x] 是否同意“流式入口放宽、存储值解析保持严格”的边界？
- [x] 是否同意以同 `index` 数值等价作为合并判据？
- [x] 外部依赖是否变更？（结论：未变更）

审核结论：通过；随后按本稿进入 RED → GREEN 实施。

## 9. 实施与验证记录

### 9.1 RED → GREEN

| 阶段 | 证据 |
|---|---|
| RED | 先落 `A10ReasoningDetailsReanchorTest` 与最小编译桩 `parseStreamed`（仅委托 `isDetail`），`mvn -q -o -pl pi-java-ai -Dtest=A10ReasoningDetailsReanchorTest test` 报 6 tests / 5 failures / 0 errors：失败覆盖 signature-only 归一化、text/summary 的 index 离散、`id:null` 补齐、端到端采集。`emptySignatureDoesNotReplaceExistingSignature` 当时已绿，作为守卫。 |
| GREEN | `CompletionReasoningDetails` 实现 `parseStreamed` 签名归一化、按数值比较的同 `index` 合并、签名 truthy 补入与 `??=` 公共字段补齐；`OpenAICompletionsApi.java:332` 采集点改调 `parseStreamed`。`CompletionsReasoningWire` 两处严格校验保持不动。同一命令退出 0。 |

### 9.2 收口验证（JDK 25 / Maven offline）

| 验证项 | 结果 |
|---|---|
| `mvn -q -o -pl pi-java-ai test` | 2343 tests，0 failures，0 errors，4 skipped |
| `mvn -q -o -pl pi-java-coding-agent,pi-java-tui -am test` | coding-agent 2139 tests / 0 failures / 0 errors；TUI 1056 tests / 0 failures / 0 errors / 1 skipped |
| `node generate-java-catalog.ts --check` / `--verify-vendor` | `42 vendored files match VENDOR.json (fa1dfe547).`；`Catalog resources match the committed snapshots.` |
| `git diff --check` | exit 0；仅有 LF/CRLF 自动转换提示 |

### 9.3 范围确认

A10 未改 vendor、snapshot 或生成目录；未新增 provider/shard，未改 R2 范围。流式入口放宽仅限 `OpenAICompletionsApi` 的 delta 采集，存储值解析仍严格。已提交并推送到 `origin/main`。
