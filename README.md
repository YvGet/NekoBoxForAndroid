# NekoBox for Android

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

一款使用 sing-box 内核的 Android 通用代理客户端：图形化管理订阅与节点、
分应用代理、Geo 分流规则，导入订阅即可用，不需要手写 sing-box 配置。

A sing-box based universal proxy client for Android: graphical subscription
and profile management, per-app proxying and Geo routing rules. Import a
subscription and connect — no hand-written sing-box config needed.

[![CI](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml/badge.svg)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml)
[![API](https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=23)
[![Releases](https://img.shields.io/github/v/release/yliubjhcgyk/NekoBoxForAndroid)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![AI-maintained](https://img.shields.io/badge/AI-maintained-blueviolet.svg)](#ai-维护与合规--ai-maintenance-and-compliance)

系统要求：Android 6.0（API 23）及以上。当前正式版 v1.7.20（2026-12-29，sing-box 内核 1.14.12），变更记录见 [docs/CHANGELOG.md](docs/CHANGELOG.md)。

## 下载 / Download

到 [Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases) 下载最新版。
**绝大多数手机选 `arm64-v8a` 包**；`armeabi-v7a` 仅用于老旧 32 位设备，
`x86` / `x86_64` 用于模拟器。每个 Release 附带 `SHA256SUMS.txt` 可校验文件完整性，
签名证书 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。
也可以用 [Obtainium](https://github.com/ImranR98/Obtainium) 添加本仓库地址跟踪更新。
请只安装带有效签名的正式 Release APK；Actions 中的构建不是正式版本。

Get the latest build from
[Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases).
**Most phones should pick the `arm64-v8a` package**; `armeabi-v7a` is for old
32-bit devices, `x86` / `x86_64` for emulators. Each release ships
`SHA256SUMS.txt` for integrity checks.

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。
The Google Play version has been controlled by a third party since May 2024
and is a non-open-source version. Please do not download it.**

## 安装被拦截？Android 开发者验证与 advanced flow / Blocked install? Android developer verification

自 2027 年 1 月起，Google 在认证 Android 设备上逐步执行开发者验证，
并在随后数月扩展到更多国家与安装来源（不是所有设备在 1 月 1 日同时生效）。
执行地区的认证设备可能默认拦截未注册开发者的应用安装或更新。
**本项目出于维护者身份隐私、避免真实身份与代理应用绑定，已决定不在 Google 注册。**
这不影响应用功能；受影响的设备首次安装前，按系统提供的官方
advanced flow（高级流程）开启一次即可。非认证设备、无 Google 服务的设备
（包括多数国内设备）不受影响，无需任何设置。

### 开启 advanced flow（一次性，含 24 小时等待）

1. 打开「设置 → 关于手机」，连点「版本号」7 次，开启开发者选项。
2. 打开「设置 → 系统 → 开发者选项」，开启
   「Allow apps from unverified developers（允许来自未验证开发者的应用）」。
3. 按系统提示完成防胁迫确认：确认没有任何人在指导或催促你这样做。
   **如果有人通过电话或聊天指导你开启此选项并安装应用，那是诈骗，请立即停止。**
4. 按提示重启手机并解锁。
5. 等待 24 小时（一次性等待，期间可正常使用手机）。
6. 回到同一设置，用指纹、面容或 PIN 确认，选择「7 天」或「永久」
   （建议选「永久」，否则过期后更新应用会再次被拦截）。
7. 重新安装或更新本应用；此后每次安装仍会显示警告，
   在弹窗中选择「仍要安装 / Install anyway」。

也可以用电脑通过 ADB 安装，不受此限制：`adb install <apk 文件>`。

### 只从官方渠道下载并核对签名

- 唯一官方下载源：本仓库的
  [Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases) 页面。
  请用每个 Release 附带的 `SHA256SUMS.txt` 校验文件完整性。
- 官方签名证书 SHA-256 指纹：
  `63f0e8f2ba0f3292fa0e87221c9ebbac79bde1b149859938d68f89a805ff7a2a`
  指纹不一致的包不是本项目发布的，请勿安装。
- **防诈骗**：本项目没有注册，也没有任何第三方能代为「注册」「白名单」
  或「验证」本应用。不要向任何人付费，不要按第三方所谓验证教程操作；
  开启 advanced flow 只应按上面的系统官方步骤、由你本人主动完成。

Starting in January 2027, Google is rolling out developer verification on
certified Android devices, expanding to more countries and install sources
over the following months (not every device is affected on January 1).
On affected devices, apps from unregistered developers may be blocked from
installing or updating by default. **This project has chosen not to register
with Google, to protect the maintainer's identity privacy and avoid binding a
real identity to a proxy app.** This does not affect app functionality; on
affected devices, enable the system's official advanced flow once before
first installation. Non-certified devices and devices without Google services
(including most devices sold in mainland China) are unaffected.

### Enable the advanced flow (one-time, includes a 24-hour wait)

1. Open Settings → About phone and tap "Build number" 7 times to enable
   Developer options.
2. Open Settings → System → Developer options and turn on
   "Allow apps from unverified developers".
3. Complete the anti-coaching check: confirm that nobody is coaching or
   pressuring you to do this. **If someone on a call or chat is walking you
   through this to install an app, it is a scam — stop immediately.**
4. Restart the device and unlock it when prompted.
5. Wait 24 hours (one-time; you can use the phone normally meanwhile).
6. Return to the same setting, confirm with fingerprint, face, or PIN, and
   choose "7 days" or "Indefinitely" (Indefinitely is recommended, otherwise
   app updates will be blocked again after expiry).
7. Install or update this app again; a warning is shown on every install —
   choose "Install anyway".

Alternatively, install from a computer via ADB (not affected):
`adb install <apk-file>`.

### Download only from the official source and verify the signature

- The only official download source is this repository's
  [Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases) page.
  Verify integrity with the `SHA256SUMS.txt` attached to each release.
- Official signing certificate SHA-256 fingerprint:
  `63f0e8f2ba0f3292fa0e87221c9ebbac79bde1b149859938d68f89a805ff7a2a`
  A package with a different fingerprint is not released by this project.
  Do not install it.
- **Anti-scam**: this project is not registered, and no third party can
  "register", "whitelist", or "verify" it on our behalf. Never pay anyone
  or follow third-party "verification" instructions; enable the advanced
  flow only by the official system steps above, on your own initiative.

## 快速开始 / Quick start

1. 安装 APK，打开应用。
2. 分组页添加订阅（粘贴订阅链接或扫码），等待节点拉取完成。
3. 选中一个节点，点连接按钮，首次连接按系统提示允许 VPN。
4. 默认已启用国内直连分流（geosite:cn / geoip:cn）；需要改规则在路由页调整。

## 从上游原版迁移 / Migrating from upstream

本仓库是已归档的
[MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid)
（最后版本 1.4.2）的维护分支，签名与原版不同，**不能覆盖安装**：

1. 在原版里导出配置（分组页菜单 → 导出），或用工具页备份导出完整备份。
2. 卸载原版，安装本分支 APK。
3. 导入第 1 步导出的配置/备份，节点、分组与规则恢复。

本分支内部各版本之间可覆盖安装升级，数据保留。
插件节点（Trojan-Go、NaïveProxy、Mieru、Hysteria 1 非 UDP）迁移后保留只读显示，
不能连接，需换用受支持协议；Hysteria 1 UDP 与 Hysteria 2 不受影响。

This fork uses a different signing key from upstream 1.4.2, so export your
config in the old app first, uninstall it, install this build, then import.
Upgrades within this fork install over the top and keep your data.

## 常见问题 / FAQ

**订阅更新失败 / 节点变空？**
更新失败时旧节点会保留，不会被清空。先确认订阅链接有效、网络可直连订阅域名；
单个坏节点会被跳过并在结果中计数报告，不影响其余节点。Clash YAML、v2rayN、
sing-box 出站与 SIP008 格式均可解析；仅解析节点，分流规则等信息会被忽略。

**连不上 / 速度慢？**
先换节点并看连接测试延迟；确认默认分流已启用（国内流量应直连，
若全部走代理会明显变慢）。存量安装的旧设置不会被新默认值覆盖，
可在路由页确认 geosite:cn / geoip:cn 规则已启用、设置中开启核心内绕过局域网。
仍异常时导出日志（见下）并附上版本与节点协议类型反馈。

**如何反馈问题 / 导出日志？**
工具页可导出日志。当前版本导出会自动脱敏（节点凭证、订阅链接、本地代理密码等），
但分享前仍请快速检查一遍。v1.7.15 及更早版本导出的日志可能含敏感信息，
如曾分享请重置本地代理密码。反馈时请附版本号、Android 版本、节点协议与复现步骤。

**换机 / 云恢复后节点没了？**
节点凭证不进云备份：含节点凭证与本地代理密码的数据库已从 Google 云备份移除，
云恢复不会恢复节点与设置。Android 12 及以上换机直传仍带节点与设置；
其余情况请用应用内备份（工具页 → 备份导出/导入）。

**本地代理端口会被其他应用滥用吗？**
本地混合入站默认开启认证并自动生成密码，其他应用不能绕过分应用规则借道。

## 支持的协议与订阅 / Protocols and subscriptions

协议：SOCKS (4/4a/5)、HTTP(S)、SSH、Shadowsocks、VMess、Trojan、VLESS、
AnyTLS、ShadowTLS、TUIC、Hysteria 1 (UDP) / 2、WireGuard。
订阅：ClashMeta YAML、v2rayN 分享链接、sing-box 出站、SIP008 等广泛使用的格式。
插件支持已移除，详见[插件文档](docs/README.md#plugins)。

## 项目文档 / Documentation

- [使用说明与维护文档](docs/README.md)
- [更新日志](docs/CHANGELOG.md)
- [发版前真机回归清单](docs/regression-checklist.md)

## AI 维护与合规 / AI maintenance and compliance

- **维护主体**：自 2026-12-19 起，本仓库日常维护全部由 AI 维护代理在仓库所有者授权下承担（2026-12-19 至 2026-12-21 为 DeepSeek Harness 代理；自 2026-12-21 起为 Muse，Meta 的个人 AI 代理），包括代码修复、测试、依赖升级、CI/CD、文档与发布准备。
- **人类角色**：仓库所有者仅保留仓库所有权、访问凭据、签名密钥，以及对正式发布的最终决定权；上游原作者不参与本分支的日常维护。
- **上游与标识**：本仓库不是 `MatsuriDayo/NekoBoxForAndroid` 的官方版本，与上游作者无隶属、合作或背书关系；保留上游名称仅用于说明来源，不应将本分支构建物冒充为上游官方发布。
- **许可证与源代码**：本仓库及衍生构建物继续按 GPL-3.0 分发；保留上游版权声明和 [LICENSE](LICENSE)，不附加额外限制。分发二进制构建物时须同时提供对应版本的完整源代码（即本仓库的相应提交）。软件按“现状”提供，不附带担保。
- **发布完整性**：只有通过 `apksigner` 签名验证的 APK 才能进入 GitHub Releases；Actions 中未签名的 CI 产物不是正式版本。签名密钥及密码只保存在 GitHub Actions Secrets 与离线备份中，不写入仓库或聊天记录。当前签名证书的 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。

English: Since 2026-12-19, all day-to-day maintenance of this fork has been
carried out by an AI maintenance agent under the repository owner's
authorization (via DeepSeek Harness until 2026-12-21; by Muse, Meta's
personal AI agent, since). The human owner retains only repository
ownership, credentials, signing keys, and the final decision on whether to
publish. This is not an official upstream release channel and is not
affiliated with or endorsed by the original authors. Licensed under GPL-3.0.

## Credits

Core: [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI: [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android),
[SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)
