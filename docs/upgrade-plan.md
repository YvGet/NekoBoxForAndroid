# NekoBox 更新计划

## 当前方向：核心与必要更新优先（2026-12-19 调整）

根据维护人与使用者的反馈，后续不再以界面整理为主线，优先处理 sing-box 核心升级、稳定性修复和必要维护；界面只做低风险的缺陷修复或与核心升级直接相关的适配。

### 核心现状

- 已发布的 `v1.6.0` 仅调整设置层级、首次引导和节点卡片操作，**没有改动 sing-box 核心**。
- 当前锁定的核心仍是 `MatsuriDayo/sing-box` 的 `1.12.19-neko-1`（提交 `aed32ee`，2026-02-02）。对应官方 `1.12.19`（2026-02-01）。
- 官方稳定版已到 [`v1.14.10`](https://github.com/SagerNet/sing-box/releases/tag/v1.14.10)（2026-12-18）；`v1.15.0-beta.3` 仍是测试版。
- `MatsuriDayo/sing-box` 已有 [`1.14.x` 分支](https://github.com/MatsuriDayo/sing-box/tree/1.14.x)，tip 为 `1.14.0-neko-1`（提交 `0bd0381`，2026-09-03），保留了 Neko 侧的 7 个补丁，但只基于官方 `1.14.0`，没有包含官方 `1.14.1`–`1.14.10` 的后续修复。

### 是否有必要更新

**有必要，建议列为下一版（v1.7.0）的主线。**

- 锁定的 `1.12.19` 连旧稳定分支的 `1.12.20`–`1.12.25` 修复都未包含（30 个提交，含 DNS 缓存锁 goroutine 泄漏、TUIC UDP context、WireGuard GSO fallback、Clash API WebSocket/goroutine 泄漏等），后续又经过完整的 `1.13.x` 与 `1.14.x` 更新。
- 仅官方 `1.14.1`–`1.14.10` 就包含 430 余个提交，涉及连接读写竞态、无界 ICMP socket、URLTest 选择与空闲连接引用、规则集启动/关闭竞态、FakeIP 与 DNS 缓存、WebSocket/HTTP2 帧处理、UDP/TLS/QUIC 边界处理等稳定性与资源管理问题。继续停留在 1.12 会持续累积维护债务。
- 不建议立即追 `1.15` alpha/beta；应先追上 `1.14` 稳定线，观察 `1.15` 稳定后再评估。

### v1.7.0 核心升级计划

1. **确定基线**
   - 先以 `MatsuriDayo/sing-box` 的 `1.14.x`（`1.14.0-neko-1`）做兼容验证，保留 Neko 的 `boxapi`、`nekoutils`、选择器回调和 vless/rule-set 补丁。
   - 评估把 Neko 的 7 个小补丁移到官方 `1.14.x` 较新补丁上。`1.14.5` 是仍可用 Go 1.25.5 的最后一个补丁；`1.14.6` 起要求 Go 1.26。当前本地与 CI 使用 Go 1.25.14，需要选择“升级 Go 到 1.26”或“先停在 1.14.5 并补回关键修复”。
   - 不把 `1.15` 测试版作为升级目标。
2. **完成 libcore 兼容层**
   - 初步依赖检查已发现 `1.14.x` 移除了 `experimental/libbox/platform` 与 `common/conntrack`：需要把 `libcore/platform_box.go` 迁移到新的 `adapter.PlatformInterface`（TUN、接口监控、进程查找、通知等），并迁移连接重置逻辑。
   - 按官方[迁移文档](https://github.com/SagerNet/sing-box/blob/v1.14.10/docs/migration.md)核对 1.13/1.14 的配置与行为变更，调整 `ConfigBuilder`、规则/DNS/出站字段生成，必要时为旧字段做兼容映射。
   - 更新 `libcore/go.mod`、`go.sum`、核心提交锁定与构建缓存键，产出四个 ABI 的 `libcore.aar`。
3. **守住兼容性底线**
   - 不因核心升级静默丢失现有协议、节点、订阅或路由数据；必须先记录兼容影响和回退方式。
   - 上游在 1.13 起已停止对 Android 5.0 的正式支持；若升级到 1.14 后无法保留 API 21，需要单独决定提高最低系统版本或提供 legacy 构建，不能默默改变支持范围。
4. **验证门槛**
   - libcore 四 ABI 构建；`testOssDebugUnitTest`、`lintOssDebug`、签名 `assembleOssRelease` 通过。
   - 现有协议连接回归（至少 Shadowsocks、VMess、VLESS、Trojan、Hysteria2、TUIC、WireGuard、AnyTLS），以及订阅更新、路由规则、DNS/FakeDNS、TUN 模式、分应用代理、测速、Clash API。
   - 先出预发布构建做真机灰度，确认没有连接回归后再发布正式 `v1.7.0`。
5. **必要更新同批处理**
   - 核心升级所依赖的 Go/NDK/Gradle/依赖更新、CI 缓存与发布链路修复、崩溃和资源泄漏修复优先。
   - 设置搜索、工具页合并、历史资源清理、无障碍走查等界面候选继续靠后；只在影响正确性或本次升级适配时处理。

## 已完成：v1.6.0 精简体验（2026-12-19）

- 设置拆为 9 个常用项的首页和 31 个高级项的子页；保留全部 40 个键、默认值、控件和监听，高级项默认值仍会在打开设置首页时落盘。
- 侧栏移除外链「文档」，文档入口统一放到「关于」页。
- 空配置引导（添加订阅 / 二维码 / 剪贴板；空订阅显示更新订阅），添加菜单新增「添加订阅」；修复默认空未分组页面被移除导致引导不显示的问题。
- 节点卡片编辑、分享、删除统一收进「更多操作」菜单并支持撤销；当前正在使用的节点不可编辑或删除，操作前会重新检查状态。
- 验证：27 个单测全部通过；`lintOssDebug` 为 `No issues found.`；GitHub Actions CI 与 Release Build 通过；四个 ABI 的 v1.6.0 APK（versionCode 250）已完成签名与校验值复核。

## 下一步

从 `v1.7.0` 核心兼容性验证开始：先跑通 `1.14.x` 的 libcore 编译并列出全部适配改动，再决定 Go 工具链与最低 Android 版本的取舍。UI 功能开发进入冻结，只保留必要修复。
