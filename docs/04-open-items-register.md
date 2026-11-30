# 04 - 未结项

> 【背景摘要】本文只保留**真正未结／待拍板**的内容与仍需遵守的范围裁决。`100%` 是加权读数：权重 0 的已裁决窄差、面外项与持续约束不计入分母，明细见各层 `docs/map/`，本表不复写。历史沿革在 git。
>
> 当前锚点为 pi `a00a5048d`（2026-11-24 P12 收口后切换，见 `docs/map/ANCHOR.md`）。
>
> **保留文档**：`docs/08-b161-codemode-mechanism-design.md`（B161 codemode 机制，**已实施**：能力版落地、仍不进对齐分母）、`docs/09-pi-latest-reanchor-plan.md`（**未对齐项清单**，只保留未完成项）。现行结论入口为 `docs/01`–`docs/05`、`docs/07`、`docs/map/`。

## 0. 口径与读数

- **B**：功能或行为缺口。编号已用到 **B302**（R30 行缓存 B299 已闭环；B300 发版质量门与环境隔离已闭环；B301 pi-java 自有品牌面已闭环；B302 e2e 回归追溯与离线 reasoning replay 覆盖已闭环）；B288 已随 B161 落地（`AgentTool.prepareLoadout`）；新工单从 **B303** 起。
- **D**：已登记的窄差。编号已用到 **D326**；新窄差从 **D327** 起，明细存于对应 `docs/map/`。
- **当前读数（2026-11-29）**：L0–L6 ＝ **100%**；L7 未收口（§1.2 开放缺口已清；余计分单元见 `docs/09` §3.1）；L8 按件 **88/88**。发布读数 **1,381.5/1,384＝99.8%**（L7 复核：C16／T2／W16 与修复批次 K5／S32／R12／R13／R28 部分对齐（形状差）→对齐；K19 滚轮归一化按 pi 模型移植后同批翻正；S28 按 11.9.0、T6 按 10.7.3＋27 scope 映射、R7 按 vendor `lovely-mermaid@0.3.3`、K12 按 B297 挂起、S2 按 B298 图像协议、R30 按 B299 行缓存收口；B301 后 R22/R27 按 pi 自身品牌面出分母，逐行复算见 `map/05`）。
- **为什么还有 D/B 条目却仍是 100%**：`100%` 按加权单元计；权重 0 的已裁决窄差、R5 面外项与持续约束不进分母。未结项只列在 §1。
- **验证状态（2026-11-30）**：B300 定向 12 测试（release gate 6／hermetic 2／eval gate 4）与三个 gate 脚本 `bash -n` 通过；B301 定向 29 测试（品牌资产 3／公告 1／隐藏命令 4／logo overlay 2／header 3／widget 高度 13／挂起回归 3）与干净 reactor 全绿；B302 定向 12 个测试类全绿（含新增 `ResponsesReasoningReplayWireTest`）；全仓在线 `mvn clean verify -Dfrontend.skip=true` **14/14 模块 SUCCESS**（含 `pi-java-dist` 的 4 个进程级 IT），Checkstyle 0 违规。离线 failsafe 插件缺失已通过在线下载解除；在线首跑暴露的 Windows GBK stderr 严格 UTF-8 解码失败，已在 dist 冒烟 helper 固定子进程 `stdout.encoding`／`stderr.encoding` 后消除（非 B301 代码缺陷）。

## 1. 未结项

### 1.1 L5 配置（458/458＝100%）

无未结项（settings 四条已清：E2-32／E2-54 对齐、E2-43 重判、E2-50 按 R5 出分母，见 `map/04` E2 处置表）。

### 1.2 L7 TUI（开放缺口已清）

无。E5-31、B38、B39、B46、B145 已对齐（证据见 `docs/map/05`、`docs/map/04`）；E5-31 余 7 个成员无 TUI 面或由设置驱动，登记窄差 **D323**（权重 0）。B296 R7 收口后，背景填充与极端 ZWJ emoji 分段残差登记 **D324**（权重 0，见 `docs/map/05`）；B297 K12 收口后，外部 `kill -TSTP`（非 `Ctrl+Z` 入口）无 Java 公开 signal handler 可挂接，登记 **D325**（权重 0，见 `docs/map/05`）；B298 S2 收口后，CJK 选词词典差异（`BreakIterator` vs `Intl.Segmenter`）与 iTerm2 部分滚动整图重绘近似登记 **D326**（权重 0，见 `docs/map/05`）。B301 把 R22/R27 裁决为 pi 自身品牌/彩蛋面：pi-java 以自有公告、header logo 与隐藏命令闭环，两项出分母、不登记 D。

R29 安装变更重启警告维持不做；若新的 `selfUpdateCommand` 形成真实安装变更通道，再重新裁决。

### 1.3 仍可动作的窄差

无。

## 2. 仍需遵守的范围裁决

- **R1**：pi 已删除的面，不为旧参照物补功能；删除项须给 pi 删除提交或新锚点缺席证据后才出分母。
- **R2**：Provider 只覆盖已批准的主流范围（26 个内置）；其余长尾 provider 仍排除。
- **R5**：codemode 能力版已按 B161/B177 落地（仍不进对齐分母）；durable、chord、pico3、micro 等面外子系统不做对齐、不进分母；新锚点 telemetry 的 links/propagation、TelemetryStore、renderTrace 同属面外。共享主流行为不能随 R5 跳过。
- **P13-A1（2026-11-30，候选锚点 `31f506b8b`）**：`apps/p4` 并入 R5，不对齐、不进分母。证据：锚点 `a00a5048d` 的 `apps/` 只有 `p2`、`p2-mac`、`p3`；候选锚点新增 `apps/p4`（121 文件，包名 `@earendil-works/p4`，私有 bin `p4`），由 `614cf8d33` 从 p3 逐字复制、`6015d6bc4` 改名为 p4，`package.json` 依赖 `@earendil-works/pi-durable`，`packages/` 内无任何消费者。切锚时同步写入 `map/ANCHOR.md` §范围口径。
- **P13-A2（2026-11-30，候选锚点 `31f506b8b`）**：安装遥测按 R1 删除面处理。pi 在 `484da3a86` 删除 `/api/report-install`、`enableInstallTelemetry` 与 `PI_TELEMETRY`，`client-identity.ts` 的 `getClientIdentity()` 不再接收 settings，归因恒发 `PI_ATTRIBUTION`；pi-java 随之删除 `InstallTelemetry` 门与 `enableInstallTelemetry` 设置项，归因恒发。B253 裁决⑤“安装 ping 不移植”不变；`enableAnalytics`/`trackingId` pi 仍保留，pi-java 不动。实施走独立包（设计稿先审）。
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
