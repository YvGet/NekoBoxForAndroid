# Changelog / 版本记录与已知问题

## v1.7.22（2026-12-30，本分支）

- **测试补强**：新增 Room 迁移测试（Robolectric，按导出 schema 建 v1–v4 旧库，经 Room 执行 1→6 迁移与 schema 校验，5 例）、schema 契约测试（5 例）与其余 14 类配置 Bean 及 ProxyEntity 的 Kryo 往返快照（20 例）；单测由 199 增至 229。
- **迁移缺陷修复**：Room 自动生成的 4→5 迁移给可空列 `anyTLSBean` 加 `DEFAULT NULL`，与导出 schema（无默认值）不符，旧库升级时 schema 校验失败；改为手写 `MIGRATION_4_5` 并注册到数据库构建。
- **依赖升级**：AndroidX core-ktx 1.16.0、recyclerview 1.4.0、fragment-ktx 1.8.9、browser 1.8.0、constraintlayout 2.2.1、navigation 2.8.9、preference-ktx 1.2.1、appcompat 1.7.1、work-runtime/multiprocess 2.10.5；`SagerNet` 适配 WorkManager 2.10 的 `workManagerConfiguration` 属性。`material-about-library` 3.2.0-rc01 已是 JitPack 最新版，未改动。
- **验证**：本地 `testOssDebugUnitTest` + `lintOssDebug` 通过（37 个测试文件、229 个用例、1 跳过、0 失败，lint 无问题）；`assembleOssRelease` 本地签名构建通过，4 个 ABI 的 APK 经 apksigner 校验签名指纹 `c6af…9057`、包名 `moe.nb4a`、versionCode 365、minSdk 23、16 KB LOAD 对齐，并生成 `SHA256SUMS.txt`。发布当天 GitHub Actions 被仓库级禁用（`Actions has been disabled for this repository`），CI 与 Release Build 未能运行；本版 Release 由本地按同等步骤校验后发布（[v1.7.22](https://github.com/YvGet/NekoBoxForAndroid/releases/tag/v1.7.22)，Release id 503677945，arm64 SHA-256 `d3308098…e5c5bd`），CI、模拟器冒烟与 Runtime Smoke 未执行（属未验证项）。
- **兼容性**：v1.7.17 起同签名可覆盖升级；数据库版本仍为 6。

## v1.7.21（2026-12-29，本分支）

- **合并上游 v1.7.20**（`1295dde..0dd061e`，含上游 v1.7.17–v1.7.20 与文档 PR #59/#60）：移除外部插件系统与 Clash API/yacd；数据库迁移失败保护与升级前快照（`DatabaseGuard`）；Room 数据库 1→2、2→3 迁移注册；sing-box 内核升级至 1.14.11/1.14.12（Android WireGuard 回环进 TUN、FakeIP HTTPS/SVCB、DNS cache bypass、VMess/VLESS mux、WebSocket Host、Hysteria2 padding、QUIC BBR、域名规则尾随点、DNS source-IP 修复、URLTest 定时测试、QUIC 嗅探误识别）；`ConfigBuilder` 数据快照注入；CI 模拟器冷启动冒烟与 release 质量门禁；issue 模板与用户页文档。上游版本号（1.7.17–1.7.20）与本分支独立，不占用本分支版本序列。
- **本分支处理与加固**：云备份规则采纳上游「排除全部域」方向（凭据与设置均不上云），同时保留 `device-transfer` 对 `configuration.db` 两个 database domain 的包含（上游仅列 `device_database`），并重写 `BackupRulesTest` 锁定；README、RELEASING、SECURITY、CONTRIBUTING、CODEOWNERS 按本分支定位重写（独立发布渠道、上游仅作参考、完整残余风险清单与校验步骤）；新增 ADR 0005 记录本次合并与分支决策；版本号 `1.7.21 / 72`（versionCode 360），保持在上游之上。
- **兼容性**：v1.7.17 起本分支各版本同签名可覆盖升级；上游 v1.7.17–v1.7.20 使用旧证书（`63f0…7a2a`），不能覆盖到本分支，迁移需导出配置、卸载、重装、导入。插件节点（Trojan-Go / NaïveProxy / Mieru / Hysteria 1 非 UDP）保留只读显示、不能连接。
- **验证**：Release Build run 52552995667 全绿（LibCore、单测与 lint、四 ABI 构建、签名/版本/16KB 对齐校验、发布）；四个 APK 与 `SHA256SUMS.txt` 已发布并复核哈希与证书指纹；CI run 52557033690（`a241ea6`，含 Gradle 缓存 `restore-keys` 回退）五项任务全过，含此前因 Maven Central 429 未跑通的模拟器冷启动冒烟；细节见 [upgrade-plan.md](upgrade-plan.md)。

## v1.7.17（2026-12-25，本分支首版）

- 合并上游 `yliubjhcgyk/NekoBoxForAndroid` 的 `7fa7470..1295dde`：上游 v1.7.16 发布记录、已知问题版本警告、上游 AOCI 首批索引（不并入），以及 PR #35 的本地 DNS transport 去重修复（`NewSingBoxInstance` 复用 `InitCore` 的本地解析代理，不再按实例重传 Java 单例）。
- 本分支加固：Android 12+ 云备份与遗留备份排除凭据库（`sager_net.db` / `configuration.db`），换机迁移保留；release 构建 `neko.log` 落盘逐行脱敏；连接测试 UI 策略与服务启停状态机抽成纯 Kotlin 并补 15 项 JVM 单测；跨平台冒烟脚本与夜间 Runtime Smoke（VMess TLS、Hysteria2 故障注入）。
- 维护主体：本项目自 2026-12-25 起由 DeepSeek 模型维护；本仓库为跟踪上游的加固分支（见 ADR 0003）。
- **签名轮换**：2026-12-25 按仓库所有者决定更换发布签名密钥（新证书 SHA-256 指纹 `c6afc72510d702f635532f51a69db89d8444758c1a6a92f1ba96824c128b9057`，见 ADR 0004）。**v1.7.16 及更早版本（含上游同签名版本）无法覆盖安装 v1.7.17**：请先在旧版本导出配置，卸载旧版本后安装 v1.7.17 再导入配置。此后本分支各版本可互相覆盖升级。

## ⚠️ 已知问题版本（请勿使用）

### v1.7.15（2026-12-23）— 已知连接问题

- 在部分设备（已确认 Android 16）上所有节点无法连接，Wi-Fi 与移动数据
  切换后也不能恢复。根因是默认接口监控的存量缺陷（推送丢失、netlink
  枚举被 SELinux 拒绝），已在 v1.7.16 修复。
- 该版本导出的日志文件头部 Settings 转储可能包含本地代理密码明文。
  如曾导出并分享过日志，请在设置中重置本地代理密码。
- **请改用 v1.7.22 或更新版本。** 本版本下载保留仅供对照与回退排查。

### v1.7.13（2026-12-21）— 已知连接问题

- 网络切换后核心可能保持暂停状态，节点域名解析与订阅更新失败，
  表现为无法连接。已在后续版本修复。
- **请改用 v1.7.22 或更新版本。** 本版本下载保留仅供对照与回退排查。

## v1.7.16（2026-12-25）

修复 v1.7.15 的连接问题链（接口监控、protect 竞态、underlying 网络、
平台接口表、gomobile Seq 引用崩溃循环）与静默全局代理（默认分流规则
geosite:cn/geoip:cn 默认启用、核心内绕过局域网默认开启），并补全日志
脱敏覆盖。存量安装的已保存设置不会被新默认值覆盖：如分流未生效，
请手动开启「核心内绕过局域网」并在路由页启用 geosite:cn 与 geoip:cn。

## 上游参考记录（yliubjhcgyk/NekoBoxForAndroid，已并入本分支）

### 上游 v1.7.17（2026-12-26）

小而精收敛：移除外部插件系统（trojan-go、naive、mieru、Hysteria1
非 UDP 不再支持，存量节点可读并标记不支持，导入跳过计数；Hysteria1
UDP/Hysteria2 不受影响）与 Clash API/yacd（9090 控制面与面板移除，
旧设置值无主数据无需清理）。保留 Clash YAML 订阅、常用协议、分流、
DNS、测速、日志脱敏与本地代理认证默认开。修复订阅 skipped-only
结果被丢弃。真机补测分应用/链式/selector/备份恢复暂时没问题。

### 上游 v1.7.18（2026-12-26）

数据层止血：数据库迁移失败不再静默清空数据，升级前自动快照，
失败阻断弹窗保留数据并可导出快照，降级装回上一版继续使用原数据。
云备份方案 A：节点凭证库与设置库移出 Google 云备份，Android 12+
换机直传仍带节点/设置，云恢复后用工具页备份导出/导入恢复。
selector/备份恢复新增 10 例单测、ConfigBuilder 设置快照注入与
主流协议快照 7 例进 CI，用户功能零变化。

### 上游 v1.7.19（2026-12-28）

sing-box 内核升级至 1.14.11：修复 Android WireGuard 回环进 TUN、
FakeIP HTTPS/SVCB 记录、DNS cache bypass、VMess/VLESS mux、
WebSocket Host、Hysteria2 padding 与 DNS 未初始化数据。
一并发布 CI 模拟器冷启动冒烟门禁、release 质量门禁（单测+lint，
本版首次在发版流程运行并通过）、ConfigBuilder 数据快照注入
（173 项单测）、AOCI 代码索引 131 条与 README 用户页。
真机清单验证通过（Xiaomi 13 / Android 16，含 selector 切换、
订阅更新、Wi-Fi 与移动网络切换，日志无崩溃与 DNS 失败）。
未验证：迁移失败弹窗模拟、云备份排除系统侧表现、16KB 页真机；
sing-box 1.15 仍为 beta，未进入本版。

### 上游 v1.7.20（2026-12-29）

sing-box 内核升级至 1.14.12：QUIC BBR 吞吐修复（Hysteria2/TUIC
速度）、域名规则尾随点匹配、DNS 规则 source-IP 导致启动被拒修复、
URLTest 组定时测试、QUIC 嗅探误识别。注册 Room 数据库 1→2、2→3
迁移（此前 v1/v2 数据库无迁移路径；仅对极老数据库触发，当前用户
不受影响；迁移注册仅编译验证，DatabaseGuard 快照与阻断弹窗兜底）。
真机清单验证通过（Xiaomi 13 / Android 16，日志无崩溃、超时与
DNS 失败，Hysteria2/VLESS/直连流量正常）。回退版本 v1.7.19
同签名可直接覆盖安装。sing-box 1.15 仍为 beta，未进入本版。
