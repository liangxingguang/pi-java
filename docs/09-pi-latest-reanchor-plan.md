# 09 - 未对齐项清单（目标锚点 a00a5048d）

> 【背景摘要】本稿只保留**尚未对齐**的单元与仍可动作的窄差；已对齐或已完成的批次记录全部移除，历史在 git。
>
> 读数真源：`docs/05` §1（发布读数）；逐行证据：`docs/map/05-tui-web.md`、`docs/map/04-coding-agent.md`；未结项权威表：`docs/04` §1。当前锚点 `a00a5048d`（`CURRENT_PI_PIN`）。范围裁决（R1/R2/R5 等）见 `docs/04` §3，本稿不复写。

## 1. 剩余差距总览

> L0–L6 与 L8（88/88，按件）已全部对齐，不在本稿范围。

| 层 | 发布读数 | 未对齐项 |
|---|---:|---|
| L7 TUI/web（map/05） | **247.5/250＝99.0%** | 3 个非对齐计分单元（§3.1）；R22/R27 品牌面出分母；§3.2 开放缺口已清 |
| **全仓 L0–L7** | **1,381.5/1,384＝99.8%** | 仅 L7 |

## 2. L5 coding-agent（458/458＝100%）

settings 四条已清：E2-32／E2-54 对齐、E2-43 重判、E2-50 按 R5 出分母（`map/04` E2 处置表）。

### 2.1 仍可动作的窄差

无。

## 3. L7 TUI/web 未对齐（2.5 分）

> 151 个计分单元中 3 个非对齐（对齐 148，未加权 148/151＝98.0%）。R22/R27 按 pi 自身品牌面出分母。逐行证据与 D 账见 `map/05`。
>
> 锚点 `a00a5048d` 逐项复核后，本轮对 §3.1 可修项实施修复：K5／S32／R12／R13／R28 翻正为对齐（平台键位与 newline 分流、登录 URL 复制、工具卡流式计时、bash 增量与排队区、生产 onEntry 终态去重均已落地并有定向测试），S2／S28／T11 维持部分对齐（形状差）。读数按逐行复算 239.5/252（＋4.0）。
>
> 2026-11-28：K19 滚轮归一化按 pi `wheel-scroll.ts` 模型移植（速度加速 ≤6 行、macOS/SSH 平台分支、Alt+wheel×5、数字臂固定行数），部分对齐（形状差）→对齐；读数 241.0/252（＋1.5）。同日 S2 补齐双击选词/三击行选/拖选边缘自动滚动，残余收窄为图像协议子集，维持部分对齐（读数不变）；S28 按 pi vendor highlight.js 11.9.0 收口（＋0.5），读数 241.5/252。
>
> 2026-11-29：B295 T6 vendor highlight.js 10.7.3，补 27 scope→ThemeToken/Style 映射、eager 语言白名单（无自动侦测）与 owner 级四元组缓存；部分对齐（形状差）→对齐，读数 242.5/252（＋1.0）。
>
> 2026-11-29：B296 R7 vendor `lovely-mermaid@0.3.3` IIFE＋`Intl.Segmenter` shim，补会话级内置 transformer、现读模式/宽度、流式半图与警告回退、角色/class 主题色及 `[link=]` 能力门控；缺失→对齐，读数 243.5/252（＋1.0），D309 关闭，背景填充与极端 ZWJ emoji 分段残差登记 D324（权重 0）。
>
> 2026-11-29：B297 K12 `Ctrl+Z` 挂起收口——OS 原生 win32 门默认键、`SuspendController` 编排（非守护保活、`SIGINT` ignore/restore、终端 restore→`kill(0,SIGTSTP)`→resume）、FFM `kill`/`signal` 绑定；缺失→对齐（＋1.0），读数 244.5/252，D316 关闭、外部 `kill -TSTP` 自动恢复登记 D325（权重 0）。
>
> 2026-11-29：B298 S2 图像协议收口——Kitty `a=t` 传输一次＋`a=p` placement-only、`crop` 按 `y/h/r` 源窗滚动裁剪、每帧 `deleteAllKittyPlacements`、离屏 16 张/32MB/64MB 预算淘汰、退出 `d=A` 清理；部分对齐（形状差）→对齐（＋1.0），读数 245.5/252；CJK 选词词典差异与 iTerm2 部分滚动近似登记 D326（权重 0）。
>
> 2026-11-29：B299 R30 应用层行缓存收口——`ViewportRowCache` 按消息/draft 引用、宽度、per-card 展开态与图片设置复用 flatten 产物（行数组/消息行区间/图片锚点），内容未变帧跳过 `TextLayout.wrap`、仅写视口行；缺失（窄差 D）→对齐（＋2.0），读数 247.5/252（未加权 148/153＝96.7%）。
>
> 2026-11-29：B301 R22/R27 按 pi 自身品牌面出分母——pi-java 以 `PiJavaBrand`／`BrandAnnouncement`／`BrandLogoOverlay` 与隐藏命令实现自有公告、header 和彩蛋，不复制 pi 品牌；分母 252→250、分子 247.5 不变，读数 247.5/250（未加权 148/151＝98.0%）。

### 3.1 非对齐计分单元

| 域 | 编号 | 判定 | 权重 | 当前缺口 |
|---|---|---:|---:|---|
| 屏幕/面板 | S2 | 对齐 | 2 | 2026-11-29 随 B298 收口：Kitty 传输一次＋placement-only 重绘、`cropKittyImageLine` 等价源窗裁剪（`ImageRenderSupport.crop`）、每帧清 placement、离屏缓存三档预算与退出 `d=A` 清理；双击选词/三击行选/拖选边缘自动滚动同前。残余 CJK 选词 `BreakIterator` 词典差异与 iTerm2 部分滚动整图重绘登记 D326（权重 0）。 |
| 屏幕/面板 | S28 | 对齐 | 1 | 2026-11-28 随 B294 收口：vendor highlight.js 11.9.0 经 `HljsHighlighter`/QuickJS 产出 `hljs-*` span（含 v11 复合类），补 `.hljs*` CSS 与 9 个 `--syntax*` 变量；golden 对拍 java/python/json 与 `highlightAuto` 全过。原 D-W8-3 关闭。 |
| 屏幕/面板 | S32 | 对齐 | 1 | `LoginDialogScreen` 已保存 `authUrl`，Ctrl+X 复制完整 URL 并渲染 `Copied URL to clipboard`／失败提示；设备码路径按 pi 不提供 URL 复制。 |
| 渲染特性 | R7 | 对齐 | 1 | 2026-11-29 随 B296 收口：vendor `lovely-mermaid@0.3.3` IIFE＋`Intl.Segmenter` shim，`TuiMermaidRenderer`／`MermaidTheme`／`MermaidMarkdownTransformer` 覆盖模式/宽度/流式/警告回退/主题色/hyperlink 门控，内置 transformer 随会话前置且现读 `markdown.mermaid`；D309 关闭，残余 D324（权重 0）。 |
| 渲染特性 | R12 | 对齐 | 2 | `ToolRunning` 实时卡原地更新＋`Elapsed X.Ys` 计时，终态转 `Took X.Ys` 无重复；事件级对位 pi `isPartial`。窄差：无 1Hz 定时重绘（仅事件到达时刷新）。 |
| 渲染特性 | R13 | 对齐 | 2 | `executeBash` 传 `outputSink` 每 chunk 发 `BashExecutionUpdate`；TUI `BashRunning` 卡原地累积、挂排队区，`EntryAppended` 与生产 `onEntry` 两条终态路径均去重收口。 |
| 渲染特性 | R28 | 对齐 | 1 | `PendingQueueView` 增 `runningCards` 组件槽，bash 流式期间挂卡、终局移出；与 R13 同批交付。 |
| 渲染特性 | R30 | 对齐 | 2 | 2026-11-29 随 B299 收口：`ViewportRowCache` 缓存 flatten 产物（行/消息行区间/图片锚点），命中时跳过 `MessageBubble.lines`＋`TextLayout.wrap`，逐帧仅写视口行；输入按消息/draft 引用、宽度、per-card 展开态、图片设置失效。`ChatViewportRowCacheTest` 5 用例全过。 |
| 渲染特性 | R33 | 缺失（窄差 D） | 1 | ASCII/字素快路径与 `Text.setText` 性能契约无 Java 等价（D287–D288）。 |
| 键绑定/交互 | K5 | 对齐 | 2 | `FOLLOW_UP` 按 `windowsKeybindings` 分流（Windows/WSL ⇒ Ctrl+Q，其余 Alt+Enter）；`isNewlineEnter` 收窄为 Shift+Enter／LF，followUp 不再被提前吞掉。窄差：设置页提示仍硬编码 Alt+Enter。 |
| 键绑定/交互 | K12 | 对齐 | 1 | 2026-11-29 随 B297 收口：`app.suspend` 默认 `ctrl+z`（仅 OS 原生 win32 无键）；`SuspendController` 顺序 `ignoreSigint→restore→kill(0,SIGTSTP)→resume→restoreSigint`，异常逆序清理、重入门、非守护保活；FFM `kill`/`signal` 懒加载，Windows 只上屏提示。外部 `kill -TSTP` 不做（D325，权重 0）。 |
| 键绑定/交互 | K19 | 对齐 | 3 | `WheelScrollAccelerator` 精确移植 pi 模型：事件间隔速度加速（≤6 行）、单 notch 突发不加速、`defaultAccelerate()` 在 macOS 本地终端返回 false（SSH 视为未知平台）；`PiTuiLauncher` 按 `fullscreenWheelScrollLines` 数字/auto 分流；`GlobalKeyRouter` 应用 SGR Alt 位 ×5 与 invert。`WheelScrollAcceleratorTest` 7 用例＋`PiTuiAppScrollTest` 6 用例全过。 |
| TUI 组件 | C21 | 缺失（窄差 D） | 1 | render 只读/缓存契约：TamboUI 组件协议不可改，无应用层接缝（D287–D288）。 |
| 主题/样式 | T6 | 对齐 | 2 | 2026-11-29 随 B295 收口：27 scope→ThemeToken/Style 映射；vendor highlight.js 10.7.3 eager 白名单（无自动侦测），span/实体解析成 Segment；`CodeHighlighterCache` 按 `(code, lang, theme, languageCount)` 四元组 owner 缓存；编辑器词法器保留并统一读色板。 |
| 主题/样式 | T11 | 部分对齐（形状差） | 1 | 已修半面：`TerminalColors.parseOscReply` 解析 OSC 10/11/4（BEL/ST、hex6/12、rgb），`ThemeController` 暴露注入缝。残余：TamboUI 后端无 OSC 查询发送面，仍走 COLORFGBG／tier-3（D123）。 |

**权重 3 剩余差异项**：无（26 条权重 3 单元全部对齐；K19 于 2026-11-28 收口，C16／T2 于 2026-11-26 收口，证据见 `map/05` 对应行）。

### 3.2 开放缺口（已收口）

无。E5-31（余 7 个无 TUI 面的成员登记窄差 D323，权重 0）、B38、B39、B46、B145 均已对齐：B39 压缩窗口 Esc ⇒ `abortCompaction`；B38 压缩成功后按上下文条目整表重建并追加摘要卡/成本通知、中止/错误文案逐字；B46 TUI 消费工具执行实时卡（终态条目去重）；B145 补启动后台目录刷新点。

## 4. 关闭口径

1. 逐项修完后回填对应 `docs/map/` 行、`docs/05` §1 与 `docs/04` §1，读数按加权公式复算。
2. 无法消除的差异登记 D 窄差后再复算；未编号前不进入发布读数。
3. 范围裁决（R1/R2/R5、模型可见面优先等）维持 `docs/04` §3，不因本稿变化；R22/R27 属 pi 自身品牌/彩蛋面，按面外项出分母，不登记 D。
4. 验证：分模块 `mvn test -pl <module> -am`；收口时全仓 `mvn clean verify -Dfrontend.skip=true`（零错误、零告警）。
