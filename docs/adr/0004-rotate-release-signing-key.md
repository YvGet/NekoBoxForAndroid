# ADR 0004：轮换发布签名密钥（v1.7.17 起）

- 状态：已接受（2026-12-25）
- 决策者：仓库所有者；维护者（DeepSeek 模型）执行
- 相关：[RELEASING.md](../RELEASING.md)、[SECURITY.md](../SECURITY.md)、[ADR 0002](0002-yvget-as-canonical-home.md)、[ADR 0003](0003-track-upstream-as-deepseek-maintained-fork.md)

## 背景

ADR 0002 第 2 条原定「签名密钥不换」，前提是继续使用上游 `yliubjhcgyk/NekoBoxForAndroid` Actions Secrets 中保存的私钥（证书指纹 `63:F0:E8:F2:…:7A:2A`）。2026-12-25 核对发现：本机没有该密钥库的离线备份，旧仓库的 Secrets 也无法在 `YvGet` 直接复用。仓库所有者随后明确决定**换新钥**。

## 决策

1. **生成新密钥**：维护者按所有者指示在仓库外生成 4096 位 RSA 的 PKCS#12 密钥库（alias `release`，有效期 10000 天），新证书 SHA-256 指纹为 `c6afc72510d702f635532f51a69db89d8444758c1a6a92f1ba96824c128b9057`。私钥只保存在所有者的本地 `signing/` 目录与 GitHub Actions Secrets，不进入仓库或聊天记录。
2. **流水线与文档对齐**：`.github/workflows/release.yml` 的 `EXPECTED_CERT_SHA256`、README、`docs/README.md`、`SECURITY.md`、`RELEASING.md` 统一改为新指纹；旧证书退役，不再用于任何新发布。
3. **迁移告知**：v1.7.16 及更早版本（含上游同签名版本）与新签名不同，**无法覆盖安装** v1.7.17。README、CHANGELOG、文档与回归清单写明：先导出配置 → 卸载旧版 → 安装 v1.7.17 → 导入配置；自 v1.7.17 起本分支内部版本可互相覆盖升级。
4. **回滚含义**：v1.7.17 不能与 v1.7.16 及更早版本互相降级覆盖；回退需卸载后安装旧版。

## 后果

- 正面：不再依赖无法取得的旧私钥，发布链路由本仓库自主掌控；旧证书退役后信任面收敛。
- 代价：存量用户必须卸载重装并手动导入配置；Obtainium 等工具的签名校验需重新信任；与上游版本之间不再能互相覆盖。
- 风险：新私钥若仅存于本地与 Actions Secrets，需所有者尽快做离线备份；遗失后只能再次轮换并再次要求用户重装。
