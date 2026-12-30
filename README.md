# NekoBox for Android（DeepSeek 维护的加固分支）

> **⚠️ 已知问题版本警告 / Known-bad versions**
>
> **v1.7.15 与 v1.7.13 存在已知连接问题，请勿使用，请改用
> [v1.7.22](https://github.com/YvGet/NekoBoxForAndroid/releases/tag/v1.7.22)
> 或更新版本（从 v1.7.16 及更早版本升级到本分支需卸载重装，见下方签名轮换提示）。** 这两个旧版本的下载保留仅供对照与回退排查。
> 另：v1.7.15 及更早版本导出的日志可能包含敏感信息（包括本地代理密码），
> 如曾导出并分享过日志，建议在设置中重置本地代理密码。详见
> [docs/CHANGELOG.md](docs/CHANGELOG.md)。
>
> **签名轮换提示：** 自 **v1.7.17** 起本仓库更换了发布签名密钥，v1.7.16 及更早版本
> （含上游同签名版本）**无法覆盖安装**本分支 v1.7.17 及更新版本。请先在旧版本导出配置，
> 卸载旧版本后安装新版再导入（详见下方「签名与迁移」）。
>
> **v1.7.15 and v1.7.13 have known connection problems. Do not use them;
> use v1.7.22 or later (upgrading from v1.7.16 or earlier requires a reinstall because of the signing-key rotation; see below).** Their downloads are kept only for comparison and
> rollback diagnosis. Logs exported from v1.7.15 or earlier may contain
> sensitive information (including the local proxy password); if you ever
> exported and shared a log, reset the local proxy password in settings.

> **维护分支 / Maintenance fork**
>
> 本仓库是 [yliubjhcgyk/NekoBoxForAndroid](https://github.com/yliubjhcgyk/NekoBoxForAndroid) 的加固分支（后者基于已归档的
> [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) 最后版本 `1.4.2` 继续维护）。
> 上游仍在活跃维护，本分支把它当作**更新参考与回退对照**，但版本、构建、签名与发布完全独立：
> 本分支的构建与发布以本仓库的 [Actions](https://github.com/YvGet/NekoBoxForAndroid/actions) 与
> [Releases](https://github.com/YvGet/NekoBoxForAndroid/releases) 为准。
> 本仓库由 **DeepSeek 模型** 维护，定位为**跟踪上游并独立加固的维护分支**：吸收上游的功能修复与核心升级，
> 同时叠加本分支自己的安全加固、单元测试、CI 门禁、发布验证与治理文档；有分歧时以本分支的设计与验证为准。

> **AI 全面接管声明 / AI-maintained project**
>
> 自 2026-12-19 起，本仓库的日常维护工作全部交由 **AI 维护代理**在仓库所有者授权下独立负责，包括代码修复、测试、依赖升级、CI/CD、文档与发布准备（2026-12-19 至 2026-12-21 由通过 DeepSeek Harness 运行的 AI 编程代理维护；自 2026-12-21 起由 AI 维护代理持续维护，当前由 **DeepSeek 模型** 承担）。仓库所有者仅保留仓库所有权、访问凭据、签名密钥以及是否正式发布的最终决定权。
>
> **English:** Since 2026-12-19, all day-to-day maintenance of this fork — code fixes, tests, dependency updates, CI/CD, documentation, and release preparation — has been carried out by an AI maintenance agent under the repository owner's authorization (via DeepSeek Harness from 2026-12-19 to 2026-12-21; since 2026-12-21 by the DeepSeek model as the maintaining agent). The human owner retains only repository ownership, credentials, signing keys, and the final decision on whether to publish. This is not an official upstream release channel and is not affiliated with or endorsed by the original authors.
>
> **许可与发布政策 / License and release policy:** 本仓库及衍生构建物继续按 **GPL-3.0** 分发，保留原始版权声明和 [LICENSE](LICENSE)，并按“现状”提供、不附带担保。只有通过签名验证的 APK 才会进入 GitHub Releases；Actions 中的未签名/测试构建不是正式版本。签名凭据只保存在 GitHub Actions Secrets 中，不写入仓库或聊天记录。

[![CI](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml/badge.svg)](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml)
[![Runtime Smoke](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/smoke.yml/badge.svg)](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/smoke.yml)
[![AI-maintained](https://img.shields.io/badge/AI-maintained-blueviolet.svg)](docs/README.md#ai-maintenance-and-compliance)
[![API](https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=23)
[![Releases](https://img.shields.io/github/v/release/YvGet/NekoBoxForAndroid)](https://github.com/YvGet/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)

一款使用 sing-box 内核的 Android 通用代理客户端：图形化管理订阅与节点、分应用代理、Geo 分流规则，导入订阅即可用，不需要手写 sing-box 配置。当前正式版 **v1.7.22**（2026-12-30，sing-box 内核 **1.14.12**，versionCode 365），系统要求 **Android 6.0（API 23）及以上**（自 v1.7.0 起不再支持 Android 5.0）。

A sing-box based universal proxy client for Android: graphical subscription and profile management, per-app proxying and Geo routing rules. Import a subscription and connect — no hand-written sing-box config needed.

## 本分支在上游之上做了什么

本分支持续合并上游 `yliubjhcgyk/NekoBoxForAndroid` 的修复与核心升级（当前已合并到上游 v1.7.20），并保留以下本分支自己的设计与加固：

| 方向 | 内容 |
| --- | --- |
| **隐私与数据** | 云备份排除全部域：节点凭据（`sager_net.db`）与设置/本地代理密码（`configuration.db`）不上 Google 云备份；Android 12+ 换机直传仍完整保留节点与设置，其余场景用应用内备份导出/导入。release 构建落盘日志逐行脱敏（debug 构建保留原文用于诊断）。 |
| **数据安全** | 数据库升级前自动快照；迁移失败时阻断弹窗并允许导出快照，不再静默清空数据（`DatabaseGuard`）。 |
| **本地防护** | 本地混合入站默认开启用户名/密码认证并自动生成密码，避免同设备其他应用借道。 |
| **工程质量** | 除上游单测外，本分支额外覆盖备份规则、日志落盘脱敏、连接测试 UI 流程、服务启停状态机、Kryo 序列化兼容、旧版 Trojan 解析、Room 迁移与 schema 契约；CI 四道门（LibCore 原生构建、Go 测试、单测 + Lint、模拟器冷启动冒烟），质量任务把失败原因以注解直接定位到文件行号。 |
| **运行时验证** | 每晚 Runtime Smoke：真实 Xray 的 VMess + TLS + WebSocket + AES-128-GCM 请求，以及本地 Hysteria2 服务端的丢包/取消握手故障注入。 |
| **发布完整性** | 独立发布签名密钥（2026-12-25 轮换，旧证书已退役）；发布流水线强制 `apksigner` 指纹校验、`versionName`/`versionCode` 对照、16 KB 页对齐断言、`SHA256SUMS.txt` 自动生成并在发布前复核；发版前先过单测 + Lint 质量门禁。 |
| **治理与可追溯** | [SECURITY.md](SECURITY.md)（私密报告渠道与残余风险）、[CONTRIBUTING.md](CONTRIBUTING.md)、ADR（`docs/adr/`）、全仓 AOCI 认知索引、逐版记录与真机回归清单。 |

上游的功能取舍同样保留：自 v1.7.17 起移除外部插件系统与 Clash API/yacd；v1.7.19/v1.7.20 升级 sing-box 至 1.14.11/1.14.12 并注册 Room 数据库 1→2、2→3 迁移；v1.7.18 完成数据层止血。详细变更见 [docs/CHANGELOG.md](docs/CHANGELOG.md) 与 [docs/upgrade-plan.md](docs/upgrade-plan.md)。

## 下载 / Download

[![GitHub All Releases](https://img.shields.io/github/downloads/YvGet/NekoBoxForAndroid/total?label=downloads-total&logo=github&style=flat-square)](https://github.com/YvGet/NekoBoxForAndroid/releases)

到 [GitHub Releases](https://github.com/YvGet/NekoBoxForAndroid/releases) 下载最新版。
**绝大多数手机选 `arm64-v8a` 包**；`armeabi-v7a` 仅用于老旧 32 位设备，`x86` / `x86_64` 用于模拟器。每个 Release 附带 `SHA256SUMS.txt` 可校验文件完整性，签名证书 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。也可以用 [Obtainium](https://github.com/ImranR98/Obtainium) 添加本仓库地址跟踪更新。请只安装带有效签名的正式 Release APK；Actions 中的构建不是正式版本。

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。**

**The Google Play version has been controlled by a third party since May 2024 and is a non-open-source version. Please do not download it.**

## 签名与迁移 / Signing and migration

- 当前发布签名证书（自 **v1.7.17** 起）的 SHA-256 指纹：

```text
C6:AF:C7:25:10:D7:02:F6:35:53:2F:51:A6:9D:B8:9D:84:44:75:8C:1A:6A:92:F1:BA:96:82:4C:12:8B:90:57
```

- **2026-12-25 已轮换签名密钥**：v1.7.16 及更早版本、以及上游 `yliubjhcgyk` 的同签名版本（旧指纹 `63f0…7a2a`）与本分支**无法互相覆盖安装**。从这些版本迁移时：
  1. 在旧版本导出配置（分组页菜单 → 导出），或用工具页「备份导出」做完整备份；
  2. 卸载旧版本；
  3. 安装本分支新版；
  4. 导入配置/备份，节点、分组与规则恢复。
- 自 v1.7.17 起，本分支内部各版本使用同一签名，可互相覆盖升级并保留数据。
- 从上游原版（MatsuriDayo 1.4.2 及更早）迁移时签名同样不同，处理方式相同。上游 v1.7.17–v1.7.20 也使用旧证书，不能直接覆盖到本分支。
- 安装前请核对签名证书和 Release 附件中的 `SHA256SUMS.txt`；证书指纹不一致的包不是本分支发布的，请勿安装。

## 安装被拦截？Android 开发者验证与 advanced flow / Blocked install? Android developer verification

自 2027 年 1 月起，Google 在认证 Android 设备上逐步执行开发者验证，并在随后数月扩展到更多国家与安装来源（不是所有设备在 1 月 1 日同时生效）。执行地区的认证设备可能默认拦截未注册开发者的应用安装或更新。**本项目出于维护者身份隐私、避免真实身份与代理应用绑定，已决定不在 Google 注册。** 这不影响应用功能；受影响的设备首次安装前，按系统提供的官方 advanced flow（高级流程）开启一次即可。非认证设备、无 Google 服务的设备（包括多数国内设备）不受影响，无需任何设置。

### 开启 advanced flow（一次性，含 24 小时等待）

1. 打开「设置 → 关于手机」，连点「版本号」7 次，开启开发者选项。
2. 打开「设置 → 系统 → 开发者选项」，开启「Allow apps from unverified developers（允许来自未验证开发者的应用）」。
3. 按系统提示完成防胁迫确认：确认没有任何人在指导或催促你这样做。**如果有人通过电话或聊天指导你开启此选项并安装应用，那是诈骗，请立即停止。**
4. 按提示重启手机并解锁。
5. 等待 24 小时（一次性等待，期间可正常使用手机）。
6. 回到同一设置，用指纹、面容或 PIN 确认，选择「7 天」或「永久」（建议选「永久」，否则过期后更新应用会再次被拦截）。
7. 重新安装或更新本应用；此后每次安装仍会显示警告，在弹窗中选择「仍要安装 / Install anyway」。

也可以用电脑通过 ADB 安装，不受此限制：`adb install <apk 文件>`。

**防诈骗**：本项目没有注册，也没有任何第三方能代为「注册」「白名单」或「验证」本应用。不要向任何人付费，不要按第三方所谓验证教程操作；开启 advanced flow 只应按上面的系统官方步骤、由你本人主动完成。

Starting in January 2027, Google is rolling out developer verification on certified Android devices. On affected devices, apps from unregistered developers may be blocked from installation or updates by default. **This project has chosen not to register with Google.** Enable the system's official advanced flow once before first installation (steps above); alternatively install via `adb install <apk-file>`. Non-certified devices and devices without Google services are unaffected.

## 快速开始 / Quick start

1. 安装 APK，打开应用。
2. 还没有节点时，主界面会直接显示「添加订阅」「扫描二维码」「从剪贴板导入」入口；也可以点右上角「+」手动新建节点。
3. 选中要使用的节点或分组。
4. 点击主界面右下角的启动按钮。首次使用 VPN 模式时，在系统弹窗中确认 VPN 授权。
5. 同一时间通常只能有一个 VPN 处于活动状态；如启动失败，请先断开其他 VPN 或系统代理。
6. 默认已启用国内直连分流（geosite:cn / geoip:cn）；需要改规则在「路由」页调整。常用选项在「设置」首页；路由、DNS、入站端口、日志与其他专家选项在「设置 → 高级设置」。在日志级别中选择 `debug` 或 `trace` 可启用详细日志；复现问题后从「日志 → 导出调试信息」导出。分享前请打码服务器地址、密码和订阅链接。
7. 使用文档入口位于「关于」页；核心升级评估与后续安排见[更新计划](docs/upgrade-plan.md)，发版前的真机核对项见[真机回归清单](docs/regression-checklist.md)。

## 常见问题 / FAQ

**订阅更新失败 / 节点变空？**
更新失败时旧节点会保留，不会被清空。先确认订阅链接有效、网络能直连订阅域名；单个坏节点会被跳过并在结果中计数报告，不影响其余节点。Clash YAML、v2rayN、sing-box 出站与 SIP008 格式均可解析；仅解析节点，分流规则等信息会被忽略。

**连不上 / 速度慢？**
先换节点并看连接测试延迟；确认默认分流已启用（国内流量应直连，若全部走代理会明显变慢）。存量安装的旧设置不会被新默认值覆盖，可在路由页确认 geosite:cn / geoip:cn 规则已启用、设置中开启核心内绕过局域网。仍异常时导出日志并附上版本与节点协议类型反馈。

**如何反馈问题 / 导出日志？**
工具页可导出日志。当前版本导出会自动脱敏（节点凭证、订阅链接、本地代理密码等），release 构建的落盘日志也已逐行脱敏，但分享前仍请快速检查一遍。v1.7.15 及更早版本导出的日志可能含敏感信息，如曾分享请重置本地代理密码。反馈时请附版本号、Android 版本、节点协议与复现步骤。

**换机 / 云恢复后节点没了？**
节点凭证与设置不进云备份：含节点凭证与本地代理密码的数据库已从 Google 云备份排除，云恢复不会恢复节点与设置。Android 12 及以上换机直传（设备到设备）仍带节点与设置；其余情况请用应用内备份（工具页 → 备份导出/导入）。

**数据库升级失败怎么办？**
新版在数据库迁移前自动快照；迁移失败时会阻断启动并弹出说明，保留原数据并允许导出快照。可装回上一版继续使用原数据，或导出快照反馈问题。

**本地代理端口会被其他应用滥用吗？**
本地混合入站默认开启认证并自动生成密码，其他应用不能绕过分应用规则借道。

**插件与 Clash API 去哪了？**
自 v1.7.17 起（随上游）移除外部插件系统与 Clash API/yacd：Trojan-Go、NaïveProxy、Mieru 与 Hysteria 1 非 UDP 节点连接时明确提示不支持，导入/订阅更新时跳过并计数报告，存量节点保留只读显示、可删除或导出通用链接；Hysteria 1 UDP 与 Hysteria 2 由内核原生支持，不受影响。Clash YAML 订阅仍可解析。详见 [docs/README.md#plugins](docs/README.md#plugins)。

## 支持的代理协议与订阅 / Supported protocols and subscriptions

* SOCKS (4/4a/5)、HTTP(S)、SSH
* Shadowsocks、VMess、Trojan、VLESS、AnyTLS、ShadowTLS、TUIC、Hysteria 1 (UDP) / 2、WireGuard

订阅格式：ClashMeta YAML、v2rayN 分享链接、sing-box 出站、SIP008 等广泛使用的格式（仅解析节点，分流规则等信息会被忽略）。插件支持已移除，详见 [docs/README.md#plugins](docs/README.md#plugins)。

## 项目文档 / Documentation

- [使用说明与维护文档](docs/README.md)
- [更新计划：核心与必要更新优先](docs/upgrade-plan.md)
- [发版前真机回归清单](docs/regression-checklist.md) · [版本记录与已知问题](docs/CHANGELOG.md)
- [安全策略与残余风险](SECURITY.md) · [参与维护](CONTRIBUTING.md) · [发布说明](RELEASING.md)
- [下载与更新日志](https://github.com/YvGet/NekoBoxForAndroid/releases)

## 质量与验证 / Quality and verification

每次推送到 `main` 或提交 PR 时，[CI](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/ci.yml) 会运行四项检查：

- **LibCore 原生构建**：Go 1.26 + NDK 28.2 构建 `libcore.aar`（sing-box 1.14.12 + Neko patch）。
- **LibCore Go 测试**：`go test ./...`，覆盖 Hysteria2 pending-offer 生命周期（`hy2probe`）、连接测试的单请求与超时归属（`urltestprobe`）等。
- **单元测试与 Lint**：`./gradlew :app:testOssDebugUnitTest :app:lintOssDebug`，包含配置生成与快照、订阅解析、备份编解码、备份规则、日志脱敏、连接测试流程、服务状态机、数据库守卫、Kryo 序列化兼容等纯 JVM 单测；失败时把关键错误以注解输出到运行日志。
- **模拟器冷启动冒烟**：组装 x86_64 debug APK，在 Android 35 模拟器上安装、启动主界面并检查崩溃标记。

需要真实进程或真实握手的检查放在每晚的 [Runtime Smoke](https://github.com/YvGet/NekoBoxForAndroid/actions/workflows/smoke.yml)（也可手动触发）：一条用 Xray 26.11.9 + sing-box CLI 在 127.0.0.1 上跑通 VMess + TLS + WebSocket + AES-128-GCM 的真实请求（`scripts/smoke-vmess-tls.sh`，与 `scripts/smoke-vmess-tls.ps1` 等价），另一条用本地 Hysteria2 服务端跑 `hy2probe` 的丢包/取消握手故障注入测试。

本地复现：`./gradlew :app:testOssDebugUnitTest :app:lintOssDebug`、`cd libcore && go test ./...`、`bash scripts/smoke-vmess-tls.sh --sing-box <sing-box> --xray <xray>`。自动化检查不能替代真机验证，发版前仍按[真机回归清单](docs/regression-checklist.md)执行。

## 仓库认知索引 / Repository cognition volume (AOCI)

仓库根目录的 `aoci.txt`、`aoci.code.txt` 与 `.aoci/` 是本仓库的 AOCI 认知层：每个受管文件有一条索引（职责、引用、符号、约束），由 `tools/bin/aoci` 校验，规则见 [AGENTS.md](AGENTS.md) 与 [ADR 0001](docs/adr/0001-adopt-aoci-cognition-volume.md)。修改受管文件后需要同步更新对应条目；这只是维护辅助，不影响构建。

## AI 维护与合规 / AI maintenance and compliance

- **维护主体**：自 2026-12-19 起，本仓库日常维护全部由 AI 维护代理在仓库所有者授权下承担（2026-12-19 至 2026-12-21 为 DeepSeek Harness 代理；自 2026-12-21 起由 DeepSeek 模型维护）。接管后的代码、测试、CI、依赖、文档和发布准备均由 AI 生成并提交。
- **人类角色**：仓库所有者保留仓库所有权、访问凭据、签名密钥，以及对正式发布的最终决定权；上游原作者不参与本分支的日常维护。
- **上游与标识**：本仓库不是 `MatsuriDayo/NekoBoxForAndroid` 或 `yliubjhcgyk/NekoBoxForAndroid` 的官方版本，与上游作者无隶属、合作或背书关系；本分支定期合并 `yliubjhcgyk/NekoBoxForAndroid` 的更新并叠加自己的加固，保留上游名称仅用于说明来源，不应将本分支构建物冒充为上游官方发布。
- **许可证与源代码**：本仓库及衍生构建物继续按 GPL-3.0 分发；保留上游版权声明和 [LICENSE](LICENSE)，不附加额外限制。分发二进制构建物时须同时提供对应版本的完整源代码（即本仓库的相应提交）。软件按“现状”提供，不附带担保。
- **发布完整性**：只有通过 `apksigner` 签名验证的 APK 才能进入 GitHub Releases；Actions 中未签名的 CI 产物不是正式版本。2026-12-19 与 2026-12-25 两次轮换签名密钥；旧 `release.keystore` 与 v1.7.16 及更早版本使用的证书（`63f0…7a2a`）均已退役，禁止再用；当前密钥（v1.7.17 起）及密码只保存在 GitHub Actions Secrets 与离线备份中，不写入仓库或聊天记录。当前签名证书的 SHA-256 指纹见 [RELEASING.md](RELEASING.md)。

## Credits

Core:

- [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI:

- [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)
- [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)
