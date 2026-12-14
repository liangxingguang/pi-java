# 09 - 未对齐项清单（当前锚点 `31f506b8b`）

> 【背景摘要】本稿只保留**尚未对齐**的单元与仍可动作的窄差；已对齐或已完成的批次记录全部移除，历史在 git。
>
> 读数真源：`docs/05` §1；逐行证据：`docs/map/02-ai-units.md`、`04-coding-agent-units.md`、`05-tui-web-units.md`、`07-mcp-units.md`；未结项权威表：`docs/04` §1.4–§1.8。当前锚点为 `31f506b8b`（`CURRENT_PI_PIN`）；旧锚点 `a00a5048d` 降为参照（切锚前 1,381.5/1,384＝99.8%）。范围裁决（R1/R2/R5 等）见 `docs/04` §2，本稿不复写。

> 候选锚点 `fa1dfe547` 的切锚设计与执行计划见 [`docs/35-pi-reanchor-design.md`](35-pi-reanchor-design.md)；在 G6 完成前本文仍按当前锚点 `31f506b8b` 记录。

## 1. 剩余差距总览

> L0 telemetry、L1 AI（B304 已闭环）、L2 agent-core、L5 coding-agent（B305 已闭环）、L7 TUI/web（B306 已闭环）、L6 会话/评测与 L8 examples 均无未对齐项。

| 层 | 当前读数 | 未对齐项 |
|---|---:|---|
| **合计 L0–L7** | **1,397/1,397＝100%** | 0 |

## 2. 关闭口径

1. 逐项修完后回填对应 `docs/map/` 行、`docs/05` §1 与 `docs/04` §1，读数按加权公式复算。
2. 无法消除的差异登记 D 窄差后再复算；未编号前不进入发布读数。
3. 范围裁决（R1/R2/R5、模型可见面优先等）维持 `docs/04` §2，不因本稿变化；R22/R27 属 pi 自身品牌/彩蛋面，按面外项出分母，不登记 D。
4. 验证：分模块 `mvn test -pl <module> -am`；收口时全仓 `mvn clean verify -Dfrontend.skip=true`（零错误、零告警）。
