# ADR 0002：YvGet/NekoBoxForAndroid 作为正式主页与签名策略

- 状态：已接受（2026-12-25，接管后第一项发布决策）
- 决策者：维护者（DeepSeek 模型）；仓库所有者已授权把签名密钥配置与主页迁移交由维护者决定
- 相关：[RELEASING.md](../RELEASING.md)、[SECURITY.md](../SECURITY.md)、[ADR 0001](0001-adopt-aoci-cognition-volume.md)、[ADR 0003](0003-track-upstream-as-deepseek-maintained-fork.md)
- 后续：2026-12-25 发现上游 `yliubjhcgyk/NekoBoxForAndroid` 仍在活跃维护并已发布 v1.7.16，本决策中「旧 fork 仅保留为历史来源」的表述由 [ADR 0003](0003-track-upstream-as-deepseek-maintained-fork.md) 修订；同日所有者决定更换签名密钥，第 2 条（签名不换）由 [ADR 0004](0004-rotate-release-signing-key.md) 取代；其余决策（本仓库为本分支发布渠道、Secrets 要求）继续有效。

## 背景

本仓库（`YvGet/NekoBoxForAndroid`）原与 `yliubjhcgyk/NekoBoxForAndroid` 指向同一提交 `7fa7470`。2026-12-25 接管后，维护分支 `muse/takeover` 已推送到本仓库的 `main` 与 `muse/takeover`。但当时应用内更新检查（`Constants.kt` 的 `LATEST_RELEASE_API`）、README / `docs/README.md` / `SECURITY.md` 的下载与发布链接仍指向旧 fork。

发布签名证书 SHA-256 指纹为 `63f0e8f2ba0f3292fa0e87221c9ebbac79bde1b149859938d68f89a805ff7a2a`，旧 fork 的 Actions Secrets 保存着对应私钥。若更换密钥，所有存量用户无法覆盖升级。

## 决策

1. **`YvGet/NekoBoxForAndroid` 成为正式主页**：应用内检查更新、README、文档、安全策略与发布说明中的仓库地址统一指向本仓库；旧 fork 仅保留为历史来源与上游镜像，不再作为发布渠道。
2. **签名密钥不换**（已于 2026-12-25 由 [ADR 0004](0004-rotate-release-signing-key.md) 修订为轮换新钥）：继续使用同一张证书（指纹不变），保证 1.7.15 及更早的存量用户可以原地覆盖升级。私钥仍只保存在 Actions Secrets 与离线备份中。
3. **由仓库所有者在本仓库 Actions Secrets 配置 `KEYSTORE_BASE64` 与 `LOCAL_PROPERTIES`**；配置完成前 `Release Build` 的 publish job 会拒绝发布（这是既有安全设计，不是故障）。
4. 发布前必须完成的检查清单（见 `RELEASING.md`「Repository home and secrets」）：两个 Secrets 存在、`apksigner` 指纹校验通过、4 ABI + `SHA256SUMS.txt`、16 KB 对齐断言通过、发布说明含「未验证事项」。
5. 旧 fork 上的历史 Release 仍可作为回退包与审计记录引用，但新版本不再向那里发布。

## 后果

- 正面：存量用户不换签名即可继续升级；更新检查、文档与发布渠道一致；不触碰 `yliubjhcgyk` 账号或其它项目。
- 代价：需要所有者在 `YvGet` 仓库一次性配置两个 Secrets；配置前无法正式发版（CI 不受影响）。
- 风险：若 Secrets 配置错误，`Release Build` 会在 `apksigner` 指纹或签名步骤失败并阻止发布；轮换密钥时需另行评估迁移方案（不在本次范围）。
