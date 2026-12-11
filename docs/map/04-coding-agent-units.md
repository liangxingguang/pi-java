# 04 CLI 宿主 / 产品层（pi-java-coding-agent）

> 【背景摘要】本图是 coding-agent（CLI 宿主 / 产品层）的全量加权盘点：CLI 参数、子命令、slash 命令、扩展系统、settings 键、会话管理、包管理器等逐单元判定与证据。开放缺口的权威台账是 [`../04-open-items-register.md`](../04-open-items-register.md)。
> **当前锚点 `31f506b8b`**：读数 **`462/462＝100%`**（B305 四项收口，见 [`../04` §1.5](../04-open-items-register.md)）；旧锚点 `a00a5048d` 为 458/458。

## 基准与口径

- 范围：`D:\workplaceForai\pi-java\pi-java-coding-agent` ↔ `D:\workplaceForai\pi\packages\coding-agent`。
- 基准：pi @ `ea448f454`（2026-10-11，v1.1.0-22，历史基线）；**当前 PI_PIN = `31f506b8b`**（P13，2026-11-30；`56cae7823`／`a00a5048d` 为历史锚点）；pi-java @ `edc8749d`（2026-10-11，main，旧读数）→ L5 关闭时 `e00fc5e7`（2026-11-05，main）。
- 判定三档：**对齐**（两侧都有且行为相同）/ **缺失**（pi 有、pi-java 无）/ **存疑**（形状存在但语义/可达性有差，或台账未结）。
- 所有证据为 `file:line`；pi 侧路径省略 `D:\workplaceForai\pi\packages\coding-agent\` 前缀，java 侧省略 `D:\workplaceForai\pi-java\pi-java-coding-agent\src\main\java\com\pijava\coding\agent\` 前缀（跨模块证据会写明模块）。
- **权重口径**：权重 = 用户可观察影响 × 频率，不含排期优先级。`3`＝每轮主路；`2`＝每次会话或常用；`1`＝低频/内部；`0`＝非目标。完成系数：对齐 1、存疑 0.5、缺失 0。旧基线最终量化快照见 docs/05，新分母待全层重测。
- **R5 可达性**：只算 `bin pi` 主流可达的；`coding-agent/src/experimental/**` 一律权重 0。
- **R1 作废**：`src/experimental/micro/**` 与 `src/experimental/mini/**` 已被 pi 删除（`7fd478a2e`）⇒ 相关单元权重 0、移出分母。
- **MCP 面整体移出本图**：MCP 注册表 / `pi mcp` CLI / MCP 工具·渲染器接线（含 B161/B162/B203/B214/B218/B221）由 [`07-mcp.md`](07-mcp.md) 覆盖；本图保留单元编号与判定，证据列只给指针，不展开。

---
## 规模

| 模块 | pi 包 | pi LOC | java LOC | 比例 |
|---|---|---:|---:|---:|
| **产品层合计（src/main）** | `packages/coding-agent/src`（64 文件在两锚点间改动，其中 61 个 `.ts`） | **86,152** | **14,886**（非 MCP **11,931**） | **17.3%**（非 MCP 13.9%） |
| ├ 扩展系统 | `core/extensions` **5,005** + `src/extensions` **7,456** | 12,461 | 1,529（`extension/` 非 MCP 717 + agent-core `hook/` 812） | 12.3% |
| ├ 包管理器 | `package-manager.ts` 2,760 + `package-manager-cli.ts` 1,141 + `pi-manifest.ts` 35 + `utils/tools-manager.ts` 400 | 4,336 | 496 | 11.4% |
| ├ 主题系统 | `modes/interactive/theme/*`（2,261 `.ts` + 156 JSON） | 2,417 | 113（在 **pi-java-tui**：`PiTheme.java`） | 4.7% |
| ├ 会话管理 | `core/session-manager.ts` | 2,013 | 773（`SessionPersistence` 256 + `PersistentSessionRepositories` 399 + `core/session/` 118） | 38.4% |
| ├ 资源发现 | `skills.ts` 514 + `prompt-templates.ts` 320 + `resource-loader.ts` 1,287 | 2,121 | 896（`skill/` 613 + `prompt/` 283；`ContextFileDiscovery` 已移至 agent-core） | 42.2% |
| ├ RPC | `modes/rpc/*` | 1,797 | 1,331 | 74.1% |
| ├ CLI/TUI 交互 | `modes/interactive/*` 21,895 + `cli/*` 1,959 + `utils/*` 3,770 | 27,624 | ~2,800（`mode/` 450 + `modes/` 285 + `cli/` 607 + `subcommand/` 非 MCP 587 + `core/slash/` 747 + 顶层 126） | ~10.1% |
| ├ **MCP 面（→ map/07）** | `extensions/mcp` 4,240 + `core/mcp-servers.ts` 346 + 新包 `packages/mcp` 3,244 | 7,830 | 13,808（**pi-java-mcp** 主源 10,853 ＋ 本模块 `extension/mcp` 1,762 ＋ `subcommand/Mcp*`·`BrowserLauncher` 1,193） | 见 map/07 |
| ├ **codemode / tool-search / virtual-models / nested-tool-calls（R5 面外增量不进图，存量单元保留）** | `extensions/codemode` 1,360 + 新包 `packages/codemode` 2,597 + `extensions/tool-search` 265 + `core/virtual-models.ts` 238 + `core/nested-tool-calls.ts` 263 | 4,723 | **0** | **0%** |
| └ **可执行验收规格 examples/**（→ L8） | 新锚点 `examples/`（102 个 `.ts`，16,033 行；L8 分母 **88**＝102−8 外部运行时−1 R5−5 范围面主动） | 16,033 | **0** | **0%** |
| 测试 | `test/` | 71,535 | 12,413 | 17.4% |
| **（作废，R1）** `experimental/{micro,mini}/` | 已删除 | **0** | — | — |

> java 侧 14,886 行按包：`core` 6,399（含 `core/slash/` 747、`core/session/` 118）/ `rpc` 1,331 / `extension` 2,479（其中 MCP 1,762）/ `skill` 613 / `cli` 607 / `subcommand` 1,780（其中 MCP·Browser 1,193）/ `export` 489 / `mode` 450 / `prompt` 283 / `modes` 285 / `spi` 44 / 顶层 126。
> pi 侧 `core` 35,393；`modes` 23,938；`extensions` 7,456；`utils` 3,770；`cli` 1,959；`experimental` 9,950（**权 0**）；根 `.ts` 3,686。
> **`interactive-mode.ts` 7,109 行**。
> **扩展系统的 812 行在 `pi-java-agent-core/src/main/java/com/pijava/agent/hook/`**，不在本模块 —— 且**没有桥接到 `PiExtension`**（见 §扩展系统）。
> ⚠️ LOC 比只能作「大致铺满」的粗指标（Java record/javadoc/显式类型比 TS 冗长）；判完成度一律看正文判定列。MCP 面 java LOC 大于 pi 不代表「超额对齐」。

---

## A. CLI 参数对齐

逐条数：pi `src/cli/args.ts`（479 行）共 **41 个 flag** + `--` + `@files` + 扩展注册 flag。新增 **`--no-mcp`**（`:191`）属 MCP 面，见 `map/07`，**不计入本图 43 个能力单元**。本图计 **40 个主流 flag + `--` + `@files` + 扩展注册 flag = 43 单元**。
java `cli/ArgsParser.java` 共 **43 个 `@Option`**，其中 **4 个 java 独有**（`--base-url:36`、`--port:63`、`--debug:144`、`--trace-payloads:147`）。

| # | 参数/子命令 | pi 行 | java 有 | 权重 | 判定 | 证据 |
|---|---|---|---|---|---|---|
| 1 | `--help`/`-h` | `args.ts:92` | ✅ `ArgsParser.java:54` | 2 | 对齐 | `Main.java:57` exit 0 |
| 2 | `--version`/`-v` | `args.ts:94` | ✅ `ArgsParser.java:57` | 1 | 对齐 | `Main.java:61` |
| 3 | `--mode` | `args.ts:96` | ✅ `ArgsParser.java:60` | 2 | 对齐 | java 多 `web`（`Args.java:26`） |
| 4 | `--continue`/`-c` | `args.ts:111` | ✅ `ArgsParser.java:48` | 2 | 对齐 | `SessionPersistence.java:169` |
| 5 | `--resume`/`-r` | `args.ts:113` | ✅ `ArgsParser.java:51` | 2 | **对齐** | **批 14（2026-10-23，docs/25）**：选择器全链——`SessionSelectorProvider` SPI（裁决①）＋tui `SessionSelectorComponent`（pi 1,045 行域）＋`SessionSelectorRunner` 启动壳；取消 ⇒ `No session selected` exit 0；SPI 缺席报 D70 干净错误 |
| 6 | `--provider` | `args.ts:115` | ✅ `ArgsParser.java:27` | 2 | 对齐 | |
| 7 | `--model` | `args.ts:117` | ✅ `ArgsParser.java:30`；L5 起解析走 `ai/model/CliModelResolution`＋`core/CliModelWiring` | **3** | **对齐** | 均支持 `provider/id` 与 `:thinking`。**L5 W6（2026-11-05，docs/25 §7，B277d）**：`resolveCliModel` 逐字（未知 provider／歧义 authHint 三臂／not-found／自定义 id 五类文案）；初始模型三级优先（fork 携带＞scope 首条＞CLI）；显式 `--model` 失败抛 `SessionResolutionExit`（`Error: <msg>` exit 1），settings `defaultModel` 失败仍回落可用模型；**行为变化**：裸未知 id 报错（不再兜底默认 provider 的自定义模型）、歧义不再目录序兜底；Java 独有便利臂与运行时注册 provider 的两条形态登 **D227** |
| 8 | `--api-key` | `args.ts:119` | ✅ `ArgsParser.java:33` | 2 | 对齐 | |
| 9 | `--system-prompt` | `args.ts:121` | ✅ `ArgsParser.java:39` | 1 | 对齐 | |
| 10 | `--append-system-prompt` | `args.ts:123` | ✅ `ArgsParser.java:42` | 1 | 对齐 | 均 repeatable |
| 11 | `--name`/`-n` | `args.ts:126` | ✅ `ArgsParser.java:66` | 1 | 对齐 | `AgentSession.java:529` |
| 12 | `--no-session` | `args.ts:132` | ✅ `ArgsParser.java:69` | 1 | **对齐** | **批 14（docs/25 T14）**：web 臂 `--no-session` 赢（裁决⑤，**B54 销号**）——`resolvePersistentWeb` ephemeral 早退，`WebNoSessionTest` 钉无持久仓写入 |
| 13 | `--session` | `args.ts:134` | ✅ `ArgsParser.java:72` | 2 | **对齐** | **批 14（docs/25 T6/T7）**：pi `main.ts:391-413` 逐字——⓪ 路径快道→①② local（B53 阶梯）直开→③ global 提示 `Session found in different project`＋`promptConfirm` fork（EOF/n ⇒ `Aborted.` exit 0）；not_found 文案逐字＋`SessionResolutionExit` 干净错误面（裁决②） |
| 14 | `--session-id` | `args.ts:136` | ✅ `ArgsParser.java:75` | 2 | **对齐** | **批 14（docs/25 T6/T8）**：pi `main.ts:436-448` 逐字——只项目内精确（`findLocalById` header-only）；缺 ⇒ `Warning: No project session found with id ...`＋`createWithId` 带 id 新建（修丢 id 现状） |
| 15 | `--fork` | `args.ts:138` | ✅ `ArgsParser.java:78` | 1 | **对齐** | **批 14（docs/25 T6/T9）**：pi `main.ts:368-390` 逐字——`--session-id` 目标查重（`Session already exists with id` exit 1）＋`forkFrom {id}`；`validateForkFlags` 互斥诊断 |
| 16 | `--session-dir` | `args.ts:140` | ✅ `ArgsParser.java:81` | 1 | 对齐 | `AgentSession.java:131/164/180` |
| 17 | `--models` | `args.ts:142` | ✅ `ArgsParser.java:84`；L5 起歧义诊断走 `ModelScopeDiagnostic.AMBIGUOUS` | 2 | **对齐** | **批 14（docs/25 T17）核销**：消费链早已通（账面滞后）——`AgentSession.java:374` `ModelScoping.resolve` 吃 `args.models()` → `:677 setScopedModels` → `PiTuiApp.java:665` Ctrl+P 轮转＋`:423-428` 初始模型（pi `main.ts:499-535` 对位）。**L5 W6（2026-11-05，docs/25 §7）**：scope 歧义不再落 `no-match`——按 pi `resolveModelScopeFromModels` 把**全部候选**入 scope 并产一条逐字 warning `Pattern "<p>" matches several providers: <排序列>. Use provider/id to choose one.`；空 pattern 改 not-found |
| 18 | `--no-tools`/`-nt` | `args.ts:147` | ✅ `ArgsParser.java:93` | 1 | 对齐 | `-nt` 由 `:258` 展开；**批 1 补注**（B236/docs/11）：注册面语义对齐——空 allowlist ⇒ 注册面空（pi `noTools:"all"` ⇒ `getAllTools()==[]`，`DefaultToolsSelectionTest.noToolsEmptiesTheRegistry`） |
| 19 | `--no-builtin-tools`/`-nbt` | `args.ts:149` | ✅ `ArgsParser.java:96` | 1 | 对齐 | **批 1 补注**（B236/docs/11）：注册面保留八件、激活面空（pi `noTools:"builtin"` 语义；扩展工具默认激活臂 java 无扩展面，免登） |
| 20 | `--tools`/`-t` | `args.ts:151` | ✅ `ArgsParser.java:87` | 2 | **对齐** | **批 1（2026-10-18，B236/docs/11）**：`*` 通配（`ToolNameMatcher`，mcp-servers.ts:11-42 对位）、`+name`/`-name` 修饰符（`ToolSelection`，settings-manager.ts:83-137＋sdk.ts:280-294 对位）、`mcp__` 保留策略（裁决③）、解析期 `getToolListError` 逐字校验；窄差 D1：诊断前缀恒 `--tools`（picocli 不暴露实敲别名） |
| 21 | `--exclude-tools`/`-xt` | `args.ts:162` | ✅ `ArgsParser.java:90` | 1 | **对齐** | **批 1（2026-10-18，B236/docs/11）**：`*` 通配 denylist（同一 `ToolNameMatcher`），注册面剔除（`_isAllowedTool` 对位 `Resolved.isAllowed`），excluded 优先于 allowlisted |
| 22 | `--thinking` | `args.ts:167` | ✅ `ArgsParser.java:45` | 2 | 对齐 | 两侧都是 7 档 `off..max`（`ThinkingLevels.java:33`） |
| 23 | `--print`/`-p` | `args.ts:177` | ✅ `ArgsParser.java:126`；L5 起含长度截断收尾 | **3** | **对齐** | pi 吞下紧随的非 `@`/`-` 参数（`:179-181`）。**L5 W10（2026-11-05，docs/25 §11，B281）**：末条 assistant `stopReason=LENGTH` ⇒ stderr 逐字 `Response was truncated: the model reached its output token limit.` ＋退出码 1（aborted/error 不误报）；`PrintModeTruncationTest` |
| 24 | `--export` | `args.ts:184` | ✅ `ArgsParser.java:129` | 1 | **对齐** | **批 14（docs/25 T13）**：第二位置参数＝输出路径（`Main.java` `parsed.messages().getFirst()`）；文案逐字 `Exported to: <path>`／`Error: <msg>` exit 1；窄差 D77（默认名 `pi-java-session-*` 品牌族） |
| 25 | `--extension`/`-e` | `args.ts:186` | ✅ `ArgsParser.java:99` | 2 | **对齐** | **批 14（docs/25 T15）**：`AgentSession.loadExtensions` 显式 JAR 恒加载（`-ne` 旁路，pi `resource-loader.ts:578/690` 对位）；`-ne` 裸早退不变；窄差 D78（不收 `builtin:<name>`） |
| 26 | `--no-extensions` | `args.ts:189` | ✅ `ArgsParser.java:102` | 1 | 对齐 | `AgentSession.java:1142` |
| 27 | `--skill` | `args.ts:193` | ✅ `ArgsParser.java:105` | 1 | 对齐 | `SkillDiscovery.java:36` |
| 28 | `--prompt-template` | `args.ts:196` | ✅ `ArgsParser.java:111` | 1 | 对齐 | `PromptTemplates.java:47` |
| 29 | `--theme` | `args.ts:199` | ✅ `ArgsParser.java:117`＋`SessionSetup.cliThemePaths`（批 21） | 1 | **对齐** | **批 21（docs/32 T9）**：pi 语义——值是**路径来源**（本地路径对 cwd 解析，main.ts:555-556 对位）进主题发现（CLI 车道先于 resolve 车道）；删 .tcss 选型误用（裁决⑦）；帮助文案逐字 |
| 30 | `--use-theme` | `args.ts:202` | ✅ `ArgsParser.java:126` | 1 | **对齐** | **批 14（docs/25 T16）**：flag＋缺值/`-` 起头两诊断（`--use-theme requires a theme name` 逐字）＋消费 `PiTuiLauncher.themeFrom`（优先于 `--theme`）＋`-r` 选择器 SPI `useThemeOverride`（pi `main.ts:681-683` 对位） |
| 31 | `--no-skills`/`-ns` | `args.ts:210` | ✅ `ArgsParser.java:108` | 1 | 对齐 | |
| 32 | `--no-prompt-templates`/`-np` | `args.ts:212` | ✅ `ArgsParser.java:114` | 1 | 对齐 | |
| 33 | `--no-themes` | `args.ts:214` | ✅ `ArgsParser.java:120` | 1 | 对齐 | |
| 34 | `--no-context-files`/`-nc` | `args.ts:216` | ✅ `ArgsParser.java:123` | 2 | 对齐 | 消费者 `AgentSession.java:423-425`（`discover` 由此门控） |
| 35 | `--list-models` | `args.ts:218` | ✅ `ArgsParser.java:132` | 1 | 对齐 | 均可选搜索词（`cli/list-models.ts:29`） |
| 36 | `--tui-mode` | `args.ts:225` | ✅ `ArgsParser.java:138` | 1 | 对齐 | 默认均为 fullscreen |
| 37 | `--verbose` | `args.ts:239` | ✅ `ArgsParser.java:141` | 1 | 对齐 | |
| 38 | `--approve`/`-a` | `args.ts:241` | ✅ `ArgsParser.java:150` | 2 | 对齐 | |
| 39 | `--no-approve`/`-na` | `args.ts:243` | ✅ `ArgsParser.java:153` | 1 | 对齐 | |
| 40 | `--offline` | `args.ts:245` | ✅ `ArgsParser.java:135` | 1 | **对齐** | **批 14（docs/25 裁决④）**：java 启动网络操作全集＝模型目录刷新，已被 `ModelCatalogRefresh.java:77` 门控；pi 其余 `PI_OFFLINE` 消费点在 java 无对应子系统（version-check/self-update/install-telemetry/package-update-check 均不存在）——按「pi 零消费⇒声明面即全量」同族口径（批 12 裁决③）；触发条件入 docs/04 §4 |
| 41 | `--`（选项终止） | `args.ts:83-90` | ✅ `ArgsParser.java:168-176` | 1 | **对齐** | **批 14（docs/25 T12）**：首个 `--` 预分流——后段 `@x` ⇒ fileArgs、其余 ⇒ messages（含 `-`/`--` 起头）；修 `-- -foo` 误判 `Unknown option`；夹具×3 |
| 42 | `@files` 位置参数 | `args.ts:248`（另 `:85-86`） | ✅ `ArgsParser.java:204-205` | 2 | 对齐 | 两侧都剥离 `@` 前缀进 `fileArgs` |
| 43 | 扩展注册的 CLI flag | `args.ts:250-259` + `registerFlag`/`getFlag`（`extensions/types.ts:1664/1680`） | ✅ `extension/ExtensionFlag*.java`＋`Main.java:71` | 1 | **对齐** | **批 16（docs/27 T1）**：registerFlag/getFlag（所有权门＋default set-if-absent）＋`ExtensionFlagBinder`（三态配对＋boolean 恒 true/string 无值诊断/未注册汇总逐字）＋`startupDiagnostics` 落点＋`--help` Extension CLI Flags 段（轻量装载、无 flag 整段消失） |

**汇总（L5 重测后）：对齐 43 / 缺失 0 / 存疑 0 / 合计 43 = 100%**；**Σ权重 62 / Σ(w×c) 62.0 / 加权 100%（第十个满分域）**
> **L5（2026-11-05，docs/25 W6）**：A-7 `--model`／A-17 `--models` 曾因模型引用新策略判存疑，W6 落地后**维持对齐**（证据补到新锚点口径，含两处行为变化与 D227）。Σ 权重与判定不变：62.0/62。
> 批 14（2026-10-23，docs/25）：**11 行翻动**——A-5/A-12/A-13/A-14/A-15/A-24/A-30/A-40/A-41 存疑⇒对齐、A-17/A-25 缺失⇒对齐（A-17 核销）；A-29 重排批 20、A-43 重排批 15（判定不动，证据改注）。Σ 50.0→**60.5/62 ≈ 97.6%**。
> 批 16（2026-10-23，docs/27）：A-43 缺失→**对齐**（T1 扩展 flag 面全链＋--help 段）。Σ 60.5→**61.5/62 ≈ 99.2%**（余 A-29〔批 20〕）。
> 批 21（2026-10-25，docs/32）：A-29 存疑→**对齐**（T9：`--theme` 重裁纯路径来源＋CLI 车道进主题发现；.tcss 选型删除）。Σ 61.5→**62.0/62 = 100%**。
> pi 新增 `--no-mcp`（`args.ts:191` → `disabledBuiltinExtensions:["mcp"]`，`main.ts:787`）属 MCP 面，判定归 map/07。
> 本锚点改判：`--tools`（A-20）/ `--exclude-tools`（A-21）对齐 → **存疑**（pi 现收 pattern `*`；`--tools` 另收 `+name`/`-name`/`mcp__`，java 仅裸名切分）。
> 批 1（2026-10-18，B236/docs/11）：A-20/A-21 存疑 → **对齐**（三层语义全落，窄差 D1 登记）。

### B. 子命令对齐

pi `main.ts:617`（`mcp`）＋ `handlePackageCommand`/`handleConfigCommand`/`runAuthCommand` 共 **8 个**；java `SubcommandHandler.java:11-12` 同为 8 个。

| # | 子命令 | pi 有 | java 有 | 权重 | 判定 | 证据 |
|---|---|---|---|---|---|---|
| 1 | `install <source> [-l]` | ✅ | ✅ `PackageCommand.java`（pkg 面） | 2 | **对齐** | **批 19（2026-10-24，docs/30 T4）**：npm/git/local 三源分派逐字＋写回链；http(s) URL 按 git 源解析（旧 JAR 下载臂删，裁决④） |
| 2 | `remove <source> [-l]` | ✅ | ✅ `PackageCommand.java` | 2 | **对齐** | **批 19**：npm 目录删除（D113）／git removeGit／local 无 fs 动作；`No matching package found for` 逐字 |
| 3 | `uninstall <source>`（别名） | ✅ | ✅ `SubcommandHandler.java:41` | 1 | 对齐 | |
| 4 | `update [source\|self\|pi]` | ✅ `package-manager-cli.ts:449/458` | ✅ `PackageCommand.java` | 2 | **对齐** | **批 19**：`--extensions`（update 机制）＋`--models`（15s 短路臂）落地；self 恒不可用臂＋exit 1。**批 22（docs/33 T2，裁决①）终裁**：java 无 npm/managed 分发形态 ⇒ 恒不可用臂＝pi 未知形态臂终局（D115 保留） |
| 5 | `list` | ✅ `package-manager-cli.ts:996` | ✅ `PackageCommand.java` | 2 | **对齐** | **批 19**：user/project 分组＋`(filtered)` 对象形标记＋installedPath 两行式逐字 |
| 6 | `config [-l]` | ✅ `package-manager-cli.ts:813`（**TUI**） | ✅ `ConfigCommand.java`＋tui `ConfigSelectorComponent` | 2 | **对齐** | **批 19（T5+T6，裁决①全做）**：TUI 本体（双份 resolve／Tab 切域／三态覆写／搜索）＋`enable\|disable` 便利臂改 pi pattern 代数 |
| 7 | `auth <cmd>` | ✅ check / print-api-key / print-bearer-token（`auth-command.ts:52-60`） | ✅ `AuthCommand.java:42-47` | 2 | 对齐 | java 是**超集**：多 `oauth-login`、`profile set/unset/list/set-key`。**L5 W6（2026-11-05，docs/25 §7.3 第 7 项）复核**：pi `credential-print.ts` 用 `resolveModelReference` 按模型限定 provider；java 的 auth 是 `<provider>` 位置参数、credential 面不经过模型解析 ⇒ 无对位形态，不构成缺口，判定维持对齐。**L5 W1（2026-11-23，docs/19）**：新增 `auth login/logout <provider>`（`AuthLoginCommand`/`AuthLogoutCommand`/`AuthTerminal`/`RadiusMcpPlan`＋`AuthCommand` 分派；伙伴 Provider 排序；结构化 AuthUrl 消费＋`cli/WebUrl` 清洗；logout 四臂）；`AuthCommandsTest`/`RadiusMcpPlanTest` |
| 8 | `mcp` | ✅ `main.ts:617`（`extensions/mcp/cli.ts` 599 行） | ✅ `SubcommandHandler.java:44-47` | 2 | 对齐 | java 有 `pi mcp`（`subcommand/Mcp*`，1,193 行）；**子命令逐项判定与明细整体见 `map/07-mcp.md`，本图不展开** |

**汇总（L5 重测后）：对齐 8 / 缺失 0 / 存疑 0 / 合计 8 = 100%**；**Σ权重 15 / Σ(w×c) 15.0 / 加权 100%（第十二个满分域）**
> **L5（2026-11-05，docs/25 W4/W6）**：#4 `update` 复核维持对齐（W4 `selfUpdateCommand` 落地后真执行配置命令）；#7 `auth` 因模型引用新策略曾判存疑，W6 复核确认 java 无对位形态 ⇒ 维持对齐（证据补注）。Σ 权重 15.0/15 不变。
> 批 22（2026-10-25，docs/33）：#4 `update` 存疑⇒对齐（+1.0，自更新终裁裁决①，同 E6-10 一件两表投射）。Σ 14.0→**15.0/15 = 100%**。

---

## C. Slash 命令对齐

pi `core/slash-commands.ts:18-43` 共 **24 条**（两锚点间零变动，`/bug` 保留）；java `CommandRegistry.withBuiltins()` 注册 **26 条**（批 15 后 pi 24 条全覆盖＋独有 2 条）。
java 独有 **2 条**（`/help`、`/create-skill`，`MiscCommands.java:34`、`SkillsCommands.java:30`），不计入 pi 侧单元。
pi 另有 **`/skill:name` 命令族**（`enableSkillCommands` 默认 true，`interactive-mode.ts:805-815`）—— 单列（下表 #25，批 2 已对齐：注册面＝补全目录＋提交透传，非真命令）。

| # | 命令 | pi 行 | java 有 | 权重 | 判定 | 证据 |
|---|---|---|---|---|---|---|
| 1 | `/settings` | `:20` | ✅ `SettingsCommands.java`＋tui `screen/settings/` | 2 | **对齐** | **批 31（2026-10-30，docs/43 T1–T3）**：完整 32 项、搜索/环绕/10 行窗口、warnings/theme/model-thinking 子菜单、三态 quietStartup 与嵌套 record 写回；独立终端消费面/鼠标不扩 scope，登记 D177/D178。**L5 W2/W9（2026-11-23，docs/19）**：`cacheWarming` 默认 `idle`（`SettingsNetworkAccessors`）；选择器搜索框 Left/Right/Home/End 只移光标不重过滤（tui `SelectList`）；`SelectListTest`/`DeclaredSettingsAccessorsTest` |
| 2 | `/model` | `:21` | ✅ `ModelCommands.java`＋`core/ModelExactMatch.java` | 2 | **对齐** | **批 15（2026-10-23，docs/26 T9）**：直设臂——`findExactModelReferenceMatch` 逐字（全形/拆形/裸 id 唯一，歧义⇒null）、候选集 scoped 优先（未命中收口选择器）、无 scope 未命中 15s 刷新回落后再找、命中 `setModel`＋`Model: <id>`＋auth 警告时机；窄差 D86（裸选择器无搜索词预选） |
| 3 | `/tree` | `:22` | ⚠️ `SessionCommands.java:61` | 1 | **对齐** | 批 8（docs/18）：marker 拆分＋原地导航＋摘要三选流；**批 9（docs/19）**：选择器本体＝entry 树落地（`TreeSelectorOverlay`＋`TreeListModel`＋`TreeListRenderer`，map/05 S12/S13 对齐，D37/D40 销号，窄差 D43–D46/D48） |
| 4 | `/thinking` | `:23` | ✅ `ThinkingCommands.java`＋tui `ThinkingLevelScreen.java` | 2 | **对齐** | **批 15（2026-10-23，docs/26 T8）**：空参⇒选择器 marker（裁决⑥ SelectList 简版——当前级预选/Enter 即设/Esc，persist 第二键与 DEFAULT 标记属 S8 域登 D84）；有参⇒大小写不敏感精确匹配 `getAvailableThinkingLevels`（七值全集/目录映射过滤逐字），未中逐字错文、中⇒直设＋`Thinking level: <level>` |
| 5 | `/scoped-models` | `:24` | ✅ `ScopedModelController.java`＋tui `ScopedModelsScreen.java` | 1 | **对齐** | **批 31（docs/43 T4/T5）**：搜索、单项/全选/清空/provider 切换、排序、不可用项；`All` 与显式空表分流，修改只动会话 scope，Ctrl+S 才持久化；15 秒刷新与代次取消，登记 D181。**L5 W9（2026-11-23，docs/19）**：搜索框光标键只移光标、fuzzy 首项即最佳匹配（`SelectList`）；`SelectListTest` |
| 6 | `/export` | `:25` | ✅ `MiscCommands.java`（`pathCommandArgument`）＋`export/HtmlSystemMessages`（L5 W8） | 2 | **对齐** | **批 15（2026-10-23，docs/26 T10）**：引号解析逐字（配对取内/无配对⇒缺省/空白截断）；`.jsonl` 尾⇒JSONL、其余（含无参）⇒HTML——无参 `session-<ISO :.→->.html` 落 cwd；状态/失败文案逐字。**L5 W8（2026-11-05，docs/25 §9，B277f）**：导出 HTML 的系统消息两条臂（首条 system 条目渲染＋后续更新合并）、迭代式祖先回溯（20,000 条线性会话不再栈溢出，pi #11225）、read 工具行区间、CJK 强调放宽（**D225**）；OSC 8 超链接转 `<a>` 不移植（Java 导出无 ANSI/OSC 层，窄差 **D275**）；`HtmlExportSystemMessagesTest`／`HtmlExportDeepChainTest`／`HtmlExportCjkTest` |
| 7 | `/import` | `:26` | ✅ `MiscCommands.java:61` | 1 | 对齐 | |
| 8 | `/share` | `:27` | ✅ `SessionShareService.java`＋`RadiusArtifactUploader.java`＋`GhCli.java`＋tui `ShareFlow.java`；L5 起接 `sessionShareDestination` | 1 | **对齐** | **批 31（docs/43 T10）**：当前分支含 `pi.share` 序列化；有 Radius token 走 `/v1/artifacts`，一旦尝试所有结局均不 fallback；无 token 才经 `gh auth status`→HTML→私有 gist，返回 viewer＋gist URL；loader/Esc 取消/临时目录清理，状态码回落登 D180。**L5 W4（2026-11-05，docs/25 §5.2，B277b）**：`/share` 目的地三臂门——`gist` 跳 Radius／`radius` 未认证逐字报错**不回落**（`Radius authentication is not configured. Run '/login radius' first.`）／`auto` 保持旧行为；`SessionShareServiceTest` +3 项 |
| 9 | `/bug` | `:28` | ✅ `core/bugreport/`＋`core/crash/`＋tui `BugReportFlow.java` | 1 | **对齐** | **批 15（2026-10-23，docs/26 T1–T7，B79 销号）**：全链——三屏流＋脱敏＋metadata/diagnostics＋摘要缝＋multipart 上传＋ZIP＋会话尾记录＋crash-log；**批 31 D85 销号**：有 Radius token 带 Bearer、无 token 匿名、刷新失败不匿名降级；其余窄差 D79–D84/D87/D88 |
| 10 | `/copy` | `:29` | ✅ `MiscCommands.java:96` | 2 | 对齐 | **L5 W7（2026-11-23，docs/19）**：`SessionDataViews.lastAssistantText` 按 pi `agent-session.ts:4526-4545`——非正常结束且无有效文本的回合跳过（#12119）、结果 trim；RPC `get_last_assistant_text` 同源；`LastAssistantTextTest` |
| 11 | `/name` | `:30` | ✅ `SessionCommands.java:22` | 1 | 对齐 | `AgentSession.java:529` |
| 12 | `/session` | `:31` | ✅ `SessionCommands.java`＋`core/SessionStats.java`＋`core/UsageCostBreakdown.java` | 1 | **对齐** | **批 15（2026-10-23，docs/26 T11，D68 销号）**：pi 段序全量——Session Info（Name?/File/ID）→ Messages → Tokens（Input 三件套和＋缓存拆分命中率）→ Cache Warming → Cost（breakdown 分桶 responseModel 优先/Tools 桶/滤零/降序；Cache Re-billed 搬入本段） |
| 13 | `/changelog` | `:32` | ✅ `MiscCommands.java`＋`core/ChangelogSupport.java` | 1 | **对齐** | **批 15 核销**（批 12 已落，docs/26 T12）：bundled CHANGELOG.md 读取＋parse＋reverse＋`What's New` 头拼接（命令级形状钉 `SlashChangelogCompactTest`）；与 pi 差仅 Markdown 渲染（D63 在册） |
| 14 | `/hotkeys` | `:33` | ✅ `MiscCommands.java:122` | 1 | 对齐 | |
| 15 | `/fork` | `:34` | ✅ `SessionCommands.java:33` | 2 | **对齐** | **批 10（2026-10-22，B254/docs/21）**：user-message 选择器落地（`UserMessageSelectorScreen`，pi `user-message-selector.ts` 155 行对位——全量 user 消息、初始选中最后一条、环绕导航、选中 fork＋编辑器回填选中消息文本＋"Forked to new session"）；描述改 pi 逐字；窄差 D50（带参 `forkCopy` 臂 java 独有） |
| 16 | `/clone` | `:35` | ✅ `SessionCommands.java:48` | 1 | 对齐 | |
| 17 | `/trust` | `:36` | ✅ `SettingsCommands.java:30` | 2 | 对齐 | |
| 18 | `/login` | `:37` | ✅ `ProviderLoginCatalog.java`＋`ProviderLoginService.java`＋tui `LoginFlow.java`＋`RadiusMcpOffer.java` | 2 | **对齐** | **批 31（docs/43 T6–T9/T11）**：认证方式/provider 搜索与直参分派、API key 掩码/OAuth 双法、凭证保存后单 provider 刷新、默认模型持久化与迟到选择保护；Radius 顶层末位、MCP 保字段写回＋Yes 后 reload；文本级对话框登 D179。**L5 W1/W9/W10（2026-11-23，docs/19）**：伙伴 Provider 置顶（`PreferredProviders`）、搜索 Enter 取 fuzzy 首项、登录 URL 走 `cli/WebUrl` 清洗与 http/https 门、Radius MCP 规划复用（`RadiusMcpPlan`）；`AuthCommandsTest`/`RadiusMcpPlanTest` |
| 19 | `/logout` | `:38` | ✅ `MiscCommands.java:164` | 1 | 对齐 | |
| 20 | `/new` | `:39` | ✅ `SessionCommands.java:63` | 2 | 对齐 | |
| 21 | `/compact` | `:40` | ✅ `MiscCommands.java` | 2 | **对齐** | **批 15 核销**（docs/26 T12）：abort-first 已落——`AgentSession.compact(...)` 三入口首句 `abortAndWaitForIdle()`（pi `compact()` 首句 `await this.abort()` 对位，agent-core 批 1 #17；`AgentSessionCompactAbortTest`＋dispatch 路 `SlashChangelogCompactTest` 双钉：agent_end 先于 CompactionStart） |
| 22 | `/resume` | `:41` | ✅ `SessionCommands.java:70` | 2 | 对齐 | **L5 W3/W4/W9（2026-11-23，docs/19）**：恢复分支模型/thinking（`SessionSelectionRestore`，不可用模型回退 warning）＋run 起点记 thinking（`SessionSelectionRecorder`）；渐进加载 `selectionTouched`＋pending path 保选中（`SessionListModel`）；cwd 缺失三臂会话内走非交互错误臂（窄差 **D277**）；`SessionSelectionRestoreTest`/`SessionCwdTest` |
| 23 | `/reload` | `:42` | ✅ `core/SessionReload.java`＋`SettingsCommands.java` | 1 | **对齐** | **批 16（docs/27 T5，B246 销号）**：`AgentSession.reload()` 七步序（shutdown{reload}→defaultTools 快照→settings 重载＋队列模式同步→provider 重置→skills/prompts 替换重扫→defaultTools diff 三分支→session_start{reload}＋resources_discover 重放）；双门与成败文案逐字；窄差 D90（不重建扩展运行时）/D93（用户可见面收窄）；themes 重扫随批 20 |
| 24 | `/quit` | `:43` | ✅ `MiscCommands.java:173` | 2 | 对齐 | |
| 25 | `/skill:<name>` 命令族 | `interactive-mode.ts:805-815` | ✅ `CommandRegistry.java` dispatch 透传＋`SkillCommandItems.java` | 2 | **对齐** | **批 2（2026-10-19，B244/docs/12）**：注册面＝补全目录（`PiTuiApp.loadSlashItems` skill 臂，受开关门）＋提交透传（`/skill:` 前缀 dispatch 返回 null 落 prompt，批 4 展开器接手）＋RPC `get_commands` skill 臂（`RpcDispatcher.buildCommands`）；裁决②展开不受开关门；窄差 D3 仅放行 `/skill:` 前缀（pi 任何未识别 slash 都落 prompt） |

**汇总（L5 重测后）：对齐 25 / 缺失 0 / 存疑 0 / 合计 25 = 100%**；**Σ权重 38 / Σ(w×c) 38.0 / 加权 100%（批 31，满分域第十四）**
> **L5（2026-11-05，docs/25 W4/W8/W10）**：C-6 `/export`（W8 系统消息/深链/CJK）、C-8 `/share`（W4 destination 门）证据补到新锚点口径；`/import` `/share` `/resume` 三行描述文案按 W10 逐字更新。判定与 Σ 38.0/38 不变。
> 批 2（2026-10-19，B244/docs/12）：#25 缺失 → **对齐**。同批更正本行旧账（旧行「对齐 11/Σwc 25.0」与逐行判定不符；逐行实算为对齐 10/Σwc 24.0，与下方汇总表 C 域 24.0 一致）。
> 批 10（2026-10-22，B254/docs/21）：#15 `/fork` 存疑 → **对齐**（user-message 选择器，窄差 D50 登记）。
> 批 15（2026-10-23，docs/26）：**7 行翻动**——#2 `/model` 存疑→对齐（T9 直设臂）、#4 `/thinking` 缺失→对齐（T8）、#6 `/export` 存疑→对齐（T10 默认臂＋引号解析）、#9 `/bug` 缺失→对齐（T1–T7 全链，B79 销号）、#12 `/session` 存疑→对齐（T11 全段，D68 销号）、#13 `/changelog` 存疑→对齐（T12 核销）、#21 `/compact` 存疑→对齐（T12 核销 abort-first）。余 6 存疑：#1 设置选择器/#5 scoped-models 选择器/#8 Radius 分享/#18 Radius 登录/#23 reload（批 16）。
> 批 16（2026-10-23，docs/27）：#23 `/reload` 存疑→**对齐**（T5 七步序＋双门文案逐字，B246 销号；窄差 D90/D93）。余 5 存疑：#1/#5/#8/#18 不动。
> 批 31（2026-10-30，docs/43）：#1/#5/#8/#18 四行存疑→**对齐**；设计前逐行实为 21 对齐＋4 存疑＝35.0/38（旧汇总 34.5 错位），闭环 **38.0/38＝100%**，C 域成为满分域第十四。

---

## D. 扩展系统对齐（41 事件）

pi 的扩展事件面 = `ExtensionAPI.on()` 的 **41 个重载**（`core/extensions/types.ts:1569-1636`）。`ExtensionEvent` 联合在 `:1377-1409`。
`on()` 返回类型仍为 **`() => void`**（全部 41 条，可运行时退订，实现 `extensions/loader.ts`）。两锚点间**事件集零变动**（仅 `agent_settled` 加 `aborted` 字段、`tool_execution_end` 加 `durationMs`）。
pi-java 的**扩展 SPI** = `PiExtension.java`，只有 **2 个钩子**：`register(ExtensionContext)`（`:18`）与 `sessionStartResources()`（`:29`）。
pi-java 的**引擎钩子** = `pi-java-agent-core/.../agent/hook/HookSystem.java`，**13 个**（`onBeforeRun:43`…`onPrepareNextTurn:103`），**但 `ExtensionContext` 不暴露 `hookSystem()`** ⇒ 扩展拿不到。

判定口径：按「**扩展能否订阅该事件**」判；引擎侧有同形钩子的记 **存疑** 并在证据列写明「引擎钩子 X（未桥接）」。

| # | 事件 | pi 行 | java 有 | 权重 | 判定 | 证据 |
|---|---|---|---|---|---|---|
| 1 | `project_trust` | `:1569` | ✅ `SessionEventFirer.projectTrust`＋`ProjectTrustResolver` 七级链 | 2 | **对齐** | **批 23（docs/34 T3）**：first-wins 分发（runner.ts:292-320 逐字——undecided 穿透/处理器抛错只进 errors）＋`ProjectTrustStore`（trust.json 最近祖先继承/null 删键/逐字节线格式/FileChannel 锁 RMW——**替换并删除 `TrustManager` 标记文件**，裁决②）＋`ProjectTrustResources` 敏感资源门（8 条目＋祖先 `.agents/skills` HOME 豁免）＋预信任装配＋TUI `TrustPromptRunner` 启动壳；窄差 D134/D136/D137 |
| 2 | `resources_discover` | `:1571` | ✅ `PiExtension.java:29` | 2 | **对齐** | `ExtensionManager.java:85-100` 合并保序 + 异常隔离 |
| 3 | `session_start` | `:1574` | ✅ | 2 | **对齐** | 批 coding-agent-5（docs/15）：装配期发射（初始恒 startup，CLI resume 也是——pi 逐字）；`createReplacing` 带 new+previous、`switchTo` 带 resume+previous；fork 臂批 6 落（docs/16：forked 全量 `loadExtensions`＋`start{fork, previous}`，pi rebind→bindExtensions 对位） |
| 4 | `session_info_changed` | `:1575` | ✅ | 1 | **对齐** | 宿主生产者已有（`AgentSession.java:706`——旧证据「零生产者/B30」已过期）；批 coding-agent-4（docs/14）`SessionEventBridge` 桥接 |
| 5 | `session_before_switch` | `:1577` | ✅ | 2 | **对齐** | 批 5 `AgentSession.switchTo` 集中（cancel ⇒ 旧会话不动，pi runtime :201-203 逐字）；预检目标存在再 teardown（pi 序） |
| 6 | `session_before_fork` | `:1581` | ✅ | 2 | **对齐** | 批 5 `forkCopy`/`forkFromEntry` 内发射（cancel ⇒ `Optional.empty`）；`forkCopy` 映射 `{当前叶,"at"}`（窄差 D17） |
| 7 | `session_before_compact` | `:1585` | ✅ | 2 | **对齐** | 批 5 `EngineHookBridge` 第 5 适配器：preparation（Plan 视图；无 fileOps=窄差 D22）＋cancel 短路＋supplied 接管（fromHook=true）；signal=abortToken |
| 8 | `session_compact` | `:1588` | ✅ | 2 | **对齐** | 批 5：`compactionEntry` 落（D4 销号——`CompactionObserver.onEnd` 第 6 参穿透）；`fromExtension` 读条目 `fromHook`（D6 销号） |
| 9 | `session_compact_failed` | `:1589` | ✅ | 1 | **对齐** | 批 4 桥接（`CompactionEnd` 失败/中止臂）；pi `aborted` 判定为**信号权威**（`agent-session.ts:2887`） |
| 10 | `session_shutdown` | `:1590` | ✅ | 2 | **对齐** | 批 5：`close()`=quit、`closeForReplacement`/`fireSessionShutdown` 带 reason+target（hasHandlers 门同 pi :258-267）；TUI 退出/RPC EOF 批 6 落（docs/16：`PiTuiApp.exit()` 关当前会话、`RpcDispatcher.close()` 关 dispatcher 当前会话，quit 在两退出路径发射） |
| 11 | `mcp_servers_change` | `:1591` | ✅ `McpServersChangeEvent`＋装配尾 changeListener 接线 | 2 | **对齐** | **批 23（docs/34 T2）**：事件变体/spec＋firer 广播＋装配尾接线（firer 创建后、sessionStart 前——pi bindCore :457-461 相对序）＋`UnhandledMcpServerReporter` 无处理器臂（runner.ts:749-765 逐字错文、按名去重）；MCP 订阅者本体随 B221① 批 24 |
| 12 | `session_before_tree` | `:1593` | ✅ | 1 | **对齐** | 批 coding-agent-8（docs/18）：`SessionEventFirer.sessionBeforeTree`（通用 emit 逐字——cancel 短路＋最后发言者赢）＋`navigateTree` 发射（preparation 活列表＋signal；cancel/摘要/三覆盖臂）；死引擎钩 `onBeforeNavigation` 三件套删除（裁决①）；**互斥语义**：`isCompacting()` 含分支摘要在飞（pi getter :1622-1630，终审①修真） |
| 13 | `session_tree` | `:1596` | ✅ | 1 | **对齐** | 批 8（docs/18）：导航后发射（newLeafId=导航后当前叶、summaryEntry、fromExtension 仅在有摘要时有值，pi :4140-4147 逐字） |
| 14 | `context` | `:1597` | ✅ | **3** | **对齐** | 批 4 `EngineHookBridge`（`transform_context` 适配器）：两阶段逐字、系统消息过滤＋restore、引用相等快照（docs/14 §3.4.1） |
| 15 | `context_with_system` | `:1598` | ✅ | **3** | **对齐** | 批 4 阶段二：全量可见、返回即采用、弄丢头系统 `emitError` 上报仍采用（错误文本逐字） |
| 16 | `cache_warming_decision` | `:1600` | ✅ | 2 | **对齐** | 批 13（docs/24）：`CacheWarmingBridge`（pi runner.ts:1121-1142 逐字——last-override-wins＋逐处理器异常 emitError 后继续；未安装/无订阅 ⇒ 事件自带 action）＋`CacheWarmer` decide 消费（双层回落 :315-317 同保留）＋事件/结果/spec 三件套 |
| 17 | `before_provider_request` | `:1604` | ✅ | **3** | **对齐** | 批 coding-agent-7（docs/17）：ai 缝 `ProviderHooks`＋`ProviderEventBridge`——七车道 `onPayload`（车道原生载荷，同型守卫裁决⑤），链式替换＋逐处理器异常隔离（pi runner.ts:1360-1392 逐字） |
| 18 | `before_provider_headers` | `:1607` | ✅ | 2 | **对齐** | 批 7：`transformHeaders` 在 createApi 前缝消费（pi models.ts:866-871 对位，钩本体剥离）——原位改写＋null 删除（合并集内；SDK 默认头抑制不可达＝窄差 D34） |
| 19 | `after_provider_response` | `:1608` | ✅ | 2 | **对齐** | 批 7：SDK 四车道 `withRawResponse`（成功获取后、流消费前）＋自备两车道 `SseResponseObserver` 终态面（含错误状态，pi fetch 车道同形）；**google 不发＝pi 同缺**（pi google-generative-ai.ts 全文件零命中） |
| 20 | `provider_stream_event` | `:1609` | ✅ | 2 | **对齐** | 批 7：七车道迭代点首行（原始事件、归一化前）；事件五键 {data,provider,api,model}，`api` 目录未命中时 null |
| 21 | `before_agent_start` | `:1611` | ✅ | **3** | **对齐** | 批 5 `SessionEventFirer`（processPrompt 内、覆盖应用后）：systemPrompt 链式覆盖＋result.message 累积；options 可变对象不移植、覆盖是 harness 全局态（窄差 D11/D19） |
| 22 | `agent_start` | `:1614` | ✅ | 2 | **对齐** | 批 4 桥接（顺带 `turnIndex = 0`，pi `:1286` 同） |
| 23 | `agent_end` | `:1615` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `AgentEnd`，`AgentSessionEvent.java:28`） |
| 24 | `agent_before_settle` | `:1617` | ✅ | 2 | **对齐** | 批 5 `BoundaryBridge`（引擎新钩 `before_settle`，firing 于 drive 循环 settle 前门——pi :1839 同位）；草稿四型＋预览＋continue 校验全落 |
| 25 | `agent_settled` | `:1620` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `AgentSettled`，`:46`；`{aborted}` 直译） |
| 26 | `ui_prompt_start` | `:1621` | ✅ `UiPromptEventExtensionUI`＋`SessionEventFirer.uiPromptStart` | 1 | **对齐** | 批 17（docs/28 T2）：深度计数嵌套只发最外层＋同步抛先 finish＋异步发射（queueMicrotask⇒FIFO 单虚拟线程执行器） |
| 27 | `ui_prompt_end` | `:1622` | ✅ 同上 | 1 | **对齐** | 批 17（docs/28 T2）：深度归零发、kind/title 取最外层记录值（activePrompt 回落逐字） |
| 28 | `turn_start` | `:1623` | ✅ | 2 | **对齐** | 批 4 桥接（`{turnIndex, timestamp}`；turnIndex 桥内跟踪，pi `_turnIndex` 同构） |
| 29 | `turn_end` | `:1624` | ✅ | 2 | **对齐** | 批 5 `BoundaryBridge`（`should_stop_after_turn` 钩，位置与 pi finishTurn 包裹同位；顺手修真钩子载荷——旧喂 lane.partial＋空工具结果）；`turnIndex` 与宿主桥共享 |
| 30 | `message_start` | `:1625` | ✅ | 2 | **对齐** | 批 4 桥接 |
| 31 | `message_update` | `:1626` | ✅ | **3** | **对齐** | 批 4 桥接：`message` 从 `StreamEvent.partial()` 投影（`Message.AssistantMessage.fromPartial`，验证任务 V1 通过）；无订阅者零投影快走 |
| 32 | `message_end` | `:1627` | ✅ | 2 | **对齐** | 批 5 裁决①＋**B312**：assistant 在 `PiLoopRunner` 定案时经 `Sink.finalizeAssistantMessage` 替换（返回值进入 `callsOf`／工作副本／下游事件，与 pi 原地替换一致）；user/system/tool/custom 仍在 `PiLaneSink` 替换；观察/结果同批火一次（宿主桥 case 已删防双发） |
| 33 | `tool_execution_start` | `:1628` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `SessionRunner.java:231`），字段直译 |
| 34 | `tool_execution_update` | `:1629` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `SessionRunner.java:235`）—— 台账 **B46** 的扩展面已补 |
| 35 | `tool_execution_end` | `:1630` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `SessionRunner.java:239`）；载荷与 pi types.ts:1086-1097 逐字段一致（`durationMs` 可空直译；pi 的 end 本就无 `args`） |
| 36 | `model_select` | `:1631` | ✅ `SessionEventFirer.modelSelect`＋`AgentSession.setModel/cycleModelForward` | 2 | **对齐** | **批 16（docs/27 T6）**：`ModelSelectEvent`（types.ts:1103-1111）＋equals 门（同模型不发）＋setModel 尾发射（source "set"，思考档变更后）＋cycleModelForward 发射（source "cycle"）；"restore" pi 本锚点无发射点（仅声明保留） |
| 37 | `thinking_level_select` | `:1632` | ✅ | 2 | **对齐** | 批 4 桥接（宿主 `AgentSession.java:513`）；`previousLevel` 桥内跟踪（种子＝装配时当前等级）—— 台账 **B35** 的扩展面已补 |
| 38 | `tool_call` | `:1633` | ✅ | **3** | **对齐** | 批 4 `EngineHookBridge`（`before_tool` 适配器）：block 短路、异常向上传播（pi 逐字）、input 原地可变链（docs/14 §3.4.2） |
| 39 | `tool_result` | `:1634` | ✅ | **3** | **对齐** | 批 4（`after_tool` 适配器）：逐字段合并＋structuredContent 丢弃规则（pi :1194-1214 逐字）；顺带修真 `applyAfterToolPatch` 洗 `isError`/`structuredContent` 的存量 bug（docs/14 §2.3） |
| 40 | `user_bash` | `:1635` | ✅ | 1 | **对齐** | 批 5 `executeBash` chokepoint 拦截（异常重抛不回落，pi :1262-1296 逐字）；**B286（2026-11-19）** 补 `{operations}` 臂：`UserBashEventResult.Operations(ShellExecutor)` 换执行后端、宿主照常落会话；`{result}` 替换臂不变 |
| 41 | `input` | `:1636` | ✅ | **3** | **对齐** | 批 5 `processPrompt` 内、展开**之前**（pi :1991 逐字）；transform 链＋handled（SessionResult "handled"）；images 恒 null（窄差 D12） |

**汇总（宽口径，批 coding-agent-23 后）：对齐 41 / 缺失 0 / 存疑 0 / 合计 41 = 100%**；**Σ权重 83 / Σ(w×c) 83.0 / 加权 100%（满分域第十三，缺失清零）**
**汇总（严格口径）**：批 8 起与宽口径**合一**——最后一个未桥接引擎钩子（#12 `before_navigation`）随死钩删除出账，D 域不再有死 firing 点。
> ⚠️ D 域 Σ权重 **83** = 模块 496 的 **16.7%**。批 coding-agent-13（docs/24）翻 1 行（#16 缺失→对齐 +2.0）；缺失 5 行＝#1 project_trust／#11 mcp_servers_change／#26/#27 ui_prompt×2／#36 model_select（各随子系统：B221/E5）。批 8 翻 2 行（+1.5）：存疑**清零**。批 16（docs/27）翻 1 行（#36 model_select 缺失→对齐 +2.0）；#11 经裁决⑤随 E5-23 批（发射链唯一生产者＝registerMcpServer，不在批 16 范围）。批 17（docs/28）翻 2 行（#26/#27 ui_prompt×2 缺失→对齐 +2.0）。**批 23（docs/34）翻 2 行（#1 project_trust／#11 mcp_servers_change 缺失→对齐 +4.0）——缺失清零 ⇒ 满分域第十三。**
> ⚠️ **基线纪律**（批 4 起）：D 域与模块合计按逐行实算（批 4 发现汇总行与逐行不符同族教训——批 4 基线实算 11.5≠旧汇总行 10.5）。

### D 域窄差（D1–D8）

| # | 内容 | 等级 |
|---|---|---|
| D1 | `context` 快照用引用相等（pi `===` 同构）；java 无 `structuredClone`（Message 不可变，无需） | 无影响 |
| D2 | `tool_call`/`tool_result` 事件不做 pi 的逐工具判别子类型（`BashToolCallEvent` 等 9 支），`input` 恒 map 形 | [内部] |
| D3 | `message_update` 的 `message` 提取自 StreamEvent partial（V1 通过：`fromPartial` 投影；无快照帧不发射） | 边缘场景 |
| D5 | `extension_error` TUI 暂不展示（RPC 线已逐字）；TUI 通知面归 D′ 域 | [用户可见，边缘] |


### D 域窄差（D9–D23）

| # | 内容 | 等级 |
|---|---|---|
| D9 | `message_end` 观察处理器与结果处理器同批火一次（看到链中值）；pi 观察与结果同序但后续观察看到链终值。assistant 的替换在 `PiLoopRunner` 定案时（早于 `message_start/end`），其余角色在 sink 时点；替换对宿主监听者/TUI/RPC 的效果与 pi 原地改写一致（B312） | [内部] |
| D10 | ~~`user_bash` 的 `{operations}` 臂不移植~~ **已闭环（B286，2026-11-19）**：`UserBashEventResult` 改为 sealed 联合（`Operations(ShellExecutor)` / `Result(ShellResult)`），会话 bash 按臂执行并落会话；`spawnHook` 仍无对位（D240） | [内部] |
| D11 | `before_agent_start` 的 `systemPromptOptions` 可变对象不移植（java 无 BuildSystemPromptOptions 面；selectedTools 编辑臂随之不移植）；`systemPrompt` 覆盖是 harness **全局态**（粘性），非 pi 的 per-prompt options；事件的 `systemPrompt` 是配置原值（渲染拼装在引擎内） | [模型可见：覆盖持续生效] |
| D12 | `input` 事件 `images` 恒 null；扩展来源消息以 `source="extension"` 进入 processPrompt | [内部，边缘] |
| D14 | `previousSessionFile`/`targetSessionFile` 载荷装会话 **id**（裁决⑤：SQLite/JSONL 仓无文件路径面） | [内部] |
| D15 | boundary 预览的 `contextMessages`/`llmMessages` 同源（java 无 pi 的 AgentMessage→LLM 二次转换缝） | [内部] |
| D16 | `session_before_fork` 的 `skipConversationRestore` 结果臂收下不消费（java fork 无恢复跳过面） | [内部] |
| D17 | `forkCopy`（整枝拷贝）映射 `before_fork{entryId:当前叶, position:"at"}`；pi 的 fork 恒显式 entryId | [内部] |
| D18 | pi 的 emitUserBash 模式间不对称（interactive catch＋不回落、rpc 传播）；java 单发射点（executeBash），异常统一沿调用方错误链 | [内部] |
| D19 | `before_agent_start` 的 result.message 落盘序为「custom 条目先于用户消息」（java 在 drive 前 append；pi 插在本轮 user 之后） | [内部，边缘] |
| D20 | /new 臂的 shutdown 在 start 之后（java 需先建会话才知目标 id；pi 先 teardown 后 create） | [内部] |
| D21 | boundary 预览 `pendingMessages` 由队列**文本**重建 UserMessage（custom 队列项不进预览）；~~java 无 `_pendingCustomMessages` 面~~ **批 26（docs/37 T2）落地**（四 flush 点对位） | [内部] |
| D22 | `session_before_compact` 载荷 `preparation.fileOps` 不译（java 的 fileOps 在 compact() 内收集，prepare 时点缺席） | [内部] |
| D23 | 原地 resume 的 shutdown/start 在**同一条 bus** 上发射（pi 是旧/新两条 runner）；内存路 switchTo 的 start 在新侧 firer 发射 | [内部] |


### D 域窄差（D24–D30）

| # | 内容 | 等级 |
|---|---|---|
| D24 | fork 携带当前 model/thinkingLevel（pi 经 persist→settings 重解析，效果同；java 无 persist 面故直接携带）；systemPrompt/activeTools/skills 重解析＋扩展 `start{fork}` 重激活（pi createRuntime 语义） | [内部] |
| D25 | 内存路 `switchTo` 旧会话对象不关闭（内存注册表的会话对象即存储本体，关即毁数据；pi 内存 SessionManager 无切回面——`switchSession` 恒要文件路径） | [内部] |
| D26 | 内存 CLI `--fork` 经 `forkCopy` ⇒ 发射 `start{fork}`（pi CLI fork 恒 `startup`；持久路不过 forkCopy＝startup，与 pi 一致） | [内部，测试路] |
| D27 | 内存 CLI `--fork` 的初始会话空转 `start{startup}` 后被弃置不 close（两步装配的存量形状；持久路无此问题） | [内部，测试路] |
| D28 | 内存 fork/clone 后旧会话已关但仍列在内存注册表（`/resume` 选到 ⇒ 拿到 closed 会话）；pi 内存态无切回面 | [内部，边缘] |
| D29 | 无 `extensionRunner.invalidate` 对位（pi dispose :1405 的 stale ctx 防御）；java 会话关闭后扩展持有的旧 ctx 仍可调共享 services | [内部，边缘] |
| D30 | providers 注册表 fork 间共享（初始装配注入缝无复制面）；扩展在 fork 两侧重复注册 provider 会叠加 | [内部，边缘] |


### D 域窄差（D31–D35）

| # | 内容 | 等级 |
|---|---|---|
| D31 | 替换 payload 类型不符 ⇒ 车道抛 `IllegalStateException`（请求失败）；pi 会把垃圾形状发给 provider 收 400——同属「扩展弄坏请求 ⇒ 请求失败」，失败点提前（裁决⑤） | [内部，边缘] |
| D32 | google 车道 payload 载体是 `GooglePayload(model, contents, config)` record（pi 是单一 `GenerateContentParameters` 对象；java SDK 三分参调用所致） | [内部] |
| D33 | `before_provider_headers` 事件头集＝models.json 三层（provider⨁model⨁override）合并值；pi 另有 `auth.headers` 与调用方显式 `options.headers` 两层（java 无生产者）。~~及 attribution 层~~——**批 20 B253 销号**（attribution 并入钩前头集，pi transformHeaders 闭包对位）；余两层不改 | [内部] |
| D34 | null 抑制 **SDK 默认头**不可达（通道只作用于 extra["headers"] 合并集；pi 的 null 还能压 provider 默认头如 User-Agent）；合并集内 null＝删除全落 | [内部，边缘] |
| D35 | 响应头摊平口径：名按 SDK/JDK 原样大小写（pi fetch `Headers.entries()` 小写化），同名多值逗号连接（≈fetch 行为） | [内部] |

**说明（非窄差）**：google 车道不发 `after_provider_response`＝pi 同缺（pi google-generative-ai.ts/google-vertex.ts 全文件零 `onResponse` 命中）；SDK 车道只在成功获取后发、fetch 车道含错误状态——pi 自身两族口径即如此（§1.4）。

### D′. 扩展 UI 注入点（非独立计分视图）

pi `ExtensionUIContext` 共 **28 个成员**（旧锚点 `types.ts:149-323`）。当前实现与余量统一记录在 **E5-31**：13 个成员已有 TUI 实现，15 个成员仍待复核或实现。

D′ 与 E5-31 描述同一能力集合，**不再独立赋予权重或计入模块分母**。旧的“0 对齐／8 缺失／1 存疑、1.0/16”是滞后且重复的账面，已从现行结论撤销。新基线按成员逐项重测后，只在 E5-31 计分。

---

## 能力单元清单（其余）

### E1 配置文件 / 清单（5）

| # | 能力单元 | 类别 | pi 侧证据 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|---|
| E1-1 | `settings.json`（全局） | 配置 | `config.ts:628-630` → `~/.pi/agent/settings.json` | `FileSettingsStorage.java:41/52` | 2 | 对齐 | — |
| E1-2 | `settings.json`（项目级） | 配置 | `.pi/settings.json`（`settings-manager.ts:192`，另 `:318`） | `FileSettingsStorage.java:42` | 2 | 对齐 | — |
| E1-3 | `auth.json` | 配置 | `auth-storage.ts:497-498`（revision + 文件锁 + stale 检测） | `ai/auth/FileCredentialStore.java`、`OAuthCredentialStore.java`（＋ AuthKind 分派） | 2 | **对齐** | **批 21（docs/32 T2）**：读-改-写收进同一把 `FileChannel` 锁（pi `withLock(fn)` 对位；修真前 RMW 非原子＋撕裂读）；`FileModelsStore` 同修真；revision 缓存/stale 检测/共享读态不移植（java 无进程内读缓存——窄差 D131） |
| E1-4 | `models.json` | 配置 | `core/models-store.ts` 147 + `model-config.ts:84`（`ModelsConfigSchema`）/`:115`（`ModelConfig`）+ `core/remote-catalog-provider.ts` 158 | `ai/provider/ModelsJsonProvider.java` + **`core/RemoteCatalogProvider.java`（326 行）** + `ModelCatalogRefresh.java` | 2 | **对齐** | **批 21（docs/32 T1d）核销**：F6 注记症状已过期——`Args.baseUrl` 经 `DefaultProviders:429`（CLI＞settings）＋:225（per-model 投影）消费；`FileModelsStore` 批 21 补跨进程锁（pi FileAuthStorageBackend 对位） |
| E1-5 | pi manifest（`package.json` 的 `pi` 字段） | 配置 | `core/pi-manifest.ts`（35 行；新锚点增 `changelogPath`） | `pkg/PiManifest.java`（批 18 已落，逐字对位）；L5 起读 `pi.changelogPath` | 2 | **对齐** | **批 21（docs/32 T1a）核销**（账面滞后）：`PiManifestTest` 六用例（四键/非字符串键跳过/非对象⇒null/BOM）批 18 已在。**L5 W4（2026-11-05，docs/25 §5.1，B277b）**：`changelogPath`（仅 string）经 `PackagePaths.resolvePackageChangelogPath` 解析（缺省 `CHANGELOG.md`，须真实存在＋普通文件＋`isPathInside` 包根内）写进 `PathMetadata`/`SourceInfo`；`hasManifestResourceFields` 使「只含 changelogPath 的 `pi` 对象」不阻断开目录自动发现 |

**E1 汇总（L5 重测后）：对齐 5 / 缺失 0 / 存疑 0 / 合计 5 = 100%**；**Σ权重 10 / Σ(w×c) 10.0 / 加权 100%（第七个满分域）**
> **L5（2026-11-05，docs/25 W4/W10）**：E1-5 因新锚点 `changelogPath` 曾判存疑，W4 落地后**维持对齐**；E1-3 的 auth lock EPERM 重试面不适用（Java 用 `FileChannel` 锁，无 lockfile 目录重试）登 **D223**。Σ 10.0/10 不变。
> 批 21（2026-10-25，docs/32）：**3 行翻动**——E1-3 存疑⇒对齐（+1.0，T2 读改同锁修真＋D131）、E1-4 存疑⇒对齐（+1.0，T1d 核销：F6 症状过期＋FileModelsStore 补锁）、E1-5 缺失⇒对齐（+2.0，T1a 核销：批 18 PiManifest 已逐字落地）。Σ 6.0→**10.0/10 = 100%**。

### E2 settings.json 键（57 计分 + 1 出分母 = 58 行；L5 W4 新增 3 键）

pi 键全部来自 `core/settings-schema.ts:206-430`（`SettingsSchema`；`interface Settings` 在 `:471`，Omit 掉 schema-only 的 `queueMode`/`websockets`）；java 来自 `core/Settings.java:26-119`。
**判定为「对齐」需字段存在且有非零消费者**（getter/setter 不算消费者；**批 12（docs/23 裁决①）起 TUI 模块的消费点计入本图**——map/04 行（settings 键）与 map/05 行（屏/组件单元）是不同单元，不构成重复计分；先例 E2-11 证据引 `TreeNavigationFlow:169`）。

| # | 键 | pi 行 | java 行 | 权重 | 判定 | 证据 |
|---|---|---|---|---|---|---|
| E2-1 | `lastChangelogVersion` | `:209` | `:95` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T7）**：changelog 流全链——`ChangelogSupport`（parse/compareVersions/getNewEntries 逐字对位 utils/changelog.ts:111/173/182-192）＋`forDisplay` 三臂（interactive-mode.ts:1332-1357：有消息⇒不显示／全新安装只写版本／有更新写回＋返回拼接）＋启动装配 `PiTuiLauncher.runInteractive`＋`/changelog` 全量 reverse 不回写（pi :6774-6793）；内置 `resources/CHANGELOG.md`（裁决⑦ 数据各自维护）；窄差 D63（纯文本渲染随 R1 批） |
| E2-2 | `defaultProvider` | `:210` | `:26` | **3** | 对齐 | `SettingsAccessors.java:20` |
| E2-3 | `defaultModel` | `:211` | `:27` | **3** | 对齐 | `SettingsAccessors.java:30` |
| E2-4 | `defaultThinkingLevel` | `:212` | `:28` | 2 | 对齐 | `SettingsAccessors.java:40` |
| E2-5 | `modelThinkingLevels` | `:213` | `:31` | 2 | **对齐** | **批 11（2026-10-22，docs/22 T2）**：字段＋四访问器（`SettingsAccessors:52`，settings-manager.ts:768-793 对位）＋三消费点（`SessionSetup.thinkingLevelFor` 第四臂／`AgentSession.setModel:780`＋`thinkingLevelForModelSwitch:789`／`cycleModelForward:764`；RPC/Web/TUI 切模型全改道）；**B15-残留-5 销号**；窄差 D54 |
| E2-6 | `transport` | `:218` | `:33` | 2 | 对齐 | 4 处消费 |
| E2-7 | `steeringMode` | `:224` | `:34` | 2 | 对齐 | `SettingsAccessors.java:60` |
| E2-8 | `followUpMode` | `:229` | `:35` | 2 | 对齐 | `SettingsAccessors.java:70` |
| E2-9 | `theme` | `:234` | `:36` | 2 | **对齐** | **批 21（docs/32 T7/T9/T11）**：值语义＝pi 的 JSON 主题名/`light/dark` 对（`SettingsAccessors.getThemeSetting`/`getTheme` 双访问器拆分，settings-manager.ts:741-750 对位）；消费链＝启动 initTheme（TUI 控制器/选择器/Main headless）＋设置页 Theme 子菜单写回＋扩展面 `setTheme`；旧 `.tcss` 值静默回落 system（pi 同） |
| E2-10 | `compaction` | `:235` | `:37` | **3** | 对齐 | java `Compaction` 含 `enabled/reserveTokens/keepRecentTokens/modelOverrides`（`Settings.java:134-148`）；per-model resolver `getCompactionSettings(ModelId)` 三级回退（`SettingsAccessors.java:260-267`），消费点 `AgentSession.java:420/717-718` —— A9 闭环 |
| E2-11 | `branchSummary` | `:236` | `:42` | 2 | **对齐** | **批 11（2026-10-22，docs/22 T1）核销**（账面滞后）：B1 已在 agent-core 批 4 销号——字段＋访问器（`getBranchSummaryReserveTokens`/`getBranchSummarySkipPrompt`）＋消费点 `AgentSession.java:1231`（reserve 进分支摘要选项）＋`TreeNavigationFlow.java:169`（skipPrompt 门，TUI） |
| E2-12 | `retry` | `:237` | `:66` | 2 | 对齐 | `SettingsAccessors.java:197` `getRetrySettings()` → `AgentSession.java:317`；`getProviderRetrySettings():218` → api options |
| E2-13 | `hideThinkingBlock` | `:238` | `:38` | 2 | 对齐 | 2 处消费 |
| E2-14 | `showCacheMissNotices` | `:239` | `:97` | 1 | **对齐** | 批 11：字段＋UiPrefs 访问器；**批 13（docs/24，裁决⑥）**：有载体三门落地——:4110 暖用量行（`ChatScreen.appendUsageNotice` 门控收口＋:3449 即时臂 `EntryAppended`＋onEntry 去重）、:4185 即时臂（`CacheMissTracker.detectOnMessageEnd`，判定后推进 prev 对位 pi scan 本 run 可见性）、:3999 重建臂（rebuildTranscript 逐条 feed＋气泡后注入，pi :4062 序）；设置页行（SettingsScreen "Cache miss notices"＋改动 rebuild，pi :5045-5048）；**两门无载体登 D67**（:4121 压缩成本通知挂 B38／:4151 thinking-drop 挂 diagnostics 面）。**L5 W7（2026-11-23，docs/19）**：:4151 载体落地——`tui/util/ReasoningDropNotice`（Anthropic/OpenAI 两型、计数/原因、同类且计数不增即抑制）＋`CacheNoticeRenderer.appendReasoningDropNotice`；D67 仅余 :4121 压缩成本通知；`ReasoningDropNoticeTest` |
| E2-15 | `externalEditor` | `:245` | `:39` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T3）**：accessor 回落链逐字（`SettingsAccessors.getExternalEditorCommand`：configured⇒VISUAL⇒EDITOR⇒平台默认，settings-manager.ts:946-956）＋`ExternalEditorSupport`（pi external-editor.ts:14-44：tmpdir/pi-editor-\*/prompt.md、split(" ") 简单拆、BOM＋尾换行规范化）＋Ctrl+G 接线 `PiTuiApp.openExternalEditor`（pi :4596-4611；alt 屏退出/重进） |
| E2-16 | `shellPath` | `:248` | `:40` | 2 | 对齐 | 5 处消费 |
| E2-17 | `quietStartup` | `:253` | `:42` | 1 | 对齐 | `SettingsAccessors.java:80` |
| E2-18 | `defaultProjectTrust` | `:259` | `:43` | 2 | 对齐 | `SettingsAccessors.java:90` |
| E2-19 | `shellCommandPrefix` | `:265` | `:41` | 2 | 对齐 | 4 处消费 |
| E2-20 | `npmCommand` | `:268` | `Settings.java` 字段＋`SettingsAccessors.getNpmCommand`（防御性拷贝，settings-manager.ts:1013 对位）＋`pkg/NpmCommand` 校验（文案逐字） | 2 | **对齐** | **批 18（2026-10-24，docs/29 T1）**；HTTP 实现不消费命令本体＝窄差 D104 |
| E2-21 | `collapseChangelog` | `:274` | `:99` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T7）**：折叠门两臂（pi :843-872）——折叠 ⇒ 一行文案逐字（"Updated to vX.Y.Z. Use /changelog to view full changelog."）、非折叠 ⇒ "What's New"＋全文；设置页行 `SettingsScreen` "Collapse changelog"（install 域）；窄差 D63 |
| E2-22 | `enableInstallTelemetry` | `:280` | `:101` | 1 | **存疑** | 批 11（docs/22 T7）：字段＋Install 访问器（`?? true`）；**批 12（docs/23 §4/裁决⑤）**：pi 两消费——changelog 版本推进后 ping `pi.dev/api/report-install`（**不移植**：pi.dev 是 pi 自有端点，复刻发送会污染其遥测，窄差 D55）＋provider 归因头（随 B253 批 19） |
| E2-23 | `enableAnalytics` | `:286` | `:103` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T8）核销**（裁决③口径先例）：pi 运行时**零消费者**（全锚点 grep：除 UUID 生成/首次设置向导/bug-report 脱敏剔除外无 analytics 客户端、无上报端点；docs/settings.md:168 自述 "Currently used only by the experimental first-run setup."）⇒ pi 侧零消费＝声明面即全量（批 11 已落字段＋访问器＋UUID 生成） |
| E2-24 | `trackingId` | `:292` | `:105` | 1 | **对齐** | 同 E2-23（批 12 核销，裁决③）；bug-report 的 trackingId/deviceId 脱敏（pi bug-report.ts:62）随批 14（/bug＋crash-log）带上 |
| E2-25 | `deviceId` | `:303` | `:80` | 1 | **对齐** | **批 11（2026-10-22，docs/22 T5）**：字段＋`SettingsInstallAccessors.getOrCreateDeviceId`（只读写全局域／生成即 flush／幂等，settings-manager.ts:1066-1074 对位）＋消费点 `AuthCommand` ChatGPT 臂（持久安装 ID，pi interactive-mode.ts:6331 对位） |
| E2-26 | `packages` | `:295` | `Settings.java` 字段（`PackageSource` union 两形）＋accessor＋`PackageManager.resolve()` 消费 | 2 | **对齐** | **批 18（2026-10-24，docs/29 T1/T5/T6）**；写回链（installAndPersist 族）随批 19（E6-14） |
| E2-27 | `extensions` | `:300` | `:44` | 2 | 对齐 | 2 处消费 |
| E2-28 | `skills` | `:308` | `:45` | 2 | 对齐 | 13 处消费 |
| E2-29 | `prompts` | `:309` | `:46` | 2 | 对齐 | 5 处消费 |
| E2-30 | `themes` | `:312` | `:47` | 2 | 对齐 | 4 处消费 |
| E2-31 | `enableSkillCommands` | `:313` | `:50` | 2 | **对齐** | **批 2（2026-10-19，B244/docs/12）**：accessor（`SettingsAccessors.getEnableSkillCommands`，缺省回落 true，settings-manager.ts:1156-1164 对位）＋设置页字段（`SettingsScreen` "Skill commands"）＋补全目录门（`PiTuiApp.loadSlashItems`）；裁决③ legacy 对象形 `skills` 迁移不移植（窄差 D1） |
| E2-32 | `terminal` | `:319`（schema `:74-100`，7 键） | `:49`（7 键，`Settings.java:155-166`） | 1 | **存疑** | 字段形状已齐（7/7）；**批 12（docs/23 §4）**：pi 消费面＝能力覆盖（hyperlinks/trueColor/images 短路终端探测）＋OSC 9;4 进度＋工具卡 inline 图片＋clearOnShrink——全部依赖 TamboUI 后端能力面或 java 没有的终端协议面（窄差 D56；可移植子集 OSC 9;4/clearOnShrink 随 TUI 屏域拍板〔变量③〕再裁） |
| E2-33 | `images` | `:320` | `:55` | 1 | **对齐** | java 2 键与 pi 同；**批 9（2026-10-16）`autoResize` 已消费**（`ImagePolicies.resolve` 经 ToolContext 晚绑定，原 docs/18）；**批 11（2026-10-22，docs/22 T6）`blockImages` 消费链接通**：`ImageBlockFilter`（pi sdk.ts:296-329 逐字）＋`EngineHookBridge.transformContext` 尾部殿后＋`--no-extensions` 裸注册；压缩/分支摘要不滤（pi 同） |
| E2-34 | `enabledModels` | `:321` | `:51` | 2 | 对齐 | `SettingsAccessors.java:101` |
| E2-35 | `defaultTools`（支持 `+name`/`-name`） | `:326` | `Settings.java:59` | 2 | **对齐** | **批 1（2026-10-18，B236/docs/11）**：字段＋`mergeDefaultTools` 分层特判（`SettingsManager.merge`，settings-manager.ts:124-129/139-145 对位）＋`resolveDefaultTools`（`SettingsAccessors.getDefaultTools`，:1328-1333 对位）；消费点 `SessionSetup.resolveToolSelection`；窄差 D3：形状异常 pi 容忍、java 类型化读入即抛 |
| E2-36 | `doubleEscapeAction` | `:332` | `:52` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T2）**：accessor 默认回落 `"tree"`（settings-manager.ts:1341-1343）＋空编辑器双击 Esc 行为（`PiTuiApp` INTERRUPT 臂，pi interactive-mode.ts:3067-3097：500ms 窗、流式中断不计双击、tree/fork 两选择器）＋设置页行已有 |
| E2-37 | `treeFilterMode` | `:338` | `:53` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T1）核销**（裁决②，账面滞后）：消费点批 9 已随树选择器落地——`TreeNavigationFlow.java:97-98` 初值读 accessor（pi :5562 对位）＋`TreeSelectorOverlay.java:141-149` 选择器内切换**不回写**（`TreeNavigationFlowTest.java:579-592` 钉死；pi tree-selector.ts:1049-1083 同形） |
| E2-38 | `thinkingBudgets` | `:353` | `:91` | 1 | **对齐** | **批 11（2026-10-22，docs/22 T1）核销**（账面滞后）：B128 三件俱齐——字段＋访问器 `SettingsAccessors.getThinkingBudgets`＋消费点 `AgentSession.java:614`（进 harness 配置） |
| E2-39 | `editorPaddingX` | `:358` | `:54` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T4）**：uiPrefs accessor（缺席 0、clamp 0..3，settings-manager.ts:1373-1380 对位）＋`EditorComponent` 双侧留白 live-read（pi editor.ts:523-524/560；java 无鼠标命中面仅渲染留白） |
| E2-40 | `outputPad` | `:364` | `:55` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T6）**：uiPrefs accessor（pi :1383-1385 逐字：仅显式 0⇒0 否则 1）＋消费链 `ChatScreen.onEntry`/`rebuildTranscript` ⇒ `ChatMessage.from(entry, pad)` ⇒ `Padded` 烘焙变体（append 时定值）⇒ `MessageBubble` indent＋`ChatViewportElement.flatten` 内容宽 −2×pad；设置页行 "Output pad"；窄差 D62（改值不回溯已渲染条目）；扩展渲染器 `ToolRenderContext.outputPad` 面 java 无（B204 域） |
| E2-41 | `autocompleteMaxVisible` | `:370` | `:56` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T5，裁决④）**：uiPrefs accessor（缺席 **5**〔java 旧硬编码 8 改齐 pi〕、clamp 3..20）＋`SlashCompleter` maxVisible live-read（pi editor.ts:2241 `new SelectList(items, maxVisible, ...)` 对位；overlay 关闭目录重建热更） |
| E2-42 | `showHardwareCursor` | `:376` | `:111` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T9）**：`TamboUIAdapter.createRunner(showHardwareCursor)` 参数化（`hideCursor(!show)`，pi tui.ts:1477-1484 resolveFakeCursors 对位：开＝真终端光标、关＝自绘假光标）＋`PiTuiLauncher.runFullscreen` 注入＋设置页行 "Hardware cursor" |
| E2-43 | `markdown` | `:379` | `:57` | 1 | **存疑** | java 2 键；**批 25（docs/36）**：`codeBlockIndent` 消费落地（`SettingsAccessors.getMarkdownCodeBlockIndent` 逐字回落→`MarkdownTheme` 现读缝→代码块缩进）；`mermaid` accessor 补上不消费（`getMarkdownMermaid` 逐字 off/final⇒streaming）——本体挂 R7（map/05），**D57 维持**（mermaid 围栏按普通代码块渲染） |
| E2-44 | `warnings` | `:380`（`WarningSettingsSchema:144`） | `:107` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T13）**：`AnthropicExtraUsageWarning`（pi :5261-5286 门控＋:321-323 文案逐字＋:325-327 判据——种类判据退化为 stored-oauth source 标记＋`sk-ant-oat` 值前缀双判据）＋四时机接线 `PiTuiApp`（init/模型选择/Ctrl+P/登录，pi :1228/:4550/:6120/:5352 对位）＋每会话一次（switchSession 重建）＋设置页行 "Warn Anthropic extra usage" |
| E2-45 | `codemode`（`CodemodeSettings`） | `:381`（schema `:154-167`） | — | 2 | **出分母** | **批 11（docs/22 裁决②）**：java 无 codemode 子系统（B161），R5 面外——不进 `bin pi` 主流发布版的不做对齐、不进分母；未来立项再入列 |
| E2-46 | `sessionDir` | `:382` | `:58` | 2 | 对齐 | 7 处消费 |
| E2-47 | `httpProxy` | `:387` | `:71` | 1 | **对齐** | **批 11（2026-10-22，docs/22 T3）**：`HttpProxySupport`（pi applyHttpProxySettings 对位，通道换 JVM 系统属性，裁决③）＋应用点 `SettingsManager.load:61`（读全局域）；窄差 D52（凭证/nonProxyHosts/socks 不解析） |
| E2-48 | `httpIdleTimeoutMs` | `:390` | `:74` | 1 | **对齐** | **批 11（2026-10-22，docs/22 T4）**：字段（number\|"disabled" 联合）＋`TimeoutSettings` 解析＋`SettingsNetworkAccessors.getHttpIdleTimeoutMs`＋消费点 `DefaultProviders.apiOptions:372`（pi sdk.ts:344-354 链序；120s 自造兜底删除⇒300s）；窄差 D53（单臂对齐） |
| E2-49 | `cacheWarming` | `:395` | `:109` | 2 | **对齐** | 批 11：字段＋Network 访问器；**批 13（docs/24）子系统全链**：`CacheWarmer` 状态机（pi cache-warmer.ts:162-401 逐字——三纯函数/双安全窗/deadline/经济闸门 $0.05/停止理由全集）＋装配（裁决①分包门：warming wrapper 只包 harness 注入点，摘要/压缩保持 recordingStreamFn；暖路径 maxRetries 钉 0/跳三钩/保头变换）＋四面接线（settled 双发射点/dispose cancel/setCacheWarmingMode＋onModeChanged/cacheWarmingStatus）＋设置页行（SettingsScreen "Cache warming" 三值循环走会话入口，pi :5005-5008）；评审 C1：isCurrent 捕获改快照（lane.messages 就地重写⇒活视图比对恒真）。**L5 W2（2026-11-23，docs/19）**：默认 `idle`（`SettingsNetworkAccessors` 回落）；背靠背暖行合并（`CacheWarmingFormatting.formatUsage(double,String)`＋`CacheNoticeRenderer` 累计＋末项原地更新）；`CacheWarmerTest`/`ChatScreenCacheWarmingTest` |
| E2-50 | `websocketConnectTimeoutMs` | `:402` | `:77` | 1 | **存疑** | 批 11（docs/22 T4/T7）：字段＋Network 访问器（缺席无兜底，settings-manager.ts:935-937 对位）；**批 12（docs/23 §4）**：pi 唯一消费者＝openai-codex-responses 的 WebSocket 传输（connect 握手超时，默认 15s、0 禁用）；java 无 WS 传输（codex 车道走 HTTP/SSE）⇒ **窄差 D58** |
| E2-51 | `tuiMode` | `:407` | `:63` | 2 | 对齐 | `SettingsAccessors.java:112`；默认均 fullscreen |
| E2-52 | `fullscreenExitOutput` | `:412` | `:113` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T10）**：退出两臂（pi :881-887＋:4322-4328）——resume-hint 只留提示行、transcript（默认）`TranscriptDump` 倾倒对话滚动回退进主屏＋两臂统一恢复提示（仅已持久化会话）；窄差 D64（文案 `pi-java -r` 指引，`-r` 选择器随批 13） |
| E2-53 | `fullscreenScrollbar` | `:418` | `:115` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T11，裁决⑧）**：`ChatViewportElement` 三态——HIDDEN 不渲染/命中恒 false/内容区不让列；AUTO/ALWAYS 同形常驻（窄差 D61：pi auto＝滚动后短暂显示 transient，java 无计时面）；渲染期现读热更＋设置页行 "Fullscreen scrollbar" |
| E2-54 | `fullscreenCopyOnSelect` | `:424` | `:117` | 1 | **存疑** | 批 11（docs/22 T7）：字段＋UiPrefs 访问器（`?? true`）；**批 12（docs/23 §4）**：消费依赖 alt-screen 选区/复制子系统（map/05 S2a-d 未排期）⇒ **窄差 D59** |
| E2-55 | `fullscreenWheelScrollLines` | `:430` | `:119` | 1 | **对齐** | **批 12（2026-10-22，docs/23 T12，裁决⑥）**：数字臂接 `ScrollConfig.from` 第三参（固定行数 `withWheelLines`，accessor 已 clamp 1–100）；auto 臂维持既有 Codex 有界加速模型（窄差 D60＝K38：pi auto 是 mac/SSH 判定＋速率加速 ≤6＋Alt×5 的速度模型，不新造） |
| E2-56 | `extensionChangelogVersions` | `:210-216` | `Settings.java` 字段＋`SettingsAccessors.get/setExtensionChangelogVersion`（仅全局域） | 1 | **对齐** | **L5 W4（2026-11-05，docs/25 §5.1）**：`Map<String,String>` 按 `{source,scope}` 键记每包 lastVersion；消费点 `ExtensionChangelogs.compute`（`ExtensionChangelogsTest` 13 项）；序列化键序紧跟 `lastChangelogVersion`（pi 键序） |
| E2-57 | `sessionShareDestination` | `:229-238` | `Settings.java` 字段＋`SettingsAccessors.getSessionShareDestination`（三值校验，非法回落 `auto`） | 1 | **对齐** | **L5 W4（2026-11-05，docs/25 §5.1/§5.2）**：`auto｜gist｜radius`，pi 缺省 `auto`（`settings-defaults.ts:5`）；消费点 `SessionShareService` 三臂门（gist 跳 Radius／radius 未认证逐字报错不回落／auto 保持旧行为）；`SessionShareServiceTest` +3 项；设置页行 `SettingsItems` "Session share destination" |
| E2-58 | `selfUpdateCommand` | `:286-293` | `Settings.java` 字段＋`SettingsAccessors.getSelfUpdateCommand`（防御性拷贝，仅全局域） | 1 | **对齐** | **L5 W4（2026-11-05，docs/25 §5.4）**：`List<String>` argv；`SelfUpdate.getConfiguredSelfUpdateArgv` 环境变量 `PI_SELF_UPDATE_COMMAND` 优先；消费点 `PackageCommand` 的 `update self`／`update pi` 臂（真执行＋退出码透传＋三占位符）；`{version}` 只作当前版本（**D221**）；`SelfUpdateTest` 4 项 |

**E2 汇总（L5 重测后）：对齐 52 / 缺失 0 / 存疑 5 / 出分母 1 / 合计 58**；**Σ权重 87 / Σ(w×c) 84.5 / 加权 97.1%**
> **L5（2026-11-05，docs/25 W4）新增 3 行**：E2-56 `extensionChangelogVersions`(1)、E2-57 `sessionShareDestination`(1)、E2-58 `selfUpdateCommand`(1)——均缺失→对齐，Σ 84→87、Σ(w×c) 81.5→84.5。分母 54→57（另含出分母的 E2-45 codemode 共 58 行）。批 21 后旧读数：对齐 49 / 存疑 5 / 出分母 1 / Σ84 / 81.5。
> `queueMode`（`:436`）/`websockets`（`:442`）只存在于 `SettingsSchema` 输入侧，`interface Settings`（`:471`）显式 Omit，非 settings.json 键，不列单元。
> 本锚点改判：`compaction`（E2-10）存疑 → **对齐**（modelOverrides 字段＋per-model resolver 接线，A9 闭环）。
> 批 1（2026-10-18，B236/docs/11）：`defaultTools`（E2-35）缺失 → **对齐**（键＋分层 merge＋解析＋消费点全落，窄差 D3 登记）。
> 批 2（2026-10-19，B244/docs/12）：`enableSkillCommands`（E2-31）存疑 → **对齐**（accessor＋设置页＋补全门全落，窄差 D1 登记）。
> 批 11（2026-10-22，docs/22）：**22 行翻动**——核销 2（E2-38/E2-11 账面滞后⇒对齐）；消费链 5（E2-5/E2-47/E2-48/E2-25/E2-33⇒对齐，B15-残留-5 销号，窄差 D52–D54）；声明面 14（缺失⇒存疑：E2-1/14/21/22/23/24/42/44/49/50/52/53/54/55）；E2-45 `codemode` **出分母**（裁决②，R5 面外 B161）。Σ 52.0→67.5（出分母后 67.5/84＝80.4%）。
> 批 12（2026-10-22，docs/23）：**15 行翻动**（全部存疑⇒对齐）＋**表头口径修订（裁决①：TUI 消费点计入）**——核销 3（E2-37 批 9 账面滞后〔裁决②〕；E2-23/E2-24 pi 侧零消费⇒声明面即全量〔裁决③口径先例〕）；TUI 行为键 5（E2-36 双击 Esc／E2-15 外部编辑器／E2-39 编辑器留白／E2-41 补全行数〔裁决④默认 8⇒5〕／E2-40 outputPad 烘焙）；声明面消费点 7（E2-1＋E2-21 changelog 流、E2-42 硬件光标、E2-52 退出两臂、E2-53 滚动条三态、E2-55 滚轮数字臂、E2-44 订阅警告）；窄差 D55–D64（D56 terminal／D57 mermaid／D58 无 WS 传输／D59 选区子系统／D60 auto 加速模型／D61 auto/always 同形／D62 不回溯／D63 纯文本／D64 提示文案）；不动 6 行证据更新（E2-14/E2-49 随 cache-warmer 子系统批）。Σ 67.5→**75.0/84＝89.3%**。另 `setModelThinkingLevel` TUI 入口落地（E2-5 批 11 已对齐，无账面）。
> 批 13（2026-10-23，docs/24）：**2 行翻动**（存疑⇒对齐）——E2-49 `cacheWarming`（+1.0：cache-warmer 子系统全链＋设置页行）、E2-14 `showCacheMissNotices`（+0.5：有载体三门落地，两门无载体登 D67 随载体批次收，裁决⑥）；窄差 D65–D68（abort＝iterator.close／暖选项现读／E2-14 两门无载体／/session 结构差）。Σ 75.0→**76.5/84 ≈ 91.1%**。
> 批 18（2026-10-24，docs/29）：E2-20/E2-26 翻对齐（+2.0×2，settings `npmCommand`/`packages`）。Σ 76.5→**80.5/84 ≈ 95.8%**（缺失清零）。
> 批 21（2026-10-25，docs/32）：E2-9 `theme` 存疑⇒对齐（+1.0，T7/T9/T11——值语义换 pi JSON 主题名/对＋消费链全接）。Σ 80.5→**81.5/84 ≈ 97.0%**。

### E3 会话管理行为（24）

| # | 能力单元 | pi 侧证据 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|
| E3-1 | 新建会话（无参） | `session-manager.ts:1057` `newSession` | `SessionPersistence.java:201` `handle.create` | **3** | 对齐 | — |
| E3-2 | 续最近会话（`-c`） | `main.ts:432-433` → `SessionManager.continueRecent`（`session-manager.ts:1793` → `findMostRecentSession:749`） | `SessionPersistence.java:170` `handle.latest(cwd)` | 2 | 对齐 | A12 已结案 |
| E3-3 | `-r` 交互式会话选择器 | `main.ts:417` `selectSession`（`cli/session-picker.ts` 55 行 + `session-selector.ts` 1,045 + `session-selector-search.ts` 194） | ✅ tui `component/session/`（`SessionSelectorComponent`/`SessionListModel`/`SessionListRenderer`/`SessionSelectorHeader`/`SessionTreeBuilder`/`SessionSelectorSearch`）＋`SessionSelectorRunner`＋coding-agent SPI（批 14，docs/25） | **0（转出 L7）** | **转出** | **L5（2026-11-05，docs/25 §1.5）**：新锚点 `session-selector-search.ts` 的分层评分（名称/正文/模糊三档）是 TUI 屏域重写，选择器本体与搜索排序都在 `pi-java-tui` ⇒ 按 docs/04 归属**转 L7**，L5 保留证据与指针、权重 0、不进本层分母。批 14 后旧读数：对齐 / 权重 2 |
| E3-4 | `--session` 精确/前缀查找 | **路径形快道＋三级阶梯**（`main.ts:252-283`）：路径形（`:253-256`）→ ① `findLocalSessionByExactId`（`:243`/`:260`）→ ② 项目内前缀 `SessionManager.list`（`:263-268`）→ ③ `SessionManager.listAll`（`:273`，跨项目） | `PersistentSessionRepositories.java:59-93` 阶梯（B53）＋`findWithScope` scope 标＋`SessionPersistence.resolveSessionArg`（批 14） | 2 | **对齐** | **批 14（docs/25 T6/T7）**：pi 全序重排＋③ global 臂（提示＋`promptConfirm` fork／`Aborted.` exit 0）＋`SessionResolutionExit` 干净错误面 |
| E3-5 | `--session-id` 精确 ID（缺则建） | `main.ts:437-447` | `SessionPersistence.resolveSessionId`（批 14）＋`RepositoryHandle.findLocalById/createWithId`（T4） | 2 | **对齐** | **批 14（docs/25 T8）**：只项目内精确（pi `:437`）；缺 ⇒ warning 逐字＋带 id 新建（修丢 id）；`assertValidSessionId` 正则逐字入 ArgsParser |
| E3-6 | `--fork` 分叉 | `main.ts:369-381` | `SessionPersistence.resolveFork`（批 14） | 2 | **对齐** | **批 14（docs/25 T9）**：`--session-id` 目标查重（`Session already exists with id '<id>'` exit 1）＋not_found 文案逐字；`validateForkFlags` 互斥 |
| E3-7 | `/clone` 原位复制 | `session-manager.ts:1632` `createBranchedSession` | `SessionCommands.java:48` `forkCopy` | 1 | 对齐 | — |
| E3-8 | `/fork` 从历史用户消息分叉 | `user-message-selector.ts`（155 行） | `PiTuiApp.java`（forkFromMessage）＋`UserMessageSelectorScreen.java` | 2 | **对齐** | **批 10（2026-10-22，B254/docs/21）**：选择器本体＋fork-before＋编辑器回填全落；窄差 D50/D51 登记（同 C 域 #15——设计对账表漏列本行，闭环逐行实算同翻） |
| E3-9 | 会话列表（加强） | `listSessionsFromDir`（`:941`）、`SessionListProgress`（3 参）、`AbortSignal`、`publishPartial`、`listAll` | `RepositoryHandle.listRich/listAllRich`（批 14 T4）→ `JsonlSessionRepository.listRich/listAllRich`（B55 已落：进度＋取消＋并发） | 2 | **对齐** | **批 14（docs/25 T4）**：repo 层能力暴露到句柄面（选择器消费）；sqlite 臂退化（窄差 D74） |
| E3-10 | 导出 JSONL | `core/session-export.ts` | `PersistentSessionRepositories.java:95` | 2 | 对齐 | — |
| E3-11 | 导出 HTML | `core/export-html/`（748 行；新锚点增系统消息/迭代回溯/CJK 强调） | `export/HtmlExporter.java`＋`HtmlSystemMessages.java`＋`MarkdownToHtml.java` | 2 | **对齐** | **L5 W8（2026-11-05，docs/25 §9，B277f）复核到新锚点口径**：系统消息两臂（首条 system 条目＋后续更新合并）、祖先回溯改迭代（20,000 条线性会话不再栈溢出，pi #11225）、read 工具行区间渲染、CJK 强调放宽（**D225**：不引入 JS `marked-cjk-friendly`，以渲染结果判定）；`HtmlExportSystemMessagesTest` 11 项／`HtmlExportDeepChainTest`／`HtmlExportCjkTest` |
| E3-12 | 导入 JSONL | `session-manager.ts` | `PersistentSessionRepositories.java:109` | 1 | 对齐 | — |
| E3-13 | 会话命名 | `session-manager.ts:1304` `appendSessionInfo` | `SessionCommands.java:22` + `AgentSession.java:529` | 1 | 对齐 | **B32** |
| E3-14 | 会话树导航 | `session-manager.ts:1529` `getTree` / `:1579` `branch` | `SessionCommands.java:56` + `RpcDispatcher.java:295` | 1 | 对齐 | — |
| E3-15 | 分支摘要（branch summary） | `core/compaction/branch-summarization.ts:349-353` | agent-core `LlmSummaryGenerator.java:163`（branch-summarization.ts:340-356 对位注释）＋`CompactionService`＋TUI `TreeNavigationFlow` | 2 | **对齐** | **批 21（docs/32 T1b）核销**（账面滞后）：B1 族 agent-core 批 4 已落（生成器＋navigateTree＋`branchSummary` 设置门） |
| E3-16 | 条目标签（labels） | `session-manager.ts:1237/1246` | agent-core `JsonlSessionStorage.java:263/267` | 1 | 对齐 | — |
| E3-17 | 自定义条目（custom entry） | `session-manager.ts:1290` | agent-core `Session.java:183` | 2 | 对齐 | — |
| E3-18 | bash 执行条目 | `session-manager.ts:1071` | `AgentSession.java:1036-1045` + `AgentSessionEvent.BashExecutionUpdate:111` | 1 | 对齐 | — |
| E3-19 | `--no-session` 语义 | `main.ts`（ephemeral） | `SessionSetup.resolveSession:122`（CLI 臂）＋`SessionPersistence.resolvePersistentWeb` no-session 早退（批 14 T14） | 1 | **对齐** | **批 14（docs/25 裁决⑤，B54 销号）**：web 路径 `--no-session` 赢（ephemeral 是更安全一侧）——**设计对账表漏列本行，闭环逐行实算同翻**（批 10 E3-8 先例） |
| E3-20 | `--session-dir` | `session-manager.ts:596` `getDefaultSessionDir` | `AgentSession.java:131/164/180` | 1 | 对齐 | — |
| E3-21 | 按 cwd 分目录 | `session-manager.ts:589/596` | `AgentSession.java:131`（`--path--` 编码） | 2 | 对齐 | — |
| E3-22 | 崩溃恢复（settle 未结操作） | `session-manager.ts:341` `migrateSessionEntries` | `SessionPersistence.java:114` `settleOpenOperation` | 2 | 对齐 | — |
| E3-23 | 会话元数据变更事件 | `session_info_changed`（`types.ts:1575`） | `AgentSession.java:1237`（emit 生产者）＋`SessionEventBridge:123` 扩展桥 | 1 | **对齐** | **批 21（docs/32 T1c）核销**（账面滞后）：B30 已在批 4 台账纠错区销号（生产者早已在），本行未翻 |
| E3-24 | 提示缓存预热 | `core/cache-warmer.ts`（453 行）+ `settings-schema.ts:395` | `CacheWarmer`＋`CacheWarmingEconomics`＋`CacheStats`＋`CacheWarmingBridge`＋装配四面（批 13，docs/24） | 2 | **对齐** | **批 14 核销**：批 13 对账表漏列本行（cache-warmer 子系统即本行内容），闭环逐行实算补翻 |

**E3 汇总（L5 重测后）：对齐 23 / 缺失 0 / 存疑 0 / 转出 1 / 合计 24**；**Σ权重 38 / Σ(w×c) 38.0 / 加权 100%（第八个满分域）**
> **L5（2026-11-05，docs/25 §1.5）**：E3-3 `-r` 交互式会话选择器**转出 L7**（权重 2→0，行与证据保留作指针）——新锚点选择器搜索分层重写属 TUI 屏域。Σ 40→38，分母仍 24 行（计分 23＋转出 1）。批 21 后旧读数：对齐 24 / Σ40 / 100%。
> 批 10（2026-10-22，B254/docs/21）：E3-8 `/fork` 存疑 → **对齐**。
> 批 14（2026-10-23，docs/25）：**7 行翻动**——E3-3 缺失⇒对齐（+2.0，选择器本体）、E3-4/E3-5/E3-6/E3-9 存疑⇒对齐（+4.0）、**E3-19 同翻**（+0.5，B54 销号——设计对账表漏列，批 10 E3-8 先例）、**E3-24 核销**（+2.0，批 13 对账表漏列，cache-warmer 本体已落）。Σ 28.5→**37.0/40 ≈ 92.5%**（余 3.0：E3-15 挂 B1、E3-23 挂 B30）。
> 批 21（2026-10-25，docs/32）：**2 行翻动**——E3-15（+2.0）/E3-23（+0.5）双核销（B1/B30 早已销号，账面滞后）。Σ 37.0→**40.0/40 = 100%（第八个满分域）**。

### E4 资源发现（7）

| # | 能力单元 | pi 侧证据 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|
| E4-1 | skill 发现（目录 + `SKILL.md` + 忽略文件） | `core/skills.ts:168/414`、`resource-loader.ts` | `skill/SkillDiscovery.java:36/51` + `IgnoreFilter.java` | 2 | 对齐 | — |
| E4-2 | skill 注册为 `/skill:<name>` 命令 | `interactive-mode.ts:805-815` | ✅ `SkillCommandItems.java`＋`PiTuiApp.loadSlashItems` | 2 | **对齐** | **批 2（2026-10-19，B244/docs/12）**：补全目录条目＋来源标签 u/p/t 三值子集（裁决⑥，npm/git 复合标签窄差 D2）；pi 从不注册真命令——注册面＝补全＋透传（裁决①），同 C 域 #25 |
| E4-3 | prompt template 发现 + 参数替换 | `core/prompt-templates.ts:222` | `prompt/PromptTemplates.java:47/186` | 2 | 对齐 | **批 3（2026-10-19，B247/docs/13）**：注册面补齐（折叠进本单元，不另计分母）——补全目录模板臂（`PromptTemplateItems`，pi 无门＋u/p/t 标签＋argumentHint 透传）＋dispatch 已注册模板名透传（`CommandRegistry.java`）；记录增 `sourceInfo` 加载期打标（`loadDefaults` user/project、显式 temporary，pi :235-261） |
| E4-4 | theme 发现（JSON + schema + 目录扫描） | `theme/`：`theme.ts` 1,086 + `theme-controller.ts` 253 + `system-theme.ts` 655 + `theme-schema.ts` 146（typebox）+ `theme-tokens.ts` 121 + dark/light.json 156（旧 JSON-schema 文件已删） | `coding.agent.theme` 包 14 件（ThemeColor/Oklab/ThemeColorMath/ThemeToken×56/ThemeJsonValidator/Theme/SystemTheme/Themes/ThemeWatcher/ThemeController/ThemeLoader/ThemeSettings…）＋内建 dark/light.json 逐字拷贝＋tui `TuiThemeBridge`/`ThemeApplicator`/`SemanticColors` 委托 | 2 | **对齐** | **批 21（docs/32 T4–T8，B163 销号）**：色数学经 pi 锚点 tsx 实跑 golden 钉死（okhsl(295 50% 67%)⇒#a798d7 等）；校验恒装（裁决②，无 typebox 懒装缝）；终端 OSC 查询面无（裁决③，窄差 D123） |
| E4-5 | 上下文文件发现（`AGENTS.md`/`CLAUDE.md`） | `resource-loader.ts:185`（5 候选名）+ `loadProjectContextFiles:232` + `findShadowedContextFile:214` + worktree 影子判定（`:252-262`）+ `findGitPaths`（`footer-data-provider.ts:16-48`） | agent-core `prompt/ContextFileDiscovery.java`（5 候选名 / 向上遍历 / canonical 去重 / linked-worktree 影子去重）+ 接线 `AgentSession.java:423-425`（`--no-context-files` 有消费者） | **3** | 对齐 | — |
| E4-6 | 系统提示词文件发现 | `resource-loader.ts:1213` `discoverSystemPromptFile` | `SessionSetup.customPromptFor/appendSystemPromptFor`（发现两臂＋resolvePromptInput file-or-literal，批 21 T3） | 2 | **对齐** | **批 21（docs/32 T3）**：项目 `.pi-java/SYSTEM.md`（信任门）→ `<agentDir>/SYSTEM.md`；APPEND_SYSTEM.md 同形；CLI 值经 resolvePromptInput（现存路径⇒读文件）；/reload 不重读系统提示（窄差 D133） |
| E4-7 | 资源冲突诊断 | `diagnostics.ts`（`ResourceDiagnostic`/`ResourceCollision`） | `skill/ResourceDiagnostic.java`、`PromptTemplates.Diagnostic` | 1 | 对齐 | — |

**E4 汇总（批 21 后）：对齐 7 / 缺失 0 / 存疑 0 / 合计 7 = 100%**；**Σ权重 14 / Σ(w×c) 14.0 / 加权 100%（第九个满分域）**
> 批 21（2026-10-25，docs/32）：**2 行翻动**——E4-4（+2.0，JSON 主题系统 2,417 行域全落＋B163 销号）、E4-6（+2.0，SYSTEM.md/APPEND_SYSTEM.md 发现＋file-or-literal）。Σ 10.0→**14.0/14 = 100%**。

### E5 扩展 API 面（35）

pi 面 = `ExtensionAPI`（`core/extensions/types.ts:1564-1891`）；java 面 = `PiExtension` + `ExtensionContext`（`extension/*.java`）。

| # | 能力单元 | pi 行 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|
| E5-1 | `registerTool` | `:1643` | `ExtensionContext.java:20` `tools()` | **3** | 对齐 | — |
| E5-2 | `registerCommand` | `:1652` | `ExtensionContext.java:23` `slashCommands()` | 2 | 对齐 | — |
| E5-3 | `registerProvider` | `:1830-1831` | `ExtensionContext.java:26` `providers()` | 2 | 对齐 | — |
| E5-4 | 注册技能 | （无独立 API，靠目录） | `ExtensionContext.java:29` `skills()` | 2 | 对齐 | — |
| E5-5 | `unregisterProvider` | `:1846` | ✅ `ExtensionContext.unregisterProvider`（裁决⑥收窄） | 1 | **对齐** | **批 26（docs/37 T8）**；窄差 D153 |
| E5-6 | `registerShortcut` | `:1655` | ✅ `ExtensionContext.registerShortcut`＋`ExtensionShortcuts` 三规则＋TUI 派发缝 | 2 | **对齐** | **批 26（docs/37 T9）** |
| E5-7 | `registerFlag` / `getFlag` | `:1664` / `:1680` | ✅ `ExtensionContext.registerFlag/getFlag` | 1 | **对齐** | 批 16 T1b（loader.ts:331-349/:373-378 对位：default 类型校验抛/所有权门/set-if-absent） |
| E5-8 | `registerMessageRenderer` | `:1687` | ✅ `ExtensionMessageRenderer`＋first-wins＋TUI 消费缝 | 2 | **对齐** | **批 26（docs/37 T10）**；文本级裁决③，窄差 D152 |
| E5-9 | `registerMarkdownTransformer` | `:1690` | ✅ `MarkdownTransformer`＋渲染缝两臂；L5 起上下文带 `messageId`/`timestamp` | 2 | **对齐** | **批 26（docs/37 T11）**；窄差 D150/D151。**L5 W8（2026-11-05，docs/25 §9，B277f）**：`MarkdownTransformContext` 增加可空 `messageId`/`timestamp`——三参 `MarkdownTransformers.applyForEntry` 从持久化条目喂入，实时流式传 `null`（pi `:5350-5370` 同）；`MarkdownTransformContextTest` 5 项。**L5 W6（2026-11-23，docs/19）**：`MarkdownMessageType` 六值＋`MarkdownTransformer.messageTypes()` 缺省三面＋注册两参重载；`ExtensionSurfaceRegistries` 链内按 `context.messageType` 过滤（不命中原样透传）；TUI custom/summary/changelog 面接入（`ChatMessage`/`StartupNotices`）；`MarkdownTransformerSurfaceTest` |
| E5-10 | `registerEntryRenderer` | `:1693` | ✅ `ExtensionEntryRenderer`＋first-wins＋TUI 消费缝 | 2 | **对齐** | **批 26（docs/37 T10）**；窄差 D152 |
| E5-11 | `registerToolRenderer` | `:1696` | ✅ `ToolRendererRegistry`＋`McpToolCallRenderer`＋tui `ToolRenderers` | 1 | **对齐** | 批 16 T4（runner.ts:789-795 责任链逐字——null 直返、`next()` 显式委托；文本级接口裁决⑦，窄差 D92；B204 销号） |
| E5-12 | `sendMessage`（含 `triggerTurn`/`deliverAs`） | `:1703` | ✅ `AgentSession.sendCustomMessage` 五臂＋三缓冲；L5 起 `triggerTurn` 空闲臂走 `PromptPipeline.startRunCustom` | 2 | **对齐** | 批 26（docs/37 T2，存疑→对齐）：pi :2293-2329 逐字序；窄差 D157/D159。**L5 W1（2026-11-05，docs/25 §2，B275）复核**：custom 触发改走启动窗（空发 `before_agent_start` 的旧形已修），settled 延迟表改重入 `sendCustomMessage`（pi :2401） |
| E5-13 | `sendUserMessage` | `:1713` | ✅ `ExtensionContext.sendUserMessage`（归一逐字＋source "extension"） | 2 | **对齐** | **批 26（docs/37 T3）**；D12 注记更新（source 生产者落地） |
| E5-14 | `appendEntry` | `:1719` | ✅ ctx → `AgentSession.appendCustomEntry`（批 15 既有全链） | 1 | **对齐** | **批 26（docs/37 T4）** |
| E5-15 | `setSessionName` / `getSessionName` | `:1726` / `:1729` | ✅ ctx → `AgentSession.setSessionName`/`storedSessionName` | 1 | **对齐** | **批 26（docs/37 T4）**；裁决⑪ |
| E5-16 | `setLabel` | `:1732` | ✅ ctx → `AgentSession.setLabel`＋未寻抛错文案修真 | 1 | **对齐** | **批 26（docs/37 T4）**；裁决⑦ |
| E5-17 | `exec` | `:1735` | ✅ `ExtensionExec`（pi exec.ts 逐字语义；L5 起含 `maxBuffer`/`truncated`/UTF-8 分块） | 2 | **对齐** | 批 26（docs/37 T6）；窄差 D154。**L5 W3（2026-11-05，docs/25 §4，B277a）**：`ExecOptions.maxBuffer`（缺省 256 MiB、越界抛 `IllegalArgumentException` 逐字）＋`ExecResult.truncated`＋stdout/stderr 合并计字节＋截断丢弃不完整 UTF-8 尾＋`truncated && code==0 ⇒ 1`；`ExecMaxBufferTest`／`ExecUtf8BoundaryTest` |
| E5-18 | `getActiveTools`/`getAllTools`/`setActiveTools` | `:1738`/`:1741`/`:1750` | ✅ `AgentSession` 三件套＋`ExtensionContext` 面；L5 起 `getAllTools` 投影 `reachesTools` | 2 | **对齐** | 批 16 T2（agent-session.ts:1483-1531 对位；未知名静默忽略/注册即激活臂/执行查找面接活跃集修真）；批 27：defaultActive 闸落地（D89 收窄）＋投影三字段（D91 收窄）；窄差 D164。**L5 W2（2026-11-05，docs/25 §3，B276）**：`ExtensionToolInfo` 增加可空 `reachesTools` 组件（保留旧构造器）并透传工具本体同一引用（pi `agent-session.ts:1530-1545`）；同名集合重设保持注册表序（Java 已等价，激活序来源差异登 **D219**）。**L5 W6（2026-11-23，docs/19）**：`_restoredToolNames` 对位（`ModelToolControl.restoredToolNames`）——减员仅当被去掉的名属于恢复 loadout 才清 pending（扩展隐藏自身工具不连带丢 MCP）；reload 重绑同步（`SessionReload`）；`RestoredToolLoadoutTest`/`AgentSessionPendingToolsTest` |
| E5-19 | `getSettings` | `:1744` | `ExtensionContext.java:32` `settings()` | 2 | 对齐 | — |
| E5-20 | `getCommands` | `:1753` | ✅ `ExtensionContext.getCommands()` 三源 listing | 1 | **对齐** | **批 23（docs/34 T4）**：扩展编号名＋模板＋`skill:` 前缀（agent-session.ts:3361-3381 序） |
| E5-21 | `setModel` | `:1763` | ✅ ctx → `AgentSession.setModel`＋auth 门（false 不抛） | 2 | **对齐** | **批 26（docs/37 T5）**：pi :3429-3432 逐字；auth 判据读活凭证链（裁决注记） |
| E5-22 | `getThinkingLevel`/`setThinkingLevel` | `:1766`/`:1772` | ✅ ctx → harness/`AgentSession.setThinkingLevel`（双事件桥已在） | 2 | **对齐** | **批 26（docs/37 T5）** |
| E5-23 | `registerMcpServer` | `:1866` | ✅ `ExtensionContext.registerMcpServer`（`PerExtensionContext` 覆盖，三守卫逐字） | 2 | **对齐** | **批 23（docs/34 T1，B218 销号）**：校验失败/他扩展同名/namespace 撞名三抛（loader.ts:471-489 逐字）；注册表安家 `DefaultExtensionContext`；MCP 面见 map/07 #87 |
| E5-24 | `unregisterMcpServer` | `:1869` | ✅ `ExtensionContext.unregisterMcpServer`（所有权门） | 1 | **对齐** | **批 23（docs/34 T1）**：`registry.unregister(name, extensionPath)` 对位 |
| E5-25 | `getMcpServers` | `:1872` | ✅ `ExtensionContext.getMcpServers`（深拷贝 list） | 1 | **对齐** | **批 23（docs/34 T1）**：`registry.list()` 对位 |
| E5-26 | `registerVirtualModel` | `:1883` | ✅ `ExtensionContext.registerVirtualModel`＋`VirtualModelRegistry`＋路由钩全链 | 2 | **对齐** | **批 27（docs/38 T9–T11，B162 销号）**：loader.ts:500-514 对位（route(request,ctx) 适配）；pending 两阶段不移植（同线程先例）；判别式外在化（裁决①） |
| E5-27 | `unregisterVirtualModel` | `:1886` | ✅ `ExtensionContext.unregisterVirtualModel` → 注册表删除（豁免集连动） | 1 | **对齐** | **批 27（docs/38 T11）**；窄差 D169（注销后判别失效直发——外在判别式固有代价） |
| E5-28 | `events`（扩展间 EventBus） | `:1890` | ✅ `ExtensionChannelBus`＋失效退订三路径 | 1 | **对齐** | **批 26（docs/37 T7）**；窄差 D155 |
| E5-29 | 热重载（`/reload` 重载 extensions/skills/prompts/themes + 激活新 defaultTools） | `agent-session.ts:3660`（modifier 合并 `:3662-3680`） | ✅ `SessionReload` 七步序 | 2 | **对齐** | 批 16 T5（:3660-3701 对位；窄差 D90 不重建扩展运行时/D93 可见面收窄/D94 provider 重置烘焙臂；themes 重扫随批 20） |
| E5-30 | 扩展注册 CLI flag | `:1664` + `args.ts:186` | ✅ `ExtensionFlagBinder`＋`--help` 段 | 1 | **对齐** | 批 16 T1c–T1e（args.ts:247-271 三态＋agent-session-services.ts:82-128 绑定＋args.ts:273-283 help 面对位） |
| E5-31 | 扩展 UI 注入（TUI） | `types.ts:149-323` | ⚠️ `TuiExtensionUI`（13 方法：对话四件套＋custom＋notify/setStatus/setWidget/setFooter/setHeader/setEditorText/getEditorText）＋widget/footer/header/状态段注入层；余 15 成员 default＝pi noOp 语义、TUI 臂挂账（docs/28 §4） | **0（转出 L7）** | **转出** | **L5（2026-11-05，docs/25 §1.5）**：新锚点新增 `blocked`、对话框堆叠、`KeybindingHints`，全部是 TUI 渲染/交互面 ⇒ 按 docs/04 归属**转 L7**；API 侧的 `KeybindingHints` 另见 **D220**。批 17 后旧读数：存疑 / 权重 2 |
| E5-32 | 扩展 UI 通道（RPC，9 method） | `rpc-types.ts:253-297` | ✅ `RpcExtensionUI` 九方法 typed 实现＋`RpcDispatcher` 注入（晚绑定修真——context 现读会话字段） | 1 | **对齐** | 批 17（docs/28 T3）：参数键平铺顶层（pi spread 逐字）＋signal/timeout 本地解除（裁决⑦）＋setWidget 工厂臂静默忽略（pi 同缺） |
| E5-33 | 扩展示例库（可执行验收规格） | 新锚点 `examples/`（102 个 `.ts`；L8 分母 88） | `pi-java-examples` 已移植 **88 件**（16 保留＋W1 5＋W2 8＋W3 10＋W4 10＋W5 13＋W6 4＋W7 5＋W8 17），见 docs/07 与 docs/27／51／52／54／55／56／57／58 | **0（转出 L8）** | **转出** | **L5（2026-11-05，docs/25 §1.5）**：examples 验收规格归 **L8**，L5 不保留第二计分入口（避免同一工作计两次）；主流 examples 继续全做 Java 移植，Chord plugin 按 R5 排除。**L8（docs/27）**：新分母 88＝102−8 外部运行时（D232）−1 R5−5 范围面主动（D237）；W0–W8 全部实施（**88/88＝100%**），注册表 70 项、模块 412 测 0 失败、Checkstyle 0 error；仅剩 docs/05 总表刷新（等全仓 `mvn clean verify`）。**2026-11-24 补记（docs/30）**：新锚点重写的 plan-mode／subagent 两件已补齐，D235／D244 保留，读数维持 88/88。旧读数：缺失 / 权重 3 |
| E5-34 | 扩展来源追踪（`SourceInfo`） | `types.ts:1543/2055/2098` | ✅ `ExtensionSourceInfos` 四规则＋注册即盖 sourceInfo 章 | 1 | **对齐** | **批 23（docs/34 T4）**：getDefaultSourceInfoForPath 逐字（builtin:/`<inline:`⇒temporary、`<agentDir>/extensions`⇒user、`<cwd>/.pi-java/extensions`⇒project、包源经元数据携带 origin=package）；`CommandRegistry` 登记目注册即盖章（loader.ts:317 对位） |
| E5-35 | `on()` 返回退订函数 | `types.ts:1569-1636`（41 条 `() => void`） | ✅ `ExtensionContext.on(spec, handler)`（批 4，docs/14 §3.2）→ `AutoCloseable` 退订：按实例移除、空表删键（loader.ts:272-288 逐字语义） | 2 | **对齐** | — |

**E5 汇总（L5 重测后）：对齐 33 / 缺失 0 / 存疑 0 / 转出 2 / 合计 35**；**Σ权重 53 / Σ(w×c) 53.0 / 加权 100%（第十五个满分域）**
> **L5（2026-11-05，docs/25 §1.5/§2–§9）**：E5-31 扩展 UI **转出 L7**（权重 2→0）、E5-33 examples **转出 L8**（权重 3→0）；E5-12 `sendMessage`（W1 custom 触发）、E5-17 `exec`（W3 maxBuffer/truncated）、E5-18 `getAllTools`（W2 reachesTools 投影）、E5-9 markdown transformer（W8 messageId/timestamp）四行证据补到新锚点口径。Σ 58→53（计分 53，转出 5 权重 0），Σ(w×c) 54.0→**53.0** ⇒ 加分母内缺口清零，**满分域第十五个**。批 27 后旧读数：对齐 33 / 缺失 1 / 存疑 1 / Σ58 / 54.0 / 93.1%。
> 批 16（2026-10-23，docs/27）：**5 行翻动**——E5-7/E5-30 缺失→对齐（T1 flag 面）、E5-18 缺失→对齐（T2 激活门三件套）、E5-11 缺失→对齐（T4 registerToolRenderer，B204 销号）、E5-29 存疑→对齐（T5 /reload 七步序，B246 销号）；E8-7 注记行随翻（不计入分母）。
> 批 23（2026-10-25，docs/34）：**5 行翻动 +5.5**——E5-23（+2.0）/E5-24/E5-25（+1.0×2）缺失→对齐（T1 扩展 MCP 三件，B218 销号）、E5-20 缺失→对齐（+1.0，T4 getCommands 三源序）、E5-34 存疑→对齐（+0.5，T4 `ExtensionSourceInfos` 四规则）。未加权计数逐行实算收平：批 17 两翻（E5-31 缺失→存疑、E5-32 存疑→对齐）当时未入汇总行（基数 11/21/3 滞后，实为 12/20/3），本批按行实算 17/16/2。
> **批 26（2026-10-28，docs/37）：14 行翻动 +22.0**——E5-5/6/8/9/10/13/14/15/16/17/21/22/28 十三行缺失→对齐、E5-12 存疑→对齐（T1–T11 全落）；E5-26/27 裁决①挂账（收编 B162）；新窄差 D150–D159（docs/04 §4 批 26 段）；E5-31 维持存疑挂账、E5-33 维持 F 类。
> **批 27（2026-10-28，docs/38）：2 行翻动 +3.0**——E5-26（+2.0）/E5-27（+1.0）缺失→对齐（B162 整域：tool-search＋virtual-models＋nested-tool-calls，B162 销号、D7 销号、D89/D91 收窄）；新窄差 D160–D171（docs/04 §4 批 27 段）；E5-31 维持存疑挂账、E5-33 维持 F 类。
> **L8 前置包（2026-11-09，docs/50 B284/B285）**：本表 35 行不增不减（下表按 pi `ExtensionAPI` 的能力单元计分，宿主上下文/只读会话面不在其中）。补落 19 个宿主成员，均为对齐：`ExtensionContext` 10 项（`getModel`/`modelRegistry`/`getContextUsage`/`compact`/`reload`/`shutdown`/`isIdle`/`getSystemPrompt`/`isProjectTrusted`/`newSession`，实现簇 `ExtensionHostOperations`＋`ExtensionHostCompletion`）、`ExtensionSessionView` 9 项（`getBranch`/`getEntry`/`getLabel`/`getLeafEntry`/`getSessionFile`/`getCwd`/`getSessionId`/`getLeafId`/`getTree`，`DefaultExtensionSessionView`）。`modelRegistry.complete` 走 `ModelCompletion`＋`AssistantResponseCollector`（`LlmSummaryGenerator` 同步改委托）；`newSession` 复用 `SlashContext.onSwitchSession`。窄差 D233（无 `findOfType`/`classify`）、D234（无 `newSession.setup`）。
> **L8 分母修正（2026-11-09，用户裁决 D237）**：`overlay-test`／`overlay-qa-tests`（W5）、`snake`／`space-invaders`（W6）、`mac-system-theme`（W7）五件出分母——无可证明的宿主行为或平台无对位，且 overlay 全参受 D99 约束。examples 分母 93→**88**；本表 E5 段行数不变（examples 是转出行）。W5 余 13 件、W6 余 4 件、W7 余 5 件仍按文本级/序列级断言实施。详情见 docs/07 §3、docs/27 §2.4b/§2.5。
> **L8 W2（2026-11-09，docs/51）**：生命周期/压缩 8 件落 `pi-java-examples`（plan-mode utils/index、reload-runtime、trigger-compact、custom-compaction、send-user-message、system-prompt-header、handoff）——`PlanModeUtils` 33 条破坏性＋50 条白名单正则逐字、`planModeTools/normalModeTools` 保序去重、持久化 `toolsBeforePlanMode` 空时略键、恢复只扫 `plan-mode-execute` 之后的助手消息；reload 走 `terminate`＋`agent_settled` 的 `expandPromptTemplates` 命令派发；压缩接管走 `SuppliedCompaction`（`fromHook=true`）；handoff 分支投影按压缩条目＋`firstKeptEntryId` 切片。窄差 D235（主题/删除线降级纯文本）、D236（加载器同步方言）。注册表 27 项，模块 **125 测 0 失败**。

### E6 包管理器（18）

| # | 能力单元 | pi 侧证据 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|
| E6-1 | `install` 本地源 | `package-manager.ts:112` | `pkg/PackageManager.install`（local 臂校验存在，文案逐字）＋CLI 面 | 2 | **对齐** | **批 19（2026-10-24，docs/30 T1/T4）** |
| E6-2 | `install` http(s) URL | `package-manager.ts` | `SourceParser`（https ⇒ git 源，pi parseSource 对位） | 2 | **对齐** | **批 19（T4，裁决④）**：旧 JAR 下载臂随 `ExtensionPackageManager` 删除退役 |
| E6-3 | npm 源（版本/range/pinning） | `package-manager.ts:139-147` | `pkg/HttpNpmResolver.java`＋`pkg/Semvers.java`（semver4j 适配）＋`NpmResolver` seam | **3** | **对齐** | **批 18（2026-10-24，docs/29 T3，裁决①③）**：HTTP registry 直拉（pinned 直拉约定 URL／range maxSatisfying／SRI 校验）；npm CLI 臂留 seam；窄差 D102/D104 |
| E6-4 | git 源 | `package-manager.ts` | `pkg/GitPackageStore.java`＋`pkg/GitRunner.java` | 2 | **对齐** | **批 18（docs/29 T4，裁决②）**：spawn 系统 git 命令表逐字（clone／checkout ref／ensureGitRef marker 恢复／update 双臂／remote HEAD／removeGit 修剪／temporary 刷新静默保留缓存）；窄差 D103 |
| E6-5 | 作用域 user/project/temporary | `package-manager.ts:135` | `pkg/SourceScope.java`＋`SourceResolver`（信任门逐字）＋`InstallLayout`（temporary sha256-8 检出） | 2 | **对齐** | **批 18（docs/29 T2/T5）**；窄差 D109 |
| E6-6 | 资源过滤 | `package-manager.ts:187-194` | `pkg/ResourcePatterns.java`（四符代数逐字）＋`MinimatchLite`＋`PackageFilter` 三支 | 2 | **对齐** | **批 18（docs/29 T5）**；窄差 D110 |
| E6-7 | 资源优先级（5 档） | `package-manager.ts:171-184` | `PathMetadata.resourcePrecedenceRank` 逐字＋`PackageManager.toResolvedPaths`＋T6 会话装配消费 | 2 | **对齐** | **批 18（docs/29 T5/T6，裁决⑨：旧 USER→PROJECT 直扫退役，project 压 user 行为变化钉死）** |
| E6-8 | 忽略文件 | `package-manager.ts:206` | `pkg/PackageIgnore.java`（三文件名＋拍平加前缀，JGit IgnoreNode 承载） | 1 | **对齐** | **批 18（docs/29 T5）**；窄差 D107 |
| E6-9 | 进度回调 `onProgress` | `package-manager.ts:96` | `pkg/ProgressEvent.java`＋`ProgressCallback`＋`withProgress`（start/complete/error 三型发射） | 1 | **对齐** | **批 18（docs/29 T4/T5，裁决⑪口径：发射面齐即翻）**；**批 19**：CLI 消费面落（START 行 plain，D116）＋T7 启动更新通知第二消费者。**L5 W8（2026-11-23，docs/19）**：`result` 型＋逐包 from→to（`ProgressEvent.result`/`PackageUpdater`，git 7 位截断、配置序）；CLI 四臂汇总；`PackageUpdateResultTest`。capture 输出面就绪（`GitRunner` 非交互 env／尾部 8000／凭据提示），TUI 无安装触发点（窄差 **D278**） |
| E6-10 | `update self` / `update pi` | `package-manager-cli.ts:449`（self-update 执行段 `:218`）+ `utils/windows-self-update.ts`；本锚点新增旧版本清理 `pruneManagedReleases:137` | ⚠️ `PackageCommand` self 臂＝恒不可用说明＋exit 1（pi unknown 安装形态臂对位） | 2 | **对齐** | **批 22（docs/33 T2，裁决①）终裁**：pi-java 无 npm/managed 分发形态（本地构建/Native Image，无远程制品仓）⇒ pi 的未知形态臂即终局行为；npm/managed/pruneManagedReleases 永远不适用；D115 保留 |
| E6-11 | `update --extensions` | `package-manager-cli.ts:449` | `pkg/PackageUpdater.java`（并发 4 闸/首错 detached/npm 分批/git pinned 参与）＋CLI 面 | 2 | **对齐** | **批 19（docs/30 T3/T4，裁决⑥）**；窄差 D113（npm 逐包顺装）。**L5 W8（2026-11-23，docs/19）**：离线/warned/无更新/有更新四臂逐字（`PackageCommand`）；git clean 失败发 progress 警告并保留 marker（`GitPackageStore`）；`PackageCommandRunTest` |
| E6-12 | `update --models`（模型目录刷新） | `package-manager-cli.ts:458` + `core/remote-catalog-provider.ts` | `PackageCommand` --models 短路臂（settings/trust 之前，15s 超时＋错误聚合逐字） | 1 | **对齐** | **批 19（docs/30 T4）**：`ModelCatalogRefresh` 缝复用（批 15 先例） |
| E6-13 | `config` TUI（Tab 切作用域、逐资源开关） | `package-manager-cli.ts:813` + `config-selector.ts` | `core/ConfigResourceWriteBack.java`＋tui `ConfigSelectorComponent`/`ConfigSelectorModel`＋SPI 壳 | 2 | **对齐** | **批 19（docs/30 T5+T6，裁决①全做）**：双份 resolve／Tab 切域门／三态覆写真值表／搜索保头；java 独有 `enable\|disable` 便利臂保留（不计分母） |
| E6-14 | 持久化到 `settings.packages` | `package-manager.ts:112` | `SettingsManager.setPackages/setProjectPackages`（字段级 merge 落盘，未知键保留）＋`pkg/PackageConfigWriter`（身份去重/原位替换/追加） | **3** | **对齐** | **批 19（docs/30 T1+T2，裁决③）** |
| E6-15 | pi manifest 读取 | `core/pi-manifest.ts` | `pkg/PiManifest.java`（pi-manifest.ts 35 行逐字）＋`PackageResourceCollector` manifest 臂消费 | 2 | **对齐** | **批 19 终判（docs/30 §1.5）**：机制＋收集消费批 18 已落；pi `list` 无独立 manifest 标记（唯一标记＝`(filtered)` 对象形判定）⇒ 展示面无残件 |
| E6-16 | `remove` / `uninstall` | `package-manager.ts:118` | `pkg/PackageManager.remove` 三臂＋`HttpNpmResolver.uninstall`（目录删除，D113）＋CLI 面 | 2 | **对齐** | **批 19（docs/30 T1/T4）** |
| E6-17 | 安装失败不阻塞启动＋启动警告 | `package-manager.ts:98-112,1371-1454`；`resource-loader.ts:115-133,562-566,732-736` | `pkg/ResolvedPaths.installFailures`＋`pkg/PackageInstaller`（新拆件）＋`core/PackageInstallWarnings`＋`ExtensionLoading` 汇入 `startupDiagnostics`＋`ConfigCommand` 打 `Warning:` 行 | 2 | **对齐** | **L5 W5（2026-11-05，docs/25 §6.1，B279 销号）**：单包安装失败记 failure 并跳过其资源、其余照常解析；`onMissing=error` 仍抛 `Missing source:`；三档警告文案逐字（user 无 `--local`／project 带 `--local`／temporary「Check the source and try again.」）；`PackageInstallFailureTest` 8 项 |
| E6-18 | temporary 源自动刷新 | `package-manager.ts:1437-1449,2137-2163` | `pkg/GitPackageStore.refreshTemporaryGitSource`（commit-ref 预检）＋`HttpNpmResolver.hasAvailableUpdate`＋`PackageUpdater.reportUnchangedNpmUpdates` | 1 | **对齐** | **L5 W5（2026-11-05，docs/25 §6.2，B280 销号）**：temporary git 臂即使 `pinned` 也刷新 moving branch，只有 ref 是 7–64 位十六进制且 HEAD 已命中才跳过网络；temporary npm 未固定版本⇒按 `name@latest` 重装，失败静默保留缓存；`update --extensions` 的「宣告但没变」progress 消息逐字；`TemporarySourceRefreshTest` 9 项＋`PackageUpdateMessageTest` 3 项；npm CLI 特有行为不适用登 **D222** |

**E6 汇总（L5 重测后）：对齐 18 / 存疑 0 / 缺失 0 / 合计 18 = 100%**；**Σ权重 34 / Σ(w×c) 34.0 / 加权 100%（第十一个满分域）**
> **L5（2026-11-05，docs/25 W5）新增 2 行**：E6-17 安装失败不阻塞启动＋启动警告(2)、E6-18 temporary 源自动刷新(1)——均缺失→对齐，Σ 31→34。批 22 后旧读数：对齐 16 / Σ31 / 100%。
> 批 22（2026-10-25，docs/33）：E6-10 存疑⇒对齐（+1.0，自更新终裁裁决①——恒不可用臂＝pi 未知形态臂终局）。Σ 30.0→**31.0/31 = 100%**。

### E7 RPC 面（7）

| # | 能力单元 | pi 侧证据 | pi-java 侧证据 | 权重 | 判定 | 台账 |
|---|---|---|---|---|---|---|
| E7-1 | RPC 命令集（pi 33 / java 33） | `rpc-types.ts:22-74` 33 个 `type` | `RpcCommand.java:23-55` 33 个 `@JsonSubTypes`（含 `ClearQueue:236`，`:298` 分发） | **3** | 对齐 | B34 闭环，两边集合逐一对上；**批 3（2026-10-19，B247/docs/13）**：`get_commands` 线格式对齐——`data` 包 `{commands}` 键（rpc-types.ts:241）、条目 `(name, description?, source, sourceInfo)`、去内置（pi 语义＝可经 prompt 调用）；~~扩展臂随 B221（窄差 D5）~~ **批 23（docs/34 T4）扩展臂落地**：登记目＋`:N` 撞名编号（runner.ts:805-840 逐字）＋`buildCommands` 第一臂（rpc-mode.ts:684-690——`source:"extension"`＋per-command sourceInfo），**批 3 窄差 D5 销号** |
| E7-2 | `extension_ui_request/response` 双向通道 | `rpc-types.ts:253-297`（9 method） | `RpcExtensionUI.java`（九方法 typed，参数平铺＝pi spread）＋`RpcDispatcher` `pendingUiRequests` 按 id 路由＋new_session 重绑 | 2 | **对齐** | **批 20（docs/31 T3 核销）**：生产者＝批 17 `RpcExtensionUI`（行注「无生产者」已过时）；`ExtensionUiWireParityTest` 钉九 method 键名/三 response 形。**L5 W5（2026-11-23，docs/19）**：替换臂统一 `rebindSession`（订阅/UI/诊断各一次）；`ctx.shutdown()` 空闲退出（`RpcMode.shutdownRequested/awaitIdle`＋`activeCommands` 门）；会话层 reload 双门；`SessionShutdownHook` 首信号清理（重复强退登 **D274**）；`RpcIdleShutdownTest`/`StartupDiagnosticsDedupTest`/`SessionReloadSessionGateTest` |
| E7-3 | `get_state` 状态字段 | `rpc-types.ts:96-109`（`model?: Model` 对象） | `RpcDispatcher.buildState`＋`RpcModel.java`（全对象）＋`AgentSession.storedSessionName`＋`harness.getMessages()` | 2 | **对齐** | **批 20（docs/31 T2）**：**B31/B32/B33 全销**——model 全对象（cost −1⇒0/compat NONE⇒省略/无模型⇒键省略）、sessionName stored 缺席化＋--name 写 session_info、messageCount 工作副本口径；窄差 D118/D121/D122 |
| E7-4 | RPC 事件线格式 | `modes/json-event.ts` | `mode/JsonEventMapper.java` | **3** | **对齐** | **批 20（docs/31 T4 核销）**：行注的 **B27/B28/B29 早在包④（RPC 重试面，2026-09-19）闭环**、台账重建（258b29b5）时已清出——行注滞后修正；`JsonEventParityTest` 钉 message_update 拍平/toolcall_start 补 id+toolName＋错位错文逐字/透传 |
| E7-5 | RPC 命令线的 `Instant` 序列化 | pi 无此问题 | `rpc/JsonlWriter.java` | 1 | 对齐 | **B52 已修** |
| E7-6 | RPC `prompt` 回执 `disposition` | `rpc-types.ts:118` `PromptDisposition`（＝`"handled"\|"queued"\|"started"`，agent-session `:310-311`） | `RpcDispatcher`（prompt/steer/follow_up 全透传 `QueuedInputDisposition`）＋`AgentSession` 扩展命令臂＋queueUserInput 全序 | 1 | **对齐** | **批 20（docs/31 T1，B237 销号）**：`handled` 两臂落地——扩展命令即执行（CommandRegistry EXTENSION 标签）＋input 事件吞没（steer/followUp 同过）；扩展命令入队错文逐字 fail |
| E7-7 | 思考档 RPC 按模型能力过滤 | `agent-session.ts:2726-2753`（`cycleThinkingLevel` 先 `supportsThinking()` 否则 `undefined`；`getAvailableThinkingLevels` 走 `getSupportedThinkingLevels(model)`）；`rpc-mode.ts:502-512`（无级别⇒`null`、过滤集） | `RpcSessionPayloads.cycleThinking`／`availableThinkingLevels` 改走 `ThinkingCommands.availableLevels(session)` | 1 | **对齐** | **L5 W9（2026-11-05，docs/25 §10，B259 销号）**：非 reasoning 模型⇒`get_available_thinking_levels` 返 `["off"]`、`cycle_thinking_level` 返 `null`；reasoning 且 thinkingLevelMap 缺 xhigh/max ⇒ 过滤集不含两档且轮转跳过；无模型⇒七值全集（pi 同）；`ThinkingRpcLevelsTest` 钉四臂 |

**E7 汇总（L5 重测后）：对齐 7 / 缺失 0 / 存疑 0 / 合计 7 = 100%**；**Σ权重 13 / Σ(w×c) 13.0 / 加权 100%（第六个满分域）**
> **L5（2026-11-05，docs/25 W9，B259 销号）新增 1 行**：E7-7 思考档 RPC 按模型能力过滤(1)——缺失→对齐，Σ 12→13。批 20 后旧读数：对齐 6 / Σ12 / 100%。

---

## G. 主流新增子系统（MCP / codemode / tool-search / virtual-models / nested-tool-calls）

这些是旧基准**不存在**的 pi 侧子系统（新包＋新扩展），均在 `bin pi` 主流路径上（`src/extensions/index.ts` 注册为 builtin 扩展，每会话加载）。
**MCP 面（G-1..G-5）的判定、证据与 LOC 整体在 `map/07-mcp.md`**；本表保留行与判定作汇总指针。tool-search、virtual-models 和 nested-tool-calls 已有 Java 实现；codemode 按 R5 出分母。

| # | 能力单元 | pi 侧证据 | 权重 | 判定 | 说明 |
|---|---|---|---|---|---|
| G-1 | MCP 客户端 + 协议 + 连接运行时 | `packages/mcp`（3,244）＋ `extensions/mcp/runtime.ts`·`index.ts`（1,344） | 2 | **对齐** | **明细见 map/07**：客户端/协议/运行时已落；builtin 工厂接线批 24 落地（**B221① 销号**——六事件订阅＋注册同步全通） |
| G-2 | MCP 传输（stdio / streamable-http / in-memory） | `packages/mcp/src/transports/*` | 2 | **对齐** | **明细见 map/07**（三条传输全落） |
| G-3 | MCP OAuth（discovery + RFC 9207 + client ID metadata + callback server） | `packages/mcp/src/oauth/*` ＋ `extensions/mcp/oauth.ts` | 1 | **对齐** | **明细见 map/07**（两半全落；两侧均未端到端实测） |
| G-4 | `mcp.json` 配置 + `pi mcp` 子命令 + 审批 UI | `extensions/mcp/config.ts` 242、`cli.ts` 599、`ui.ts` 259；`main.ts:617` | 2 | **对齐** | **明细见 map/07**：配置面与 `pi mcp` 五个子命令已落（`subcommand/Mcp*`）；管理器 UI 批 24 落地（**B214 销号**——文本级 `McpManagerView`） |
| G-5 | MCP 工具暴露（`codemode`/`deferred`/`direct`/`hidden`）+ 工具/资源接入模型 | `core/mcp-servers.ts`（346）、`extensions/mcp/tools.ts`、`resources.ts` | 2 | **对齐** | **明细见 map/07**：exposure ADT 与 `AgentTool` 适配全落；激活路径依赖 B161/B162（B203） |
| G-6 | codemode 沙箱运行时（quickjs-wasi host/worker/protocol/prelude） | `packages/codemode`＋`extensions/codemode/execute.ts` | **0（R5）** | **面外** | 不对齐、不进新分母 |
| G-7 | codemode 工具（执行 JS、描述/inlineBudget、`mode: on\|only`、renderer） | `extensions/codemode/tool.ts`、`renderer.ts`；`settings-schema.ts` | **0（R5）** | **面外** | 不对齐、不进新分母 |
| G-8 | `tool_search` 工具（BM25 排序 + 按需加载 deferred 工具） | `extensions/tool-search/`（265 行） | 2 | **对齐** | **批 27（docs/38，B162 销号）**：`toolsearch` 包逐字（tokenizer/BM25/文档构建/工具定义）＋`builtin:tool-search` 装配＋MCP ensureDiscoveryActive deferred 臂。**L5 W7（2026-11-05，docs/25 §8，B277e）复核到新锚点口径**：`tokenize` NFC⇒边界正则⇒小写⇒非词字符替换⇒ASCII 快路径/`BreakIterator`；`ToolSearchDocument` 独立 `namespaceText`（名称不再进 `text`）；`Bm25Ranker` 分字段（名称权重 3／命名空间 0.5／长度只归一描述，排序键 exact→covered→score，本地名全命中加奖励）；删 `ToolSearchTool.isToolSearchTool`（pi 已删该导出）；**D224** 登记 UAX#29 与浏览器词典分词的无空格连写差异 |
| G-9 | 虚拟模型（registry + route + 状态条目） | `core/virtual-models.ts`（238 行）＋ `ExtensionAPI.registerVirtualModel:1883` | 2 | **对齐** | **批 27（docs/38）**：`core/virtual/` 包（注册表/路由/分支态条目）＋扩展面两件；窄差 D160/D163/D169–D171 |
| G-10 | 嵌套工具调用（`ctx.executeTool()`、`nestedCalls`、大小上限） | `core/nested-tool-calls.ts`（263 行） | 1 | **对齐** | **批 27（docs/38）**：`NestedCallRecorder`＋`NestedToolCallRunner`＋宿主缝＋扩展面；窄差 D161/D162/D166–D168 |

**G 当前口径**：G-1..G-5 只作 map/07 指针，不重复计分；G-6/G-7 按 R5 权重 0；G-8/G-9/G-10 在旧基线为对齐。新权重汇总待全层重测后计算。
> **L5（2026-11-05，docs/25 W7）**：计分三行（G-8/G-9/G-10）Σ权重 5、Σ(w×c) 5.0 ⇒ **加权 100%**；G-8 证据补到新锚点口径（W7 Unicode 分词＋分字段 BM25），G-9/G-10 复核无改动。

> **模块归属**：MCP 面的 Java 代码主在**新模块 `pi-java-mcp`**（主源 10,853 行）；工具与资源的 `AgentTool` 适配在本模块 `extension/mcp`（1,762 行）—— `AgentTool` 在 agent-core，而 `pi-java-mcp` 看不见它（`ai ← mcp`）。映射裁决与 B205 见 map/07。
> 部分落地的行记「存疑」（形状/一半存在），**不拆行**（拆行会改权重层归属）。
> 其余「其它」新增面**已折叠进既有单元**，不另计：`defaultTools` 的 `+name/-name` → **E2-35/A-20**；`/reload` 激活新加入工具 → **E5-29**；RPC `prompt` disposition → **E7-6**；`/login` 提供 Radius 与 MCP 设置 → **C-18**；fullscreen 默认 → **E2-51**；`codemode` 设置键 → **E2-45**；`--no-mcp` → map/07。

### E8 边缘/面外子系统（与 E3/C/G 重叠，不计入模块合计）

| # | 能力单元 | pi 侧证据 | 权重 | 判定 |
|---|---|---|---|---|
| E8-1 | 提示缓存预热 | `core/cache-warmer.ts` 453 行（已计入 E3-24） | 2 | **对齐**（随 E3-24，批 14 核销） |
| E8-2 | bug 上报（`/bug`） | `core/bug-report.ts` 375 + `bug-report-upload.ts` 37 + `modes/interactive/bug-report.ts`（已计入 C-9） | 1 | **对齐**（随 C-9，批 15） |
| E8-3 | 崩溃日志（crash log） | `core/crash-log.ts` **170 行** | 1 | **对齐**（批 15 T1/T2：`CrashLog` 本体＋启动提示/未捕获钩/`/import` fatal/`/bug` 建议；D81 死终端面不做） |
| E8-4 | 扩展加载器依赖延迟（jiti lazy / Bun·SEA static） | `core/extensions/jiti-loader.ts` 3 + `jiti-static-loader.ts` + `virtual-modules.ts` 38 | 1 | **缺失（不适用）** |
| E8-5 | ~~`experimental/micro`~~ | **整块被 `7fd478a2e` 删除 ⇒ R1 作废（权重 0，移出分母）** | ~~1~~ | **作废** |
| E8-6 | WSL / zip 工具 | `utils/wsl.ts` + `utils/zip.ts` | 1 | **缺失**（zip 已随批 15 T5 收编〔`core/util/ZipArchives`，裁决① JDK 形 D79〕；余 wsl——java 无 WSL 调用面） |
| E8-7 | 系统提示词分节构建与差分 | `core/system-prompt.ts`（229 行） | 1 | **对齐**（批 16 T3：构建/校验/diff 侧既有，本批接生产者——`before_agent_start` 可变 sections 写回 harness→装配；段补丁消息进转录全链通）。**L5 W11（2026-11-23，docs/19）**：preamble/tools/docs 文本按 `a00a5048d` 收紧（品牌 pi-java 与真实 docs 路径保留）；`SystemPromptsTest` |

**E8 汇总（不计入模块）：对齐 3 / 缺失 3 / 存疑 0 / 作废 1**；**Σ权重 7 / Σ(w×c) 4.0 / 加权 57.1%**（批 15：E8-2/E8-3 对齐、E8-1 随 E3-24 已对齐——旧行漏算 E8-1，逐行实算更正）

### L5 新单元（2026-11-23 收口，`docs/19` §2.2）

| # | 能力单元 | pi 证据 | 权重 | 判定 | 证据 |
|---|---|---|---:|---|---|
| N-1 | 会话 cwd 缺失 Continue/Fork/Cancel | `core/session-cwd.ts:40-57`；`main.ts:739-760,6840` | 2 | **对齐** | `SessionCwd`/`SessionCwdPrompter`/`SessionPersistence.attachOpened`＋tui `SessionCwdPromptRunner`；启动期三臂逐字（非交互 `Error: Session cwd does not exist: <cwd>` exit 1）；会话内 `/resume` `/import` 走非交互错误臂（窄差 **D277**）；`SessionCwdTest` |
| N-2 | 每提示前记 thinking level＋模型回退上报 | `core/agent-session.ts:662-706,1979`；`core/sdk.ts:217-231`；`main.ts:927` | 2 | **对齐** | `VirtualModelSelections.getBranchSelection`＋`SessionSelectionRestore`＋`SessionSelectionRecorder`（run 起点按分支 clamp 写 thinking）；不可用模型 warning `Could not restore model p/m[. Using p/m]` 进去重诊断；`SessionSelectionRestoreTest`/`StartupDiagnosticsDedupTest` |
| N-3 | 会话替换诊断／空闲 shutdown／信号关停 | `core/agent-session-runtime.ts:127`；`rpc/rpc-mode.ts:754`；`print-mode.ts:56-70` | 2 | **对齐** | 诊断按 `type\0message` 去重＋替换继承（`SessionDataViews.carryReportedDiagnosticsFrom`）；`RpcMode` shutdownRequested/awaitIdle＋activeCommands；`SessionShutdownHook` 首信号清理（重复强退登 **D274**）；`RpcIdleShutdownTest` |
| N-4 | llama.cpp 默认端口 9931 | `extensions/llama/provider.ts:25` | 1 | **出分母（R2／F1）** | Java 无 llama 扩展（R2 范围外）；本地 OpenAI 兼容服务经 `models.json` 已可接 |
| N-5 | dropped-reasoning 转录提示 | `interactive-mode.ts:497-523,4384` | 1 | **对齐** | `tui/util/ReasoningDropNotice`＋`CacheNoticeRenderer`（门 `showCacheMissNotices`、同类计数不增即抑制）；`ReasoningDropNoticeTest` |
| N-6 | `pi update` 逐包版本 | `package-manager.ts:1269-1330`；`package-manager-cli.ts:1058,1133` | 1 | **对齐** | `ProgressEvent.result`＋四臂；`PackageUpdateResultTest`/`PackageCommandRunTest` |
| N-7 | 登录 URL 协议/控制字符清洗 | `utils/web-url.ts:8-20` | 1 | **对齐** | `cli/WebUrl`（仅 http/https、控制字符替换）＋AuthLogin/TUI 两消费点；`AuthCommandsTest` |

**新单元合计：Σ权重 10（计分 9；llama 1 按 F1／R2 出分母）／Σ(w×c) 9.0。**

---

## 整块视图（非独立计分）

**L5 收口（2026-11-23，`docs/19`）：Σ权重 461 / Σ(w×c) 461.0 = 100%**
> 逐域实算：A 62.0/62、B 15.0/15、C 38.0/38、D 83.0/83、E1 10.0/10、E2 87.0/87、E3 38.0/38、E4 14.0/14、E5 53.0/53、E6 34.0/34、E7 13.0/13、G 5.0/5，合计 452.0；新单元 9.0（N-1..N-3、N-5..N-7；N-4 llama 出分母）。无缺口行；窄差 D274／D275／D277／D278 均已登记（D276 未用）。

**模块合计（L5 重测后，2026-11-05）：Σ权重 452 / Σ(w×c) 449.5 = 99.45%**
> 逐域实算：A 62.0/62、B 15.0/15、C 38.0/38、D 83.0/83、E1 10.0/10、E2 84.5/87、E3 38.0/38、E4 14.0/14、E5 53.0/53、E6 34.0/34、E7 13.0/13、G 5.0/5。E8 按既有口径不计入模块。
> 唯一缺口是 **E2 的 5 行存疑**（E2-22 `enableInstallTelemetry`／E2-32 `terminal`／E2-43 `markdown`／E2-50 `websocketConnectTimeoutMs`／E2-54 `fullscreenCopyOnSelect`，合计 −2.5），均为已登记的平台/终端能力窄差，属预期状态。分母变化：转出 E3-3(2)＋E5-31(2)＋E5-33(3)＝−7；新增 E2×3＋E6×2＋E7×1＝＋7，净持平 452。
> 旧读数（批 27 后）：424.0/452＝93.81%。

整块视图不再重复计分。examples 只在 E5-33 保留一个计分入口；扩展 UI 只在 E5-31 计分。JSON 主题、包管理、会话选择器等已有对应细单元，不再保留“整块全缺”的旧结论。

旧基线最终量化快照见 docs/05；新基线分母须在逐行重测和去重后重新计算。

## 新锚点 `a00a5048d` 重测（2026-11-21 预审计 → 2026-11-24 P12 正式）

> 本节保留预审计过程；最终发布读数见本图「加权汇总」段（2026-11-24 P12）。

- **L5 投影：439.5/462 ≈ 95.1%**（旧锚点正式读数 449.5/452＝99.45%）。区间 94.7%–95.6%。
- **既有单元重开约 27 权重**：B-7 `auth login/logout`(2)、C-1/C-5/C-10/C-18/C-22（2+1+2+2+2）、E2-14(1)、E2-49(2)、E5-9(2)、E5-18(2)、E6-9(1)、E6-11(2)、E7-2(2)。预计 −8～−12 分；涉及 B、C、E2、E3、E5、E6、E7 域，A/D/E1/E4/G 不变。
- **新增约 10 权重**：会话 cwd 缺失的 Continue/Fork/Cancel(2)、每提示前记 thinking level＋模型回退上报(2)、会话替换诊断/空闲 shutdown/信号关停(2)、llama 默认端口 9931(1)、dropped-reasoning 转录提示(1)、`pi update` 分项版本(1)、登录 URL 协议/控制字符清洗(1)。预审计中几乎全未实现。
- **工具语义不计入本层**（find/grep/read/edit/bash/truncation 的损失已在 `map/03` 计入，避免重复）。
- examples（E5-33）仍转出 L8；正式行级重判归 P12。口径见 [`../05-module-alignment-map.md` §1.2](../05-module-alignment-map.md)。
- **收口（2026-11-23，`docs/19`）**：13 个重开单元全部恢复「对齐」，7 个新单元落地（N-1..N-7；N-4 llama 按 F1／R2 出分母）⇒ **461/461＝100%**（462 预期减 1）。行为不变量保持（工具名/参数、slash 集合、RPC 33 命令、JSONL 线形、扩展注册面不变，无新模块）；新增窄差 D274（重复信号强退）、D275（/export OSC8）、D277（会话内 cwd 三臂非交互臂）、D278（capture 无 TUI 安装触发点）。
