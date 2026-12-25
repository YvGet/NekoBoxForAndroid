# NekoBox for Android (AI-maintained fork)

> **⚠️ 已知问题版本警告 / Known-bad versions**
>
> **v1.7.15 与 v1.7.13 存在已知连接问题，请勿使用，请改用
> [v1.7.16](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases/tag/v1.7.16)
> 或更新版本。** 这两个旧版本的下载保留仅供对照与回退排查。
> 另：v1.7.15 及更早版本导出的日志可能包含敏感信息（包括本地代理密码），
> 如曾导出并分享过日志，建议在设置中重置本地代理密码。详见
> [docs/CHANGELOG.md](docs/CHANGELOG.md)。
>
> **v1.7.15 and v1.7.13 have known connection problems. Do not use them;
> use v1.7.16 or later.** Their downloads are kept only for comparison and
> rollback diagnosis. Logs exported from v1.7.15 or earlier may contain
> sensitive information (including the local proxy password); if you ever
> exported and shared a log, reset the local proxy password in settings.

> **维护分支 / Maintenance fork**
>
> 本仓库是 [yliubjhcgyk/NekoBoxForAndroid](https://github.com/yliubjhcgyk/NekoBoxForAndroid)，基于已归档的
> [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) 最后版本 `1.4.2` 继续维护。
> 上游已于 2026 年归档；本分支的构建、修复和发布以本仓库的
> [Actions](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions) 与
> [Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases) 为准。

> **AI 全面接管声明 / AI-maintained project**
>
> 自 2026-12-19 起，本仓库的日常维护工作全部交由 **AI 维护代理**在仓库所有者授权下独立负责，包括代码修复、测试、依赖升级、CI/CD、文档与发布准备（2026-12-19 至 2026-12-21 由通过 DeepSeek Harness 运行的 AI 编程代理维护；自 2026-12-21 起由 Muse（Meta 的个人 AI 代理）接管维护）。仓库所有者仅保留仓库所有权、访问凭据、签名密钥以及是否正式发布的最终决定权。
>
> **English:** Since 2026-12-19, all day-to-day maintenance of this fork — code fixes, tests, dependency updates, CI/CD, documentation, and release preparation — has been carried out by an AI maintenance agent under the repository owner's authorization (via DeepSeek Harness from 2026-12-19 to 2026-12-21; by Muse, Meta's personal AI agent, from 2026-12-21). The human owner retains only repository ownership, credentials, signing keys, and the final decision on whether to publish. This is not an official upstream release channel and is not affiliated with or endorsed by the original authors.
>
> **许可与发布政策 / License and release policy:** 本仓库及衍生构建物继续按 **GPL-3.0** 分发，保留原始版权声明和 [LICENSE](LICENSE)，并按“现状”提供、不附带担保。只有通过签名验证的 APK 才会进入 GitHub Releases；Actions 中的未签名/测试构建不是正式版本。签名凭据只保存在 GitHub Actions Secrets 中，不写入仓库或聊天记录。

[![CI](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml/badge.svg)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml)
[![AI-maintained](https://img.shields.io/badge/AI-maintained-blueviolet.svg)](docs/README.md#ai-maintenance-and-compliance)
[![API](https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=23)
[![Releases](https://img.shields.io/github/v/release/yliubjhcgyk/NekoBoxForAndroid)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)

> 系统要求：Android 6.0（API 23）及以上。自 v1.7.0 起不再支持 Android 5.0。

sing-box / universal proxy toolchain for Android.

一款使用 sing-box 的 Android 通用代理软件.

## 下载 / Downloads

[![GitHub All Releases](https://img.shields.io/github/downloads/yliubjhcgyk/NekoBoxForAndroid/total?label=downloads-total&logo=github&style=flat-square)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)

[GitHub Releases 下载](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)

构建产物可在 [Actions](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions) 中查看；请只安装带有有效签名的正式 Release APK。也可以用 [Obtainium](https://github.com/ImranR98/Obtainium) 添加本仓库地址跟踪更新。

**签名与迁移说明**：本分支的发布签名证书 SHA-256 指纹为 `63f0e8f2ba0f3292fa0e87221c9ebbac79bde1b149859938d68f89a805ff7a2a`（见 [RELEASING.md](RELEASING.md)），每个 Release 都附带 `SHA256SUMS.txt` 可供校验。本分支内部各版本之间可覆盖安装升级；从上游原版（MatsuriDayo 1.4.2 及更早）迁移时签名不同，需要先在原版里导出配置（分组页菜单 → 导出），卸载原版后安装本分支，再导入配置。

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。**

**The Google Play version has been controlled by a third party since May 2024 and is a non-open
source version. Please do not download it.**

## 项目文档 / Documentation

- [使用说明与维护文档](docs/README.md)
- [更新计划：核心与必要更新优先](docs/upgrade-plan.md)
- [发版前真机回归清单](docs/regression-checklist.md)
- [下载与更新日志](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)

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

- **维护主体**：自 2026-12-19 起，本仓库日常维护全部由 AI 维护代理在仓库所有者授权下承担（2026-12-19 至 2026-12-21 为 DeepSeek Harness 代理；自 2026-12-21 起为 Muse）。接管后的代码、测试、CI、依赖、文档和发布准备均由 AI 生成并提交。
- **人类角色**：仓库所有者仅保留仓库所有权、访问凭据、签名密钥，以及对正式发布的最终决定权；上游原作者不参与本分支的日常维护。
- **上游与标识**：本仓库不是 `MatsuriDayo/NekoBoxForAndroid` 的官方版本，与上游作者无隶属、合作或背书关系；保留上游名称仅用于说明来源，不应将本分支构建物冒充为上游官方发布。
- **许可证与源代码**：本仓库及衍生构建物继续按 GPL-3.0 分发；保留上游版权声明和 [LICENSE](LICENSE)，不附加额外限制。分发二进制构建物时须同时提供对应版本的完整源代码（即本仓库的相应提交）。软件按“现状”提供，不附带担保。
- **发布完整性**：只有通过 `apksigner` 签名验证的 APK 才能进入 GitHub Releases；Actions 中未签名的 CI 产物不是正式版本。2026-12-19 已轮换签名密钥并从当前树移除旧 `release.keystore`（仅保留在旧提交历史中，禁止再用）；当前密钥及密码只保存在 GitHub Actions Secrets 与离线备份中，不写入仓库或聊天记录。当前签名证书的 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。
## Credits

Core:

- [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI:

- [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)
- [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)

Web Dashboard:

- [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta)
