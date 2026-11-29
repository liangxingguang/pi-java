# 17 - B296 R7 Mermaid 图渲染对齐包设计稿

> **状态：待用户审核（docs/00 §2 步骤 3 闸门）。审核通过前不写代码。**
>
> 目标锚点：pi `a00a5048d`（`CURRENT_PI_PIN`）。拟登记工单 **B296**（关闭后回填 `docs/04`、`docs/05`、`docs/09`、`docs/map/05`）。
>
> 本稿只覆盖 **R7/D309**（TUI Mermaid 围栏图渲染）；不改 `markdown.mermaid` 设置键与设置页（已接通），不碰 S28/B294 HTML 导出、T6/B295 语法高亮、codemode 脚本渲染，也不做 mermaid.js/SVG/headless 浏览器路线。

## 1. 目标与计分影响

| 单元 | 现状 | 目标 | 权重 | 本包增量 |
|---|---|---|---:|---:|
| R7 Mermaid 图渲染 | 缺失；` ```mermaid ` 围栏按普通代码块渲染，D309 登记 | 对齐：顶层 mermaid 围栏替换为 Unicode 终端图，模式/宽度/警告回退/主题色到位 | 1 | +1.0 |

- 全仓读数：`1,376.5/1,386`（99.3%）→ `1,377.5/1,386`（99.4%）。
- L7 读数：`242.5/252`（96.2%）→ `243.5/252`（96.6%）。
- 未加权：`144/153`（94.1%）→ `145/153`（94.8%）；非对齐计分单元 `9 → 8`。

> 若 §6 的 D2/D3/D4 走保守分支（无真实宽度、无 streaming、无 class/hyperlink），R7 只能判「部分对齐（形状差）」，增量为 +0.5，并登记新窄差 **D324**；本稿推荐完整分支，按上表 +1.0 计。

## 2. pi 事实清单（锚点 `a00a5048d`）

### 2.1 依赖与渲染器形态

- `packages/coding-agent/package.json:58`：`"lovely-mermaid": "0.3.3"`。
- `lovely-mermaid@0.3.3/package.json`：`type=module`、`dependencies` 为空、`license=Apache-2.0`、`engines.node>=18`。
- `lovely-mermaid@0.3.3/dist/index.js:35`：`export function render(src)`；`:1-6` 为多文件 ESM import/re-export，不能直接当单文件脚本喂给 QuickJS，实施时需一次性 bundle 成 IIFE 并 vendor 产物。
- `lovely-mermaid@0.3.3/dist/ansi.js:6` `DEFAULT_THEME`，`:43` `toAnsi(art, theme)`；角色为 `border/text/edge/edgeLabel/title`，span 另带 `classes`/`href`。
- `lovely-mermaid@0.3.3/dist/width.js:14`：`const segmenter = new Intl.Segmenter('en', { granularity: 'grapheme' });`——**模块加载即取用**，无 `Intl.Segmenter` 会直接失败。

事实结论：pi 用的不是 mermaid.js/SVG/浏览器渲染，而是零依赖纯 JS 终端文本渲染器；`render()` 产 `plain/styled/width/warnings/classDefs`，样式与 OSC 8 由消费层决定。

### 2.2 `createMermaidMarkdownTransformer`

`packages/coding-agent/src/modes/interactive/components/mermaid.ts`（96 行）：

- `:11-14` 选项：`getMode()` + 可选 `theme`；
- `:16-18` `isMermaid(token)`：`lang.trim().split(/\s+/,1)[0].toLowerCase() === "mermaid"`（只认顶层 code token）；
- `:20-38` `codeSpan(line)`：空行用 `\u00a0`；反引号围栏取「最长连续反引号 +1」；首尾反引号加 padding；每行包成 inline code 以保住空格与 box-drawing 字符；
- `:40-63` `themedLines(art, theme)`：角色映射 `border→borderMuted`、`text→text`、`edge→accent`、`edgeLabel→text`、`title→1;accent`；仅当终端支持 hyperlinks 才保留 `span.href`，且只给 `text` 角色加 OSC 8；结果交给 `toAnsi`；
- `:68-76` 早退：`mode==="off"`、消息类型非 `user/assistant/summary`、`isStreaming && mode!=="streaming"` ⇒ 原文透传；
- `:78-94` `Marked.lexer(markdown).map(...)`：非 mermaid token 原样回 `token.raw`；`render(token.text)` 为空或 `art.width > context.availableWidth` ⇒ 原文；非 streaming 且有 warnings ⇒ 原文 + `Mermaid diagram not rendered: <第一条>(+N more)` 的 codeSpan 行；否则各行 codeSpan 以两个空格 + 换行拼接，末尾补 `\n`。

### 2.3 设置与 golden 夹具

- `packages/coding-agent/src/core/settings-manager.ts:1435-1438`：`getMermaidRenderingMode()`，`off/final` 直传，其余（含缺省）回落 `streaming`；`:1440-1445` setter。
- `packages/coding-agent/test/mermaid.test.ts:30-166` 共 10 组：Unicode 替换（`:31`）、不支持/过宽原文回退（`:43`）、pie 等新增类型（`:51`）、角色主题色（`:60`）、author class 覆盖（`:79`）、hyperlink 能力门控（`:94`）、streaming 半图（`:114`）、class 赋值图（`:120`）、警告回退与多警告摘要（`:129/:145`）、模式与消息类型门控（`:155`）。

## 3. pi-java 现状与差距

1. `docs/map/05-tui-web.md:63` 将 R7 判「缺失」，`D309` 记「pi 依赖 JS 包，Java 无等价库；围栏按代码块渲染」；`docs/09:41` 同判。§2.1 的取证推翻了「无等价库」——pi 用的是可 vendor 的零依赖纯 JS 渲染器。
2. `pi-java-tui/src/test/java/com/pijava/tui/component/MarkdownRendererTest.java:254-259` 现有断言就是 `graph TD` 原样代码块；这是待翻正的 RED 夹具。
3. 设置面已齐：`Settings.java:281` 的 `mermaid` 字段、`SettingsCompactionAccessors.java:90-117` 的 getter/setter、`SettingsItems.java:87-89` 的 `off/final/streaming` 开关、`SettingsActionHandler.java:61` 均已接通；本包只消费 `getMarkdownMermaid()`，不再改设置键。
4. 变换链已齐：`MarkdownTransformers.java:20-70` 串行链；`PiTuiApp.java:121/444` 随会话装/重注 `session::markdownTransformers`；`MessageBubble.java:174/196` 在渲染前应用。但 `MarkdownTransformers.apply` 当前恒传 `isStreaming=false`、`availableWidth=-1`（`:56-58`），不满足 pi 的 streaming 与宽度门控。
5. 渲染原语已齐：`InlineMarkup.java:14,126,145-146` 已有 `[link=href]` OSC 8 臂，`[bold]`/`[italic]`/`[#RRGGBB]` 亦在用；`TerminalCapabilities` 已探测 hyperlinks。零 Maven 新依赖，`pi-java-tui/pom.xml` 已显式依赖 `pi-java-codemode`。
6. 实测限制：当前 `QuickJsEngine` 的 `Intl=undefined`、`Intl.Segmenter=false`（JDK 25 + jshell 通过 `JsEngine.evaluate` 探测）；直接 vendor `lovely-mermaid@0.3.3/dist/*.js` 会在 `width.js:14` 抛错。B294/B295 已验证 vendor JS + Java wrapper 的路线可行。

## 4. 改动方案（推荐 B1）

### 4.1 资源与依赖

- 以 `lovely-mermaid@0.3.3` 为唯一来源，一次性生成单文件 IIFE（构建期用 esbuild/rollup，产物入库），落到 `pi-java-tui/src/main/resources/tui/lovely-mermaid-0.3.3.js`；同时 vendor `LICENSE.lovely-mermaid`（Apache-2.0）与 `NOTICE.lovely-mermaid`（注明源自 xai-org/grok-build 的 Apache-2.0 布局算法）。
- bundle 前置一个 `Intl.Segmenter` 兼容 shim：保留 `segment()` ⇒ `{segment}` 迭代形状；默认实现按 code point 切分，并带 emoji modifier/ZWJ/VS16 的最小合并规则。对普通 Mermaid 标签（ASCII/CJK/box-drawing）与 pi 等价；极端 ZWJ emoji 标签若与 UAX #29 不同，登记窄差 D324（权重 0）。
- 锁 sha256 写入资源头注释；运行时零网络、零 npm 依赖；不改 `pom.xml`（外部依赖变更仅为 vendor 资源，需本闸门批准）。

### 4.2 新增类（`com.pijava.tui.component`）

1. `TuiMermaidRenderer`：持有 `JsEngine` 与 bundle 源；`MermaidArt render(String source)` 返回 `plain/styled/width/warnings/classDefs`，`null` 表示无图；异常吞掉并回 `null`，与 pi 的 best-effort 同形。public record：`MermaidSpan(text, role, classes, href)`、`MermaidClassStyle(fill, stroke, color, bold)`。
2. `MermaidTheme`：5 个角色 → `ThemeToken`（`borderMuted/text/accent/accent+1`），并提供 span → markup 的 `[hex]`/`[bold]`/`[link=...]` 序列化；`classDefs` 的 `fill/stroke/color/bold` 尽最大努力覆盖；背景色填充若无 markup 承载则登记 D324。
3. `MermaidMarkdownTransformer implements MarkdownTransformer`：`messageTypes()` 显式 `USER/ASSISTANT/SUMMARY`；构造接 `Supplier<String> getMode`、`Supplier<Integer> availableWidth`、`Supplier<Boolean> isStreaming`；复刻 §2.2 的门控、顶层围栏切分、宽度/warning 回退、inline code 行拼接。
4. `MarkdownTransformers` 增 `apply(..., boolean isStreaming, int availableWidth)` 重载；`MessageBubble` 的 live assistant（`messageId==null`）传 `isStreaming=true`，持久化条目传 `false`；宽度由 `ChatViewportElement.flatten(contentWidth)` 处的 supplier 现读，拿不到时回落 `80` 并登记窄差。

### 4.3 修改现有类

- `PiTuiApp.java:121/444`：内置 transformer 前置于会话链（先内置、后扩展，便于扩展覆盖），两处注入同形；`switchSession` 后自然跟随。
- `MarkdownRendererTest.java:254-259`：翻正为「渲染出 box-drawing 行、无 `` ```mermaid ``」；保留 unsupported/oversized 原样夹具。
- `TuiMermaidRenderer` 结果按 `(source, mode, theme, width, streaming)` 做 owner 级缓存，绑定 `MarkdownRenderCache`，主题/宽度变化自动失效。

### 4.4 明确不做

- `mermaid.js`、SVG/HTML、headless Chrome、WASM 路线；
- 把 `lovely-mermaid` 的 Sugiyama 布局/解析器移植成 Java（代码量与偏差风险都远大于 vendor）；
- 改 `markdown.mermaid` 设置键、设置页文案与 accessor；
- `getLanguageFromPath` 63 项扩展名表、T6/S28 既有高亮；
- `R22`/`R27` 启动公告与 3D 彩蛋。

## 5. 测试计划与验收

1. **RED-first**：先把 `mermaid.test.ts:30-166` 的 10 组转成 Java 断言（`MermaidMarkdownTransformerTest`），接实现前必须红；`MarkdownRendererTest` 的 mermaid 原样断言同步翻红。
2. `TuiMermaidRendererTest`：flowchart `A[Start]-->B[Done]` 的 `┌───────┐` / `│ Start ├───▶│ Done │`；pie `████`；state/class/ER 各一组；`render("")=null`；无 `Intl.Segmenter` 时 shim 生效；bundle 源码与 LICENSE 存在且 sha256 匹配。
3. `MermaidMarkdownTransformerTest`：`off/final/streaming` × `isStreaming` 门控；三类消息类型放行/thinking/custom/changelog 透传；`gantt` 不支持与 `maxWidth=10` 过宽原文；不完整围栏 streaming 出 `───▶`；warning 回退与 `(+1 more)`；class 赋值、author class 颜色、`[link=...]` 能力门控；行尾两空格硬换行。
4. **变异探针**：去掉 shim ⇒ renderer 测试红；把宽度门改成恒真 ⇒ oversized 测试红；把 `codeSpan` 的空行 `\u00a0` 去掉 ⇒ 空行高度测试红；把模式门去掉 ⇒ `off` 测试红；把 `[link=]` 去掉 ⇒ hyperlink 测试红。
5. 静态与构建：JDK 25；`mvn -pl pi-java-tui -am test`；checkstyle ≤500 行/文件、无 `System.out.println`；真实终端冒烟（docs/00 §5b）：流式半图→终态图/警告回退稳定、`/settings` 切 `Mermaid diagrams` 即时生效、滚动不乱；全仓 `mvn clean verify -Dfrontend.skip=true`。
6. 验收标准：上述 golden 全过；`docs/map/05-tui-web.md` R7 行翻正为「对齐」、D309 关闭；若任一 D 走保守分支则改判 +0.5 并登记 D324。

## 6. 风险与待拍板事项

| # | 决策点 | 建议 |
|---|---|---|
| D1 | vendor `lovely-mermaid@0.3.3` bundle＋`Intl.Segmenter` shim，还是 Java 重写/换 mermaid.js？ | 建议 vendor；零依赖、与 pi 同版，shim 可控；换路线会丢对拍基线 |
| D2 | `availableWidth` 从哪来？ | 建议从 `ChatViewportElement.flatten(contentWidth)` 注入 supplier，缺失回落 80 并登记窄差；不建议恒 `Integer.MAX_VALUE`（过宽图无法回退） |
| D3 | streaming 标志怎么来？ | 建议用 `messageId==null` 判 live assistant 并给 `MarkdownTransformers` 加显式重载；不建议全按 final（会丢 streaming 半图） |
| D4 | class/hyperlink 保到什么程度？ | 建议角色色＋classDef 前景/加粗＋`[link=]` 能力门控；背景填充若无可承载 markup 则登记 D324，不单开 markup 协议 |
| D5 | 内置 transformer 与扩展链顺序？ | 建议内置前置、扩展后置（pi `createMarkdownTransform` 的链语义）；两处注入同形 |
| D6 | 缓存作用域？ | 建议 owner 级（绑 `MarkdownRenderCache`），键含 source/mode/theme/width/streaming；非静态全局 |

## 7. 台账回填（审核通过并实施后）

- `docs/map/05-tui-web.md`：R7 行翻正为「对齐」，渲染域加权 `39.0→40.0`、合计 `242.5→243.5`、L7 `96.6%`；D309 关闭，新窄差按 §6 落 D324（权重 0）。
- `docs/05` §1/§1.1、`docs/09` §1/§3、`docs/04` §0 与 `docs/map/ANCHOR.md` 同步复算：全仓 `1,377.5/1,386`（99.4%）、未加权 `145/153`（94.8%）。
- B296 关闭，新工单从 **B297** 起；按 `docs/04` §6 删除本稿（历史在 git）。
