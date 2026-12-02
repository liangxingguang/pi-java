# 32 - B310 Native Image 重启设计稿

> 【背景摘要】用户希望重新开启 GraalVM Native Image：此前放弃的直接原因是**运行报错**和**产物体积大**。本稿给出重启路径：先用 Tracing Agent 补齐可达性配置并让 native 二进制跑通关键流程，再做体积优化。Native Image 是 pi-java 独有能力，无 pi 对照分母，按 R5 不进对齐分母；当前 `docs/05` 读数维持 `1,397/1,397＝100%`。
>
> 【编号说明】当前工作树最大编号为 `docs/31`，故本稿编号 **32**；B309 已用于 beta 类型族评估并关闭，新包从 **B310** 起。
>
> 【审核结论（2026-12-02）】用户拍板：① 按建议分阶段，阶段 1 仅 CLI/RPC + SQLite + FauxProvider；② Native Image 定位为**实验性 CI artifact**；③ 体积先实测三平台基线，本包不设硬门槛；④ GraalVM 使用**当前最新社区版**（截至 2026-12-02 为 Community 25 Innovation 6，`graal-25.6.5.1` / JDK `25.0.5.1`，仍满足 enforcer `[25,26)`）。
>
> 【状态】只做设计，未改代码、未 push。步骤 3 是硬性闸门；收到“可以开始实现”后才进入 RED-first 实现。

## 1. 目标与非目标

| 项 | 内容 |
|---|---|
| 目标 | 让 `pi-java` 的 native-image 产物在三平台构建成功且**运行不报错**，并把配置生成与冒烟固化为 CI 门禁。 |
| 根本问题 | 当前仓库只有 `native-image.properties`，没有 consolidated `reachability-metadata.json`；反射/JNI/资源路径未被记录。 |
| 顺序 | 先补配置跑通，再按平台量体积，最后做体积优化；不把两件事混成一步。 |
| 默认建议 | 分阶段：阶段 1 做 CLI/RPC + SQLite 会话 + FauxProvider；阶段 2 再做 TUI/MCP/全 provider；阶段 3 压体积。 |
| 不做项 | 不在 Windows 本机交叉编译 mac/linux；不做安装包、签名、公证；不在本包引入 `pi-ai` native 产物（当前 workflow TODO 明确仍缺 `pi-java-ai` shade）。 |
| 外部依赖 | 按审核结论升到当前最新 GraalVM 社区版：CI pin `graalvm/setup-graalvm@v1` 的 `version: '25.6'`、`java-version: '25.0.5.1'`、`distribution: 'graalvm-community'`；`native-maven-plugin` 暂维持 `0.10.6`，若构建不兼容再单独评估。根 POM 的 `version.graalvm` 属性同步改为 `25.6.5.1` 或等价可复现标识；若 action 不接受 patch 级 pin，则暂用 `version: '25i-latest'` 并在门禁记录 `native-image --version` 实测值。 |

## 2. 证据清单

### 2.1 当前仓库事实

| 事实 | 证据 |
|---|---|
| 官方仍写 Native Image 已放弃 | `CLAUDE.md:28`、`docs/01-requirements-analysis.md:74,104,121`、`docs/02-architecture-design.md:134`、`README_zh-CN.md:64` |
| native profile 存在且绑定 `package` | `pi-java-dist/pom.xml:118-150`；主类 `com.pijava.coding.agent.Main`，镜像名 `pi-java` |
| 构建参数 | `pi-java-dist/pom.xml:140-144`：`--enable-url-protocols=https`、`--enable-native-access=ALL-UNNAMED`、`-H:+JNI` |
| native profile 副作用 | 根 `pom.xml` native profile：`skipTests=true`、`logback-classic` 降 provided、加入 `slf4j-simple` |
| JLine 初始化已修 | `63c068d2` 把 `--initialize-at-build-time=org.jline` 改为同时 `--initialize-at-run-time=org.jline.nativ`，避免 `UnsatisfiedLinkError` |
| 缺失可达性配置 | `META-INF/native-image/` 下仅有 `native-image.properties`，git 历史无 `reachability-metadata.json` / `reflect-config.json` / `jni-config.json` |
| CI 矩阵存在但冒烟偏窄 | `.github/workflows/native.yml:17` 三平台；`:42-51` 只跑 `--version`、一次 faux prompt、RPC `get_state` |
| 发布门只可选冒烟 | `release-gate.sh:149-177`：没产物默认跳过，`--require-native` 才强制；现有检查不含 SQLite/TUI |
| `pi-ai` native 仍缺 | `.github/workflows/native.yml:53` TODO：`pi-java-ai` 模块尚需补 shade + native-image |

### 2.2 历史 Phase 5 设计（已删，git 可核）

用 `git show 8387a4b3:docs/10-phase5-native-design.md` 可复核：

- §6：要求 Tracing Agent 覆盖 JSONL/SQLite create/open/list/fork/import/export、settings.json、工具调用、交互 TUI；产出 GraalVM 25 的 **consolidated `reachability-metadata.json`**。
- §6 实操要点：裸 `java` 会解析到系统 jdk-26，必须用 GraalVM 25 全路径；`--version` / `--list-models` 录不到 Jackson sealed record，必须跑会话持久化。
- §7：平台矩阵 win-x64 / mac-arm64 / linux-x64；Windows 本机无 MSVC，native 链接委托 `windows-latest`；`-march=compatibility` 只用于 x86；SQLite 本地库随归档分发。
- §8：体积 stretch 约 15–20MB、上限 ≤30MB；启动 `<100ms` 为 stretch、100–300ms 可接受；空闲内存 <50MB。
- §9：风险 N1 Jackson 反射面、N2 sqlite-jdbc JNI、N3 TamboUI/JLine 后端、N4 Logback 反射、N6 配置漂移、N7 Windows MSVC。
- §10：验收要求三平台构建、native 二进制完成会话全链路、CI 自动冒烟、TUI 可输入。

## 3. 根因与方案总览

**运行报错的根因**：native-image 只编入静态可达代码。Jackson sealed record、Picocli 注解、JLine provider、`Class.forName`、sqlite-jdbc JNI、`META-INF/services` 和资源都需显式元数据。当前配置为空，因此打包成功但运行时缺类/缺方法/缺资源/缺 JNI 库。

**体积大的根因**：native-image 把静态可达链全部链入；sqlite-jdbc 本地库、JLine/TamboUI、provider catalog、locale 与资源文件都占体积。体积优化不能替代可达性配置，配置漏了会报错；裁剪过度也会报错。

**方案**：三轮推进：

1. **配置补齐**：Tracing Agent 生成 `reachability-metadata.json`，人工复核后入仓。
2. **功能验证**：native 二进制跑同一组冒烟；失败项回到 agent 冒烟矩阵补录，循环收敛。
3. **体积优化**：在功能稳定后，按平台测量、逐步裁剪。

## 4. 改动方案（关键路径与签名）

### 4.1 可达性配置

新增：

```text
pi-java-dist/src/main/resources/META-INF/native-image/com.pi-java/pi-java-dist/reachability-metadata.json
```

单文件包含 GraalVM 25 的 `reflection` / `resources` / `jni` / `bundles` / `serialization` 段。保留现有 `native-image.properties` 的 JLine 初始化参数。

生成命令（Windows 用 GraalVM 全路径，避免解析到系统 jdk-26）：

```bash
export JAVA_HOME=/path/to/graalvm-jdk-25       # Windows: D:\soft\jdk\graalvm-jdk-25
REPO="$(pwd)"                                 # 在仓库根目录执行
CONFIG="$REPO/pi-java-dist/src/main/resources/META-INF/native-image/com.pi-java/pi-java-dist"

"$JAVA_HOME/bin/java" -agentlib:native-image-agent=config-output-dir="$CONFIG" \
  -jar pi-java-dist/target/pi-java.jar --version

"$JAVA_HOME/bin/java" -agentlib:native-image-agent=config-merge-dir="$CONFIG" \
  -jar pi-java-dist/target/pi-java.jar -p "hello" --offline --provider faux --model hello \
    --session-id native-trace --no-extensions --no-mcp --no-tools --no-context-files

# 后续入口一律用 config-merge-dir，避免覆盖已录到的条目。
```

> 实施注（2026-12-03）：上面第二步的 faux prompt 命令**实际跑不通**——fat jar 未注册
> `faux` provider（`--list-models --offline` 查不到）。阶段 1 改用 RPC `get_state` /
> `clone`、`--list-models` 与 sqlite/jsonl 两套 settings 触发持久化入口，完整命令见
> `.github/workflows/native-trace.yml`。另外 GraalVM 25 agent 把 JNI 可达性写进
> `reflection` 条目的 `jniAccessible`，**不产出顶层 `jni` 段**，测试断言已按实际格式调整。

### 4.2 冒烟矩阵（必须覆盖动态行为入口）

| 入口 | 覆盖点 | 阶段 |
|---|---|---|
| `--version`、`-p hello --offline --provider faux` | Picocli、日志、基础输出 | 1 |
| RPC `get_state` | JSON-RPC 编解码、Jackson 基础类型 | 1 |
| settings.json 解析 | `Settings` DTO、Jackson | 1 |
| JSONL v4 编解码 + SQLite create/open/list/fork/import/export | `Entry` / `LaneRecord` / `Message` / `ContentBlock` sealed record、判别 enum、sqlite-jdbc JNI | 1 |
| `Class.forName("...SqliteSessionCreateOptions")` | coding-agent 反射入口，fork 路径触发 | 1 |
| `META-INF/services/*`、models.json | ServiceLoader 与资源可达性 | 1 |
| TUI 启动与 slash 命令 | JLine provider、Panama/JLine 后端 | 2 |
| MCP / 扩展 / 全 provider | 仅纳入范围时再录，避免无谓增大体积 | 2 |

> 普通业务逻辑不需要登记；只登记反射、JNI、资源、序列化、动态代理入口。

### 4.3 CI / 发布门

- 保留 `.github/workflows/native.yml` 三平台矩阵。
- 扩展 native smoke：在现有三项后增加 SQLite create/recover/fork 与 JSONL 往返；TUI 可用 PTY harness 或先保留人工门禁，审核时决定。
- `release-gate.sh` 扩展 `--require-native` 的 smoke 内容，与 workflow 共用同一组命令，避免两处漂移。
- `.github/workflows/native.yml:53` 的 `pi-ai` TODO 本包不做，除非审核时扩范围。

#### Tracing Agent 托管分工

本地缺 GraalVM 25 / MSVC，且默认 `JAVA_HOME` 指向 jdk-26 会触发 enforcer `[25,26)` 失败；Tracing Agent 只是 JVM agentlib，不需要 MSVC，因此**生成配置应在 CI，而不是本地或发布时**。

| 场景 | 做什么 |
|---|---|
| 手动 `workflow_dispatch`（新增 `native-trace.yml`） | 三平台各跑一次 agentlib 生成配置，按 OS 上传 artifact（如 `reachability-<os>`） |
| 每个 PR 的 CI | 校验配置存在且含关键段、按配置做 native build + 扩展 smoke；可选在临时目录再跑一次 trace 做**漂移检测**，只报告 diff、不自动改文件 |
| CD / release | **只消费已入仓配置**：native build + `release-gate.sh --require-native`；不在发布时现场生成配置 |
| 本地 | 仅开发调试；可选安装 GraalVM 25 跑 agentlib，不是必要条件 |

实施约束：

1. CI 已有 `setup-graalvm`（`native.yml:22-28`），它把 `JAVA_HOME` 指向 GraalVM 并加入 PATH；建议显式加 `components: 'native-image'` 保证 agentlib 可用。按 §1 审核结论把 `:25-26` 的 `java-version: '25'` pin 到 `version: '25.6'` / `java-version: '25.0.5.1'`。
2. 先构建 fat jar：`./mvnw -pl pi-java-dist -am package -DskipTests`（**不带 `-Pnative`**），shade 在普通 `package` 阶段产出 `pi-java-dist/target/pi-java.jar`（`pi-java-dist/pom.xml:57-88`）。全程用 `$JAVA_HOME/bin/java`，避免解析到系统 jdk-26。
3. 首个入口用 `config-output-dir`，后续一律 `config-merge-dir`（§4.1）；三平台并行时每个 OS 写独立目录和 artifact，不能共用同一路径。
4. trace workload 与 smoke 必须共用同一组命令（§4.2）：现有 `native.yml:42-51` 只有 `--version`、faux prompt、RPC `get_state`，录不到 Jackson sealed record 与 sqlite-jdbc JNI。
5. 同一次 run 内生成配置后直接 native build 不会自动生效——`native-image` 在 `package` 阶段读取 classpath 上的 `META-INF/native-image/.../reachability-metadata.json`（`pi-java-dist/pom.xml:118-150`）。必须先写回源码树、按 §6 人工复核、再构建。
6. CI 默认 `contents: read`（`ci.yml:12-14`）；自动提 PR 需 `contents: write` + `pull-requests: write` 并开启仓库设置。建议只上传 artifact，由人建 PR，避免 agent 输出噪声直接进主干。
7. 成本：公开仓库三平台 runner 免费；私有仓库计费且 macOS 分钟数为 10 倍。tracing 本身只是 JVM 运行 fat jar，开销小；漂移检测可夜间或手动触发。

### 4.4 文档回填（实施闭环时）

- `CLAUDE.md:28`、`docs/01` NF5 与判定、`docs/02` 分发形态、`README.md` / `README_zh-CN.md`：从“已放弃”改为“实验性/受支持（按审核结论）”。
- `docs/04` §2 增加 Native Image 配置维护约束；读数不变（独有能力，按 R5 不进分母）。
- 设计稿闭环后按流程删除或归档。

## 5. RED 测试计划与变异探针

先落夹具确认红，再改实现：

1. `NativeReachabilitySmokeTest`（新增，进程级）：在 CI 跑 native 二进制，覆盖 §4.2 阶段 1 全部入口。
2. `ReachabilityMetadataTest`（新增）：断言 `reachability-metadata.json` 存在且含关键类/资源/JNI 段，防止空配置蒙混过关。
3. 扩展 `ReleaseGateScriptTest`：`--require-native` 在缺产物或 smoke 失败时必须失败；确认 native 缺失默认跳过仍保留。
4. 变异探针：
   - 删除 `Entry` / `LaneRecord` 的 reflection 条目 → SQLite/JSONL smoke 必须失败；
   - 删除 sqlite-jdbc 的 `jni` / `resources` 条目 → 会话 create/recover 必须失败；
   - 删掉 `--initialize-at-run-time=org.jline.nativ` → TUI smoke 必须失败；
   - 把 native smoke 降为只跑 `--version` → `NativeReachabilitySmokeTest` 必须失败。

## 6. 验收标准

- JDK 25 / GraalVM 25 baseline：`./mvnw -Pnative package --batch-mode` 三平台构建成功。
- native 二进制通过 §4.2 阶段 1 全部门槛；阶段 2 项按审核范围决定。
- 全仓 JDK 25 `mvn -o -q clean verify -Dfrontend.skip=true` 通过，Checkstyle 0、SpotBugs 0。
- 生成并入库 `reachability-metadata.json`，人工复核记录：只保留必要条目、判别 enum `fromValue` 已注册、`META-INF/services` 已进资源段。
- 三个变异探针按预期失败，恢复后全绿。
- 体积与启动时间按平台实测记录并形成基线；历史 `≤30MB` / `15–20MB` 仅作参照，本包不设硬门槛（审核结论 3）。
- 不 push，直到用户明确指示。

## 7. 风险与待拍板

| 风险 | 影响 | 缓解 |
|---|---|---|
| Agent 覆盖不到的路径仍会运行失败 | 潜在线上报错 | 冒烟矩阵随功能更新；每次依赖升级重新生成并复核 |
| Windows 本机无 MSVC | 本地链接失败 | win-x64 只走 `windows-latest`；本机只跑 JVM/agent |
| 平台差异（JLine provider / sqlite 本地库） | 单平台配置不覆盖三平台 | 每平台各自跑 smoke，差异项合并进同一配置 |
| 体积超预期 | 分发不可用 | 功能稳定后再裁剪；按平台量，不跨OS套用 |
| 配置漂移 | 后续 PR 悄悄破坏 native | `-Pnative package` + native smoke 纳入每 PR |
| 文档状态冲突 | 仍写“已放弃” | 实施闭环时同步 §4.4 清单 |

## 8. 审核结论与实现闸门

| 项 | 结论 |
|---|---|
| 阶段 1 范围 | 按建议：CLI/RPC + SQLite + FauxProvider；TUI/MCP/全 provider 留到阶段 2。 |
| Native Image 定位 | 实验性 CI artifact；不改“fat jar 是受支持分发格式”的正文，只把 Native Image 标成实验性重建。 |
| 体积目标 | 先实测三平台体积与启动时间形成基线，本包不设硬门槛。 |
| GraalVM 基线 | 当前最新社区版；精确 pin 见 §1“外部依赖”。仍满足 JDK 25 enforcer。 |

用户已于 2026-12-03 明确“可以开始实现”，下面的 §9 记录阶段 1 的实施结果。

## 9. 阶段 1 实施记录（2026-12-03）

| 项 | 结果 |
|---|---|
| 可达性配置 | 已生成 `reachability-metadata.json`（176 条 reflection / 40 条 resources），由本地 GraalVM 25.0.4 JVM 的 Tracing Agent 按 `config-output-dir` → `config-merge-dir` 合并；三平台 artifact 仍待 `native-trace.yml` 刷新合并。 |
| CLI/RPC 缺口 | fat jar 无 `faux` provider，原 faux prompt 冒烟不可用；阶段 1 改用 RPC `get_state` / `clone`、`--list-models` 与 sqlite/jsonl settings 触发动态入口。FauxProvider 本身未被本包移除，只是不作为进程级冒烟入口。 |
| sealed record 覆盖 | CLI/RPC 不写会话正文，录不到 `Entry` / `LaneRecord`；新增 `NativeTraceHarness`（dist test 源码）写读 JSONL 会话，CI trace 与本地生成都以 `config-merge-dir` 跑它。 |
| 共享 smoke | 新增 `native-smoke.sh`，被 `native.yml`、`release-gate.sh` 与 `NativeReachabilitySmokeIT` 共用，避免三处命令漂移。 |
| RED → GREEN | `ReachabilityMetadataTest`、`NativeSmokeScriptTest`、`ReleaseGateScriptTest#nativeGateSmokeCoversSqliteAndJsonl` 先红后绿；dist 模块 `verify` 退出码 0，checkstyle 0 错误，failsafe 5 项完成、1 项（native IT）因无二进制跳过。 |
| 变异探针 | 删除 `Entry` 反射条目 → `ReachabilityMetadataTest` 失败；smoke 退化为只跑 `--version` → `NativeSmokeScriptTest` 失败；两者恢复后全绿。JLine `--initialize-at-run-time` 探针需要 native 二进制，本地无法执行。 |
| 本地未验证 | 本机 GraalVM 25.0.4 只有 JVM、无 `native-image` 组件，且 Windows 本机无 MSVC：三平台 native build、native 运行 smoke、体积/启动基线均未在本地验证，必须在 CI 上按 `native.yml` 完成。 |
| 提交状态 | 未提交、未 push；`.trae/` 未触碰。 |
