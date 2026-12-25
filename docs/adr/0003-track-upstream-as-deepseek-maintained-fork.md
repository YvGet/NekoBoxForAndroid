# ADR 0003：由 DeepSeek 模型维护，作为跟踪上游的加固分支

- 状态：已接受（2026-12-25）
- 决策者：仓库所有者；维护者（DeepSeek 模型）执行
- 相关：[ADR 0002](0002-yvget-as-canonical-home.md)、[upgrade-plan.md](../upgrade-plan.md)、[CHANGELOG.md](../CHANGELOG.md)

## 背景

2026-12-25 的核查显示，上游 `yliubjhcgyk/NekoBoxForAndroid` 并未停止维护：它当天发布了 `v1.7.16`（tag 指向 `c1cf4e6`，即本分支 fork 点 `7fa7470` 加版本号变更），随后合并了 PR #32–#35（v1.7.16 记录、已知问题版本警告、上游 AOCI 认知索引、本地 DNS transport 去重修复 `ca5bfb5`），并仍在持续提交。ADR 0002 中「旧 fork 仅保留为历史来源」的前提不再成立；同时项目所有者明确本仓库由 **DeepSeek 模型** 维护。

## 决策

1. **维护主体**：本仓库由 DeepSeek 模型作为 AI 维护代理、在仓库所有者授权下维护；README、`docs/README.md`、`SECURITY.md`、ADR 与升级计划统一使用这一表述。仓库所有者保留所有权、访问凭据、签名密钥与是否发布的最终决定权。
2. **定位**：本仓库是**跟踪上游的加固分支**。上游 `yliubjhcgyk/NekoBoxForAndroid` 继续作为更新来源；本分支在其之上叠加安全加固（云备份排除凭据库、release 日志落盘脱敏）、纯 JVM 单测、CI 诊断与夜间运行时冒烟（VMess TLS、Hysteria2 故障注入）、治理文档与 AOCI 认知索引。
3. **同步方式**：定期 `git fetch origin` 后把 `origin/main` 合并进本分支（不 rebase 已推送历史）；代码与文档冲突逐项按「上游功能修复优先、本分支加固保留」处理；AOCI 卷保留本分支的覆盖全仓版本，合并后重跑 `aoci_maintain` 对齐，不并入上游的首批部分索引。
4. **版本号**：不占用上游已发布的版本号。合并上游 `v1.7.16` 后本分支发布为 `1.7.17`（versionCode 68，×5 = 340）；此后本分支版本号在上游之上递增，tag 由本仓库 `Release Build` 生成。
5. **主页与发布渠道**：本分支的更新检查（`Constants.kt`）、README、文档与发布仍指向本仓库 `YvGet/NekoBoxForAndroid`（ADR 0002 第 1、3–5 条继续有效）；签名证书已于 2026-12-25 轮换（新指纹 `c6af…9057`，见 [ADR 0004](0004-rotate-release-signing-key.md)），v1.7.17 起使用新密钥，v1.7.16 及更早版本的用户需先导出配置、卸载后重装。

## 后果

- 正面：不再错误宣称上游已归档；用户与本分支都能继续获得上游修复；本分支的加固项有明确归属与记录。
- 代价：需要周期性同步上游并处理文档/AOCI 冲突；两个仓库各自发布，版本号必须错开（本分支 ≥ 1.7.17）。
- 风险：上游若发生大范围重构，合并成本上升；届时按 [upgrade-plan.md](../upgrade-plan.md) 评估是否暂停同步并记录原因。
