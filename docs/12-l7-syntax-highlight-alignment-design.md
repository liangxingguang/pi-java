# 12 - L7 S28 语法高亮导出对齐包设计稿

> **状态：已实施（2026-11-28；用户回复“可以开始实现”后执行），待 docs/00 步骤 7 人工审核 diff 与台账回填。**
>
> 目标锚点：pi `a00a5048d`（`CURRENT_PI_PIN`）。拟登记工单 **B294**（关闭后回填 `docs/04`、`docs/map/05`、`docs/09`、`docs/05`）。
>
> 本稿只覆盖 **S28**（`/export` HTML 代码块高亮）；**T6**（TUI 语法高亮主题映射）因属于 pi 的另一条 hljs 链路，单列为后续包 B295，本稿不实施。

## 1. 目标与计分影响

| 单元 | 现状 | 目标 | 权重 | 本包增量 |
|---|---|---|---:|---:|
| S28 `/export` HTML 导出 | 部分对齐（形状差），代码块仅转义 | 对齐：产出 `hljs-*` span 与 `.hljs*` CSS | 1 | +0.5 |

- 全仓读数：`1,375.0/1,386`（99.2%）→ `1,375.5/1,386`（99.2%，四舍五入不变）。
- L7 读数：`241.0/252`（95.6%）→ `241.5/252`（95.8%）。
- T6 若在 B295 收口再 +1.0；本稿不承诺该增量。

## 2. pi 事实清单（锚点 `a00a5048d`）

1. **导出入口**：`packages/coding-agent/src/core/export-html/index.ts:143-177` 读取模板和三个 vendor 文件；`:150` 读取 `vendor/highlight.min.js`，`:176` 以 `{{HIGHLIGHT_JS}}` 内联注入。模板 `template.html:44-49` 以 `<script>{{HIGHLIGHT_JS}}</script>` 加载，是浏览器全局 `hljs`，不是 ES import。
2. **vendor 版本**：`packages/coding-agent/src/core/export-html/vendor/highlight.min.js:1-4` 为 `Highlight.js v11.9.0 (f47103d4f1)`，121,727 字节，BSD-3-Clause。与 `packages/coding-agent/package.json:54` 声明的 TUI 侧 npm `highlight.js 10.7.3` **不是同一条链路**。
3. **代码块渲染**：`template.js:1768-1788` 的 marked `code(token)` 逐字行为：
   - `lang && hljs.getLanguage(lang)` → `hljs.highlight(code,{language:lang}).value`；
   - 否则 → `hljs.highlightAuto(code).value`；
   - 任一异常 → `escapeHtml(code)`；
   - 外层恒为 `<pre><code class="hljs">…</code></pre>`；行内 `codespan` 只转义（`:1790-1792`）。
4. **语言解析**：无 Java/TS 侧映射表，`token.lang` 原样交给 hljs 11.9.0 的 `getLanguage`/别名注册与自动检测。
5. **CSS**：`template.css:977-991` 定义 `.hljs`、`.hljs-comment`、`.hljs-keyword`、`.hljs-string`、`.hljs-title.function_`、`.hljs-title.class_`、`.hljs-variable.language_` 等 23 个类；`--syntax*` 变量由 `index.ts:111-128` 的 `generateThemeVars` 注入。
6. **工具输出高亮**（本包不做）：`template.js:950-980` 的 `formatExpandableOutput` 仅在有 `lang` 时调用 `hljs.highlight`，无 lang 走纯文本。

## 3. pi-java 现状与差距

1. `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/export/MarkdownToHtml.java:210-216`：`emitCodeBlock` 收集了 `lang` 但直接丢弃，只输出 `escape(code)`；`:326-332` 的 `escape` 覆盖 `&<>"`。
2. `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/export/HtmlExporter.java:31-82`：`CSS_TEMPLATE` 无任何 `.hljs*` 规则；`:149` 注入 `ExportThemeVars.rootVars`。
3. `ExportThemeVars.rootVars`（`:44-61`）只产 11 个变量（page/card/user/accent/text/muted/error/success/border/code/heading），无 `syntaxComment` 等 9 个变量。
4. 测试 `MarkdownToHtmlTest.java:18-24` 当前只断言 `<pre><code class="hljs">` 与不含 `language-java`；`HtmlExporterTest.java:50` 同样只查 `class="hljs"`；两侧都没有 hljs span 的逐字对拍夹具。
5. **可复用能力**：`pi-java-coding-agent/pom.xml:24-28` 已依赖 `pi-java-codemode`；`pi-java-codemode/src/main/java/com/pijava/codemode/backend/QuickJsBinding.java:35-71,149-182` 提供公开 `new QuickJsBinding()`、`eval(String,String)`、`readString(long)`、`exception(long)`，`WasmModule` 静态缓存（`:73-78`）。无需新增 Maven 依赖。
6. **未发现**：Nashorn/GraalJS/Rhino、Java 版 highlight.js、commonmark/flexmark 依赖。

## 4. 改动方案（B294）

### 4.1 新增 `pi-java-codemode` 窄接口（避免 coding-agent 直接依赖 backend 内部类）

- `com.pijava.codemode.api.JsEngine`：`String evaluate(String source, String expression)`，一次求值返回字符串结果；异常抛 `JsEngineException`。
- `com.pijava.codemode.backend.QuickJsEngine implements JsEngine`：内部持有 `QuickJsBinding`，`eval` 后取 `readString`、`exception` 检查，单次调用同步；提供 `close()`。约 80 行。
- 取舍：比直接在 coding-agent 里 `new QuickJsBinding()` 多一个接口，但把 wasm ABI 留在 codemode 模块内。

### 4.2 新增 `pi-java-coding-agent/src/main/java/com/pijava/coding/agent/export/highlight/HljsHighlighter.java`

- 资源：`src/main/resources/export/highlight.min.js`，从 pi vendor **逐字复制**（121,727 字节，保留 BSD-3-Clause 头），同目录附 `LICENSE.highlightjs`（BSD-3-Clause 全文，从 pi 仓库许可证文件取）。
- API：`String highlight(String code, @Nullable String lang)`；`String fallback(String code)`。
- 行为逐字对齐 `template.js:1768-1788`：先注入 vendor 源码，再调用 `hljs.getLanguage` / `hljs.highlight` / `hljs.highlightAuto`；异常回落 `escape(code)`；**不**自行改写 hljs 输出的 span。
- 线程模型：单实例 + `synchronized`（导出是低频 CLI 操作）；`QuickJsBinding` 非线程安全，不共享给 codemode 沙箱。

### 4.3 改动现有类

- `MarkdownToHtml.emitCodeBlock`（`:210-216`）：把 `lang.toString()` 传给 `HljsHighlighter.highlight`；保留外层 `<pre><code class="hljs">` 包装；失败回落现有转义路径。
- `HtmlExporter.CSS_TEMPLATE`（`:31-82`）：加入 `template.css:977-991` 的 `.hljs*` 规则（逐字，含 v11 复合类）。
- `ExportThemeVars.rootVars`（`:44-61`）：补 9 个 `--syntax*` 变量，色值取 Java 主题中 `ThemeToken.SYNTAX_*` 的解析结果，与 pi `generateThemeVars` 的键名一致。

### 4.4 明确不做（本包）

- 工具输出高亮（`template.js:950-980`）；
- TUI 侧 `buildCliHighlightTheme` 的 28 键映射与 `renderHighlightedHtml`（T6 / B295）；
- 用 hljs 10.7.3 替换 11.9.0，或为此引入 npm/Node 运行时。

## 5. 测试计划与验收

1. **RED-first 夹具**：先用 pi 锚点 `highlight.min.js` 在 Node 里对 3 段样本（java/python/json）生成 golden span 字符串，落成 Java 测试常量；Java 侧未接高亮时这些测试必须红。
2. `MarkdownToHtmlTest` 新增：
   - 有 lang → 输出包含 golden `hljs-*` span，外层仍是 `<pre><code class="hljs">`；
   - 无 lang / 未注册 lang → `highlightAuto` 路径有 span；
   - 强制异常 → 回落纯转义，且不抛到导出调用方；
   - 行内代码仍只有 `<code>`，不带 hljs span。
3. `HtmlExporterThemeTest` 新增：`dark` 主题下 9 个 `--syntax*` 变量 golden。
4. `HljsHighlighterTest`：验证 vendor 资源存在、版本头为 11.9.0、BSD-3-Clause 声明存在。
5. 静态与构建：JDK 25；`mvn -pl pi-java-codemode,pi-java-coding-agent test`；checkstyle 单文件 ≤500 行、无 `System.out.println`；最后跑全仓 `mvn clean verify '-Dfrontend.skip=true'`。
6. **当前环境阻塞**（已知，与本包无关）：全仓 verify 在 `pi-java-agent-core` 有 3 个既有环境敏感失败（两个符号链接用例、一个 shell 超时用例），且 `wsl.exe` 被安全策略黑名单拦截。若审核通过时仍未解除，验收以分模块 verify + 明确记录跳过项为准。

## 6. 风险与待拍板事项

| # | 决策点 | 建议 |
|---|---|---|
| D1 | 新增 `JsEngine` 窄接口，还是 coding-agent 直接用 `QuickJsBinding`？ | 建议新增接口，保持模块边界 |
| D2 | vendor 121KB `highlight.min.js` + BSD-3-Clause 许可证进资源目录？ | 建议接受，逐字复制不改写 |
| D3 | 对齐目标以导出侧 11.9.0 还是 TUI 侧 10.7.3 为准？ | 本包以导出侧 11.9.0 为准；T6 另案 |
| D4 | 验收是否要求全部语言的 `highlightAuto` 逐字一致？ | 建议 golden 覆盖 3 种常见语言 + fallback，其余以 hljs 自身行为兜底 |
| D5 | 是否把工具输出高亮纳入本包？ | 建议不纳入，避免 S28 单元内混入非 markdown 面 |

## 7. 台账回填（审核通过并实施后）

- `docs/map/05-tui-web.md` S28 行：残余改为「对齐」，补 file:line 证据；`map/05` 汇总 241.5/252。
- `docs/09` §1 / §3.1、`docs/04` §0 读数、`docs/05` §1 同步复算；B294 关闭，新工单从 B295 起。
- 若 D2 引入新依赖面但无 Maven 依赖变更，需在 `docs/02` 记录新增 vendor 资源说明。
- T6 另立 B295 设计稿，不并入本包读数。

## 13. 实施记录（2026-11-28）

- 用户回复「可以开始实现」后进入步骤 4；D1–D5 全部按建议执行（窄接口、vendor 资源、11.9.0 口径、三语言 golden、不纳入工具输出高亮）。
- `pi-java-codemode`：新增 `JsEngine` / `JsEngineException` / `QuickJsEngine`，JS 侧捕获异常以保留原始错误消息；`QuickJsEngineTest` 4 用例全过。
- `pi-java-coding-agent`：vendor `highlight.min.js`（sha256 `837a6fa5b0c736b52bbde2b2b6190f305da3fc9ed41681db5321507057b5c846`，与 pi 锚点逐字相同）与 `LICENSE.highlightjs`；`HljsHighlighter` 复用 QuickJS，逐字对齐 `template.js:1768-1788` 的 highlight/highlightAuto/fallback 行为。
- 接入点：`MarkdownToHtml.emitCodeBlock`、`HtmlExporter.CSS_TEMPLATE`、`ExportThemeVars.rootVars`（补 9 个 `--syntax*`）；`HljsHighlighterTest`、`MarkdownToHtmlTest`、`HtmlExporterTest`、`HtmlExporterThemeTest` 全过。
- 验证：JDK 25 下 `mvn -pl pi-java-codemode,pi-java-coding-agent verify`，静态检查（checkstyle/SpotBugs）与打包通过；模块测试 2106 个中 2 个 bash 用例失败（`SessionLifecycleEventsTest.executeBashEmitsIncrementalOutputChunks`、`RpcDispatcherTest.bashCommandRunsAndReturnsResult`），输出为乱码且伴随 `wsl.exe` 被安全策略拦截，判定为环境问题，与 S28 无关。全仓 verify 仍受 agent-core 3 个环境敏感用例与该黑名单阻塞。
- 台账未改：按 `docs/00` 步骤 7，待人工审核 diff 后同步 `docs/04`、`docs/05`、`docs/09`、`docs/map/05`；B294 关闭与新编号从 B295 起也在该步执行。
