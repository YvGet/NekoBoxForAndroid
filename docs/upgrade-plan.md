# NekoBox 更新计划

## 当前方向：核心与必要更新优先

后续以 sing-box 核心升级、稳定性修复和必要维护为主线；界面只做低风险的缺陷修复或与核心升级直接相关的适配。设置搜索、工具页合并、历史资源清理、无障碍走查等界面候选继续靠后。

## v1.7.0：sing-box 1.14 核心升级（2026-12-19）

### 结果

- 核心从 `MatsuriDayo/sing-box` 的 `1.12.19-neko-1`（2026-02-02）升级到官方 [`v1.14.10`](https://github.com/SagerNet/sing-box/releases/tag/v1.14.10)（2026-12-18）加 Neko 补丁。
- 以官方 `v1.14.10` 提交 `b668747` 为基线，重放并修正 Neko 侧 7 个补丁，版本为 `1.14.10-neko-1`。补丁以可审计的 `buildScript/lib/core/sing-box-1.14.10-neko.patch` 保存，CI 从官方仓库检出 `v1.14.10` 后应用，无需额外维护一个内核 fork。
- Neko 补丁包含 `boxapi`、`nekoutils`、选择器回调、vless mux flow 处理和 rule-set 本地实现；并适配了 1.14 的 `ConnectionTracker.RoutedFlow` 统计接口。
- 工具链升级到 Go `1.26.12`（1.14.6 起要求 Go 1.26）；CI、Preview、Release 工作流同步更新，libcore 产出四 ABI 的 `libcore.aar`。
- **最低系统版本提升到 Android 6.0（API 23）**：不再支持 Android 5.0；Gradle `minSdk`、libcore gomobile API 和构建脚本的 NDK clang 目标同步更新。

### 必要适配

- **libcore 平台接口**：迁移到 1.14 的 `adapter.PlatformInterface`，保留 TUN、Wi-Fi 状态、进程归属、防回环和连接重置行为；新增证书提供者注册表、DNS 传输的 `ExchangeAsync`/`Reset` 生命周期方法，并适配 1.14 所需的 `gVisor` 版本。1.14 启动时会派发默认接口更新，而 Android 端的默认接口监控仍是 stub，会在启动时把网络置为 paused；libcore 在核心启动成功后检测并 `NetworkWake()`，恢复此前 Android 行为。连接重置改用 `trafficManager.CloseAllConnections()` 与 `Network().ResetNetwork()`。
- **DNS 配置**：设置中的旧 DNS 地址写法在生成配置时转换为 1.14 的 `type` + `server` 新格式；`fakeip` 改为独立服务器类型；DNS 阻断改用 `action: predefined`；移除已废弃的 `outbound` DNS 规则项和顶层 `fakeip`、`independent_cache`，统一设置 `route.default_domain_resolver`。
- **路由与出站配置**：移除 1.13 起已删除的入站 `sniff`/`domain_strategy`/`sniff_override_destination` 字段，改用路由 `sniff` 与 `resolve` 动作；出站 `domain_strategy` 改为 `domain_resolver`；TUN 地址合并到 `address`；**WireGuard 配置由出站迁移为 endpoint，并可继续被 selector、前置/落地代理引用**。
- **上游已移除的能力**：`sniff_override_destination` 在 1.13 被上游移除且没有等价动作。流量探测设置由三档合并为「关闭 / 探测用于路由」，历史值 2 自动归一为 1，不再展示无法兑现的「覆盖目标地址」选项。

### 验证

- 35 个 JUnit 单元测试全部通过（新增 DNS 地址解析 7 项、WireGuard endpoint 序列化 1 项）。
- 使用本地编译的 `sing-box 1.14.10-neko-1` CLI 对新生成配置做 `check`：迁移后的 DNS/策略/阻断、TUN 地址、sniff/resolve 路由、WireGuard endpoint + selector，以及实际构建器产出的 VMess、VLESS、Shadowsocks、SOCKS、SSH 出站样例均通过。
- `:app:lintOssDebug` 通过（`No issues found.`），本地签名 `:app:assembleOssRelease` 通过；四个 ABI 的 APK 均为 1.7.0 / versionCode 255 / minSdkVersion 23。远端 CI 与 Release Build 由发布流水线复核。
- 当前环境没有 Android 设备或模拟器；真实网络下的协议连接、TUN、订阅更新、分应用代理、测速和 Clash API 仍需灰度安装验证。

## v1.7.1：高级设置返回后的提示按钮崩溃（2026-12-19）

- 用户提供的 v1.7.0 日志显示：在高级设置修改需要重启的选项后返回上一页，再点击仍停留在 Activity 上的「应用」Snackbar 按钮，主线程抛出 `IllegalStateException: Fragment SettingsAdvancedFragment not attached to a context`，调用点为 `needRestart` 的点击回调 `requireContext()`。
- 修复：`Fragment.needRestart()` 在显示 Snackbar 时捕获 `applicationContext`，点击回调不再引用 Fragment；`triggerFullRestart`、`SagerConnection.bindService` 和 `ProcessPhoenix` 均可使用应用上下文。
- 验证：35 个单测通过，`lintOssDebug` 为 `No issues found.`，本地签名 `assembleOssRelease` 通过；版本 `1.7.1`（versionCode `52`，实际 `260`），继续沿用原签名证书。当前环境无 Android 设备/模拟器，未执行真机点击回归。

## v1.7.2：修复 1.14 DNS detour 导致连接无法启动（2026-12-19）

- 连接真机（Xiaomi 13 / fuxi，Android 16 / API 36，arm64-v8a）测试 v1.7.1 时，点击连接后提示：`失败:: start dns-transport: start dns/https[dns-direct]: detour to an empty direct outbound makes no sense`。`sing-box check` 不触发该运行时检查，1.14 在 `common/dialer/detour.go` 创建 detour 时拒绝指向空 direct 出站的配置。
- 根因：旧版 ConfigBuilder 给 `dns-local`、`dns-direct` 都设置了 `detour: direct`；1.14 的新 DNS transport 默认本身就走 direct dialer，显式指向一个空 direct 出站反而非法。修复为不为 DNS 服务器设置 detour，语义与旧版显式指向 direct 相同，仅需跟随 1.14 migration 文档。
- 真机复测（v1.7.2 / versionCode 265）：设置日志级别 → 返回 → 点击 Snackbar「应用」后进程正常重启且无 `AndroidRuntime` FATAL；随后用现有 Hysteria2 节点点击连接，状态栏出现 VPN 标识，流量计数增长，应用内测速显示 `连接成功: HTTP 握手耗时 425ms`。测试后已停止 VPN，并恢复测试前的日志级别与分应用代理设置。
- 本地：35 个单测通过，`lintOssDebug` = `No issues found.`，签名 `assembleOssRelease` 通过；无新增自动化测试（该错误只在 runtime dialer 初始化时触发，由真机连接测试覆盖）。

## v1.7.3：VMess over TLS 兼容新版 Xray 服务端（2026-12-19）

- 用户反馈新增 VMess 测试节点后仍无法上网；真机调试日志显示 VMess 出站正常进入 `outbound/vmess[proxy]`、服务端域名可解析，但每个连接在 2–5 秒内无下载数据就结束，流量统计显示只有上传、下载为 0，且没有 ERROR 日志。
- 根因：sing-box 在 VMess 启用 TLS 且 `security` 为 `auto` 时，会把它改为已不安全的 `zero`（无加密）。Xray-core `26.7.11` 起已移除 VMess 的 `none`/`zero` 加密（PR #6303），新服务端会以 `unknown security type` 拒绝这类连接。其它客户端把 `auto` 视为 AES-128-GCM，所以仍然可用。
- 复现与验证：本地运行 Xray-core `26.11.9` VMess+TLS 服务器（127.0.0.1）并用 sing-box `1.14.10-neko-1` CLI 作为客户端：`security: auto` 时 curl 返回 `Empty reply from server`，Xray 日志为 `encoding: unknown security type: UNKNOWN`；改为显式 `security: aes-128-gcm` 后同一请求返回 204。
- 修复：`vmessSecurity()` 在 `encryption == "auto"` 且 `security == "tls"` 时向 sing-box 显式输出 `aes-128-gcm`；不启用 TLS 或用户显式选择其它加密时保持原值。新增 3 个单测覆盖（总计 38 个）。
- 验证：38 个单测通过，`lintOssDebug` = `No issues found.`，签名 `assembleOssRelease` 通过；版本 `1.7.3`（versionCode `54`，实际 `270`）。测试期间设备随后断开，未立即再次在真机确认 v1.7.3，修复已由上述同版本 sing-box 客户端 + Xray 服务器本地复现验证；随后用户在安装 v1.7.3 后确认该 VMess 节点已可正常使用（此前出现的 `Get "http://cp.cloudflare.com/": EOF` 是修复前的测试错误）。

## 后续原则

1. 核心、安全与解析/连接稳定性修复优先；不以界面工作挤占核心维护时间。
2. 跟随稳定的 `1.14.x` 维护补丁，保持 Neko 补丁小而可审计；`1.15` 测试版暂不纳入。
3. 新界面功能默认冻结，只接受明确的缺陷修复或核心升级所必需的适配。

## 已完成：v1.6.0 精简体验（2026-12-19）

- 设置拆为 9 个常用项的首页和 31 个高级项的子页；保留全部 40 个键、默认值、控件和监听。
- 侧栏移除外链「文档」，文档入口统一放到「关于」页；主界面增加空配置引导与「添加订阅」入口。
- 节点卡片编辑、分享、删除统一收进「更多操作」菜单并支持撤销。
- 验证：27 个单测通过；`lintOssDebug` 为 `No issues found.`；GitHub Actions CI 与 Release Build 通过；四个 ABI 的 v1.6.0 APK（versionCode 250）已完成签名与校验值复核。
