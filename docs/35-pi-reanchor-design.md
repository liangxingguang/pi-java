# 35 - 切换 pi 锚点详细设计与计划（候选 `fa1dfe547`）

> 【背景摘要】用户要求拉取 `D:\workplaceForai\pi` 最新内容，输出切换对齐锚点的详细设计与计划；随后纠正 codemode 口径：**pi-java 的 codemode 已实现，但仍按 R5 不进正式对齐分母**。本稿把原先只在聊天里给出的设计固化为正式文档，并按该纠正修订 R5、能力维护与共享消费链判据。
>
> 【文档状态】**设计稿，未执行切锚**。当前锚点仍为 `31f506b8b5748960c0974a505218a1f1845a57c2`；候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00` 已拉取但**未生效**。在 G6 完成前不改 `CURRENT_PI_PIN`、不发布新锚点读数；G1 各分项按各自设计稿逐包实施（见 §15）。

## 1. 目标

将 pi-java 的正式对齐锚点从：

- 当前锚点：`31f506b8b5748960c0974a505218a1f1845a57c2`（2026-11-30）

切换到候选新锚点：

- 候选锚点：`fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00`（2026-12-13）

切换不是简单改 SHA，而是一次完整收口：

1. 用新锚点逐行重测 L0–L7 与 L8；
2. 按 R1/R2/R5 做范围裁决；
3. 补齐主流行为差异；
4. 对已实现但出分母的能力（codemode）做回归维护；
5. 同步所有 map、读数表、开放项与锚点文档；
6. 全仓验证通过后才更新 `CURRENT_PI_PIN`。

## 2. 已知事实

### 2.1 拉取结果

`D:\workplaceForai\pi` 已拉取到最新：

```text
31f506b8b..fa1dfe547  main -> origin/main
```

锚点间规模：

- 3218 个提交
- 4676 个文件变更
- +662,874 / -157,953 行

### 2.2 差异分布

按顶层目录：

```text
apps     3582 文件
packages 1070 文件
scripts     7
.github     7
root        7
```

`apps/` 内：

```text
p4          2442
p3           539
p2           251
p4-mac       189
p4-windows   161
```

`packages/` 内：

```text
chord            490
coding-agent     167
durable          109
ai               109
env               60
evals             58
tui               29
mcp               20
codemode          20
telemetry          2
schema             2
agent              2
```

主流 packages 合计：

```text
385 files changed, 136738 insertions(+), 3501 deletions(-)
```

其中 `evals` 的约 12 万行几乎都来自 `packages/evals/lab/catalog/*.json`（Radius、Sentry、PagerDuty、Twilio 等），属于生成/实验数据的嫌疑很高，需先裁决是否出分母，不能让它污染主流分母。

## 3. 约束与原则

### 3.1 固定锚点取证

只使用固定 SHA，不跟工作树移动：

```bash
git -C D:/workplaceForai/pi show fa1dfe547:<path>
git -C D:/workplaceForai/pi diff 31f506b8b..fa1dfe547 -- <path>
```

changelog 只用于圈定候选差异，不能替代源码证据。

### 3.2 R5 口径（修正版）

原聊天版把 codemode 与 `apps/*`、`chord`、`durable`、`env` 写成同一句“不对齐、不进分母”，计分结论没错，但漏掉了“**已实现能力仍要维护**”。本稿改为三层：

| 范围 | 当前状态 | 切锚处理 |
|---|---|---|
| `apps/*`（p2/p3/p4 及 mac/windows 变体）、`chord`、`durable`、`env`、`pico3`、`micro` | 不对齐、不进分母 | R5 出分母；只保留 consumer evidence，不做实现 |
| `codemode` | **已实现能力**（B161/B177/B288，`pi-java-codemode`，见 `docs/08`）；按 R5 不进正式对齐分母 | codemode-only 变化只做能力回归，按 C 类能力维护处理，不新增 L0–L7 分母 |
| 从 codemode 进入主流共享消费链的行为 | 计分归属消费方 | `tool_search`、`resolveSchemaRef`、MCP deferred tool discovery、通用 tool namespace 等，按消费方所在层重新计分 |

判据：

```text
apps/*、chord、durable、env、pico3、micro：R5，出分母。

codemode：已实现能力，按 R5 不进正式对齐分母；
但新锚点变化必须做能力回归。
若变化进入主流共享消费链，则按消费方所在层重新计分。
```

`docs/04` 中的 codemode 条目必须保持“已实施，仍不进对齐分母”，不得改成“缺失”或“未实现”。

### 3.3 由底向上

按项目规则逐层收口，不按横向功能包跳层：

```text
L0 → L1 → L2 → L3 → L4 → L5 → L6 → L7 → L8
```

### 3.4 三处读数同步

项目口径要求每收口一层同步三处：

1. `docs/map/NN`
2. `docs/05-module-alignment-map.md` 发布读数与口径边界（旧称 §1.2，当前文件为 §1/§1.1）
3. `docs/09-pi-latest-reanchor-plan.md` §3 / §4（当前文件尚未恢复这两节，切换执行时补回）

同时维护：

- `docs/04-open-items-register.md`
- `docs/map/ANCHOR.md`

### 3.5 构建约束

Maven 必须先切 JDK 25：

```powershell
$env:JAVA_HOME="D:\soft\jdk\jdk-25"
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -q -o -pl <module> -am test
```

Java 单文件 500 行上限；新增职责优先拆类。

## 4. G0：读数矛盾裁定

切换前必须先裁定读数真源。上一轮设计记录的矛盾是：

- `docs/04-open-items-register.md:13`：`1,397/1,397＝100%`
- `docs/map/ANCHOR.md:15`：`1,391.5/1,397＝99.6%`

本稿裁定：

1. `docs/04` §0 与 `docs/05` §1 一致，且两者都包含 B303/B304/B305/B306 收口结果：**`1,397/1,397＝100%`** 为当前正式读数。
2. `docs/map/ANCHOR.md:15` 的 `99.6%` 是 P13 收口前、TUI 尚未完成 B306 的旧值，属滞后文本，已随本稿修正。
3. 新锚点复算基线为 `1,397/1,397＝100%`。
4. 在 G6 前不发布 `fa1dfe547` 的新读数；候选锚点只作为取证目标。

## 5. 范围裁决设计

### 5.1 明确出分母

| 范围 | 裁决 |
|---|---|
| `apps/p2`、`apps/p3`、`apps/p4` 及 mac/windows 变体 | R5，出分母 |
| `packages/chord` | R5，出分母 |
| `packages/durable` | R5，出分母 |
| `packages/env` | R5，出分母 |
| `packages/codemode` | **已实现能力**；按 R5 不进正式对齐分母，见 §5.3 |
| 纯性能、缓存、帧复用、渲染微优化 | 作为 NFR 或权重 0 窄差处理，不自动进功能分母 |

### 5.2 待裁决范围

| 项 | 初步判断 | 需确认的问题 |
|---|---|---|
| `packages/evals/lab/catalog/*.json` | 生成/实验数据，建议出分母 | 是否被主流 eval 路径消费 |
| Google AI Ultra provider | 新 provider，R2 当前固定 26 个内置 provider | 是否扩 R2 范围 |
| GPT-6.3 Astra | 现有 OpenAI provider 新增模型 | 是否计入模型目录单元 |
| Radius intro / memberships | 品牌/产品入口嫌疑 | 是否共享主流行为 |
| pending namespaces | codemode 关联 | 仅 codemode-only 则走 §5.3；若有 `tool_search`／MCP／扩展 API 消费则回主流层计分 |
| OpenRouter images API | image 面此前已出分母 | 是否仍出分母 |
| TUI 渲染优化 | NFR/性能 | 是否有可观察行为差 |

裁决必须写进对应 map 行，不能只留在聊天里。

### 5.3 codemode 能力维护包（C 类）

新锚点 codemode 相关变化点至少包括：

- code-mode tool 的 typed value；
- pending namespaces；
- `reachesTools` 语义变化；
- codemode 脚本等待工具注册的行为；
- MCP `exposure=codemode` 自动激活与告警措辞是否随之上移。

处理方式：

1. 在 `fa1dfe547` 下逐项取证，区分 codemode-only 与共享消费链；
2. codemode-only 项登记为 **C 类能力维护项**，不进 L0–L7 分母，不发布新对齐读数；
3. 若 pi-java 现有实现被新语义影响，做兼容性修复并补能力测试；参考 `docs/08` 已列端到端、MCP exposure、store/worker/prelude 相关测试；
4. 若变化进入 `tool_search`、`resolveSchemaRef`、MCP deferred tool discovery 或通用 tool namespace，拆出该行为，按消费方所在层重新计分并更新对应 `docs/map/NN`；
5. C 类维护项如需正式工单，按 `docs/04` 分配 B 编号，但明确标注权重 0/出分母，不混入正式完成度。

## 6. 分层重测设计

### L0 telemetry

涉及：

- `packages/telemetry`：2 文件，少量变化
- `packages/schema`：2 文件，少量变化

工作：

1. 查看 `fa1dfe547` 下具体 diff；
2. 判断是否只是 schema 文案或 link/propagation 外部面；
3. 若仍是 R5/面外，维持出分母；
4. 若进入主流，新增或更新对应 map 行；
5. 更新 `docs/map/01-infra.md`。

验收：L0 读数可复算，无未解释的新增主流消费者。

### L1 AI

涉及：`packages/ai`，109 文件，+3,625 / -949。

候选行为簇：

1. GPT-6.3 Astra：模型目录、定价、reasoning effort 限制；确认是否计入现有 provider 模型目录单元。
2. Anthropic OAuth 工具名：`claudeCodeToolNames`；若主流可达，需 Java provider 侧对齐。
3. Qwen Token Plan thinking 修正：`off` 不再被夹到 `low`；与现有 thinking level 单元相关。
4. model `rank` / `label`：影响模型排序或展示；判断属于 L1 数据还是 L7 展示。
5. Google AI Ultra：新 provider；默认 R2 不扩面，除非用户裁决。
6. OpenRouter image API 改名：image 面按既有裁决大概率出分母。

工作：

1. 以 `fa1dfe547:packages/ai/...` 逐项取证；
2. 对照 `docs/map/02-ai-units.md` 的 provider / wire / catalog 行；
3. 新增主流单元或更新既有行；每个新行为先写 RED 测试；
4. 更新 `docs/map/02-ai.md`、`docs/map/02-ai-units.md`。

验收：L1 新读数可从逐行权重复算；新 provider/新模型是否入分母有明确证据。

### L2 agent-core

涉及：`packages/agent`，2 文件，+11 / -3。

工作：

1. 查看具体 diff；
2. 若只是类型声明或注释，维持零行为变化；
3. 若有事件/状态语义变化，更新 `docs/map/03-agent-core.md` 对应行。

验收：L2 读数维持或可解释变化。

### L3 / L4 共享面

虽然没有明确的 L3/L4 大包，仍须检查：

- 新 `rank` / `label` 是否进入 agent prompt；
- MCP schema 变化是否影响 tool schema 主流消费；
- `schema` / `telemetry` 小改动是否有跨层引用；
- codemode 中的 `reachesTools` / pending namespaces 是否进入通用 tool namespace 消费链。

工作：用 consumer grep 确认是否有非 R5 调用链；有主流消费者则开单元，无消费者则写 R5/面外证据。

### L5 coding-agent

涉及：`packages/coding-agent`，167 文件，+6,510 / -2,038。

候选行为簇：

1. system prompt 的 model 段跟随模型切换；
2. AGENTS.md 符号链接/Windows 大小写去重；
3. 文件工具保留路径前导 `@`；
4. `/export`、`/share`、`--export` header 统计所有 usage；
5. `markdown.showLinkUrls` / link resolve；
6. llama.cpp thinking effort；
7. Radius intro / memberships；
8. pending namespaces 若进入扩展 API/tool namespace 主流面，按共享消费链处理，否则归 §5.3。

工作：

1. 按 `docs/map/04-coding-agent-units.md` 找到归属单元：file tools、system prompt、compaction/usage/export、settings、extensions；
2. 新行为先写 Java RED 测试；
3. 避免大文件超 500 行，必要时拆类；
4. 更新 `docs/map/04-coding-agent.md`、`04-coding-agent-units.md`。

验收：L5 逐行证据指向 `fa1dfe547`；新行为有 Java 测试覆盖；R5 排除项有 consumer evidence。

### L6 session / evals

涉及：`packages/evals`，58 文件，+123,564 / -4；`packages/session-backend-sqlite` 无变化。

工作：

1. 已取证据：`evals/src/harness.ts` 有通用内联扩展注入（入 L6，见 §14 A43），不再按“零变化”处理；
2. `evals/lab/catalog/*.json` 42 个新增 JSON 无生产路径引用，出分母（见 §14 A44）；
3. 按 A43 更新 `docs/map/06-session-evals-chord.md`，其余实验资产不进分子分母。

验收：12 万行增量不污染主流分母；若出分母，有明确路径与消费链证据。

### L7 TUI / web

涉及：`packages/tui`，29 文件，+2,466 / -409。

候选行为簇：

1. `@` 文件补全插入纯路径并保留名字中的 `@`；
2. Editor undo 上限 1000；
3. Markdown 链接：`resolveLink`、`showLinkUrls`、文件链接打开失败时纯文本显示；
4. 主题切换后的缓存颜色刷新；
5. 非 ASCII 宽度/换行正确性；
6. 长 transcript 渲染性能优化：Box 背景采样、Spacer 复用、容器 join、帧节流等。

web UI 本身仍是 pi-java 独有面；只对事件/线格式语义做对齐，不对 `pi-java-web` 呈现层做 pi 对齐。

工作：

1. 对照 `docs/map/05-tui-web-units.md` 的 Editor、Markdown、Settings、Theme、Scrollback/rendering；
2. 可观察行为差异优先实现；
3. 纯性能优化登记为 NFR 或权重 0 窄差；
4. 更新 `docs/map/05-tui-web.md`、`05-tui-web-units.md`。

验收：L7 新读数可复算；TUI 相关 Java 测试覆盖新行为；web 事件线格式不受损。

### MCP

涉及：`packages/mcp`，20 文件，+562 / -98。

候选行为簇：

1. `StdioTransport.close()` 超时收口；
2. Windows 退出时杀 MCP server 进程树；
3. `OAuthCallbackServer` 对非 URL target 返回 400；
4. `isMcpInputSchemaDeclarable` 是否主流消费；
5. `createMcpResultSchema` 标题变化是否只服务 codemode。

工作：

1. 对照 `docs/map/07-mcp-units.md`；
2. 优先处理 stdio 生命周期与 OAuth 行为；
3. codemode-only 项按 §5.3 出分母；若进入 `tool_search`／deferred discovery 等主流消费链，按消费方层重判；
4. 更新 `docs/map/07-mcp.md`、`07-mcp-units.md`。

验收：MCP 新读数可复算；Windows 进程树相关行为有测试或明确 Java 侧约束说明。

### L8 examples

工作：

1. 已核实 `fa1dfe547`、`31f506b8b` 与 `ea448f454` 均无顶层 `examples/`（见 §14 A45）；
2. 先回查 `docs/07-examples-alignment.md` 的 88 件来源（疑为 vendor 快照/外部源），再决定是否逐件重算；
3. 来源未澄清前不发布 L8 新读数，也不按“零变化”继承；
4. 澄清后按 R1/R5 裁决，新增/删除或有行为差的做 Java 移植或登记窄差。

验收：按件读数从新锚点重算；`docs/07-examples-alignment.md` 与 `docs/05` 同步。

## 7. B/D 台账设计

当前文档口径：

- 新 B 从 `B313` 起；
- 新 D 从 `D328` 起。

建议预留工作包：

| 预留编号 | 范围 |
|---|---|
| B313 | 读数基线裁定与锚点文档骨架（G0） |
| B314 | AI 主流变化：模型、thinking、provider 范围裁决 |
| B315 | coding-agent 主流变化：prompt、path、usage/export、settings |
| B316 | TUI 主流变化：Editor、Markdown、主题缓存 |
| B317 | MCP stdio/OAuth 生命周期 |
| B318 | evals lab 范围裁决与 L6 复核 |
| B319 | L8 examples 重测 |

实际编号在开工时按 `docs/04` 正式分配；以上是设计预留。

codemode 能力维护按 §5.3 走 C 类，不占上述 B 预留；若必须建 B，则明确权重 0/出分母。

D 窄差用于：

- 性能项无法逐字对齐；
- 平台 API 差异；
- 品牌/彩蛋面；
- 权重 0 的近似行为。

## 8. 文档变更设计

### 8.1 `docs/map/ANCHOR.md`

切换完成后更新：

```text
CURRENT_PI_PIN=fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00
CURRENT_PI_DATE=2026-12-13
REFERENCE_PI_PIN=31f506b8b5748960c0974a505218a1f1845a57c2
REFERENCE_PI_DATE=2026-11-30
```

切换前只允许临时记录：

```text
候选新锚点：fa1dfe547（未生效）
```

不得改 `CURRENT_PI_PIN`。本稿已同步修正旧读数与 R5 codemode 表述。

### 8.2 `docs/map/NN`

每个 map 文件必须：

1. 头部写当前锚点读数；
2. 判定列证据路径指向 `fa1dfe547`；
3. 新增行带权重；
4. 删除/出分母项带 R1/R2/R5 证据；
5. 历史证据保留但标注为旧锚点；
6. codemode 相关行标注“已实现能力，能力回归”或“共享消费链已回主流层”。

### 8.3 `docs/04-open-items-register.md`

更新：

- §0 当前正式读数；
- §1.4–§1.8 各层未结项；
- §2 范围裁决新增项；
- B/D 编号进度；
- 保留文档清单补本稿。

### 8.4 `docs/05-module-alignment-map.md`

更新：

- 标题中的当前锚点；
- §1 发布读数；
- §1/§1.1 口径边界与三处同步位置；
- §4 R1/R2/R5 新裁决指针。

### 8.5 `docs/09-pi-latest-reanchor-plan.md`

更新：

- §3 未对齐项清单；
- §4 切换执行记录；
- 关闭口径保持现有四条。

### 8.6 `docs/01` / `docs/02`

只更新“当前锚点”和 codemode 实现状态陈述，不回写历史证据表。

## 9. 验证设计

### 9.1 分层验证

每层完成后：

```powershell
$env:JAVA_HOME="D:\soft\jdk\jdk-25"
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" -q -o -pl <module> -am test
```

### 9.2 codemode 能力回归

即使 codemode 不出分母，只要有候选锚点变化，就必须运行 `pi-java-codemode` 与 codemode 端到端相关测试；重点覆盖：

- typed value 与 store 往返；
- pending namespaces 与脚本内工具可调用集合；
- `reachesTools` 语义与 MCP `exposure=codemode` 自动激活；
- 脚本等待工具注册、取消与 worker 上限；
- `docs/08` §13 已列的端到端与 MCP exposure 用例。

回归失败时按 C 类能力维护修复；若失败根因进入主流共享消费链，则转 §3.2 的主流层重判。

### 9.3 收口验证

```powershell
$env:JAVA_HOME="D:\soft\jdk\jdk-25"
& "D:\soft\apache-maven-3.9.9\bin\mvn.cmd" clean verify -Dfrontend.skip=true
```

要求：

- 全仓 reactor 成功；
- Checkstyle 0 违规；
- SpotBugs 0 finding；
- 无新编译警告；
- Java 文件不超过 500 行。

### 9.4 漂移检查

切换前：

```bash
bash docs/map/check-drift.sh D:/workplaceForai/pi
```

切换后脚本应以新 pin 为比较基准。

## 10. 执行阶段与门禁

| 阶段 | 内容 | 门禁 |
|---|---|---|
| G0 | 裁定读数矛盾、冻结候选锚点、完成范围裁决 | 读数基线已裁定；候选单元表见 §14，待书面确认后进入 G1 |
| G1 | L0–L2 重测 | 三层读数可复算 |
| G2 | L5 coding-agent 重测与实现 | 新行为有 RED-first 测试；codemode 共享链已拆出 |
| G3 | L6/L7/L8 重测 | eval lab、TUI 性能、examples 裁决完成 |
| G4 | 文档三处同步 | map + docs/05 + docs/09 一致 |
| G5 | 全仓 verify + codemode 能力回归 | 零失败、零告警、Checkstyle/SpotBugs 清 |
| G6 | 正式切锚 | CURRENT/REFERENCE 更新，过渡清理 |

## 11. 风险与缓解

| 风险 | 缓解 |
|---|---|
| 3218 提交过多，逐提交读不完 | 按包/行为簇聚合；changelog 只圈候选；最终逐行源码取证 |
| R5 误排除主流共享消费 | 每个排除项查 consumer chain；codemode 尤其按 §3.2 拆分 |
| codemode 已实现却被当成“不做” | 文档统一写“已实施，仍不进分母”；只做能力回归，不改完成度 |
| evals 12 万行污染分母 | 已取证据：`lab/catalog` 42 个新增 JSON 无生产路径引用，出分母；`evals/src/harness.ts` 内联扩展注入是通用 API，入 L6，见 §14 |
| 当前读数本身不一致 | G0 已裁定为 `1,397/1,397`；旧文本同步修正 |
| 新 provider 扩大 R2 | 默认不扩，除非明确批准 |
| TUI 性能项难逐字对齐 | 区分可观察行为与 NFR，必要时登记权重 0 窄差 |
| Java 文件超 500 行 | 新职责拆类，遵守 checkstyle |
| 追移动 main | 固定 `fa1dfe547`，后续另开换锚周期 |

## 12. 回滚设计

正式切锚前的任何阶段失败：

1. 保留候选锚点记录；
2. `CURRENT_PI_PIN` 继续是 `31f506b8b`；
3. 已实现的主流行为可以保留为代码改进，但不进入新锚点读数；
4. 文档回退到切锚前状态；codemode 能力修复可保留为 C 类维护。

正式切锚后若发现问题：

1. 恢复 `ANCHOR.md` 的 CURRENT/REFERENCE；
2. 恢复 `docs/04`、`docs/05`、`docs/09`；
3. 代码改动按 commit 粒度回退或转为普通行为修复。

## 13. 建议的第一步（已由 §14 落实）

原定 G0 剩余工作——列候选单元、给 R1/R2/R5 初判、拆分 codemode 两条路径——已固化到 §14。仍需用户书面确认范围表后，才进入 G1（L0–L2 逐行重测）并分配 `B313` 起的正式编号。

## 14. G0 候选单元表与 R1/R2/R5 初判

### 14.1 取证口径

- 旧锚点 `31f506b8b`，候选锚点 `fa1dfe54714cb1f59a5d53d2fc84cbf3d9735e00`；只使用 `git show` / `git diff`，路径与行号均为候选锚点 blob。
- 本节沿用项目裁决语义，**不采用“R1=可观察”这类外部口径**：
  - **R1**：pi 已删除的面，出分母。
  - **R2**：只覆盖已批准的 26 个内置 Provider；长尾/需自行注册的 provider 出分母。
  - **R5**：`codemode`、`durable`、`chord`、`env`、`pico3`、`micro`、`apps/*` 等面外子系统；共享主流消费链不能随 R5 跳过。
- “入分母”表示按消费方所在层进入 L0–L7 或 L8；权重与完成系数待逐行重测确定，本节只定范围。

### 14.2 主流候选单元与初判

| ID | 候选单元 | pi 侧证据（候选锚点 file:line） | 初判 | 理由 / 归属层 |
|---|---|---|---|---|
| A01 | GPT-6.3 Astra 入 OpenAI/OpenAI Codex 目录，含定价与长上下文档 | `packages/ai/catalog/families/openai.ts:39,75,89,125`；`packages/ai/catalog/providers/openai.ts:41,81`；`packages/ai/catalog/providers/openai-codex.ts:19,44,69` | 入分母 | 内置 provider 可见模型与定价，L1 |
| A02 | GPT-6.3 Astra 禁用 `off` reasoning effort | `packages/ai/catalog/families/openai.ts:129-145` | 入分母 | 模型可见 thinking 档位，L1 |
| A03 | Anthropic `claudeCodeToolNames` 选项 | `packages/ai/src/api/anthropic-messages.ts:539,543,775,1108,1347`；`packages/ai/src/providers/anthropic.ts:76,90` | 入分母 | 直接改变模型看到的工具名，L1 |
| A04 | 模型 `rank` / `label` 字段与选择器排序 | `packages/ai/src/types.ts:895,897`；`packages/ai/src/providers/faux.ts:51-52,512-513`；`packages/coding-agent/src/core/model-resolver.ts:291-297`；`packages/coding-agent/src/modes/interactive/components/model-selector.ts:284-298,344-347` | 入分母 | 用户裁决对齐 pi-agent 主流行为（L1/L7）；只有确属 llama 扩展专属的消费链才随 A28 出分母，不重复计 |
| A05 | Qwen Token Plan thinking `off` 与 `thinking_budget` 修正 | `packages/ai/catalog/providers/qwen-token-plan.ts:42,44,49,52,57-58` | 入分母 | 内置 provider 可见思考档位，L1 |
| A06 | Google AI Ultra provider + `google-interactions` API | `packages/ai/src/providers/google-ai-ultra.ts:14,16,29`；`packages/ai/src/api/google-interactions.ts:46,80,197`；`packages/ai/src/providers/all.ts:136-139`（旧锚点不在 `builtinProviders()`）；`packages/coding-agent/src/core/model-runtime.ts:74,227-231` | 入分母（R2 已扩） | 用户裁决纳入 R2；候选切锚时按 L1 主流 Provider 对齐，G6 生效后同步 `docs/map/02` |
| A07 | OpenRouter 原生 images endpoint 与 chat-images 改名 | `packages/ai/src/types.ts:82`；`packages/ai/catalog/sources/openrouter.ts:96-104`；`packages/ai/src/providers/images/register-builtins.ts:47,77`；`packages/ai/src/api/openrouter-images.ts:12,64` | 出分母 | 沿用 P13-A4：image 能力不扩主流分母（#92/#94） |
| A08 | classifier / decision 模型目录扩展 | `packages/ai/catalog/define.ts:152`；`packages/ai/catalog/providers/baseten.ts:89-90`；`packages/ai/catalog/providers/opencode.ts:179,192`；`packages/ai/catalog/sources/models-dev.ts:236-247` | 出分母（R5） | 沿用 #94 分类器 API/适配器面外裁决 |
| A09 | DeepSeek Flash system 消息、Groq strict tools 兼容修复 | `packages/ai/catalog/providers/deepseek.ts:54-55`；`packages/ai/catalog/providers/groq.ts:15` | 入分母 | 内置 provider wire 行为，L1 |
| A10 | OpenAI completions reasoning_details 增量合并修复 | `packages/ai/src/api/openai-completions-reasoning.ts:134,162,164,167,173` | 入分母 | 流式 wire 正确性，低权重，L1 |
| A11 | OpenRouter `MALFORMED_RESPONSE` 重试收窄 | `packages/ai/src/utils/openrouter-finish-reason.ts:30-49` | 入分母 | 错误恢复行为，L1 |
| A12 | `ClassifierOptions` / `ImagesOptions` 增加 `sessionId` | `packages/ai/src/types.ts:267,383,392` | 出分母 | 消费方为 classifier/image 面，随 A07/A08 出分母 |
| A13 | `agent` / `schema` / `telemetry` 包 | 仅 `package.json` 版本 `1.7.0→1.10.0` 与 CHANGELOG；`src/` 零 diff | 出分母 | 本锚点区间无行为变化，版本维护不进分母 |
| A14 | system prompt 新增可序列化 `model` 段，扩展看到切换后的模型 | `packages/coding-agent/src/core/system-prompt.ts:45,140,202`；`packages/coding-agent/src/core/agent-session.ts:1582-1606,1864,1887,2066,3713`；`packages/coding-agent/src/core/extensions/types.ts:107-111` | 入分母 | 模型可见 prompt + 扩展 API，L5/L2 |
| A15 | `ToolInfo.outputSchema` 暴露给扩展 | `packages/coding-agent/src/core/agent-session.ts:1626`；`packages/coding-agent/src/core/extensions/types.ts:2173-2180` | 入分母 | 主流扩展 API，L5 |
| A16 | AGENTS.md/context 文件按 real path + 平台大小写去重 | `packages/coding-agent/src/core/resource-loader.ts:273,278,295-298`；`packages/coding-agent/src/core/extensions/loader.ts:898-902`；`packages/coding-agent/src/core/tools/file-mutation-queue.ts:14-27` | 入分母 | 上下文加载与文件工具行为，L5 |
| A17 | 文件工具保留路径前导 `@` | `packages/coding-agent/src/core/tools/path-utils.ts:40,48`；`packages/coding-agent/src/utils/paths.ts:120-124`；`packages/coding-agent/test/path-utils.test.ts:21-26,51-56` | 入分母 | 主流文件工具语义，L5 |
| A18 | bash 工具新增 `env` 命令传输 | `packages/coding-agent/src/core/tools/bash.ts:11,127-145`；`packages/coding-agent/src/index.ts:505` | 入分母 | 主流工具参数，L5 |
| A19 | `prompt()` 并发排队与二次 `isStreaming` 竞态修复 | `packages/coding-agent/src/core/agent-session.ts:2215-2260,2308,2328-2348` | 入分母 | 核心运行时行为，L5 |
| A20 | session 目录/custom dir、树导航、分支摘要边界 | `packages/coding-agent/src/core/session-manager.ts:1003,1013-1032,1146,1165-1176,1205,1795-1840`；`packages/coding-agent/src/core/agent-session.ts:388-407,4229-4252,4342`；`packages/coding-agent/src/core/compaction/branch-summarization.ts:103-139` | 入分母 | 会话/压缩主流行为，L5 |
| A21 | 终端丢失（EPIPE/conhost）、shutdown 超时与 `terminal_lost` crash 记录 | `packages/coding-agent/src/modes/interactive/interactive-mode.ts:312-327,328,1392-1396,2390`；`packages/coding-agent/src/core/crash-log.ts` | 入分母 | 鲁棒性可观察行为，L5/L7 |
| A22 | cache 未命中用实际服务模型判断 | `packages/coding-agent/src/core/cache-stats.ts:88,97-107` | 入分母 | 缓存统计行为，L5 |
| A23 | `/export` usage 全量统计 + `pi.appendUsage()` 扩展 API | `packages/coding-agent/src/core/export-html/template.js:1465-1507`；`packages/coding-agent/src/core/extensions/types.ts:1823-1829,2162-2166,2252`；`packages/coding-agent/src/core/agent-session.ts:3656-3659` | 入分母 | 导出与扩展 API，L7/L5 |
| A24 | RPC / JSONL 线格式 | `packages/coding-agent/src/modes/rpc/**`、`src/rpc-entry.ts`、`src/modes/print-mode.ts` 无源码 diff；仅测试模型名改动 | 出分母 | 无新行为单元，不登记 B/D |
| A25 | `markdown.resolveLink` 与 `showLinkUrls` 设置/UI | `packages/coding-agent/schemas/settings.schema.json:609`；`packages/coding-agent/src/core/settings-defaults.ts:51`；`packages/coding-agent/src/core/settings-schema.ts:142`；`packages/coding-agent/src/core/settings-manager.ts:1453-1462`；`packages/coding-agent/src/modes/interactive/components/settings-selector.ts:86,587-588,978`；`packages/coding-agent/src/modes/interactive/interactive-mode.ts:145,1595,5284`；`packages/coding-agent/src/utils/paths.ts:165-172` | 入分母 | 模型/用户可见链接行为，L7/L1 |
| A26 | `radiusIntroShown` 设置与 Radius 介绍动画 | `packages/coding-agent/schemas/settings.schema.json:14`；`packages/coding-agent/src/core/settings-manager.ts:706-715`；`packages/coding-agent/src/modes/interactive/interactive-mode.ts:433,1286-1288,3579-3583` | 出分母（R5） | 沿用 R22/R27 品牌/彩蛋面出分母 |
| A27 | Radius 默认模型变更 | `packages/coding-agent/src/core/model-resolver.ts:26,31,49` | 入分母 | 默认模型可见，L1 |
| A28 | llama 模型分类/rank/label/thinking effort | `packages/coding-agent/src/extensions/llama/model-kind.ts:1-119`；`packages/coding-agent/src/extensions/llama/provider.ts:24-31,63-73,141-203`；`packages/coding-agent/src/extensions/llama/client.ts:229-245` | 出分母（R2） | 沿用 map/04 N-4：Java 无 llama 扩展 |
| A29 | skill name/description `copyString()` 内存优化 | `packages/coding-agent/src/core/skills.ts:336-352` | 出分母 | 无外部行为变化，NFR |
| A30 | tool-execution 渲染缓存、主题 invalidate、keybindings 警告 | `packages/coding-agent/src/modes/interactive/components/tool-execution.ts:37,238-270`；`packages/coding-agent/src/modes/interactive/interactive-mode.ts:1159-1166,1273-1280,1367-1370,2973` | 入分母 | 主题/渲染契约可观察，L7 |
| A31 | `codemode.inlineBudget` 默认 3000→0 | `packages/coding-agent/schemas/settings.schema.json:666`；`packages/coding-agent/src/core/settings-defaults.ts:64` | 出分母 | E2-45 codemode 设置面出分母；只做能力回归 |
| A32 | `@` 文件补全插入纯路径与 trigger | `packages/tui/src/autocomplete.ts:131,134,136,270`；`packages/tui/src/components/editor.ts:306,2325` | 入分母 | 用户可见插入文本，L7 |
| A33 | Editor undo 栈上限 1000 | `packages/tui/src/undo-stack.ts:2,18` | 入分母 | 可观察撤销边界 + NFR，L7 |
| A34 | Markdown 引用/HTML/LaTeX 块样式上下文 | `packages/tui/src/components/markdown.ts:654,734,860,1025` | 入分母 | 可见颜色修正，L7 |
| A35 | Box bgFn 缓存契约、Spacer readonly 数组、非 ASCII 宽度修正 | `packages/tui/src/components/box.ts:56-58,110`；`packages/tui/src/components/spacer.ts:21-27`；`packages/tui/src/utils.ts:183,187,241,335,567` | 入分母 | 可见契约/宽度修正；性能部分可登记窄差，L7 |
| A36 | Markdown lex 复用、LaTeX 检测、ChildLines join、帧节流、prepareFrame 行复用 | `packages/tui/src/components/markdown.ts:267,494,162`；`packages/tui/src/tui.ts:368,435,723-727`；`packages/tui/src/tui-main-screen.ts:205,238` | 出分母 | 纯 NFR/性能，输出不变；必要时登记权重 0 窄差 |
| A37 | fuzzy `getPenalty` 惩罚分 | `packages/tui/src/fuzzy.ts:120,127,160` | 入分母 | 排序契约 API，L7 |
| A38 | MCP `StdioTransport.close()` 超时与流销毁 | `packages/mcp/src/transports/stdio.ts:8,189,202,205-206` | 入分母 | stdio 生命周期，MCP |
| A39 | Windows 退出 `taskkill /F /T` 杀进程树 | `packages/mcp/src/transports/stdio.ts:11,49,52,59,130,142` | 入分母 | 平台生命周期行为，MCP |
| A40 | OAuthCallbackServer 非 URL target 返回 400 | `packages/mcp/src/oauth/callback.ts:117,132,133` | 入分母 | OAuth 协议行为，MCP |
| A41 | MCP config-schema 导出 | `packages/mcp/src/config-schema.ts:1` | 入分母 | 通用配置 API，MCP |
| A42 | `mcpServerSummary` 跳过冒号结尾标题行 | `packages/mcp/src/naming.ts`（1.9.0 diff） | 入分母 | 用户可见摘要，MCP |
| A43 | evals harness 支持内联扩展注入 | `packages/evals/src/harness.ts:56,289` | 入分母 | 生产 eval harness 行为，L6 |
| A44 | evals lab/catalog 实验数据 | `packages/evals/lab/catalog/*.json`（42 个 A）；`packages/evals/lab/catalog.ts:1`；无生产路径引用 | 出分母 | 实验/生成数据，参照 D237 同类裁决 |
| A45 | examples | `git ls-tree` 检查：`31f506b8b` 与 `fa1dfe547` 均无顶层 `examples/`，历史基线 `ea448f454` 亦无 | 待裁决 | `docs/07` 的 88 件来源需回查 vendor 快照；本轮不从 pi 仓库 examples 重算 |

### 14.3 codemode 两栏拆分

#### A 类：codemode-only（C 类能力维护，不进 L0–L7 分母）

| 变化项 | pi 侧证据 | 处理 |
|---|---|---|
| code-mode tool typed value 描述迁移到 `describeToolOutput` | `packages/coding-agent/src/extensions/codemode/tool.ts:28,137,211`；`packages/codemode/src/declarations.ts:101-177` | 回归 codemode 工具描述与 store/worker 测试 |
| pending namespaces 在 codemode 执行期的等待与解析 | `packages/coding-agent/src/extensions/codemode/execute.ts:602,759-816,818-828,841-871`；`packages/coding-agent/src/extensions/codemode/tool.ts:68-71`；`packages/coding-agent/src/extensions/codemode/index.ts:46,63-65` | 回归脚本等待工具注册、取消、60s 上限 |
| pending 命名空间传入 VM/prelude | `packages/codemode/src/runtime/protocol.ts:16-19`；`packages/codemode/src/runtime/execution.ts:173-181,241,395-404,521-523`；`packages/codemode/src/runtime/vm.ts:305,325`；`packages/codemode/src/runtime/names.ts:37-43`；`packages/codemode/src/runtime/prelude-source.ts:9-26,31,71-99,113-186,206` | 回归 QuickJS/prelude 兼容 |
| codemode discovery 引擎独立化 | `packages/codemode/src/discovery.ts:1-14,94-136,366-392` | 仅作为 B 类共享排序器的上游实现，codemode 自身回归 |
| `codemode.inlineBudget` 默认变化 | 见 A31 | E2-45 出分母；只做设置面回归 |

#### B 类：共享消费链（必须按消费方所在层重新计分）

| 变化项 | pi 侧证据 | 消费方与归属 |
|---|---|---|
| PendingNamespace 扩展 API 与 loader 实现 | `packages/coding-agent/src/core/extensions/types.ts:584,1861,1863-1864`；`packages/coding-agent/src/core/extensions/loader.ts:455-471`；注册方 `packages/coding-agent/src/extensions/mcp/index.ts:572-604,715`；消费方 `packages/coding-agent/src/extensions/codemode/execute.ts:764` | L2（ExtensionAPI）+ MCP；不是 codemode-only |
| `reachesTools` 语义重写 | `packages/coding-agent/src/core/extensions/types.ts:661-667`；`packages/coding-agent/src/extensions/codemode/tool.ts:259`（返回 `[]`）；`packages/coding-agent/src/extensions/mcp/index.ts:1284-1297`；`packages/coding-agent/src/extensions/tool-search/tool.ts:104`（保持 `"all"`） | L2 契约 + MCP/L5 消费；codemode 自身只做回归 |
| MCP 等待/重连 pending 命名空间 | `packages/coding-agent/src/extensions/mcp/index.ts:239-243,544-547,572-604,1265,1271,1284-1297` | MCP 层重新计分 |
| `tool_search` 排序收敛到 codemode discovery，`resolveSchemaRef` 迁移 | `packages/coding-agent/src/extensions/tool-search/tool.ts:1-3,11-13,52-84`；`packages/codemode/src/ranking.ts`；`packages/codemode/src/discovery.ts:283-308,669-680` | L5 `tool_search` + L1 共享实现；不能按 R5 跳过 |
| `isMcpInputSchemaDeclarable` 共享判定 | `packages/mcp/src/input-schema.ts:16,22`；`packages/mcp/src/index.ts:20`；消费 `packages/coding-agent/src/extensions/mcp/index.ts:159`、`packages/coding-agent/src/extensions/tool-search/tool.ts:67` | MCP + L5 tool_search；虽注释提 code mode，但属共享消费链 |
| `createMcpResultSchema` 标题 `McpContent` | `packages/mcp/src/result-schema.ts:10-12`；`packages/mcp/src/tools.ts:17,144`；`packages/codemode/src/discovery.ts:586-710`；`packages/evals/lab/lab.ts:340` | MCP（源头）+ L1（codemode 渲染），**不是** codemode-only |
| system prompt `sections` 通道新增写/读方 | `packages/coding-agent/src/core/system-prompt.ts:210`；`packages/coding-agent/src/extensions/codemode/index.ts:55-72`；`packages/coding-agent/src/extensions/mcp/index.ts:1265,1280-1281` | L2 机制复用 + L5 两扩展回归 |

### 14.4 G0 裁决结果（用户已确认）

1. **A06 Google AI Ultra**：批准纳入 R2，按 L1 主流 Provider 对齐；当前锚点 `31f506b8b` 的 P13-A3 不变，G6 切锚生效后同步 R2 与 `docs/map/02`。
2. **A04 rank/label**：按 pi-agent 主流行为对齐（L1/L7），不归入 llama 扩展专属出分母；只有确属 llama 扩展消费的分支才随 A28 出分母且不重复计。
3. **A45 examples**：回查 `docs/07` 的 88 件来源；来源未澄清前不发布 L8 新读数，也不按“零变化”继承。
4. **A43 evals harness**：通用内联扩展注入 API 入 L6；其驱动的 codemode eval 数据走 §14.3 A 类能力回归。
5. **B 类 codemode 交叉项**：按 §14.3 回 `tool_search`、`resolveSchemaRef`、`reachesTools`、MCP pending 与 `McpContent` 对应主流层重计分，不得整包按 R5 跳过。
6. **编号**：正式 B 从 `B313` 起按逐层重测分配；A01–A45 仅是候选标识。
7. **执行顺序**：按 §3.3 由底向上进入 G1；先 L0 复核，再 L1 AI 首批单元。

## 15. G1 执行记录

### 15.1 L0 telemetry / schema — 已复核，零行为变化

取证命令：

```bash
git -C D:/workplaceForai/pi diff --stat 31f506b8b..fa1dfe547 -- packages/telemetry packages/schema
```

结果：仅 4 个非行为文件变化：

```text
packages/schema/CHANGELOG.md    | 8 ++++++++
packages/schema/package.json    | 2 +-
packages/telemetry/CHANGELOG.md | 8 ++++++++
packages/telemetry/package.json | 2 +-
```

`src/` 零 diff；T18–T20 仍按 R5 出分母，现有 17 计分单元无候选变化。结论：L0 读数维持 `17/17＝100%`（加权 `36/36`），`docs/map/01-infra.md` 已补候选锚点证据。G6 切锚前不发布新锚点读数。

### 15.2 L1 AI — 首批已完成（A01–A06）及 A09/A10/A11 兼容修复

> 包级设计稿：`docs/36-g1-l1-ai-first-batch-reanchor-design.md`（事后补档，覆盖 A01–A06）；A09 设计稿：`docs/37-a09-compat-reanchor-design.md`；A10 设计稿：`docs/38-a10-reasoning-details-reanchor-design.md`；A11 设计稿：`docs/39-a11-openrouter-retry-narrowing-design.md`（均按 `docs/00` 先审后写）。

按 §14.2 的 A01–A13 逐行重测；首批已完成 A01/A02/A05/A03/A04/A06，A07/A08/A12 沿用既有出分母裁决；A09、A10、A11 已按各自独立设计稿完成 RED → GREEN 收口。

当前进展：

- **A03 `claudeCodeToolNames` 已实施**：`AnthropicStreamSupport` 新增 `claudeCodeToolNamesOf()`（缺席/非法 ⇒ true），`AnthropicMessagesApi` 构造期读入并透传给 `AnthropicRequestBuilder`，只在 `oauth && claudeCodeToolNames` 时做工具名改写；OAuth/身份/beta 不受影响。三个 RED 用例（顶层工具表、历史 `tool_use`、native tool change）已转绿。
- **A04 `rank` / `label` 已实施**：`ModelInfo` 规范构造器末尾加 `rank`/`label`，保留旧 16 参便捷构造；`CatalogModel` wire DTO 与 `ModelsJsonSchema.ModelDef`/`ModelOverrideDef` 双向保真；`ModelJsonMerge.rebuild`/`mergeOverride` 支持 override 覆盖；CLI 与 TUI 选择器按 provider/model → rank 排序，label 优先于 displayName。
- **A01/A02/A05 已随 vendor 重锚落地（fa1dfe547）**：`catalog-generator` 重新 vendor 20 个锚点内变化的文件（`VENDOR.json` anchor → `fa1dfe547`、逐文件 sha256 重算），`--fetch` 重抓上游快照（2026-12-13），`generate-java-catalog.ts` 适配新 `RadiusCatalog`（chat/images/classifiers；R5 下 images/classifiers 传空）、`MODELS_DEV_PROVIDER_KEYS` 增加 `bailing`（ant-ling 从写死 3 模型改为 models.dev 驱动）并更新 ATTRIBUTION 锚点号。产物验证：`chat:gpt-6.3-astra` 入 openai 分片（A01，input 8/output 40 ＋ 272K 长上下文档）且 `thinkingLevelMap.off=null`（A02）；qwen-token-plan 系按 #12996 规则出 `off`/toggle 与 `thinking_budget`（A05）。该批为 23 shard 665 chat / 77 image（原 645/74）。
- **A06 Google AI Ultra 已实施**：vendor `catalog/providers/google-ai-ultra.ts` 入 `VENDOR.json`（42 个 vendor 文件哈希全部匹配 `fa1dfe547`），生成器注册 24 车并产出 `google-ai-ultra.json` 四个 chat 模型（`gemini-4-hydrogen`/`neon`/`carbon`、`gemini-3.5-flash-lite`，均走 `google-interactions`）。Java 侧新增 `Protocol.GOOGLE_INTERACTIONS`、`GoogleInteractionsApi`/`Body`/`Events`/`Errors` 与 `GoogleAiUltraProvider`，注册进 `ProviderCatalog`/`BuiltinModelCatalogs`。线格钉子覆盖无状态请求体（`store:false`、typed steps、tools、thinking_level）、SSE step → pi 事件、usage 与终态映射、`:createPerUserQuota` 的 429 三分类（每分钟重试 / 月度配额终态 / plan 外模型换模型提示）。当前目录合计 24 shard 669 chat / 77 image；pi 未把该 provider 放进 `builtinProviders()`（逐 app 批准 OAuth client），Java 按 §14.4 的用户裁决纳入内置，凭证经 `apiKey` 注入 access token，故无 `apiKeyEnvVar`。
- **A06 范围边界**：本轮只收 provider + `google-interactions` 车道（§14.2 A06 原文），pi 的逐 app OAuth/DPoP 登录流与 `loadGoogleAiUltraOAuth` 不在本单元；缺少凭证时车道显式报 `No credentials for provider: google-ai-ultra`，不静默降级。
- **A09 已完成**：`A09CompatReanchorTest` 钉住 DeepSeek Flash 的 `supportsMidConvoSystemMessages=true` 与 V4 Pro 的 `null`；RED 阶段 `customGroqEndpointDisablesStrictMode` 报 `Expecting value to be false but was true`，修复后 `CompatResolver` 把 `provider="groq"` / `api.groq.com` 加入 completions strict 否定判据，显式 `supportsStrictMode=true` 仍优先。未新增 provider/shard，未改 vendor/snapshot/生成目录。
- A09 收口后复核：定向测试 RED → GREEN；全量 `pi-java-ai` 2337 tests / 0 failures / 0 errors / 4 skipped，`pi-java-coding-agent` 2139 / 0 / 0，`pi-java-tui` 1056 / 0 / 0 / 1 skipped；catalog `--verify-vendor` 与 `--check` 通过；`git diff --check` exit 0（仅 LF/CRLF 提示）。A09 已提交并推送到 `origin/main`。
- **A10 已完成**：`A10ReasoningDetailsReanchorTest` 6 个用例先红后绿（RED 为 6 tests / 5 failures）；`CompletionReasoningDetails` 新增流式 `parseStreamed`，把只有 signature 的 `reasoning.text` 归一化为 `text:""`；`append` 改为按 `index` 数值等价合并，text/summary 不同 `index` 保持离散；签名只在源非空且目标为空时补入，`id`/`index` 按 `??=` 补齐。`OpenAICompletionsApi` 采集点改调 `parseStreamed`，`CompletionsReasoningWire` 存储值严格校验不变。未改 vendor/snapshot/生成目录。
- A10 收口后复核：全量 `pi-java-ai` 2343 tests / 0 failures / 0 errors / 4 skipped，`pi-java-coding-agent` 2139 / 0 / 0，`pi-java-tui` 1056 / 0 / 0 / 1 skipped；catalog `--verify-vendor` 与 `--check` 通过；`git diff --check` exit 0（仅 LF/CRLF 提示）。A10 已提交并推送到 `origin/main`。
- **A11 已完成**：`OpenAICompletionsApiTest` 新增 5 个用例（3 个收窄红测 + 2 个守卫），RED 为 18 tests / 3 failures；`OpenRouterFinishReason` 删除 clean-stop 白名单与 `isCleanStop`，改为大小写不敏感正匹配 `isMalformedResponse`，`OpenAICompletionsApi.java:412` 同步从“非 clean 即错误”翻转为“仅 malformed_response 且无可见输出才错误”。错误文案、retry pattern、`rawStopReason` 合成与 error/done 控制流均不变；未改 vendor/snapshot/生成目录。
- A11 收口后复核：全量 `pi-java-ai` 2348 tests / 0 failures / 0 errors / 4 skipped，`pi-java-coding-agent` 2139 / 0 / 0，`pi-java-tui` 1056 / 0 / 0 / 1 skipped；catalog `--verify-vendor` 与 `--check` 通过；`git diff --check` exit 0（仅 LF/CRLF 提示）。A11 已提交并推送到 `origin/main`。
- 测试预期随新目录更新：`gpt-5`/`gpt-5-chat-latest`/`glm-4.7` 等模型已被上游移除，wire/目录/RPC 夹具改用 `gpt-6-astra`/`gpt-5.4-nano`/`glm-5.3`/`opus-4-5` 等；provider 数 26→27、分片 23→24、chat 665→669、聚合模型 746→750；radius 基线（39→37）、openrouter 双车道（23/389）与 image 首条同步；responses 车道 grammar/strict 钉子因新 compat 的 `supportsAdditionalTools`（CHANGES 传输使顶层 tools 表为空）换到不含该位的模型。
