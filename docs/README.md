# NekoBox for Android 文档 / Documentation

本仓库是 NekoBox for Android 的 **AI 维护分支**，由 **DeepSeek 模型** 在仓库所有者授权下开发和发布：基于 `yliubjhcgyk/NekoBoxForAndroid`（其上游 `MatsuriDayo/NekoBoxForAndroid` 的 `1.4.2` 已归档）继续维护，并持续合并 `yliubjhcgyk` 的更新、叠加安全加固与测试。它不是上游官方版本。

This is the **AI-maintained fork** of NekoBox for Android, continuing the archived upstream `1.4.2`. It is developed and released by an AI maintenance agent under authorization from the repository owner, and is not an official upstream release.

## 下载与更新 / Download and updates

- 系统要求：Android 6.0（API 23）及以上。v1.7.0 起随 sing-box 1.14 核心升级，不再支持 Android 5.0。当前正式版 v1.7.21（2026-12-29，sing-box 1.14.12，versionCode 360）。
- 正式构建只发布在 [GitHub Releases](https://github.com/YvGet/NekoBoxForAndroid/releases)。ARM64 设备通常应选择 `arm64-v8a` APK。
- 应用内「关于 → 检查更新」读取本仓库的最新正式 Release；上游 `yliubjhcgyk/NekoBoxForAndroid` 仍在维护，可作为对照，但两者签名与版本独立。
- 自 v1.7.17 起，每个 APK 都使用同一新签名证书（2026-12-25 轮换，见 [ADR 0004](adr/0004-rotate-release-signing-key.md)）。SHA-256 指纹为：

```text
C6:AF:C7:25:10:D7:02:F6:35:53:2F:51:A6:9D:B8:9D:84:44:75:8C:1A:6A:92:F1:BA:96:82:4C:12:8B:90:57
```

- **v1.7.17 更换了签名密钥**：v1.7.16 及更早版本（含上游 `yliubjhcgyk` 的同签名版本）不能覆盖安装 v1.7.17。请先在旧版本导出配置，卸载旧版本后安装 v1.7.17，再导入配置；此后本分支各版本可互相覆盖升级。上游 v1.7.17–v1.7.20 也使用旧证书，同样不能直接覆盖到本分支。
- 安装前请核对签名证书和 Release 附件中的 `SHA256SUMS.txt`。Actions 中的未签名构建产物不是正式版本。
- 安装或更新遇到问题时，请确认系统允许「安装未知应用」，并优先通过系统文件管理器安装已下载的 APK。

## 快速开始 / Getting started

1. 打开 NekoBox。还没有节点时，主界面会直接显示「添加订阅」「扫描二维码」「从剪贴板导入」入口；也可以点右上角「+」手动新建节点。
2. 选中要使用的节点或分组。
3. 点击主界面右下角的启动按钮。首次使用 VPN 模式时，在系统弹窗中确认 VPN 授权。
4. 同一时间通常只能有一个 VPN 处于活动状态；如启动失败，请先断开其他 VPN 或系统代理。
5. 常用选项集中在「设置」首页；路由、DNS、入站端口、日志与其他专家选项在「设置 → 高级设置」。在日志级别中选择 `debug` 或 `trace` 可启用详细日志；复现问题后从「日志 → 导出调试信息」导出。分享前请打码服务器地址、密码和订阅链接。
6. 使用文档入口位于「关于」页；核心升级评估与后续安排见[更新计划](upgrade-plan.md)，发版前的真机核对项见[真机回归清单](regression-checklist.md)。连接测试多次补丁未收敛的根因复盘与后续验证门槛见[连接测试超时根因复核](connection-test-root-cause-analysis.md)。

## 备份与换机 / Backup and migration

- 节点凭据与设置**不上 Google 云备份**（Android 12+ 与 Android 6–11 均排除全部域）：云恢复不会带回节点与设置，这是刻意的隐私设计。
- Android 12 及以上换机时，系统「设备到设备」直传仍会带上节点与设置。
- 其他场景（含 Android 6–11 换机、云恢复、卸载重装前保存）请用工具页的「备份导出/导入」；备份文件包含节点凭据与本地代理密码，请妥善保管，不要发给他人。
- 数据库升级前会自动快照；若迁移失败，应用会阻断启动并允许导出快照，可装回上一版继续使用原数据。

## Routing rules

- 在应用的「路由」页面中添加、排序和启用规则；规则可按域名、IP、端口、协议或进程匹配，并指定出站。
- 自定义规则使用 sing-box 的路由配置语义。字段说明以 [sing-box 官方路由文档](https://sing-box.sagernet.org/configuration/route/) 为准。修改前请先备份配置。
- 规则资源 (geoip / geosite) 可在应用的「资源」管理中更新；其数据源为公开规则仓库，不代表本分支对其完整性作出保证。

## Plugins

插件支持已移除：应用不再发现或执行外部插件。Trojan-Go、NaïveProxy、Mieru 与 Hysteria 1 非 UDP（FakeTCP/WeChat Video）节点连接时明确提示不支持，导入/订阅更新时跳过并计数报告；存量节点保留只读显示，可删除或导出通用链接。Hysteria 1 UDP 与 Hysteria 2 由 sing-box 内核原生支持，不受影响。

Plugin support has been removed: the app no longer discovers or executes external plugins. Trojan-Go, NaïveProxy, Mieru and Hysteria 1 non-UDP (FakeTCP/WeChat Video) profiles fail to connect with a clear unsupported message and are skipped with a counted report on import/subscription update; stored profiles stay readable and can be deleted or exported as universal links. Hysteria 1 UDP and Hysteria 2 run natively in the sing-box core and are unaffected.

## AI maintenance and compliance

- 自 2026-12-19 起，本仓库的日常维护、修复、测试、CI/CD、文档和发布准备均由 AI 维护代理在仓库所有者授权下承担（2026-12-19 至 2026-12-21 为 DeepSeek Harness 代理；自 2026-12-21 起由 DeepSeek 模型维护）。仓库所有者保留仓库所有权、访问凭据、签名密钥及正式发布的最终决定权。
- 本分支与 `MatsuriDayo/NekoBoxForAndroid` 上游作者没有隶属、合作或背书关系；保留上游名称和版权声明仅用于说明来源。
- 本分支以 GPL-3.0 分发。每个正式版本的对应源代码就是本仓库相应的 Git tag 或提交；发布二进制时须同时提供对应源代码。软件按「现状」提供，不附带担保。
- 发布签名密钥与仓库的详细信息见 [发布说明](../RELEASING.md)；完整项目说明与合规声明见 [README](../README.md)。

Since 2026-12-19, day-to-day maintenance, fixes, tests, CI/CD, documentation, and release preparation have been carried out by an AI maintenance agent under authorization from the repository owner (the DeepSeek model as the maintaining agent since 2026-12-21); upstream yliubjhcgyk/NekoBoxForAndroid remains active and its updates are merged regularly. The owner retains repository ownership, credentials, signing keys, and the final decision on formal releases. This fork is not affiliated with or endorsed by the upstream authors and is distributed under GPL-3.0 without warranty.
