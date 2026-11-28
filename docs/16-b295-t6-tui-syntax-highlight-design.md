# 16 - B295 T6 TUI 语法高亮主题映射对齐包设计稿

> **状态：待用户审核（docs/00 §2 步骤 3 闸门）。审核通过前不写代码。**
>
> 目标锚点：pi `a00a5048d`（`CURRENT_PI_PIN`）。拟登记工单 **B295**（关闭后回填 `docs/04`、`docs/05`、`docs/09`、`docs/map/05`）。
>
> 本稿只覆盖 **T6**（TUI 语法高亮主题映射）；`getLanguageFromPath` 63 项扩展名表、HTML 导出高亮（S28/B294）、codemode 脚本渲染均不在本包。

## 1. 目标与计分影响

| 单元 | 现状 | 目标 | 权重 | 本包增量 |
|---|---|---|---:|---:|
| T6 语法高亮色板 | 部分对齐（形状差），九类词法、无 grammar/27 键映射 | 对齐：27 scope 键映射＋hljs grammar＋保守回落＋缓存 | 2 | +1.0 |

- 全仓读数：`1,375.5/1,386`（99.2%）→ `1,376.5/1,386`（99.3%）。
- L7 读数：`241.5/252`（95.8%）→ `242.5/252`（96.2%）。

> 校正：既有材料写「28 键」，按锚点 `theme.ts:894-920` 逐行点数实为 **27 个 scope 键**，本稿以 27 为准。

## 2. pi 事实清单（锚点 `a00a5048d`）

### 2.1 27 键 scope → 主题映射

`packages/coding-agent/src/modes/interactive/theme/theme.ts:887-930`，`buildCliHighlightTheme(t)` 逐字：

| scope | 目标 | scope | 目标 |
|---|---|---|---|
| `default` | `text` | `keyword` | `syntaxKeyword` |
| `built_in` | `syntaxType` | `literal` | `syntaxNumber` |
| `number` | `syntaxNumber` | `regexp` | `syntaxString` |
| `string` | `syntaxString` | `subst` | `text` |
| `comment` | `syntaxComment` | `doctag` | `syntaxComment` |
| `meta` | `muted` | `function` | `syntaxFunction` |
| `title` | `syntaxFunction` | `class` | `syntaxType` |
| `type` | `syntaxType` | `tag` | `syntaxPunctuation` |
| `name` | `syntaxKeyword` | `attr` | `syntaxVariable` |
| `variable` | `syntaxVariable` | `params` | `syntaxVariable` |
| `operator` | `syntaxOperator` | `punctuation` | `syntaxPunctuation` |
| `emphasis` | italic | `strong` | bold |
| `link` | underline | `addition` | `toolDiffAdded` |
| `deletion` | `toolDiffRemoved` | — | — |

9 个 `syntax*` token 定义于 `theme-tokens.ts:80-88`；`t.fg` / `bold` / `italic` / `underline` 见 `theme.ts:297-324`。缓存按 Theme 对象身份失效（`:889-890,924-930`）。

### 2.2 `highlightCode` 与保守回落

`theme.ts:932-955`：

1. `validLang = lang && supportsLanguage(lang) ? lang : undefined`（`:938`）；
2. **禁止自动检测**（注释 `:939-944`：实例会把散文误判为 AppleScript/LiveCodeServer）；
3. 无合法语言或异常 ⇒ 逐行 `theme.fg("mdCodeBlock", line)`（`:941-944,951-954`）；
4. 有效语言 ⇒ `highlight(code,{language:validLang,ignoreIllegals:true,theme:getCliHighlightTheme(theme)}).split("\n")`（`:945-950`），多行 scope 逐行独立带 ANSI。

`CodeHighlighter`（`:962-989`）按 `(code, lang, theme, languageCount)` 四元组缓存，owner 级而非进程级；`languageCount` 纳入键是因为延迟 grammar 会改变嵌入语言高亮。

### 2.3 grammar 与 span 解析

`packages/coding-agent/src/utils/syntax-highlight.ts`：

- `:1-51`：`highlight.js/lib/core.js` ＋ 21 个 eager 语言（bash/c/cpp/csharp/dart/go/groovy/java/javascript/json/kotlin/lua/nix/perl/php/python/ruby/rust/scala/swift/typescript），寄存器语言顺序见 `:25-47`；`package.json:54` 版本 **10.7.3**。
- `:55-70`：`loadAllHighlightLanguages()` 延迟 `import("highlight.js/lib/index.js")`，失败亦 resolve。
- `:82-138`：`hljs-` 前缀取第一个 class（`:85-99`）；scope formatter 三级查找：精确 → `.` 前缀（`title.function_`）→ `-` 前缀（`:101-124`）；scope 栈自顶向下取首个 formatter，否则 `theme.default`（`:126-138`）。
- `:140-205`：逐字符扫 `<span>` / `</span>`，`&` 实体解码（`decodeHtmlEntityAt`），`flushText()` 对文本按 `\n` 逐行套 formatter、空行不染色。
- `:207-227`：`highlight` / `supportsLanguage` / `getHighlightLanguageCount`。

### 2.4 对拍夹具

`test/syntax-highlight.test.ts:17-154`：21 eager 语言（测试列 20，缺 json）、`ada` 延迟后可用、实体解码、未映射 scope 继承父格式、TS `const value=1`、Python 多行 docstring 精确 6 行、无 scope 标识符保守 `text`、diff 围栏 `toolDiffAdded/Removed`、JS 正则→string、Python `@decorator`→muted、HTML `<div>`→keyword。

`test/code-highlighter.test.ts:18-70`：缓存四元组失效、codemode 渲染只调用一次 highlight、write 增量渲染的调用次数。

## 3. pi-java 现状与差距

1. `pi-java-tui/src/main/java/com/pijava/tui/component/SyntaxHighlighter.java`（187 行）：九类 accessor  reads `ThemeToken.SYNTAX_*`（`:44-87`），`variableColor()` 从未被 `highlight()` 使用；`highlight(line, base)`（`:96-168`）为 6 分支手写词法，无语言参数、无跨行状态、无缓存、无 hljs scope。
2. `MarkdownRenderer.java:140-158`：`emitCode` 的高亮门仅判 `!language().isEmpty()`（`:145-147`），**未做 `supportsLanguage` 白名单**；`highlightLine`（`:161-173`）把 Segment 转 `[#hex]` markup。
3. `MarkdownTheme.java:24-36`：10 键＋`codeBlockIndent`；pi 的 15 键缺 `bold/italic/underline/strikethrough/highlightCode`（pi `theme.ts:1066-1084`）。
4. `ThemeToken.java:89-106,207-215,270-278`：9 个 `SYNTAX_*` 双向映射齐全；27 个 hljs scope 名需由 9 token＋`TEXT/MUTED/TOOL_DIFF_ADDED/TOOL_DIFF_REMOVED`＋Style 修饰表达。
5. `EditorElement.java:11,126-135`：编辑器当前行也消费 `SyntaxHighlighter`。
6. `dev.tamboui.style.Style`（0.4.0）已支持 `bold()` / `italic()` / `underlined()` / `addModifier`，**无需扩展 Segment 模型**即可表达 emphasis/strong/link。
7. 依赖：`pi-java-tui/pom.xml:24-28` → `pi-java-coding-agent` → `pi-java-codemode`（`coding-agent/pom.xml:24-28`）；`JsEngine` 是 public API，可传递可见。B294 的 `HljsHighlighter` 也是 public，但其 `render()` 只产 HTML、且 lang 为空时自动检测（与 T6 相反）。

## 4. 改动方案（推荐 B1）

### 4.1 新增 `pi-java-tui` 资源与依赖

- `pom.xml` 显式加 `com.pi-java:pi-java-codemode`（避免依赖传递偶然性；无新外部 artifact）。
- vendor `highlight.js 10.7.3` UMD 到 `src/main/resources/tui/highlight-10.7.3.min.js`＋`LICENSE.highlightjs10`（BSD-3-Clause）。锚点 `node_modules/highlight.js@10.7.3` 无预构建 UMD，实施时从 npm 固定版本取 `build/highlight.min.js`，并锁 sha256。
- 若 D1 否决：改用 B294 已 vendor 的 11.9.0 资源，接受 grammar/复合类版本差并登记窄差。

### 4.2 新增三个类（`com.pijava.tui.component`）

1. `CliHighlightTheme`：27 scope → `ThemeToken` / Style 修饰的不可变映射；按当前 `Themes.current()` 解析为 `Style`；`default` / `muted` / `toolDiffAdded` / `toolDiffRemoved` 直接取 token。
2. `TuiSyntaxHighlighter`：持 `JsEngine` 与 10.7.3 源码；`boolean supportsLanguage(String)`、`int languageCount()`、`List<Segment> highlight(String code, String lang)`；无合法 lang 或失败 ⇒ 逐行 `mdCodeBlock`；复刻 `getScopeFromSpanTag` / 三级前缀回退 / 栈继承 / 实体解码 / 空行不染色；`ignoreIllegals:true`；**不做 highlightAuto**。
3. `CodeHighlighterCache`：按 `(code, lang, Theme, languageCount)` 缓存 `List<Segment>`，绑定 owner（MarkdownRenderer 实例），主题切换/grammar 数变化自动失效。

### 4.3 修改现有类

- `MarkdownRenderer.emitCode`：高亮门改为 `supportsLanguage(language)`；未命中走逐行 `mdCodeBlock`；命中走缓存＋`TuiSyntaxHighlighter`；`highlightLine` 保留 markup 转换。
- `SyntaxHighlighter`：九类 accessor 改读 `CliHighlightTheme` 对应 scope 的 Style（例如 keyword←`keyword`、未使用的 variable←`variable`），词法逻辑不变；`EditorElement` 无需改调用签名。
- `MarkdownTheme`：仅在本包内消费 `codeBlock` 回落色，**不**扩成 pi 的 15 键（bold/italic 等由 `CliHighlightTheme` 承担）。

### 4.4 明确不做

- `getLanguageFromPath` 63 项扩展名表（属 read/write 工具渲染链路，pi `theme.ts:994-1064`）；
- 延迟加载全量 grammar（pi `loadAllHighlightLanguages`）；
- HTML 导出侧（`HljsHighlighter` / 11.9.0）的改动；
- `getMarkdownTheme` 的 strikethrough 等 5 键补齐。

## 5. 测试计划与验收

1. **RED-first**：先把 `syntax-highlight.test.ts:58-154` 的 10 组 golden（scope 映射、实体、栈继承、TS/Python/diff/meta/HTML）转成 Java 断言；接实现前必须红。
2. `TuiSyntaxHighlighterTest`：27 键映射覆盖、`.`/`-` 复合 scope、空行不染色、无 lang ⇒ `mdCodeBlock` 逐行、21 eager `supportsLanguage`、`ada` false、异常回落。
3. `CodeHighlighterCacheTest`：四元组命中/失效（换 code/lang/theme/languageCount）、owner 隔离。
4. `MarkdownRendererTest`：fence 语言白名单门、无 lang 回落、多行代码块逐行 ANSI。
5. 静态与构建：JDK 25；`mvn -pl pi-java-tui -am test`；checkstyle ≤500 行/文件、无 `System.out.println`；最后全仓 `mvn clean verify '-Dfrontend.skip=true'`（2026-11-29 已零失败基线）。
6. 验收标准：上述 golden 全过；`docs/map/05-tui-web.md` T6 行可翻正为「对齐」，+1.0 分。

## 6. 风险与待拍板事项

| # | 决策点 | 建议 |
|---|---|---|
| D1 | 新 vendor 10.7.3 UMD，还是复用 B294 的 11.9.0？ | 建议 10.7.3，保证与 pi TUI 对拍；否则登记版本差窄差 |
| D2 | `pi-java-tui` 显式依赖 `pi-java-codemode`？ | 建议显式加，避免靠传递依赖 |
| D3 | 21 eager 语言是否含 `json`？ | 建议按源码含 json（pi 测试漏列属测试缺口） |
| D4 | `getLanguageFromPath` 63 项是否纳入？ | 建议不纳入，避免外溢到 read/write 工具渲染；登窄差 |
| D5 | `EditorElement` 是否也切到 grammar 高亮？ | 建议保留词法、只统一读 `CliHighlightTheme` 色板 |
| D6 | 缓存作用域 | 建议 per-owner（对齐 pi `CodeHighlighter`），非静态全局 |

## 7. 台账回填（审核通过并实施后）

- `docs/map/05-tui-web.md` T6 行翻正为「对齐」，逐域读数 16.5→17.5、合计 242.5/252；`docs/05` §1/§1.1、`docs/09` §1/§3.1、`docs/04` §0 同步复算。
- B295 关闭，新工单从 B296 起；按 `docs/04` §3.6 删除本稿（历史在 git）。
- 若 D4 否决纳入，需为 `getLanguageFromPath` 登记新 D 窄差（从 D324 起）。
