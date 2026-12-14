# 04 - 未结项

> 【背景摘要】本文只保留**真正未结／待拍板**的内容与仍需遵守的范围裁决。`100%` 是加权读数：权重 0 的已裁决窄差、面外项与持续约束不计入分母，明细见各层 `docs/map/`，本表不复写。历史沿革在 git。
>
> 当前锚点为 pi `31f506b8b`（2026-11-30 P13 收口后切换，见 `docs/map/ANCHOR.md` §当前状态）；旧锚点 `a00a5048d` 降为参照。
>
> **保留文档**：`docs/08-b161-codemode-mechanism-design.md`（B161 codemode 机制，**已实施**：能力版落地、仍不进对齐分母）、`docs/09-pi-latest-reanchor-plan.md`（**未对齐项清单**，只保留未完成项）、`docs/33-native-image-size-optimization-plan.md`（B311 native image 体积优化方案，**待实施**，产物工程不进对齐分母）、`docs/35-pi-reanchor-design.md`（候选锚点 `fa1dfe547` 切锚设计与计划，尚未生效）。现行结论入口为 `docs/01`–`docs/05`、`docs/07`、`docs/map/`。

## 0. 口径与读数

- **B**：功能或行为缺口。编号已用到 **B312**（B309 beta 类型族评估维持现状并关闭；B310 native image 重启与反射配置已闭环；B311 Native Image 体积优化待实施；B312 DSML 工具调用恢复＋`message_end` 替换控制流＋工具声明落盘修复已闭环）；B288 已随 B161 落地（`AgentTool.prepareLoadout`）；新工单从 **B313** 起。
- **D**：已登记的窄差。编号已用到 **D327**；新窄差从 **D328** 起，明细存于对应 `docs/map/`。
- **当前正式读数（`31f506b8b`，2026-11-30 P13 切锚、B306 收口）**：L1 **100%**、L5 **100%**、L7 **100%**、MCP **100%**；L0／L2／L6／L8 维持 100%，L8 按件 **88/88**。合计 **`1,397/1,397＝100%`**（分层见 `docs/05` §1，逐项见本文 §1.4–§1.7）。
- **切锚前读数（参照，旧锚点 `a00a5048d`）**：`1,381.5/1,384＝99.8%`；仅作对照，不再作为发布读数。
- **为什么还有 D/B 条目却仍是接近满分**：读数按加权单元计；权重 0 的已裁决窄差、R5 面外项与持续约束不进分母。未结项只列在 §1。
- **验证状态（2026-12-01）**：D3 切锚后全仓 `mvn clean verify -Dfrontend.skip=true`（JDK 25）复跑 **14/14 模块 SUCCESS**（含 `pi-java-dist` 的 4 个进程级 IT），Checkstyle 0 违规。B300 定向 12 测试（release gate 6／hermetic 2／eval gate 4）与三个 gate 脚本 `bash -n` 通过；B301 定向 29 测试（品牌资产 3／公告 1／隐藏命令 4／logo overlay 2／header 3／widget 高度 13／挂起回归 3）与干净 reactor 全绿；B302 定向 12 个测试类全绿（含新增 `ResponsesReasoningReplayWireTest`）；B303 定向 9 个测试类全绿（`JsonRpcIdsTest`／`McpClientIdMatchTest`／`McpConfigProtocolTest`／`McpDiscoverTest`／`McpHttpHeadersTest`／`StreamableHttpStatelessTest`／`McpClientHeaderTest`／`McpSubscriptionTest`／`McpExtensionResultTest`），收口前 SpotBugs 3 项已清零。离线 failsafe 插件缺失已通过在线下载解除；Windows GBK stderr 严格 UTF-8 解码失败已在 dist 冒烟 helper 固定子进程 `stdout.encoding`／`stderr.encoding` 后消除。B304 收口再次全仓 `mvn clean verify -Dfrontend.skip=true`（JDK 25）通过，定向测试覆盖 `ProviderRetryTest`／`AnthropicProviderHooksWireTest`／`OpenAiProviderHooksWireTest`／`RetryableErrorTest`／`OpenAICompletionsApiTest`／`AnthropicLegacyInputSchemaWireTest`／`ResponsesCompositeItemIdReplayTest`／`ResponsesGrammarToolsTest`／`GoogleThinkingWireTest`／`GoogleGenerativeAiApiTest`／`CompatResolverTest`／`ThinkingFormatWireTest` 全绿；SpotBugs 首轮 1 项已清零，终态 0 finding。B306 收口定向 72 测试（EditorHistory 11／TerminalImage 15／SettingsListElement 7／ProgramResumeProtocol 9／ProgramResumeReporter 6／ScrollbackImage 1／PiTuiLauncherExit 3／SettingsScreen 6／SettingsFlow 3／InlineTuiShell 6／SuspendController 5）全绿；收口全仓 `mvn clean verify -Dfrontend.skip=true`（JDK 25）**15/15 reactor 条目 SUCCESS**（BOM＋14 模块），Checkstyle 0 违规、SpotBugs 0 finding。B307 出分母能力补齐定向测试全绿（`ImagesOptionsTest`／`OpenRouterImagesApiTest`／`OpenAIImagesApiTest`／`UsageImageOutputTest`／`CostCalculatorTest`／`OpenRouterCostTest`／`ModelsJsonConfigTest`／`ModelsJsonProviderTest`／`PiImageApiTest`），收口全仓同样 **15/15 reactor 条目 SUCCESS**、Checkstyle 0、SpotBugs 0；读数维持 `1,397/1,397＝100%`（B307 出分母，不进分子分母）。B308 定向测试全绿（`RadiusGatewayImageCatalogTest` 4／`RadiusProviderTest` 10／`RemoteModelWireTest` 4／`FileModelsStoreTest` 7），收口全仓 **15/15 reactor 条目 SUCCESS**、Checkstyle 0、SpotBugs 0；读数同样维持 `1,397/1,397＝100%`（B308 出分母）。B312 定向 28 测试全绿（`DsmlToolCallRecoveryTest` 11／`DsmlRecoveryExtensionTest` 7／`ToolDeclarationResumeTest` 4／`MessageEndReplacementTest` 6）＋ `PromptLoadoutTest` 落盘断言；§5.4 openai-completions 端到端桩未做，登记为后续项；`pi-java-agent-core`＋`pi-java-coding-agent` 全量 2126 测试仅 `PackageUpdateTest.firstErrorThrowsWhileOthersContinueDetached` 一处既有并发 flaky（单跑通过），与 B312 无关；读数维持 `1,397/1,397＝100%`（B312 不新增计分单元）。

## 1. 未结项

### 1.1 L5 配置（settings 四条已清）

无未结项（settings 四条已清：E2-32／E2-54 对齐、E2-43 重判、E2-50 按 R5 出分母，见 `map/04` E2 处置表）。L5 层读数见 §1.5（`462/462＝100%`）。

### 1.2 L7 TUI（251/251＝100%）

无未结项（B306 四项已闭环：`K27`／`R14`／`K18`／OSC 7577，见 §1.6）。E5-31、B38、B39、B46、B145 已对齐（证据见 `docs/map/05`、`docs/map/04`）；E5-31 余 7 个成员无 TUI 面或由设置驱动，登记窄差 **D323**（权重 0）。B296 R7 收口后，背景填充与极端 ZWJ emoji 分段残差登记 **D324**（权重 0，见 `docs/map/05`）；B297 K12 收口后，外部 `kill -TSTP`（非 `Ctrl+Z` 入口）无 Java 公开 signal handler 可挂接，登记 **D325**（权重 0，见 `docs/map/05`）；B298 S2 收口后，CJK 选词词典差异（`BreakIterator` vs `Intl.Segmenter`）与 iTerm2 部分滚动整图重绘近似登记 **D326**（权重 0，见 `docs/map/05`）。B301 把 R22/R27 裁决为 pi 自身品牌/彩蛋面：pi-java 以自有公告、header logo 与隐藏命令闭环，两项出分母、不登记 D。

R29 安装变更重启警告维持不做；若新的 `selfUpdateCommand` 形成真实安装变更通道，再重新裁决。

### 1.3 仍可动作的窄差

无。

### 1.4 L1 AI — B304 已闭环（当前锚点 `31f506b8b`）

> 单元编号与权重见 [`map/02-ai-units.md`](map/02-ai-units.md)。旧锚点 `246/246`；B304 补齐 7 项在当前锚点的行为差，当前 **`246/246＝100%`**。无未结项。

**已闭环**：`#73` 失败尝试上报、`#71` retry 判据、`#37` OpenRouter `native_finish_reason`、`#114` Anthropic `$schema` 方言、Wire `A3` 回放 `status:"completed"`、Wire `A5` Gemini ID／`xhigh`／无 finish reason 文案、Wire `A2` `ant-ling` 归一为 `deepseek`；逐提交见 git 历史。

**非缺口**：`compat.supportsStrictMode` 两侧已有（[CompatResolver.java:397](pi-java-ai/src/main/java/com/pijava/ai/catalog/CompatResolver.java#L397)）；流式读行线性化为内部实现，不新增单位；`github-copilot reasoning_opaque` 属 R2 长尾，权重 0。

### 1.5 L5 coding-agent — B305 已闭环（当前锚点 `31f506b8b`）

> 权重口径见 [`map/04-coding-agent-units.md`](map/04-coding-agent-units.md)。旧锚点 `458/458`；B305 补齐 `ΔΣw=+4`（`notices.*` 四键、`--agent-dir`），`Δ(w×c)=−2.5` 已收回，当前 **`462/462＝100%`**。无未结项。

**已闭环**：`E2-14` `showCacheMissNotices` 迁移为 `notices.cacheMisses/cacheWarming/compactionCosts/reasoningDrops` 四键（含旧键迁移、Notices 子菜单、四门独立渲染，`88c6e00f7`）；`E3-18` bash `acceptingOutput` 定型（shell 退出 100 ms 宽限，迟到输出丢弃，`0ab23c37b`／`8209929fb`／`943a99e3c`／`9e9609216`）；`project_trust` 以 `ExtensionBlockedStatus.permission` 上报 OSC 7501（信任提示、首次设置、扩展 confirm 默认，`642a705e1`／`27a40ea2a`／`f8149d1ab`）；CLI `--agent-dir`（任意位置、last wins、`--` 停止、flag＞环境变量，`dd71a6fc7`）。**B312**：段补丁在 `RunLifecycle.startRun` 落盘前先合并 `toolsAdded`（`PiLaneEngine.withDeclaredTools`），否则 resume 重放为空工具集；assistant 的 `message_end` 替换经 `Sink.finalizeAssistantMessage` 回流到 `callsOf`／工作副本／下游事件（其余角色仍在 `PiLaneSink` 替换）；内置扩展 `dsml-recovery` 把 DeepSeek DSML 泄漏文本还原成真实 tool call（配置键 `dsmlRecovery`，默认激活，L3 属 pi 上游没有的扩展能力，按 B152 先例出分母）。设计见 `docs/34`。逐提交见 git 历史。

**非缺口**：Windows 生命周期（Java shutdown hook 覆盖）、会话加载（`SessionPersistence` 用 `ContextEntries.pathToLeaf`）、`models.json` 错误（构造期 stderr 全模式可见）、HTML 导出 `$`（Java `String.replace` 字面量）、WSL／Git Bash（`E8-6`，权重缺失）。

**B3 修正**：`!!` 输出不计入上下文估算（`e73029b8e`）在 `ContextUsageEstimator` 无 `excludeFromContext` 分支，但 L2／L5 均无登记单元，故不扣分；登记 D 待补登。

### 1.6 L7 TUI — B306 已闭环（当前锚点 `31f506b8b`）

> 单元与权重见 [`map/05-tui-web-units.md`](map/05-tui-web-units.md)。旧锚点 `247.5/250`；B306 收回 `Δ(w×c)=−2.5`（K27 −0.5、R14 −0.5、K18 −1.0、OSC 7577 权重 1），`ΔΣw=+1`（OSC 7577），当前 **`251/251＝100%`**。无未结项。

**已闭环**：`K27` 提示历史改为重复项前移去重（非相邻重复只留一份并位于最近）；`R14` Kitty 图片 ID 收进 signed 32 位、常规模式消息提交时输出一次（首帧 `a=t`、后续 placement-only、按 `rows` 占位）；`K18` 设置列表/警告/通告提示读 `keybindings`（默认逐字 `enter/space to change · escape/ctrl+c to cancel`）；OSC 7577 程序恢复协议（`ProgramResumeProtocol`／`ProgramResumeReporter`，token 读后删除、mac 校验、退出 clear、`pi-java [--agent-dir …] [--session-dir …] --session <id>`）。逐提交见 git 历史。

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

### 1.9 Native Image 体积优化（B311，待实施）

- 目标：在保持单 exe、同进程多 provider、Web 资源内嵌的前提下降低 native 产物体积；本项是产物工程，不进对齐分母，读数不变。
- 完整方案见 [`33-native-image-size-optimization-plan.md`](33-native-image-size-optimization-plan.md)。
- 实施顺序：A1 `--no-fallback` → A2 SQLite 按平台裁剪 → A4 反射配置测试噪音裁剪 → B1 Google 裸 HTTP → B2/B3/B4 逐步替换 OpenAI/Anthropic SDK。

## 2. 仍需遵守的范围裁决

- **R1**：pi 已删除的面，不为旧参照物补功能；删除项须给 pi 删除提交或新锚点缺席证据后才出分母。
- **R2**：Provider 只覆盖已批准的主流范围（26 个内置）；其余长尾 provider 仍排除。
- **R5**：codemode 能力版已按 B161/B177 落地（仍不进对齐分母；切锚变化做 C 类能力回归，进入共享消费链则按消费方层重判）；durable、chord、pico3、micro 等面外子系统不做对齐、不进分母；新锚点 telemetry 的 links/propagation、TelemetryStore、renderTrace 同属面外。共享主流行为不能随 R5 跳过。
- **P13-A1（2026-11-30，当前锚点 `31f506b8b`）**：`apps/p4` 并入 R5，不对齐、不进分母。证据：锚点 `a00a5048d` 的 `apps/` 只有 `p2`、`p2-mac`、`p3`；当前锚点新增 `apps/p4`（121 文件，包名 `@earendil-works/p4`，私有 bin `p4`），由 `614cf8d33` 从 p3 逐字复制、`6015d6bc4` 改名为 p4，`package.json` 依赖 `@earendil-works/pi-durable`，`packages/` 内无任何消费者。已写入 `map/ANCHOR.md` §范围口径。
- **P13-A2（2026-11-30，当前锚点 `31f506b8b`）**：安装遥测按 R1 删除面处理。pi 在 `484da3a86` 删除 `/api/report-install`、`enableInstallTelemetry` 与 `PI_TELEMETRY`，`client-identity.ts` 的 `getClientIdentity()` 不再接收 settings，归因恒发 `PI_ATTRIBUTION`；pi-java 随之删除 `InstallTelemetry` 门与 `enableInstallTelemetry` 设置项，归因恒发。B253 裁决⑤“安装 ping 不移植”不变；`enableAnalytics`/`trackingId` pi 仍保留，pi-java 不动。实施走独立包（设计稿先审）。
- **P13-A3（2026-11-30，当前锚点 `31f506b8b`）**：R2 的 26 个内置 Provider 范围不变。证据：两端 `packages/ai/src/providers/` 文件集合完全一致（无增删），仅 `compat-schema`、`github-copilot`、`model-schema`、`openrouter-api`、`radius-config`、`radius` 6 个文件改动；`models.generated.ts`、`catalog-generator/`、`providers/data/` 与 `ant-ling`／`together`／`groq`／`mistral` 均零改动，源码中无 `bailing` 字样——模型清单差异属运行时 models.dev 目录刷新，是数据而非范围。Radius 新增的 `decision`／`images` 模型种类不扩 provider 面。
- **P13-A4（2026-11-30，当前锚点 `31f506b8b`）**：新增面计分口径——**入分母**：MCP `2026-07-28` 修订（`server/discover`、`subscriptions/listen`、`Mcp-Method`／`Mcp-Name`／`Mcp-Param-*` 头、配置 `protocol`、`connectTimeoutMs`）、`--agent-dir`、OSC 7577（`program-resume.ts`）、settings `notices.*` 拆分（含 `showCacheMissNotices` 迁移）；**出分母**：`pi-decision`（沿用 map/02 #94 分类器 API／适配器 R5）、`pi-image` 及 `ImagesOptions.aspectRatio/size`、`Usage.imageOutput`／`cost.imageOutput`（沿用 #92/#94“新增图片能力不扩主流分母”）。`json-request.ts`／`sse.ts` 属内部抽取，不新增单位；`openai-completions-reasoning.ts` 归入既有 `github-copilot` 单元。单位与权重在 B7／B4／B5 重测时定稿，单个协议修订不得压过既有主单位。**B307（2026-12-01）已把这些出分母能力落地**：`ImagesOptions`＋OpenRouter `image_config`／OpenAI `size`、`Usage.imageOutput`／`PricingInfo.imageOutputPrice`／计费拆分、`PiImageApi`＋`Protocol.PI_IMAGE`＋`models.json` 图片可配置；读数仍 `1,397/1,397＝100%`（不进分子分母）。**B308（2026-12-01）补齐 Radius 图片目录**：`/v1/config#images` 解析（`IMAGE_OUTPUT`／`IMAGE_INPUT`＋`imageOutput` 价）、`RadiusProvider.getImageModels()`／`ImageApi`（`PiImageApi`）、store wire 增 `output` 与 `imageOutput` 以支持图片模型持久化往返；读数仍 `1,397/1,397＝100%`。
- **P14-A1（候选锚点 `fa1dfe547`，用户裁决）**：Google AI Ultra provider 与 `google-interactions` API 纳入 R2，按 L1 主流 Provider 对齐；旧锚点 `31f506b8b` 的 P13-A3 仍为现行口径，G6 切锚后才更新 R2 与 `docs/map/02`。证据与裁决见 `docs/35` §14 A06。
- **模型可见面**：模型能读到的提示、工具声明、参数、结果和错误文本，优先逐字对齐。
- **Anthropic SDK 3.15.0 线格约束（2026-12-02，分支 `upgrade/anthropic-java-3.15.0`）**：stable 参数族不再建模 `temperature` 与 system 消息里的 `tool_addition`／`tool_removal` 块；保持 pi 行为靠 `AnthropicRequestBuilder` 的 raw body property、`AnthropicConversationWire.Row.toParam()` 的整条 `MessageParam` 原始 JSON 回读，以及 `AnthropicMessagesApi` 直写 `x-api-key`（3.15 的 `apiKey(...)` 改发 Bearer）。这些是线格承载点，不是功能缺口；改动时必须回归 `SdkJsonEscapeHatchTest`、`AnthropicToolChangesWireTest`、`AnthropicCacheControlWireTest`、`AnthropicEffortMarkerWireTest`、`AnthropicThreadFingerprintTest`、`AnthropicAuthKindTest` 与 `AnthropicFederationTest`。SDK 类型缺失不等于模型能力缺失；上层模块不变，各层读数不变。B309 已评估 beta 类型族整族重锚，结论为**维持现状**，评估记录见 `docs/31-b309-anthropic-beta-type-family-reanchor-design.md`。
- **MCP 持续约束**（B185 SpotBugs 排除、B205 适配层位置、B208 参数序、B219 排序）与跨层转出清单见 `docs/map/07-mcp.md`；改动对应代码时必须回归。
- **D 窄差总账**：123 条已裁决窄差按层见各层 `docs/map/` 的 D 节（L1 AI/协议 25、L6 评测 8＋产物 8、L8 examples 18、L5 4、L7 TUI 59，含 D323／D324／D325／D326／D327；D316 随 B297 关闭、D325 新增；B298 关闭 S2 图像协议残差、D326 新增，L7 总数不变；B306 关闭 OSC 7577 计分缺口，Java 无法删除进程环境变量登记 D327；S28 的 D-W8-3 随 B294 关闭，原 W8 草稿标签不另改总数口径），本表不复写。

## 3. 维护规则

1. 本文只留当前结论，不追加批次实施过程。
2. 新缺口先给新锚点源码证据，再登记 B；新差异无法消除时登记 D。
3. 条目关闭后从开放表移除，历史由 git 保存，编号不复用。
4. 每层重测后同步更新对应地图；全部层完成前不发布新全仓百分比。
5. 每个实施工作包仍需独立设计稿和用户审核。
6. 批次设计稿闭环后结论回写本文与 `docs/map/`，稿件删除；例外保留 `docs/08`、`docs/09`。
