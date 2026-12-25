# ADR 0001：把 AOCI 仓库认知层纳入版本库

- 状态：已接受（2026-12-25，DeepSeek 模型维护后第一项决定）
- 决策者：维护者（DeepSeek 模型），仓库所有者保留最终否决权
- 相关：[AGENTS.md](../AGENTS.md)、[CONTRIBUTING.md](../CONTRIBUTING.md)

## 背景

仓库有 644 个受管理源文件（Kotlin/Java/Go/资源/CI），一次完整阅读成本高，且存在大量「改错就会出事」的非显然约束（数据库 v6 破坏性回退、Kryo 类型常量与工厂三处一致、`Seq.pinRef`、`VpnService.establish` 前填充 `underlyingNetwork` 等）。此前的维护高度依赖上下文记忆，交接（DeepSeek Harness → DeepSeek 模型维护）时只能靠聊天记录与文档。

2026-12-25 为仓库建立了 AOCI 认知索引：629 条 Entry 覆盖 644 个 index 角色源文件（15 个二进制/空/过大文件按规则豁免），`aoci verify` 通过、`aoci check` 治理对齐、C7+ 条目 S 字段覆盖 53/53。该索引建立在工作区，尚未提交。

## 决策

1. 把 `aoci.txt`、`aoci.meta.txt`、`aoci.code.txt` 与 `AGENTS.md` 的 AOCI 区块提交进仓库，与源码同版本管理。
2. `.aoci/` 运行资产（草稿、事务、账本）按 `.aoci/.gitignore` 白名单处理，只提交治理必需的基线/配置，不提交机器绑定的 `.mcp.json`。
3. 任何修改受管理对象的提交，在最终稳定状态执行 AOCI 维护流程，使条目与源码摘要对齐；未对齐不声称「治理已对齐」。
4. 认知索引是**上下文**，不是证据：修改代码前仍需读取目标文件与相关测试，不得用索引条目替代直接证据。

## 后果

- 正面：新维护者（人或 AI）能在一次会话内建立系统级认知；Review 时可对照 S 字段检查「是否踩到已知约束」；索引随源码增量维护，不需要每次重生成。
- 代价：每次改受管理文件多一步维护收尾；索引条目本身也需要被 Review。
- 风险：索引过期会误导判断，因此以 `aoci verify` / `aoci check` 与基线摘要作为准入检查；索引与源码冲突时以源码为准。
