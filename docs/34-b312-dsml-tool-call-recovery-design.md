# 34 - B312 DSML 工具调用恢复修复设计

> 【背景摘要】用户反馈 `帮我看一下今天AI新闻` 时，pi-java 把 DeepSeek DSML 工具调用标记当作普通 assistant 文本输出，工具未执行且当轮无后续回答。排查确认有两层问题：① 新会话转录落盘的 system 消息没有写入 `toolsAdded/toolsRemoved`，恢复会话时内置工具激活集被清空，请求里没有工具 schema；② pi-java 的 `message_end` 扩展替换只影响显示/落盘，不会回流到 agent loop 的工具分派。本稿给出修复设计：先修工具声明落盘根因，再对齐 `message_end` 的控制流语义，最后以扩展实现 DSML 恢复。
>
> 【编号说明】当前工作树最大编号为 `docs/33`，故本稿编号 **34**；B311 已用于 Native Image 体积优化，新工单从 **B312** 起。
>
> 【范围裁决】用户明确：**不考虑存量消息**。不为旧会话里没有工具声明的 transcript 做兼容回退；本方案只保证修复后的新会话/新转录正确。
>
> 【状态】已实现（2026-12-11，测试补齐 2026-12-12）：L1/L2/L3 全部落地。定向测试 28 例全绿——`DsmlToolCallRecoveryTest` 11（解析/恢复/未知工具名）、`DsmlRecoveryExtensionTest` 7（ServiceLoader 注册、message_end 桥接、`enabled`/`models`/`hideWhileStreaming` 配置门、流式掩码）、`ToolDeclarationResumeTest` 4（落盘含 `toolsAdded`、resume 恰为默认工具集、无 `(none)` 补丁、中途增删与零工具会话）、`MessageEndReplacementTest` 6（替换回流工具分派、处理器单次触发、error 替换收口不执行、role 不一致丢弃、请求体带工具本体、无处理器不变）；`PromptLoadoutTest` 补落盘断言。§5.4 端到端桩（openai-completions 重放）未做，登记为后续项。`pi-java-agent-core`＋`pi-java-coding-agent` 全量 2126 测试（补齐前基线）仅剩 `PackageUpdateTest` 一处既有并发 flaky（单跑通过），与本包无关。未 push。

## 1. 目标与非目标

| 项 | 内容 |
|---|---|
| 目标 | ① 新会话恢复后工具集不丢；② `message_end` 扩展替换能改变 agent loop 的工具分派；③ 即使端点把 DSML 工具调用回显成纯文本，也能恢复成真实工具调用并执行。 |
| 根因 A | 首条 system 消息在 `startRun` 时被提前落盘，落盘的是**未带 `toolsAdded/toolsRemoved`** 的 prompt patch；`ToolChangeDeclaration` 之后补出的带工具声明副本因时间戳抑制没有替换该条落盘记录。 |
| 根因 B | pi-java 的 `message_end` 替换只作用于 sink 层的宿主事件/工作副本/转录，没有回流到 `PiLoopRunner` 用于工具分派的局部变量。 |
| 顺序 | 先修根因 A，再修根因 B，最后实现 DSML 恢复扩展。 |
| 不做项 | 不给“AI 新闻”提示词加特判；不在流式文本里只隐藏 DSML 而不执行；不把 DSML 解析硬塞进 provider；不做存量 transcript 回退；不修改 `DsmlToolCallStrip` 的职责。 |
| 用户约束 | 不考虑存量消息：旧 transcript 缺少 `toolsAdded` 的情况不在本包兼容范围。 |

## 2. 证据清单

### 2.1 本机故障复现

| 事实 | 证据 |
|---|---|
| 正常轮次同一模型/端点调用工具正常 | 本机会话 `2026-12-09` 多轮 assistant：`model=ark-code-latest`、`provider=ark-code`、`api=openai-completions`、`stopReason=toolUse`，工具为 `bash`。 |
| 故障轮次工具列表为空 | 2026-12-11 的 user prompt `帮我看一下今天AI新闻` 前一条 system 消息：`sections.tools = "<tools>\n(none)\n\nAdditional tools may be available.\n</tools>"`。 |
| 故障输出 | 该轮 assistant `stopReason=stop`，文本里是 `<｜｜DSML｜｜ invoke name="bash">…` 裸标记，没有 `toolCall`。 |
| 后续“继续”仍失败 | 同一轮上下文仍无工具，assistant 再次输出 DSML 裸标记。 |
| 模型自己观察到异常 | assistant thinking 明确写了“工具列表显示 `(none)` 但说可能有额外工具”。 |

### 2.2 代码证据

| 事实 | 证据 |
|---|---|
| 系统提示的 `tools` 段从 `selectedTools` 生成；空集写 `(none)` | `pi-java-agent-core/src/main/java/com/pijava/agent/prompt/SystemPrompts.java:163-172` |
| prompt loadout 生成的是无工具字段的 system 补丁 | `pi-java-agent-core/src/main/java/com/pijava/agent/harness/ContextAssembler.java:154-166` |
| 工具声明副本在 loop 里才写入 `toolsAdded/toolsRemoved` | `pi-java-agent-core/src/main/java/com/pijava/agent/harness/ToolChangeDeclaration.java:116-119` |
| 该副本因时间戳相同在 sink 被抑制，不替换已落盘补丁 | `pi-java-agent-core/src/main/java/com/pijava/agent/harness/RunLifecycle.java:59-68`、`PiLaneSink.java:191-196`（一次性抑制的设置点在 `PiLaneSink.java:112`） |
| resume 从转录 system 消息重放工具 | `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/core/SessionPersistence.java:126-132` |
| 重放只看 `toolsAdded/toolsRemoved`，不看 `sections.tools` 文本 | `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/core/ModelToolControl.java:258-304`、`pi-java-ai/src/main/java/com/pijava/ai/api/Transcripts.java:110-124` |
| `message_end` 扩展替换存在，但落在 sink | `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/extension/event/ExtensionEventSpec.java:113-114`、`EngineHookBridge.java:380-403`、`PiLaneSink.java:142-159` |
| 首次 `declare` 在 `PiLoop.run` 内，带工具声明的副本由它发出 | `PiLoop.java:403-413`；`PiLoopRunner.java:95` 是每轮迭代的那一次 |
| 工具分派用的是 loop 局部变量 | `PiLoopRunner.java:122-139`；assistant `message_end` 在 `:381` emit、`:382` 返回原 message |
| 未知工具名由执行层返回错误结果 | `PiToolRunner.java:152`（`Tool <name> not found`） |

### 2.3 上游 Pi 对照

- Pi 上游 [PR #12402](https://github.com/earendil-works/pi/pull/12402)（2026-12-12 重新取证成功，此前 404 系抓取失败）：提议在 `openai-completions` provider 内核解析「完整 DSML wrapper ＋ `finish_reason: "stop"`」的泄漏，引用 #3712（silent stop），并自述与 #3976/#3973 被拒的「续跑/猜测」恢复行为相区分。**该 PR 是提案**，本稿实施时上游 provider 内核未内置该解析。
- 上游对 provider 内置解析的取舍与「endpoint 负责转 `tool_calls`」的理由出自 PR 评论线，本稿未能抓取评论正文，不作为依据引用；本稿 L3 做成扩展而非 provider 补丁的直接依据是：① 上游内核无此实现；② 第三方包 `pi-dsml` 的 `message_end` 替换路线（README：parses that text back into real tool calls at `message_end`, which is early enough that pi's agent loop still executes them）与 §2.2 的 java 缺口分析一致。
- 第三方包 `pi-dsml`（bestony 发布，v0.0.1，**非 pi 官方包**；[npm](https://npmjs.com/package/pi-dsml) / [pi.dev](http://pi.dev/packages/pi-dsml)）；本稿 L3 对齐其行为：canonical/mangled 文法、未知工具名保留、已有原生 tool call 去重、代码块不动、截断块可恢复、thinking 同样清理、流式显示隐藏（markdown transformer 把 DSML 段显示为 `⟨tool call⟩`）。其配置项为 `enabled` / `models` / `hideWhileStreaming` / `debug`。

## 3. 根因与方案总览

### 3.1 根因 A：工具声明落盘丢失

当前顺序：

1. `PiLaneEngine.java:130-131` 计算 `firstLoadout` 并交给 `startRun`。
2. `RunLifecycle.java:83-85` 先把 `firstLoadout` 落盘；此时它没有 `toolsAdded/toolsRemoved`。
3. `PiLoop.run`（`PiLoop.java:403`）才调用 `ToolChangeDeclaration.declare`，生成带工具声明的副本并在 `:410-413` 发出 `message_end`。
4. `PiLaneSink` 因时间戳相同抑制该副本的重复落盘，transcript 保留的是无工具声明版本。
5. resume 时 `restoreToolsFromTranscript` 只看 `toolsAdded/toolsRemoved`，得到空集。
6. 内置工具又被 `baseToolNames`（`SessionWiring.java:378-380`）从“新工具”集合排除，无法补回。
7. 下一轮 prompt loadout diff 生成 `<tools>(none)</tools>`；模型无工具 schema，手写 DSML。

### 3.2 根因 B：`message_end` 替换不在控制流上

pi-java 的 `message_end` 替换只影响：

- 工作副本 `lane.messages`
- transcript 落盘
- 下游/TUI/RPC 事件

但 `PiLoopRunner` 在 `PiLoopRunner.java:122` 拿到 `finalMessage`，在 `:139` 用同一个局部变量调用 `PiLoopTools.callsOf(message)`。sink 层的替换不会回流，所以即使扩展把消息改成 `toolCall`，这一轮仍不会执行工具。

### 3.3 三层方案

| 层 | 内容 | 目的 |
|---|---|---|
| L1 根因修复 | 让首条 system 消息在落盘前就带 `toolsAdded/toolsRemoved` | 修复新会话 resume 后工具为空 |
| L2 机制对齐 | 让 assistant `message_end` 替换发生在工具分派前并回流到 loop 局部变量 | 扩展能像 Pi 一样改变 agent 行为 |
| L3 防御扩展 | 在对齐后的钩子上实现 DSML 恢复扩展 | 即使端点泄漏 DSML，也能当轮恢复执行 |

## 4. 改动方案

### 4.1 L1：工具声明在落盘前完成

改动文件：

- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/PiLaneEngine.java`
- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/RunLifecycle.java`
- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/ToolChangeDeclaration.java`（视幂等性需要）
- 相关测试：`pi-java-agent-core/src/test/java/com/pijava/agent/harness/`

设计：

1. `PiLaneEngine.prompt` 在 `startRun` 之前，把 `assembler.promptLoadout(...)` 的结果先过 `ToolChangeDeclaration.declare(...)`。`declare` 需要的 `Context` 用 `lane.messages` 与 `activeTools(lane)` 构造，与随后 `startPass` 交给循环的基准一致。
2. 用声明后的 system 消息作为 `RunLifecycle.startRun` 的 `promptLoadout` 与 `drive` 的 `preparedLoadout`。
3. `PiLoop.run`（`PiLoop.java:403`）对已经声明过的 loadout 保持幂等：它剥掉 pending 的工具字段后按转录基准重算，结果与已落盘的声明相同，不新增工具；该副本经 `message_end` 到达 sink 时被时间戳抑制，不重复落盘。
4. 不做存量 transcript 兼容：旧消息没有 `toolsAdded` 时，不再回退到默认工具集。

关键不变量：

- 落盘的首条/补丁 system 消息必须带当前 `toolsAdded`。
- 同一时间戳的 system 补丁在转录里恰好一条：落盘的是 `startRun` 写入的声明版，循环内重算的副本只进工作副本。
- `Transcripts.getCurrentTools(systemMessages)` 对新 transcript 必须返回内置工具。
- `ContextAssembler.promptLoadout` 在 resume 后不应再产出 `<tools>(none)` 补丁。

### 4.2 L2：`message_end` 控制流对齐

改动文件：

- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/PiLoopRunner.java`
- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/PiLoop.java`（`Sink` 增加返回替换结果的入口）
- `pi-java-agent-core/src/main/java/com/pijava/agent/harness/PiLaneSink.java`

不改：`HookSystem`、`EngineHookBridge` 与扩展事件 API。

设计：

1. 触发点在 `streamAssistantResponse` 内部：`markAborted` / `withThinkingLevel` 之后、写入 `messages` 以及发出 `MessageStart` / `MessageEnd` 之前（`PiLoopRunner.java:369-381`）。不能放在 `:122` 拿到返回值之后，那时 `:381` 已经用原始消息发过 `MessageEnd`，下游会先看到未替换的消息。
2. `PiLoop.Sink.emit` 是 `void`，替换结果回不到循环。在 `Sink` 上增加一个默认方法（入参 assistant 消息，返回替换后的消息，默认原样返回）；`PiLaneSink` 覆写它，在现有的 emit 锁内触发 assistant `message_end` 钩子。
3. 替换结果成为：
   - `newMessages`/`messages` 中落定的 assistant 消息；
   - `PiLoopTools.callsOf(...)` 的输入；
   - `TurnEnd` 与 `NextTurnContext` 的 message；
   - `PiLoopRunner.java:387` 发出的终局 `Event.MessageEnd` 的 message。**注意**：流式路径的 `MessageStart`（`:328`）与 `MessageUpdate`（`:333`）在定案替换**之前**发出，仍携带原始流文本——pi 的原地替换会连带改掉下游持有的同一对象，java 消息不可变，早期事件保持原样，显示层由 markdown transformer 遮盖；替换后消息在终局 `MessageEnd`、工作副本与转录三处一致。
4. `PiLoopRunner.java:127` 的 error / aborted 判定读取替换后的消息，与 pi 原地替换对象的语义一致。
5. `PiLaneSink.emit` 对 assistant 的 `MessageEnd` 不再触发同一扩展处理器；user / system / toolResult / custom 角色保留原路径。
6. 所有产生 assistant 终局消息的路径都经过同一个入口，包括重试、`continueRun` 与合成的 aborted 消息。

关键不变量：

- 未注册 `message_end` 处理器时行为逐字不变。
- 返回 role 不一致仍走 `MESSAGE_ROLE_MISMATCH`。
- 同一 assistant 消息的扩展处理器只执行一次，且在 emit 锁内执行；非 assistant 角色的触发次数不变。
- TUI/RPC/web 看到的最终消息与 loop 使用的消息一致。

### 4.3 L3：DSML 恢复扩展

新增职责（建议放在独立类，遵守单文件 500 行约束）：

- DSML 扫描/解析：`DsmlToolCallParser`
- assistant 消息恢复：`DsmlToolCallRecovery`
- 扩展注册：`DsmlRecoveryExtension`
- 配置：`DsmlRecoveryOptions`

行为：

1. 只处理 assistant 消息；无 DSML 标记时快速返回原对象。
2. 支持两种块名：
   - canonical：`<｜DSML｜tool_calls>` / `<｜DSML｜invoke name="…">` / `<｜DSML｜parameter …>`
   - mangled：`<｜｜DSML｜｜ calls>` / `<｜｜DSML｜｜ invoke name="…">` / `<｜｜DSML｜｜ parameter …>`
3. `string="true"` 参数值按原始字符串；`string="false"` 按 JSON 值解析（数字/布尔/数组/对象）。
4. 解析出的调用生成 `ContentBlock.ToolUseContent`；仅当原 `stopReason` 为 `stop` 时才改为 `StopReason.TOOL_USE`。原值为 `error` / `aborted` / `length` 时保持不变，`length` 仍走 pi 既有的「截断响应不执行工具」分支。
5. 从 text/thinking block 中删除被解析的 DSML 块；保留正常文字。
6. 若消息已有原生 tool call：只清理 DSML 文本，丢弃解析副本，避免重复执行。
7. 未知工具名原样保留，让工具执行层返回 `Tool X not found` 给模型自我纠正。
8. fenced code 中的 DSML 不动，避免文档示例误触发。
9. DSML 标记未闭合时，已完整闭合的调用仍恢复；未闭合部分只清理不完整标记。这一条只看标记是否闭合，与 `stopReason` 无关（后者见第 4 条）。
10. `<｜end▁of▁sentence｜>` 一并清理。

流式显示：

- DSML 文本会先经 `message_update` 流到界面，`message_end` 的替换发生在其后。只做替换的话，用户会先看到原始标记。
- 扩展注册一个 markdown transformer（pi-java 已有 `ExtensionContext.registerMarkdownTransformer`），把流式文本中的 DSML 段显示为 `⟨tool call⟩`，与 `pi-dsml` 的 `hideWhileStreaming` 一致。该 transformer 只影响显示。

配置（`DsmlRecoveryOptions`，经 settings 键 `dsmlRecovery` 读取，全部有默认值）：

| 键 | 默认 | 含义 |
|---|---|---|
| `enabled` | `true` | 关闭后不解析、不注册 transformer；同时是本扩展的回退开关 |
| `models` | 未设置 | 匹配 **`provider/model` 拼接串**（如 `ark-code/ark-code-latest`）的正则片段，find 语义、忽略大小写；未设置时对所有模型生效（与 `pi-dsml` 一致，解析只在命中 DSML 标记时才发生） |
| `hideWhileStreaming` | `true` | 是否注册流式显示 transformer |
| `debug` | `false` | 输出一条恢复日志，含恢复出的调用数量（`recovered=N tool call(s)`） |

注册方式：内置扩展，经 `META-INF/services/com.pijava.coding.agent.extension.PiExtension` 注册，默认激活。

与现有清洗的关系：

- `DsmlToolCallStrip` 继续只做**回传历史清洗**，防止模型看到历史模板后级联模仿。
- 本扩展负责**当轮恢复执行**。
- 两者职责不合并。

## 5. 测试设计

### 5.1 L1 回归

| 用例 | 断言 |
|---|---|
| 新会话首条 system 消息 | 落盘 JSON 含 `toolsAdded`，包含 `read/edit/bash/write`。 |
| resume 新会话 | `restoreToolsFromTranscript` 后 `getActiveToolNames()` 恰为 `read/edit/bash/write`。 |
| 会话中途增删工具后 resume | 激活集与增删后的状态一致，不丢失内置工具。 |
| 零工具会话（`--no-tools`）resume | 激活集仍为空。 |
| 落盘去重 | 同一时间戳的 system 补丁在转录里只有一条。 |
| resume 后 prompt loadout | 不再生成 `<tools>(none)</tools>` 补丁。 |
| 模型请求体 | tools schema 存在且含目标工具。断言点在 `pi-java-agent-core` 的 `MessageEndReplacementTest`（capturing StreamFn 直接读 `Context.tools()`——工具本体只在该记录上，provider 边界才投影成定义）；coding-agent 层由激活集、`toolsAdded` 落盘与转录重放三处间接保证。 |
| 存量 transcript | 明确不在范围，不写兼容测试。 |

### 5.2 L2 回归

| 用例 | 断言 |
|---|---|
| 无 `message_end` 处理器 | loop 行为不变。 |
| 处理器返回 assistant + toolUse 消息 | `PiLoopTools.callsOf` 看到恢复后的 tool call 并执行。 |
| 处理器返回不同 role | 报 `MESSAGE_ROLE_MISMATCH`，不替换。 |
| 两个处理器链式替换 | 后者看到前者结果；只 fire 一次。 |
| assistant 替换后的事件/TUI/RPC | 与 loop 使用的 message 为同一对象/同内容。 |
| 下游消息一致性 | 终局 `MessageEnd`／工作副本／转录三处一致为替换后消息；流式路径的 `MessageStart`／`MessageUpdate` 保持原始文本（pi 原地改写 vs java 不可变的既有差异），显示由 transformer 遮盖。 |
| 替换后 `stopReason` 为 error / aborted | 走 `PiLoopRunner.java:127` 的收口分支，不执行工具。 |
| 非 assistant 角色的 `message_end` | 触发次数与改动前相同。 |

### 5.3 L3 扩展

| 用例 | 断言 |
|---|---|
| canonical DSML wrapper | 解析成 tool call，文本清空，`stopReason=toolUse`。 |
| mangled DSML wrapper | 同上。 |
| `string="false"` 数字参数 | `arguments.timeout` 为 JSON number，不是字符串。 |
| 混合正常文本 + DSML | 正常文本保留，DSML 移除。 |
| 已有原生 tool call + 泄漏文本 | 只清文本，不新增 tool call。 |
| fenced code 中 DSML | 不解析、不清理。 |
| 截断 wrapper | 已完整调用恢复，尾部残片清理。 |
| thinking block DSML | 同样恢复/清理。 |
| 无 DSML | 快速返回原消息对象（引用不变）。 |
| 未知工具名 | 原样进入 tool call，由执行层返回 not found。 |
| 原 `stopReason` 为 `length` | 恢复出的调用不执行，`stopReason` 仍为 `length`。 |
| 流式显示 | transformer 把 DSML 段显示为 `⟨tool call⟩`。 |
| `models` 设置后使用不匹配的模型 | 不解析、不清理。 |
| `enabled=false` | 不解析、不注册 transformer。 |

### 5.4 端到端

- 用 `openai-completions` 桩服务按 `ark-code-latest` 的响应形状重放一次 DSML 泄漏。`ark-code-latest` 走 `openai-completions`，不能用 faux provider 代替。
- 断言：工具实际执行，产生 tool result，后续 assistant 能基于结果回答。
- 断言：落盘历史中不含裸 DSML 标记。

## 6. 验证命令

使用 JDK 25：

```powershell
$env:JAVA_HOME="D:\soft\jdk\jdk-25"
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -o -pl pi-java-agent-core,pi-java-coding-agent -am test
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -o -pl pi-java-web -am "-Dfrontend.skip=true" test
```

前端未涉及；如扩展配置 UI 后续加入，再跑：

```powershell
& "pi-java-web/src/main/frontend/node_modules/.bin/tsc.cmd" --noEmit -p "pi-java-web/src/main/frontend/tsconfig.json"
npm --prefix "pi-java-web/src/main/frontend" run build
```

## 7. 文档同步

实现收口时同步以下位置：

- `docs/map/04-coding-agent-units.md`：`message_end` / 工具声明相关行。
- `docs/04-open-items-register.md`：登记 B312 与关闭记录。L1、L2 是对齐缺口的修复；L3 是 pi 上游没有的扩展能力，按 B152 先例登记为窄差，不计入对齐分母。
- `docs/05-module-alignment-map.md` §1.2、`docs/09-pi-latest-reanchor-plan.md` §3/§4：按读数同步规则更新。
- 本稿 `docs/34-b312-dsml-tool-call-recovery-design.md`：状态从“只做设计”改为“已实现／已验证”（见文首状态行）。

## 8. 风险与回退

| 风险 | 处理 |
|---|---|
| 工具声明提前声明改变 transcript 顺序 | 保持 `system patch → user` 顺序；只替换 patch 内容。 |
| `message_end` hook 位置变化影响已有扩展 | 保持事件 API/role 校验不变；先跑全量扩展事件测试。 |
| DSML 解析器误伤正常文本 | fenced code 保护；无标记快速返回；表驱动回归。 |
| 未知工具名造成额外一轮 not found | 与 `pi-dsml` 行为一致，保留反馈回路；`Tool <name> not found` 由 `PiToolRunner.java:152` 产生。 |
| L3 解析误伤或行为异常 | 把 `dsmlRecovery.enabled` 设为 `false`，扩展整体停用；L1、L2 不受影响。 |
| 上游引用 | §2.3 的 PR #12402 已于 2026-12-12 抓取到 PR 正文（提案，未并入内核）；「endpoint 负责」的理由出自评论线正文未抓到，已改为本稿可自证的依据。 |
| 存量会话不在范围 | 明确不做兼容；旧 transcript 丢失工具属于已知限制。 |

## 9. 实施顺序

1. RED：写 L1 工具声明落盘/resume 测试、L2 控制流测试、L3 解析器测试。
2. GREEN：按 L1 → L2 → L3 顺序实现。
3. REFACTOR：拆分大文件，保持单文件 ≤500 行。
4. 全量验证：JDK 25 Maven、checkstyle、目标集成测试。
5. 文档同步并关闭 B312。
