# 04 - 未结项

> 【背景摘要】本文只保留**真正未结／待拍板**的内容与仍需遵守的范围裁决。`100%` 是加权读数：权重 0 的已裁决窄差、面外项与持续约束不计入分母，明细见各层 `docs/map/`，本表不复写。历史沿革在 git。
>
> 当前锚点为 pi `31f506b8b`（2026-11-30 P13 收口后切换，见 `docs/map/ANCHOR.md` §当前状态）；旧锚点 `a00a5048d` 降为参照。
>
> **保留文档**：`docs/08-b161-codemode-mechanism-design.md`（B161 codemode 机制，**已实施**：能力版落地、仍不进对齐分母）、`docs/09-pi-latest-reanchor-plan.md`（**未对齐项清单**，只保留未完成项）。现行结论入口为 `docs/01`–`docs/05`、`docs/07`、`docs/map/`。

## 0. 口径与读数

- **B**：功能或行为缺口。编号已用到 **B303**（R30 行缓存 B299 已闭环；B300 发版质量门与环境隔离已闭环；B301 pi-java 自有品牌面已闭环；B302 e2e 回归追溯与离线 reasoning replay 覆盖已闭环；B303 MCP stateless 修订已闭环）；B288 已随 B161 落地（`AgentTool.prepareLoadout`）；新工单从 **B304** 起。
- **D**：已登记的窄差。编号已用到 **D326**；新窄差从 **D327** 起，明细存于对应 `docs/map/`。
- **当前正式读数（`31f506b8b`，2026-11-30 P13 切锚、B303 收口）**：L1 **96.3%**、L5 **98.6%**、L7 **97.8%**、MCP **100%**；L0／L2／L6／L8 维持 100%，L8 按件 **88/88**。合计 **`1,376.0/1,397＝98.5%`**（分层见 `docs/05` §1，逐项见本文 §1.4–§1.7）。
- **切锚前读数（参照，旧锚点 `a00a5048d`）**：`1,381.5/1,384＝99.8%`；仅作对照，不再作为发布读数。
- **为什么还有 D/B 条目却仍是接近满分**：读数按加权单元计；权重 0 的已裁决窄差、R5 面外项与持续约束不进分母。未结项只列在 §1。
- **验证状态（2026-11-30）**：D3 切锚后全仓 `mvn clean verify -Dfrontend.skip=true`（JDK 25）复跑 **14/14 模块 SUCCESS**（含 `pi-java-dist` 的 4 个进程级 IT），Checkstyle 0 违规。B300 定向 12 测试（release gate 6／hermetic 2／eval gate 4）与三个 gate 脚本 `bash -n` 通过；B301 定向 29 测试（品牌资产 3／公告 1／隐藏命令 4／logo overlay 2／header 3／widget 高度 13／挂起回归 3）与干净 reactor 全绿；B302 定向 12 个测试类全绿（含新增 `ResponsesReasoningReplayWireTest`）；B303 定向 9 个测试类全绿（`JsonRpcIdsTest`／`McpClientIdMatchTest`／`McpConfigProtocolTest`／`McpDiscoverTest`／`McpHttpHeadersTest`／`StreamableHttpStatelessTest`／`McpClientHeaderTest`／`McpSubscriptionTest`／`McpExtensionResultTest`），收口前 SpotBugs 3 项已清零。离线 failsafe 插件缺失已通过在线下载解除；Windows GBK stderr 严格 UTF-8 解码失败已在 dist 冒烟 helper 固定子进程 `stdout.encoding`／`stderr.encoding` 后消除。

## 1. 未结项

### 1.1 L5 配置（settings 四条已清）

无未结项（settings 四条已清：E2-32／E2-54 对齐、E2-43 重判、E2-50 按 R5 出分母，见 `map/04` E2 处置表）。L5 层读数与计分缺口见 §1.5（`455.5/462＝98.6%`）。

### 1.2 L7 TUI（245.5/251＝97.8%）

计分缺口 4 项见 §1.6（K27／R14／K18／OSC 7577）。E5-31、B38、B39、B46、B145 已对齐（证据见 `docs/map/05`、`docs/map/04`）；E5-31 余 7 个成员无 TUI 面或由设置驱动，登记窄差 **D323**（权重 0）。B296 R7 收口后，背景填充与极端 ZWJ emoji 分段残差登记 **D324**（权重 0，见 `docs/map/05`）；B297 K12 收口后，外部 `kill -TSTP`（非 `Ctrl+Z` 入口）无 Java 公开 signal handler 可挂接，登记 **D325**（权重 0，见 `docs/map/05`）；B298 S2 收口后，CJK 选词词典差异（`BreakIterator` vs `Intl.Segmenter`）与 iTerm2 部分滚动整图重绘近似登记 **D326**（权重 0，见 `docs/map/05`）。B301 把 R22/R27 裁决为 pi 自身品牌/彩蛋面：pi-java 以自有公告、header logo 与隐藏命令闭环，两项出分母、不登记 D。

R29 安装变更重启警告维持不做；若新的 `selfUpdateCommand` 形成真实安装变更通道，再重新裁决。

### 1.3 仍可动作的窄差

无。

### 1.4 L1 AI — P13 复测确认项（当前锚点 `31f506b8b`）

> 单元编号与权重见 [`map/02-ai-units.md`](map/02-ai-units.md)。下列 7 项均在旧锚点对齐、在当前锚点出现行为差；按「部分对齐（形状差）」0.5 系数计，当前 L1 读数 `237.0/246＝96.3%`（旧锚点 `246/246`）。

| 单元 | 缺口 | pi 证据 | 权重 | 扣分 |
|---|---|---|---:|---:|
| 横切 `#73 provider-retry` | `onResponse` 未上报每次失败尝试的 HTTP 状态／重试响应 | `8a57d42a5` | 3 | 1.5 |
| 横切 `#71 RetryableError` | 缺 `rate increased too quickly`、Mistral `provider stopped with: error`、OpenRouter 空 stop 等文案判据 | `0888fd79a`／`4f3d2be9a`／`9b911b409` | 2 | 1.0 |
| 横切 `#37 diagnostics` | 未记录 OpenRouter `native_finish_reason` | `ddf5868d2` | 1 | 0.5 |
| 新增 `#114` | Anthropic 非 strict 未保留 `$schema`（声明方言） | `4245b07b4` | 3 | 1.5 |
| Wire `A3 openai-responses` | 回放工具调用缺 `status:"completed"` | `69a699348` | 3 | 1.5 |
| Wire `A5 google-generative-ai` | 模型 ID 前缀识别、`xhigh` 档、流未结束无 finish reason 的错误文案 | `fe8a6f5dc`／`001ffff32`／`117eac3a0` | 3 | 1.5 |
| Wire `A2 openai-completions` | `thinkingFormat:"ant-ling"` 未按新行为映射为 `deepseek` | `1e7bc7213` | 3 | 1.5 |

**非缺口**：`compat.supportsStrictMode` 两侧已有（[CompatResolver.java:393](pi-java-ai/src/main/java/com/pijava/ai/catalog/CompatResolver.java#L393)）；流式读行线性化为内部实现，不新增单位；`github-copilot reasoning_opaque` 属 R2 长尾，权重 0。

### 1.5 L5 coding-agent — P13 复测确认项（当前锚点 `31f506b8b`）

> 权重口径见 [`map/04-coding-agent-units.md`](map/04-coding-agent-units.md)。旧锚点 `458/458`；本表合计 `ΔΣw=+4`、`Δ(w×c)=−2.5`，当前 **`455.5/462＝98.6%`**。

| 单元 | 缺口 | pi 证据 | 权重 | 计分变化 |
|---|---|---|---:|---|
| `E2-14` → `notices.*`（4 键） | `showCacheMissNotices` 已迁移为 `notices.cacheMisses/cacheWarming/compactionCosts/reasoningDrops`，pi-java 仍单键 | `88c6e00f7` | 1→4 | `ΔΣw +3`、`Δ(w×c) −1.0` |
| `E3-18` bash 执行条目 | 无 `acceptingOutput` 等价状态，命令结束后的余留输出仍可能累计 | `0ab23c37b`／`8209929fb`／`943a99e3c`／`9e9609216` | 1 | −0.5 |
| `project_trust` | 未采用 `ExtensionBlockedStatus.permission` 形态（类型在、调用无） | `642a705e1`／`27a40ea2a`／`f8149d1ab` | 2 | −1.0 |
| CLI 参数（新增） | `--agent-dir` 缺失，仅环境变量 | `dd71a6fc7` | 1 | `ΔΣw +1`、0 |

**非缺口**：Windows 生命周期（Java shutdown hook 覆盖）、会话加载（`SessionPersistence` 用 `ContextEntries.pathToLeaf`）、`models.json` 错误（构造期 stderr 全模式可见）、HTML 导出 `$`（Java `String.replace` 字面量）、WSL／Git Bash（`E8-6`，权重缺失）。

**B3 修正**：`!!` 输出不计入上下文估算（`e73029b8e`）在 `ContextUsageEstimator` 无 `excludeFromContext` 分支，但 L2／L5 均无登记单元，故不扣分；登记 D 待补登。

### 1.6 L7 TUI — P13 复测确认项（当前锚点 `31f506b8b`）

> 单元与权重见 [`map/05-tui-web-units.md`](map/05-tui-web-units.md)。旧锚点 `247.5/250`；已确认 `Δ(w×c)=−2.0`、`ΔΣw=+1`（OSC 7577），当前 **`245.5/251＝97.8%`**。

| 单元 | 缺口 | pi 证据 | 权重 | 计分变化 |
|---|---|---|---:|---|
| `K27` 提示历史 | 仅抑制与最近一条相同；pi 改为「重复提示前移去重」，非相邻重复仍会留两份 | `06a20368a` | 1 | −0.5 |
| `R14` 图片渲染 | 常规模式无增量追加，Kitty 每图全量重绘；图像 ID 未显式限制在 signed 32 位 | `fd68df1cf`／`ed0f27d62` | 1 | −0.5 |
| `K18` 键位提示 | 设置选择器仍硬编码 `Enter/Space to change · Esc to cancel`；pi 改读配置键位 | `b882d08f3` | 2 | −1.0 |
| 新增：会话恢复协议 | OSC 7577 报告 resume 命令，pi-java 无 | `cf419553d` | 1 | `ΔΣw +1`、0 |

**非缺口／窄差 D**：`K24` 补全已在 `ChatInputPortal.applyCompletion`（`:117`）接线；Tabby 右键粘贴（pi-java 无右键粘贴臂，天然一致）；GNU screen 下忽略继承的 `COLORTERM`（`TerminalCapabilities` 未特判，登记 D）；OSC 8 超过 8192 字符不输出（普通链接本就走文本臂，仅图片文件名路径缺上限，登记 D）；Markdown 未闭合 `$`（`LatexInline` 无闭合即回原文）；Mermaid 超大图（`R7` 已缺失）。

### 1.7 MCP — B303 已闭环（当前锚点 `31f506b8b`）

> 单元与权重见 [`map/07-mcp-units.md`](map/07-mcp-units.md)。旧锚点 `123/123`；B303 补齐 `ΔΣw=+8`（5 个新增单元），`#14` 的 `Δ(w×c)=−1.0` 已收回，当前 **`131/131＝100%`**。无未结项。

**已闭环**：`#14` JSON-RPC id 归一化（`c717e647d`）；`#97` `server/discover` 与 stateless `_meta`、`#98` `subscriptions/listen` 与 ack/cancel、`#99` HTTP 头协议与 `-32020` 重发、`#100` 配置 `protocol`／`connectTimeoutMs`（`981a5ee96`）；`#101` 扩展结果 hooks（`57310f8ce`）。逐提交见 git 历史。

**非缺口**：`model-content.ts` 属 p2 应用（R5）；线性读行不计分；`McpVersion.LATEST` 默认仍为 `2025-11-25`，stateless 经 `server/discover` 协商，不默认升级，不另计。

### 1.8 零变化层（P13 复测，当前锚点 `31f506b8b`）

- **B1 L0 telemetry**：`packages/telemetry/src` 零改动（仅 `package.json` 版本），`17/17＝100%` 维持。
- **B3 L2 agent**：唯一改动 `proxy.ts` 属作废 `streamProxy`（w0），`178/178＝100%` 维持。
- **B6 会话/评测**：`packages/evals/src`、`packages/session-backend-sqlite/src` 零改动；`chord`／`durable` 仍 R5。
- **B8 examples**：134 个文件两端一致，唯一改动是 `da7e26cc8` 的线性读行（与 B2 第 5 条同源），无行为差。

## 2. 仍需遵守的范围裁决

- **R1**：pi 已删除的面，不为旧参照物补功能；删除项须给 pi 删除提交或新锚点缺席证据后才出分母。
- **R2**：Provider 只覆盖已批准的主流范围（26 个内置）；其余长尾 provider 仍排除。
- **R5**：codemode 能力版已按 B161/B177 落地（仍不进对齐分母）；durable、chord、pico3、micro 等面外子系统不做对齐、不进分母；新锚点 telemetry 的 links/propagation、TelemetryStore、renderTrace 同属面外。共享主流行为不能随 R5 跳过。
- **P13-A1（2026-11-30，当前锚点 `31f506b8b`）**：`apps/p4` 并入 R5，不对齐、不进分母。证据：锚点 `a00a5048d` 的 `apps/` 只有 `p2`、`p2-mac`、`p3`；当前锚点新增 `apps/p4`（121 文件，包名 `@earendil-works/p4`，私有 bin `p4`），由 `614cf8d33` 从 p3 逐字复制、`6015d6bc4` 改名为 p4，`package.json` 依赖 `@earendil-works/pi-durable`，`packages/` 内无任何消费者。已写入 `map/ANCHOR.md` §范围口径。
- **P13-A2（2026-11-30，当前锚点 `31f506b8b`）**：安装遥测按 R1 删除面处理。pi 在 `484da3a86` 删除 `/api/report-install`、`enableInstallTelemetry` 与 `PI_TELEMETRY`，`client-identity.ts` 的 `getClientIdentity()` 不再接收 settings，归因恒发 `PI_ATTRIBUTION`；pi-java 随之删除 `InstallTelemetry` 门与 `enableInstallTelemetry` 设置项，归因恒发。B253 裁决⑤“安装 ping 不移植”不变；`enableAnalytics`/`trackingId` pi 仍保留，pi-java 不动。实施走独立包（设计稿先审）。
- **P13-A3（2026-11-30，当前锚点 `31f506b8b`）**：R2 的 26 个内置 Provider 范围不变。证据：两端 `packages/ai/src/providers/` 文件集合完全一致（无增删），仅 `compat-schema`、`github-copilot`、`model-schema`、`openrouter-api`、`radius-config`、`radius` 6 个文件改动；`models.generated.ts`、`catalog-generator/`、`providers/data/` 与 `ant-ling`／`together`／`groq`／`mistral` 均零改动，源码中无 `bailing` 字样——模型清单差异属运行时 models.dev 目录刷新，是数据而非范围。Radius 新增的 `decision`／`images` 模型种类不扩 provider 面。
- **P13-A4（2026-11-30，当前锚点 `31f506b8b`）**：新增面计分口径——**入分母**：MCP `2026-07-28` 修订（`server/discover`、`subscriptions/listen`、`Mcp-Method`／`Mcp-Name`／`Mcp-Param-*` 头、配置 `protocol`、`connectTimeoutMs`）、`--agent-dir`、OSC 7577（`program-resume.ts`）、settings `notices.*` 拆分（含 `showCacheMissNotices` 迁移）；**出分母**：`pi-decision`（沿用 map/02 #94 分类器 API／适配器 R5）、`pi-image` 及 `ImagesOptions.aspectRatio/size`、`Usage.imageOutput`／`cost.imageOutput`（沿用 #92/#94“新增图片能力不扩主流分母”）。`json-request.ts`／`sse.ts` 属内部抽取，不新增单位；`openai-completions-reasoning.ts` 归入既有 `github-copilot` 单元。单位与权重在 B7／B4／B5 重测时定稿，单个协议修订不得压过既有主单位。
- **模型可见面**：模型能读到的提示、工具声明、参数、结果和错误文本，优先逐字对齐。
- **MCP 持续约束**（B185 SpotBugs 排除、B205 适配层位置、B208 参数序、B219 排序）与跨层转出清单见 `docs/map/07-mcp.md`；改动对应代码时必须回归。
- **D 窄差总账**：122 条已裁决窄差按层见各层 `docs/map/` 的 D 节（L1 AI/协议 25、L6 评测 8＋产物 8、L8 examples 18、L5 4、L7 TUI 58，含 D323／D324／D325／D326；D316 随 B297 关闭、D325 新增；B298 关闭 S2 图像协议残差、D326 新增，L7 总数不变；S28 的 D-W8-3 随 B294 关闭，原 W8 草稿标签不另改总数口径），本表不复写。

## 3. 维护规则

1. 本文只留当前结论，不追加批次实施过程。
2. 新缺口先给新锚点源码证据，再登记 B；新差异无法消除时登记 D。
3. 条目关闭后从开放表移除，历史由 git 保存，编号不复用。
4. 每层重测后同步更新对应地图；全部层完成前不发布新全仓百分比。
5. 每个实施工作包仍需独立设计稿和用户审核。
6. 批次设计稿闭环后结论回写本文与 `docs/map/`，稿件删除；例外保留 `docs/08`、`docs/09`。
