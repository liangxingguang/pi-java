# 09 - 未对齐项清单（当前锚点 `31f506b8b`）

> 【背景摘要】本稿只保留**尚未对齐**的单元与仍可动作的窄差；已对齐或已完成的批次记录全部移除，历史在 git。
>
> 读数真源：`docs/05` §1；逐行证据：`docs/map/02-ai-units.md`、`04-coding-agent-units.md`、`05-tui-web-units.md`、`07-mcp-units.md`；未结项权威表：`docs/04` §1.4–§1.8。当前锚点为 `31f506b8b`（`CURRENT_PI_PIN`）；旧锚点 `a00a5048d` 降为参照（切锚前 1,381.5/1,384＝99.8%）。范围裁决（R1/R2/R5 等）见 `docs/04` §2，本稿不复写。

## 1. 剩余差距总览

> L0 telemetry、L2 agent-core、L6 会话/评测与 L8 examples 已全部对齐（`docs/04` §1.8），不在本稿范围。

| 层 | 当前读数 | 未对齐项 |
|---|---:|---|
| L1 AI（map/02） | **237.0/246＝96.3%** | 7 项：`#73`／`#71`／`#37`／`#114`／`A3`／`A5`／`A2` |
| L5 coding-agent（map/04） | **455.5/462＝98.6%** | 4 项：`notices.*`／`E3-18`／`project_trust`／`--agent-dir` |
| L7 TUI/web（map/05） | **245.5/251＝97.8%** | 4 项：`K27`／`R14`／`K18`／OSC 7577 |
| **合计 L0–L7** | **1,376.0/1,397＝98.5%** | 切锚前为 1,381.5/1,384＝99.8% |

## 2. L1 AI（7 项，扣 9.0）

| 单元 | 权重 | 扣分 | 缺口摘要 | 详情 |
|---|---:|---:|---|---|
| `#73 provider-retry` | 3 | 1.5 | `onResponse` 未上报每次失败尝试的 HTTP 状态／重试响应 | `docs/04` §1.4 |
| `#71 RetryableError` | 2 | 1.0 | 缺 `rate increased too quickly`、Mistral `provider stopped with: error`、OpenRouter 空 stop 判据 | 同上 |
| `#37 diagnostics` | 1 | 0.5 | 未记录 OpenRouter `native_finish_reason` | 同上 |
| `#114`（新增） | 3 | 1.5 | Anthropic 非 strict 未保留 `$schema` | 同上 |
| `A3 openai-responses` | 3 | 1.5 | 回放工具调用缺 `status:"completed"` | 同上 |
| `A5 google-generative-ai` | 3 | 1.5 | 模型 ID 前缀识别、`xhigh` 档、流未结束无 finish reason 的错误文案 | 同上 |
| `A2 openai-completions` | 3 | 1.5 | `thinkingFormat:"ant-ling"` 未映射为 `deepseek` | 同上 |

## 3. L5 coding-agent（4 项，ΔΣw +4、扣 2.5）

| 单元 | 权重 | 扣分 | 缺口摘要 | 详情 |
|---|---:|---:|---|---|
| `E2-14` → `notices.*` | 1→4 | 1.0 | `showCacheMissNotices` 已拆为 4 个 `notices.*` 键，pi-java 仍单键 | `docs/04` §1.5 |
| `E3-18` bash 执行条目 | 1 | 0.5 | 无 `acceptingOutput` 等价状态，命令结束后余留输出仍可能累计 | 同上 |
| `project_trust` | 2 | 1.0 | 未采用 `ExtensionBlockedStatus.permission` 形态 | 同上 |
| CLI `--agent-dir` | 1 | 0 | 缺失，仅环境变量 | 同上 |

## 4. L7 TUI/web（4 项，ΔΣw +1、扣 2.0）

| 单元 | 权重 | 扣分 | 缺口摘要 | 详情 |
|---|---:|---:|---|---|
| `K27` 提示历史 | 1 | 0.5 | 仅抑制与最近一条相同；pi 为重复提示前移去重 | `docs/04` §1.6 |
| `R14` 图片渲染 | 1 | 0.5 | 常规模式无增量追加，Kitty 每图全量重绘；图像 ID 未限 signed 32 位 | 同上 |
| `K18` 键位提示 | 2 | 1.0 | 设置选择器硬编码 `Enter/Space to change · Esc to cancel` | 同上 |
| OSC 7577 会话恢复 | 1 | 0 | 报告 resume 命令，pi-java 无 | 同上 |

## 5. 关闭口径

1. 逐项修完后回填对应 `docs/map/` 行、`docs/05` §1 与 `docs/04` §1，读数按加权公式复算。
2. 无法消除的差异登记 D 窄差后再复算；未编号前不进入发布读数。
3. 范围裁决（R1/R2/R5、模型可见面优先等）维持 `docs/04` §2，不因本稿变化；R22/R27 属 pi 自身品牌/彩蛋面，按面外项出分母，不登记 D。
4. 验证：分模块 `mvn test -pl <module> -am`；收口时全仓 `mvn clean verify -Dfrontend.skip=true`（零错误、零告警）。
