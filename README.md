# NekoBox for Android (AI-maintained fork)

> **⚠️ 已知问题版本警告 / Known-bad versions**
>
> **v1.7.15 与 v1.7.13 存在已知连接问题，请勿使用，请改用
> [v1.7.17](https://github.com/YvGet/NekoBoxForAndroid/releases/tag/v1.7.17)
> 或更新版本（从 v1.7.16 及更早版本升级到 v1.7.17 需卸载重装，见下方签名轮换提示）。** 这两个旧版本的下载保留仅供对照与回退排查。
> 另：v1.7.15 及更早版本导出的日志可能包含敏感信息（包括本地代理密码），
> 如曾导出并分享过日志，建议在设置中重置本地代理密码。详见
> [docs/CHANGELOG.md](docs/CHANGELOG.md)。
>
> **签名轮换提示：** 自 **v1.7.17** 起本仓库更换了发布签名密钥，v1.7.16 及更早版本
> （含上游同签名版本）**无法覆盖安装** v1.7.17。请先在旧版本导出配置，卸载旧版本后
> 安装 v1.7.17 再导入（详见下方「签名与迁移说明」）。
>
> **v1.7.15 and v1.7.13 have known connection problems. Do not use them;
> use v1.7.17 or later (upgrading from v1.7.16 or earlier to v1.7.17 requires a reinstall because of the signing-key rotation; see below).** Their downloads are kept only for comparison and
> rollback diagnosis. Logs exported from v1.7.15 or earlier may contain
> sensitive information (including the local proxy password); if you ever
> exported and shared a log, reset the local proxy password in settings.

> **维护分支 / Maintenance fork**
>
> 本仓库是 [yliubjhcgyk/NekoBoxForAndroid](https://github.com/yliubjhcgyk/NekoBoxForAndroid) 的维护分支（上游基于已归档的
> [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) 最后版本 `1.4.2` 继续维护）。
> 上游 `yliubjhcgyk/NekoBoxForAndroid` 目前仍在活跃维护（v1.7.16 于 2026-12-25 发布）；本仓库由 **DeepSeek 模型** 维护，
> 定位为**跟踪上游的加固分支**：定期合并上游更新，并叠加安全加固、单元测试、CI 与发布验证。
> 本分支的构建与发布以本仓库的 [Actions](https://github.com/YvGet/NekoBoxForAndroid/actions) 与
> [Releases](https://github.com/YvGet/NekoBoxForAndroid/releases) 为准（上游仓库保留为同步来源与回退对照）。

> **AI 全面接管声明 / AI-maintained project**
>
> 自 2026-12-19 起，本仓库的日常维护工作全部交由 **AI 维护代理**在仓库所有者授权下独立负责，包括代码修复、测试、依赖升级、CI/CD、文档与发布准备（2026-12-19 至 2026-12-21 由通过 DeepSeek Harness 运行的 AI 编程代理维护；自 2026-12-21 起由 AI 维护代理持续维护，当前由 **DeepSeek 模型** 承担）。仓库所有者仅保留仓库所有权、访问凭据、签名密钥以及是否正式发布的最终决定权。
>
> **English:** Since 2026-12-19, all day-to-day maintenance of this fork — code fixes, tests, dependency updates, CI/CD, documentation, and release preparation — has been carried out by an AI maintenance agent under the repository owner's authorization (via DeepSeek Harness from 2026-12-19 to 2026-12-21; since 2026-12-21 by the DeepSeek model as the maintaining agent). The human owner retains only repository ownership, credentials, signing keys, and the final decision on whether to publish. This is not an official upstream release channel and is not affiliated with or endorsed by the original authors.
>
> **许可与发布政策 / License and release policy:** 本仓库及衍生构建物继续按 **GPL-3.0** 分发，保留原始版权声明和 [LICENSE](LICENSE)，并按“现状”提供、不附带担保。只有通过签名验证的 APK 才会进入 GitHub Releases；Actions 中的未签名/测试构建不是正式版本。签名凭据只保存在 GitHub Actions Secrets 中，不写入仓库或聊天记录。

[![CI](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml/badge.svg)](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml)
[![AI-maintained](https://img.shields.io/badge/AI-maintained-blueviolet.svg)](docs/README.md#ai-maintenance-and-compliance)
[![API](https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=23)
[![Releases](https://img.shields.io/github/v/release/YvGet/NekoBoxForAndroid)](https://github.com/YvGet/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)

> 系统要求：Android 6.0（API 23）及以上。自 v1.7.0 起不再支持 Android 5.0。

sing-box / universal proxy toolchain for Android.

一款使用 sing-box 的 Android 通用代理软件.

## 下载 / Downloads

[![GitHub All Releases](https://img.shields.io/github/downloads/YvGet/NekoBoxForAndroid/total?label=downloads-total&logo=github&style=flat-square)](https://github.com/YvGet/NekoBoxForAndroid/releases)

[GitHub Releases 下载](https://github.com/YvGet/NekoBoxForAndroid/releases)

构建产物可在 [Actions](https://github.com/YvGet/NekoBoxForAndroid/actions) 中查看；请只安装带有有效签名的正式 Release APK。也可以用 [Obtainium](https://github.com/ImranR98/Obtainium) 添加本仓库地址跟踪更新。

**签名与迁移说明**：自 **v1.7.17** 起，本分支的发布签名证书 SHA-256 指纹为 `c6afc72510d702f635532f51a69db89d8444758c1a6a92f1ba96824c128b9057`（见 [RELEASING.md](RELEASING.md)），每个 Release 都附带 `SHA256SUMS.txt` 可供校验。**2026-12-25 已轮换签名密钥**：v1.7.16 及更早版本（含上游 `yliubjhcgyk` 的同签名版本）与本分支 v1.7.17 签名不同，**无法覆盖安装**——请先在旧版本里导出配置（分组页菜单 → 导出），卸载旧版本后安装 v1.7.17，再导入配置。自 v1.7.17 起本分支内部各版本可互相覆盖升级；从上游原版（MatsuriDayo 1.4.2 及更早）迁移时签名同样不同，处理方式相同。

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。**

**The Google Play version has been controlled by a third party since May 2024 and is a non-open
source version. Please do not download it.**

## 项目文档 / Documentation

- [使用说明与维护文档](docs/README.md)
- [更新计划：核心与必要更新优先](docs/upgrade-plan.md)
- [发版前真机回归清单](docs/regression-checklist.md) · [版本记录与已知问题](docs/CHANGELOG.md)
- [安全策略与残余风险](SECURITY.md) · [参与维护](CONTRIBUTING.md)
- [下载与更新日志](https://github.com/YvGet/NekoBoxForAndroid/releases)

## 质量与验证 / Quality and verification

每次推送到 `main` 或提交 PR 时，[CI](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml) 会运行三项检查：

- **LibCore 原生构建**：Go 1.26 + NDK 28.2 构建 `libcore.aar`（sing-box 1.14.10 + 7 个 Neko patch）。
- **LibCore Go 测试**：`go test ./internal/...`，覆盖 Hysteria2 pending-offer 生命周期（`hy2probe`）、连接测试的单请求与超时归属（`urltestprobe`）等。
- **单元测试与 Lint**：`./gradlew :app:testOssDebugUnitTest :app:lintOssDebug`，包含备份规则、日志落盘脱敏、连接测试流程与状态机等纯 JVM 单测。

需要真实进程或真实握手的检查放在每晚的 [Runtime Smoke](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/smoke.yml)（也可手动触发）：一条用 Xray 26.11.9 + sing-box CLI 在 127.0.0.1 上跑通 VMess + TLS + WebSocket + AES-128-GCM 的真实请求（`scripts/smoke-vmess-tls.sh`，与 `scripts/smoke-vmess-tls.ps1` 等价），另一条用本地 Hysteria2 服务端跑 `hy2probe` 的丢包/取消握手故障注入测试。

本地复现：`./gradlew :app:testOssDebugUnitTest :app:lintOssDebug`、`cd libcore && go test ./internal/...`、`bash scripts/smoke-vmess-tls.sh --sing-box <sing-box> --xray <xray>`。自动化检查不能替代真机验证，发版前仍按[真机回归清单](docs/regression-checklist.md)执行。

## 仓库认知索引 / Repository cognition volume (AOCI)

仓库根目录的 `aoci.txt`、`aoci.code.txt` 与 `.aoci/` 是本仓库的 AOCI 认知层：每个受管文件有一条索引（职责、引用、符号、约束），由 `tools/bin/aoci.exe` 校验，规则见 [AGENTS.md](AGENTS.md) 与 [ADR 0001](docs/adr/0001-adopt-aoci-cognition-volume.md)。修改受管文件后需要同步更新对应条目；这只是维护辅助，不影响构建。

## 支持的代理协议 / Supported Proxy Protocols

* SOCKS (4/4a/5)
* HTTP(S)
* SSH
* Shadowsocks
* VMess
* Trojan
* VLESS
* AnyTLS
* ShadowTLS
* TUIC
* Hysteria 1/2
* WireGuard
* Trojan-Go (trojan-go-plugin)
* NaïveProxy (naive-plugin)
* Mieru (mieru-plugin)

请到[插件文档](docs/README.md#plugins)了解需要单独安装的插件；相关插件仍来自上游插件仓库，本分支不重建也不签名。

See [the plugins section](docs/README.md#plugins) for protocols that require a separate plugin.
Those plugins still come from the upstream plugin repository and are not rebuilt or signed by
this fork.

## 支持的订阅格式 / Supported Subscription Format

* 一些广泛使用的格式 (如 Shadowsocks, ClashMeta 和 v2rayN)
* sing-box 出站

仅支持解析出站，即节点。分流规则等信息会被忽略。

* Some widely used formats (like Shadowsocks, ClashMeta and v2rayN)
* sing-box outbound

Only resolving outbound, i.e. nodes, is supported. Information such as diversion rules are ignored.

## AI 维护与合规 / AI maintenance and compliance

- **维护主体**：自 2026-12-19 起，本仓库日常维护全部由 AI 维护代理在仓库所有者授权下承担（2026-12-19 至 2026-12-21 为 DeepSeek Harness 代理；自 2026-12-21 起由 DeepSeek 模型维护）。接管后的代码、测试、CI、依赖、文档和发布准备均由 AI 生成并提交。
- **人类角色**：仓库所有者仅保留仓库所有权、访问凭据、签名密钥，以及对正式发布的最终决定权；上游原作者不参与本分支的日常维护。
- **上游与标识**：本仓库不是 `MatsuriDayo/NekoBoxForAndroid` 或 `yliubjhcgyk/NekoBoxForAndroid` 的官方版本，与上游作者无隶属、合作或背书关系；本分支定期合并 `yliubjhcgyk/NekoBoxForAndroid` 的更新并叠加加固，保留上游名称仅用于说明来源，不应将本分支构建物冒充为上游官方发布。
- **许可证与源代码**：本仓库及衍生构建物继续按 GPL-3.0 分发；保留上游版权声明和 [LICENSE](LICENSE)，不附加额外限制。分发二进制构建物时须同时提供对应版本的完整源代码（即本仓库的相应提交）。软件按“现状”提供，不附带担保。
- **发布完整性**：只有通过 `apksigner` 签名验证的 APK 才能进入 GitHub Releases；Actions 中未签名的 CI 产物不是正式版本。2026-12-19 与 2026-12-25 两次轮换签名密钥；旧 `release.keystore` 与 v1.7.16 及更早版本使用的证书（`63f0…7a2a`）均已退役，禁止再用；当前密钥（v1.7.17 起）及密码只保存在 GitHub Actions Secrets 与离线备份中，不写入仓库或聊天记录。当前签名证书的 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。
## Credits

Core:

- [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI:

- [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)
- [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)

Web Dashboard:

- [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta)
