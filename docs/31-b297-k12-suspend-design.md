# 31 - B297 K12 Ctrl+Z 挂起进程（SIGTSTP）对齐包设计稿

> **状态：待用户审核（docs/00 §2 步骤 3 闸门）。审核通过前不写代码。**
>
> 目标锚点：pi `a00a5048d`（`CURRENT_PI_PIN`）。拟登记工单 **B297**（关闭后回填 `docs/04`、`docs/05`、`docs/09`、`docs/map/05`、`docs/map/ANCHOR.md`）。
>
> 本稿只覆盖 **K12/D316**（TUI `Ctrl+Z` 挂起进程）；不碰 R21（java 独有的回合分隔条，维持出分母）、S28/B294、T6/B295、R7/B296，也不改设置键与扩展键位配置文件格式。

## 1. 目标与计分影响

| 单元 | 现状 | 目标 | 权重 | 本包增量 |
|---|---|---|---:|---:|
| K12 `Ctrl+Z` 挂起进程 | 缺失；键位名映射存在但无默认键、无动作分派、无 signal/终端恢复 | 对齐：非 Windows 默认 `Ctrl+Z` 恢复终端 → 向进程组发 `SIGTSTP` → `SIGCONT`/恢复点重进 TUI 并强制重绘 | 1 | +1.0 |

- 全仓读数：`1,377.5/1,386`（99.4%）→ `1,378.5/1,386`（99.5%）。
- L7 读数：`243.5/252`（96.6%）→ `244.5/252`（97.0%）。
- 未加权：`145/153`（94.8%）→ `146/153`（95.4%）；非对齐计分单元 `8 → 7`。
- 键绑定/交互域：`67/66.0`（98.5%、38/39）→ `67/67.0`（100%、39/39）。

> D316 随 K12 关闭；`docs/05` 中并列提到的 K40 在 `docs/map/05` 无独立计分行，实施时一并核对。外部 `kill -TSTP`（不经 `Ctrl+Z`）无 Java 公开 signal API 可挂接，登记新窄差 **D325**（权重 0），不影响上述 +1.0。

## 2. pi 事实清单（锚点 `a00a5048d`）

### 2.1 键位与平台门

- `packages/coding-agent/src/core/keybindings.ts:29-32`：`"app.suspend"` 的 `defaultKeys` 为 `process.platform === "win32" ? [] : "ctrl+z"`，description 为 `Suspend to background`。
- `packages/coding-agent/src/core/keybindings.ts:236`：`suspend: "app.suspend"`（配置别名）。
- `apps/p2/src/tui/keybindings.ts:21`：p2 TUI 默认键同为 `platform === "win32" ? [] : "ctrl+z"`。
- `packages/coding-agent/src/modes/interactive/interactive-mode.ts:3292`：`defaultEditor.onAction("app.suspend", () => this.handleCtrlZ())`。
- `packages/coding-agent/src/modes/interactive/interactive-mode.ts:1125`：启动头把 `app.suspend` 作为 `to suspend` 提示输出。

事实结论：`app.suspend` 的平台门是 **OS 原生 `win32`**，不是 `windowsKeybindings` 常量：WSL 下 `process.platform=linux`，仍默认 `Ctrl+Z` 且 `handleCtrlZ` 不早退；`KeybindingsManager.useWindowsKeybindings`（`KeybindingsManager.java:409-420`）把 WSL 也算 windows，不能直接复用作 suspend 门。

### 2.2 `handleCtrlZ` 的时序

`packages/coding-agent/src/modes/interactive/interactive-mode.ts:4677-4712`：

- `:4678-4681`：`win32` ⇒ `showStatus("Suspend to background is not supported on Windows")` 后返回。
- `:4686`：`setInterval(() => {}, 2 ** 30)` 保活，避免停止 TUI 后 Node 无 ref'ed handle 而在 `fg` 时提前退出。
- `:4690-4691`：挂 no-op `SIGINT` handler，挂起期间终端 `Ctrl+C` 不杀后台进程。
- `:4694-4699`：`process.once("SIGCONT", ...)`：清保活、摘 `SIGINT`、`ui.start()`、`ui.requestRender(true)`。
- `:4703`：`ui.stop()` 先恢复终端到常规模式。
- `:4706`：`process.kill(0, "SIGTSTP")` —— `pid=0` 表示**整个进程组**，连同运行中工具子进程一起停。
- `:4707-4711`：异常路径清保活与 `SIGINT` handler 后重抛。

### 2.3 TUI 的终端所有权与外部 SIGTSTP

- `packages/tui/src/tui.ts:565-577`：`setSuspendSignalHandler(handler)` 接口；注释限定「只在 `start()` 至 `stop()` 拥有终端期间」。
- `packages/tui/src/tui.ts:1099-1114`：仅当 `ownsTerminal && handler !== undefined` 时才注册 `SIGTSTP` listener；只在真实状态变化时增删，避免 off/on 窗口让默认动作误停进程。
- `packages/tui/src/tui.ts:1126-1140`：`stop()` 顺序为 `beforeTerminalStop` → `showCursor` → `terminal.stop()` → `afterTerminalStop` → 最后才 `ownsTerminal=false` 并摘 listener，保证恢复期收到 `SIGTSTP` 也被接管。
- `packages/coding-agent/src/modes/interactive/interactive-mode.ts:1090-1091`：把外部 `SIGTSTP`（`kill -TSTP`）也接到同一 `handleCtrlZ()`（上游 #12272 修复）。
- `packages/tui/test/suspend-signal.test.ts:19-107`：7 组断言覆盖 start/stop 注册、恢复期仍持有 listener、重复 start 不双注册、运行中动态改 handler。
- `packages/coding-agent/test/interactive-mode-suspend.test.ts:57-112`：`win32` 只提示不信号；非 Windows 断言 `setInterval(2**30)`、`SIGINT` no-op、`SIGCONT` once、`ui.stop` → `kill(0,"SIGTSTP")` → 恢复 `ui.start()`/`requestRender(true)`。

## 3. pi-java 现状与差距

1. `docs/map/05-tui-web.md:85` 判 K12「缺失」、权重 1；`docs/09:52` 记 `Ctrl+Z` 挂起进程：JVM 无 signal API（D316）；`docs/05:61` 把 K12/K40 并入 D316。
2. `KeybindingsNames.java:56` 已有 `"suspend" -> "app.suspend"` 名称映射，但 `KeybindingsManager.java:38-59` 无 `SUSPEND` 常量，`:318-340` 的默认键表无该项。
3. `GlobalKeyRouter.java:233-337` 的 `handleAction` 无 `app.suspend` 分支；`keys.resolve(...)`（`:164-173`）即使解析出该 id 也会落到 `default -> {}`。
4. Java 无公开 signal API：既有 `SessionShutdownHook.java:7-9` 已明确 `sun.misc.Signal` 不在 `--release` export surface，当前只用 shutdown hook 兜 SIGTERM；仓库内无 `SIGTSTP/SIGCONT` 处理。
5. TamboUI 0.4 无 suspend hook：`ToolkitRunner` 只暴露 `tuiRunner()`/`quit()`/`runOnRenderThread()`；但 `dev.tamboui.terminal.Backend`（`:89-110`）已暴露 `enterAlternateScreen/leaveAlternateScreen/enableRawMode/disableRawMode`，`UnixTerminal.java:193-235` 在 raw mode 关掉 `ISIG`，故 `Ctrl+Z` 以字节事件到达、必须走键位分派而非终端信号。
6. JDK 25 的 `java.lang.foreign`（FFM）已可用，且项目已依赖 `tamboui-panama-backend`；无需新增 Maven 依赖即可用 `kill(0, SIGTSTP)` 对位 pi 的整组停止。

## 4. 改动方案（推荐 B1）

### 4.1 键位与动作

- `KeybindingsManager` 增 `public static final String SUSPEND = "app.suspend"`；`installDefaults(boolean windowsKeybindings)` 中按 **OS 原生 win32** 判定：`bindings.put(SUSPEND, isWindowsOs() ? List.of() : List.of(KeyStroke.of("z", true, false, false)))`；新增包私有 `isWindowsOs()`（`os.name` 含 `windows`），不复用 `windowsKeybindings`。
- `GlobalKeyRouter.handleAction` 增 `case KeybindingsManager.SUSPEND -> suspendController.suspend()`；Windows/不支持平台由 controller 走状态提示分支，不改键位表。
- 控制器由 `PiTuiApp` 构造并注入 `GlobalKeyRouter`（与 `mode`/`slashFlow` 同形），不做静态全局。

### 4.2 新增类（`com.pijava.tui.app` / `com.pijava.tui.util`）

1. `SignalGateway`（接口）：`boolean supported()`、`int ignoreSigint()`、`void restoreSigint(int previous)`、`void stopProcessGroup()`。测试可注入 fake，避免真发信号。
2. `JdkPosixSignals implements SignalGateway`：FFM `Linker.nativeLinker()` 绑定 libc `kill`（`SIGTSTP=20`）、`signal`（`SIGINT=2`、`SIG_IGN=1`）；`stopProcessGroup()` 调 `kill(0, 20)`；所有 native lookup 懒加载并只在非 Windows 调用，异常向上抛由 controller 清理。
3. `TerminalSuspendSupport`：持 `Supplier<ToolkitRunner>`；`restore()` 依次 `backend.disableRawMode()`、`backend.leaveAlternateScreen()`、`terminal.showCursor()`、`backend.flush()`；`resume()` 逆序重进 alternate/raw 并 `runner.runOnRenderThread(() -> ... requestRender(true))`。Backend 方法本身幂等（见 `UnixTerminal:194/244`），inline 模式无 alternate screen 时按 no-op 处理。
4. `SuspendController`：编排保活（非守护等待闩）、`SIGINT` ignore、终端恢复、`stopProcessGroup()`、恢复点清理与重绘；`suspended` 重入门；异常路径保证逆序清理。

### 4.3 时序（对齐 §2.2）

```text
on app.suspend:
  if (!gateway.supported()) { showStatus("Suspend to background is not supported on Windows"); return; }
  keepAlive.acquireSlot();                 // 非守护线程等待
  previousSigint = gateway.ignoreSigint();
  terminal.restore();                      // show cursor + 退出 raw/alternate + flush
  gateway.stopProcessGroup();              // kill(0, SIGTSTP)，返回即已恢复
  terminal.resume();                       // 重进 alternate/raw + 强制重绘
  gateway.restoreSigint(previousSigint);
  keepAlive.releaseSlot();
```

- Java 的 `kill` 调用在 `SIGCONT` 后自然返回，等价于 pi 的 `SIGCONT` once handler；不额外注册 `SIGCONT` upcall。
- 运行中 agent/tool 不停、不改会话状态；整组 `SIGTSTP` 让子进程一起停，与 pi `pid=0` 同形。
- 仅原生 Windows 默认没有键；WSL 与 Linux/macOS 一样默认 `Ctrl+Z` 且可挂起。若原生 Windows 用户自定义绑定到 `app.suspend`，走状态提示而非信号。

### 4.4 明确不做

- 外部 `kill -TSTP`（非 `Ctrl+Z` 入口）的自动终端恢复：Java 无公开 signal handler，登记 **D325**（权重 0）。
- JNI/JNA/npm 或新 Maven 依赖；FFM 为 JDK 25 内置。
- R21 回合分隔条、设置键、扩展键位配置格式；S28/T6/R7 既有实现。
- Windows 平台启用挂起（pi 同样不启用）。

## 5. 测试计划与验收

1. **RED-first**：先落 `SuspendControllerTest`/`SuspendKeybindingTest` 断言，未接实现前必须红。
2. `KeybindingsManager`：注入 `os.name=linux` 且 `WSL_DISTRO_NAME` 存在时 `ctrl+z` 仍解析为 `SUSPEND`；仅 `os.name` 含 `windows` 时无默认键；配置别名仍可绑定。
3. `SuspendControllerTest`（fake `SignalGateway`/`TerminalSuspendSupport`）：调用顺序严格为 `ignoreSigint → restore → kill(0,SIGTSTP) → resume → restoreSigint → release`；异常路径各步骤逆序清理；重入不重复发信号。
4. `GlobalKeyRouterSuspendTest`：`SUSPEND` action 调 controller；Windows 不支持时只上屏提示且不发信号；其他全局动作无回归。
5. 变异探针：把 `kill(0,…)` 改成 `kill(pid,…)` ⇒ 进程组断言红；去掉终端 `restore()` ⇒ 顺序断言红；去掉 `SIGINT` ignore/restore ⇒ 断言红；去掉 `resume()` 重绘 ⇒ 断言红；去掉 Windows 门 ⇒ 平台断言红。
6. 静态与构建：JDK 25；`mvn -o -pl pi-java-tui -am test`、TUI `verify`、`mvn -o clean verify -Dfrontend.skip=true`；checkstyle ≤500 行/文件。
7. 真实终端冒烟（docs/00 §5b，非 Windows 本机）：全屏 TUI 中 `Ctrl+Z` → 回 shell、`jobs` 可见 stopped、`fg` 后界面完整重绘且输入可用；带运行中子工具时整组停止；原生 Windows 默认 `Ctrl+Z` 不触发挂起，WSL 与 Linux/macOS 同样触发。
8. 验收标准：上述 golden 全过；`docs/map/05` K12 行翻正为「对齐」，D316 关闭、D325 登记；键绑定/交互域未加权达 100%（39/39），L7 加权 97.0%。

## 6. 风险与待拍板事项

| # | 决策点 | 建议 |
|---|---|---|
| D1 | signal 机制：FFM `kill(0, SIGTSTP)` / `ProcessBuilder("kill","-TSTP","0")` / `sun.misc.Signal` | 建议 FFM：零新依赖、可注入 fake、与 pi `pid=0` 同形；不建议内部 API，外部 `kill` 依赖 PATH |
| D2 | 停止粒度 | 建议整进程组 `kill(0,…)`，与 pi 一致；只停 JVM 会在挂起期间留下运行中子工具 |
| D3 | 终端恢复边界 | 建议复用 TamboUI `Backend` 的 raw/alternate API，且仅在 TUI 拥有终端期间执行；恢复顺序先退出再发信号，回来后强制重绘 |
| D4 | 外部 `SIGTSTP` | 建议不做自动恢复，登记 D325（权重 0）；若要对齐 #12272 需 FFM upcall，风险与收益不成比例 |
| D5 | `SIGINT` ignore | 建议用 FFM `signal(SIGINT,SIG_IGN)` 并保存/恢复旧 disposition，对齐 pi 挂起期行为；若审核认为风险高，可改登记窄差并只做 `Ctrl+Z` |
| D6 | 保活 | 建议显式非守护等待闩；不依赖 TamboUI scheduler 线程是否 daemon，避免 `fg` 时 JVM 提前退出 |
| D7 | 平台门取 `windowsKeybindings` 还是 OS 原生 `win32` | 建议 OS 原生 `win32`：pi `app.suspend` 只看 `process.platform`，WSL 默认可挂起；复用 `windowsKeybindings` 会把 WSL 误关 |

## 7. 台账回填（审核通过并实施后）

- `docs/map/05-tui-web.md`：K12 行翻正为「对齐」，键绑定/交互域 `66.0→67.0`（100%、39/39），L7 `243.5→244.5`（97.0%、146/153）；D316 关闭，新增 D325（权重 0）。
- `docs/05` §1/§1.1、`docs/09` §1/§3、`docs/04` §0、`docs/map/ANCHOR.md` 同步复算：全仓 `1,378.5/1,386`（99.5%）、未加权 `146/153`（95.4%）、非对齐计分单元 `8→7`。
- `docs/04`：B297 关闭、新工单从 **B298** 起；D316 关闭但 D325 新增，D 总账仍 122；按 `docs/04` §6 删除本稿（历史在 git）。
