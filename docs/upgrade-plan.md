# NekoBox 更新计划

> **当前状态（2026-12-29）：正式版 v1.7.21**（合并上游 v1.7.20，sing-box 1.14.12，versionCode 360）。本分支为 DeepSeek 维护的加固分支：跟随 sing-box 稳定补丁与上游修复，保留本分支的备份/日志/测试/CI 加固，不做 Google Play、不做 MCP 控制面、不追增长。sing-box 1.15 仍为 beta，正式升级门槛为 stable 发布 + 7 天观察。2027 Android 开发者验证：维护者决定不注册（身份隐私），README 提供官方 advanced flow 指引、签名指纹公示与防诈骗警告。
>
> 下文为 2026-12-19 起的历史计划与逐版记录，其中基线版本、单测数与核心版本为当时状态，不代表当前实况；当前版本与变更以 [CHANGELOG.md](CHANGELOG.md) 为准，发版规则以 [../RELEASING.md](../RELEASING.md) 为准。

## 后续维护升级计划（2026-12-19 制定）

> 执行进展（2026-12-20）：v1.7.4 回归加固已发布并完成首轮真机回归；随后按用户日志修复连接测试超时误报并发布 v1.7.5（期间 GitHub 曾自动停用本 fork 的 Actions，维护者重新启用后恢复）。随后又根据多份真机日志修复连接测试的状态同步与超时恢复，发布 v1.7.6；v1.7.6 安装后连接测试仍会超时，发布 v1.7.7 调整超时重试顺序，但 1.7.7 日志显示无重置的重试无效、reset 后 1.5 秒才成功，再发布 v1.7.8 改为超时后立即 reset、最多三次新连接尝试；又一份 1.7.7 日志暴露了测试中途切节点时旧测试误 reset 新节点、以及 `stateless reset` 不重试的问题，再发布 v1.7.9 修正；原定的工具链与发布维护顺延为 v1.7.10。
>
> **复核状态（2026-12-20，当时记录）：** v1.7.5–v1.7.9 没有消除连接测试的冷启动停顿。最新 v1.7.9 日志里 3 次测试总耗时为 6437 / 806 / 11365 ms；两次有测试的冷启动都先发生 5 秒超时，靠 reset 后的新连接才成功。下文各版的“根因 / 修复”只是当次发布时的判断，不再是已验证的最终结论。**该状态已于 2026-12-21 更新：连接测试修复与 v1.7.10 已发布，见下方 v1.7.10 记录。** 2026-12-20 晚已实现“只取消选中出站的 pending 握手、连接测试只发一次 HTTP 请求且只做一次尝试、请求 context 是唯一超时来源、不再自动全局 reset”的候选修复（[根因复核](connection-test-root-cause-analysis.md)第六节）。首轮真机 15 次 13 成 2 败；第二轮真机 47 次 43 成、3 条切换中断、1 条移动网络新握手超时，阶段日志显示 UDP socket 1.2ms 就绪、卡在之后的 auth 往返，失败清理生效、4 秒后同一节点重测 1136ms 成功（第七、九节）。随后完成 AI 自己负责的收尾：首次超时且清理后做**一次用户可见的重试**（显示“首次握手超时，正在重试一次…”和“重试后连接成功：总耗时”），不全局 reset、不隐藏第一次超时（第十节）。并用本地真实 Hysteria2 服务端 + 可控 UDP 丢包复现同型现象：丢包 5 秒→auth 超时；取消 pending 并恢复路径→新 socket 立即成功（第十一节）。**瞬时 UDP 丢包足以解释移动网络现象**；该段保留当时的验证状态，正式发布与验证见下方记录。

> **2026-12-21 v1.7.10 已发布（当前状态）：** commit `00bb6d2`；CI [50703564486](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50703564486) success，Release Build [50704773241](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50704773241) success（tag=`v1.7.10`、play=y、publish 留空）。Release id `490568127`，tag `v1.7.10` → `00bb6d2`；四个 APK 均已下载复核，版本 1.7.10 / 305、minSdk 23、targetSdk 36、证书一致，SHA-256 与 API digest、`SHA256SUMS.txt` 一致。详细见 `### v1.7.10` 记录。

### 方向

**先稳住 sing-box 1.14，再偿还工具链与发布维护债；1.15 等正式版，界面继续冻结。**

v1.7.0 完成了 1.12 → 1.14 的核心大版本升级，随后的 v1.7.1–v1.7.3 修掉了三个问题（设置返回后的 Snackbar 崩溃、DNS detour 启动失败、VMess 加密协商）。它们有一个共同点：**单测、lint 乃至 `sing-box check` 都能通过，到真机或运行时才暴露**。所以下一阶段的首要工作不是继续追新核心，而是把这次升级的回归面补成可重复的验证；之后再处理工具链欠账，最后按门槛升级 1.15。

优先级从高到低：

1. **P0 · 连接正确性、安全与发布完整性**：连不上、崩溃、隐私或签名风险随时处理，可跳过常规节奏单独发补丁版。
2. **P1 · 1.14 回归加固（v1.7.4，已完成）**：配置生成回归测试、运行时冒烟、真机回归清单、发布校验自动化。
3. **P1 · 跟随 1.14.x 稳定补丁**：有实质修复就按核心升级门槛发 PATCH 版。
4. **P2 · 工具链与依赖维护（v1.7.10，下一版）**：compileSdk / targetSdk 36、AGP / Kotlin / Gradle 配套、NDK 与 16 KB 页、过期依赖、CI 供应链。
5. **P2 · sing-box 1.15 升级（v1.8.0）**：只接受正式版，满足进入条件才启动。
6. **P3 · 界面功能**：继续冻结（设置搜索、工具页合并、历史资源清理、无障碍走查等）；最早等 1.15 稳定并完成验证后再按反馈重排。

### 路线图

版本号按变更性质走：1.14.x 补丁或工具链维护 → PATCH；sing-box minor（1.15）→ MINOR。**每个版本一个主题，核心升级不和工具链大改同版发布。** 时间只是估计，不替代门槛。

| 版本 | 主题 | 触发 / 时机 | 主要内容 | 完成标准 |
| --- | --- | --- | --- | --- |
| v1.7.4 | 回归加固 | 立即开始，下一版 | 配置回归样本、运行时冒烟、真机清单、发布完整性自动化 | 新增验证全过；签名构建通过；真机清单有结果或明确标注未验证 |
| v1.7.5 | 连接测试超时误报修复 | 2026-12-20 用户日志反馈，立即 | 连接测试 3s→5s 与节点延迟测试统一；失败后状态栏恢复「已连接」 | 单测 / lint / 签名构建；日志根因与修复记录 |
| v1.7.6 | 连接测试超时恢复与状态同步 | 2026-12-20 真机日志反馈，立即 | 超时后重置并重试一次；同接口换网也重置出站；丢弃被切换打断的旧结果；状态文案按实际 state | 单测 / lint / 签名构建；日志根因与修复记录 |
| v1.7.7 | 连接测试超时重试顺序 | 2026-12-20 用户 1.7.6 日志反馈，立即 | 超时后先不重置重试一次（复用进行中的 QUIC 握手），仍失败才 reset 再试 | 单测 / lint / 签名构建；日志根因与修复记录 |
| v1.7.8 | 连接测试超时后立即重置 | 2026-12-20 用户 1.7.7 日志反馈，立即 | 首次超时即 reset 并重试；最多 3 次新连接尝试（3×5s），不再等待无重置的重试 | 单测 / lint / 签名构建；日志根因与修复记录 |
| v1.7.9 | 过期 box 防护与 stateless reset 重试 | 2026-12-20 用户 1.7.7 日志反馈，立即 | 测试中途切节点不再误 reset 新节点；`received a stateless reset` 也走 reset+重试 | 单测 / lint / 签名构建；日志根因与修复记录 |
| v1.7.10 | 工具链与发布维护 | v1.7.9 后，且 1.14.x 无未结 P0/P1 | SDK 36、AGP / Kotlin、NDK 16 KB 页、依赖批次、CI 供应链 | 四 ABI 可安装、可启动、关键连接回归通过 |
| v1.7.x | 1.14.x 补丁跟进 | 上游发布值得跟进的 1.14.x 稳定补丁 | 重放 Neko patch、按需适配 | 同核心升级门槛 |
| v1.8.0 | sing-box 1.15 升级 | 1.15.0 正式版 + 观察期 + 补丁可重放 | 同 v1.7.0 的升级流程 | 全套核心升级门槛通过 |

**下一步（2026-12-29 更新）：v1.7.21 已合并上游 v1.7.20 并发布。** 下一阶段继续偿还维护性欠账：Room 迁移的真机/模拟器验证与快照测试补齐，拆 `SingBoxOptions` 等巨型类，依赖分批升级与 1.15 门槛评估；真机回归清单 F 节（含 F9/F10 签名迁移）与 G 节（v1.7.21 合并回归）待执行。其余条目满足触发条件后才启动。

### v1.7.4：回归加固（已于 2026-12-20 发布）

目标：把本轮靠手工完成的验证固化下来，让以后每次核心相关改动都走同一条最低验证线。

1. **配置生成回归样本**
   - 固定 fixture 覆盖本次升级触及的配置面：DNS（旧地址写法转换、fakeip、阻断）、路由（sniff / resolve、`default_domain_resolver`）、WireGuard endpoint + selector、TUN 地址、主要出站（VMess、VLESS、Shadowsocks、SOCKS、SSH）。
   - 给 v1.7.2 的修复补断言：生成的 DNS transport 不带 `detour`，防止回归。
   - 除断言 JSON 外，样本还要交给与 app 同版本的 `sing-box check`；`check` 通过不等于运行时可用，见第 2 条。
2. **运行时冒烟**
   - 把本轮有效的手工验证脚本化：本地起 sing-box / Xray 服务端 + sing-box CLI 客户端，实际发请求。先覆盖 v1.7.3 的 VMess + TLS / AES-128-GCM 协商，再扩到 Shadowsocks、VLESS、Trojan、Hysteria2、TUIC、WireGuard、AnyTLS。
   - 不要求每次提交全量跑；**涉及出站配置或核心升级的发版候选必须跑受影响协议**，核心大版本升级全量跑。
3. **真机回归清单**
   - 覆盖安装（保留数据）、启动 / 停止 VPN、修改需要重启的设置后点 Snackbar「应用」、切后台再返回、订阅更新、DNS / FakeIP、路由规则、分应用代理、测速、Clash API。
   - 优先使用当前可用的真实节点；做不到的项在发布说明里写「未真机验证」，不能用本地冒烟代替真机结论。
   - 当前环境没有连接中的 Android 设备或模拟器（`adb devices` 为空），这一步需要仓库所有者配合提供结果。
4. **发布完整性自动化**
   - 现状：`SHA256SUMS.txt` 在 Release 附件中，但仓库里没有生成它的步骤（`release.yml` 只上传 APK），发布后需要另行补传，容易漏。
   - 在 build / publish job 中生成校验和并随 Release 上传；发布前断言签名证书 SHA-256 等于文档中的指纹。
   - 发布说明延续现有格式：根因、修复、验证、**未验证事项**。

验收：`:app:testOssDebugUnitTest`、`:app:lintOssDebug`、签名 `assembleOssRelease` 通过；新增配置断言与 `sing-box check` 通过；四 ABI 版本信息正确；真机清单逐项有结果；Release 同时带 4 个 APK + `SHA256SUMS.txt`。

### v1.7.10：工具链与发布维护（原计划 v1.7.5，因 v1.7.5–v1.7.9 五次补丁顺延）

> **实施进展（2026-12-20 晚，第一批）：** `buildToolsVersion` 35.0.1→36.0.0、`compileSdk` 35→36、`targetSdk` 35→36，AGP 8.8.1→8.9.3，Gradle 8.10.2→8.11.1；Android 36 平台/build-tools 已装入本地工具链。AGP 8.9 的新 lint 查出 10 项（`UseRequiresApi` 5 项、`UseKtx` 5 项），已按建议修复（`@TargetApi`→`@RequiresApi`，`Uri.parse`→`toUri`，`Bitmap` KTX），未改变行为。验证：53 项单测（52 通过、1 跳过）、`:app:lintOssDebug` `No issues found.`、`:app:assembleOssDebug` 与 `:app:assembleOssRelease` 成功；release APK `compileSdkVersion=36`、`targetSdkVersion=36`。**尚未升版本号、未签名发布、未真机安装**；本批只覆盖 SDK/AGP/Gradle，Kotlin/KSP、NDK 16 KB、依赖批次、CI 供应链仍待做。
>
> **第二批（NDK / 16 KB，已完成）：** NDK 25.0.8775105→**28.2.13676358**（`Helpers.kt`、`buildScript/init/env_ndk.sh`），重新用 gomobile 构建四 ABI `libcore.aar`。`llvm-readelf -l` 核对：**arm64-v8a、x86_64 的 LOAD align 均为 `0x4000`**（16 KB），32 位 armeabi-v7a / x86 为 `0x1000`；四个 release APK 均通过 `zipalign -c -P 16 4`。CI/Preview/Release 的 libcore job 在无缓存时显式安装该 NDK。再次验证 53 项单测（52 通过、1 跳过）、lint、`:app:assembleOssRelease` 通过；**仍没有 16 KB 页设备/模拟器安装结果**，也尚未签名发布。
>
> **第三批（Kotlin/KSP + Room，已完成）：** Kotlin 2.0.21→**2.1.21**，KSP 2.0.21-1.0.27→**2.1.21-2.0.2**；`kotlinOptions` 迁移到 `tasks.withType<KotlinCompile>().configureEach { compilerOptions.jvmTarget... }`。Room 2.6.1→**2.8.5**（runtime/ktx/compiler）。曾先试 Kotlin 2.2.21 + KSP 2.2.21-2.0.5：Room 2.6.1 生成代码在 Java 编译失败，升级 Room 后 release 构建仍出现 R8 无法解析较新 Kotlin metadata 的警告，因此回退到与 AGP 8.9.3 的 R8 兼容的 2.1.21 组合；最终组合 clean 构建无该警告。验证：53 项单测（52 通过、1 跳过）、lint、clean debug/release 构建通过。
>
> **第四批（依赖，已完成）：** OkHttp 5.0.0-alpha.3→**5.4.0**（稳定版；5.5.1 的 AAR 要求 compileSdk 37，超出当前 AGP 8.9.3/Android 36 组合）。`material-about-library` 在 JitPack 的最新版本仍是 3.2.0-rc01，没有更新的稳定版可升，保留。其余 AndroidX/工具库未在本轮全量追新，留作独立小批（需要真机回归的依赖不夹带进此次 P0 修复后的版本）。
>
> **第五批（CI / 供应链，已完成）：** 三个 workflow 的 `uses:` 全部固定到 commit SHA（含 `# v7` 等注释）；新增 `.github/dependabot.yml`，每周对 GitHub Actions 开升级 PR；`release.yml` 删除无校验下载的 `ghr`，改用 GitHub 托管 runner 自带的 `gh` CLI（`gh release view/delete/create`，带 `GH_TOKEN`），校验和验证步骤保留。YAML 已用 PyYAML 解析通过，尚待本轮 push 后 CI/Release workflow 实际运行验收。
>
> **v1.7.10 版本准备：** `VERSION_NAME=1.7.10`、`VERSION_CODE=61`（实际 305）、`PRE_VERSION_NAME=pre-1.7.10-20261221-1`。带 `SING_BOX_CLI=sing-box 1.14.10-neko-1` 的 clean 验证：**53 tests / 0 skipped / 0 failures**、lint `No issues found.`、`:app:assembleOssDebug` 与本地签名 `:app:assembleOssRelease` 通过；四 APK 均 `1.7.10 / 305 / minSdk 23 / targetSdk 36 / compileSdk 36`，签名指纹 `63f0…7a2a`，全部通过 `zipalign -P 16`。

1. **Android 平台适配**：当前 compileSdk / targetSdk 为 35（buildTools 35.0.1），平台已到 Android 16 / API 36。升级 compileSdk / targetSdk 36 以及配套的 AGP（现 8.8.1）、Kotlin（现 2.0.21）、Gradle（现 8.10.2），处理 Android 16 行为变更。先确定目标组合，不同时升核心。
2. **16 KB 页兼容性**：已核对 v1.7.3 arm64 的 `libgojni.so`，ELF LOAD 段对齐为 `0x1000`（4 KB）；APK 的 `zipalign -P 16` 检查通过，问题在 ELF 段本身。Android 15+ 的 16 KB 页设备要求原生库按 16 KB 对齐。把 NDK（现 25.0.8775105）升到支持 16 KB 页的版本（r28+），确认 `gomobile-matsuri` 与该 NDK 的组合，重新构建四 ABI，使 LOAD 对齐为 `0x4000`；用 `llvm-readelf -l` 与 `zipalign -c -P 16` 复核，并在 16 KB 页设备或模拟器上安装验证。
3. **依赖批次**：先处理仍是 alpha / rc 的 OkHttp `5.0.0-alpha.3`、material-about-library `3.2.0-rc01`，再按 AndroidX 与其它库分组升级。每批单独跑测试、lint 和基础连接验证，可回退；不顺手重构。
4. **CI 与供应链**：Actions 目前只按大版本 tag 引用（如 `checkout@v7`），改为按 commit SHA 固定并启用自动升级 PR；`release.yml` 下载 `ghr` 没有校验，改用官方 `gh` CLI 或固定校验和；校验和生成并入 workflow（若 v1.7.4 尚未完成）。
5. **文档卫生**：核对 README / 发布说明中的版本、API 级别与渠道现状，清理过时描述；不新增界面功能。

验收：测试、lint、签名构建通过；至少一台 Android 16 设备安装、启动并成功连接一次；能取得 16 KB 页设备或模拟器时在其上安装并连接；APK 大小、ABI、版本号、签名指纹、校验和逐项核对。

### 1.14.x 维护补丁：持续跟进

- **触发**：官方 `SagerNet/sing-box` 发布带安全或稳定性修复的 `1.14.x` 稳定补丁。
- **做法**：以新上游 tag 为基线重放 `buildScript/lib/core/sing-box-<version>-neko.patch`（当前为 `sing-box-1.14.10-neko.patch`），核对 `platform_box.go`、`box.go` 等接口是否变化，并同步 Go 工具链要求（当前 Go 1.26.12）。旧 patch 文件保留作审计。
- **门槛**：四 ABI libcore 构建、全量单测 / lint、配置样本 check、受影响协议的本地冒烟、一次真机验证。
- 无实质修复的版本不追；1.15 alpha / beta 不进入主线。

### v1.8.0：sing-box 1.15（等待正式版）

**现状（2026-12-19）**：官方最新稳定版为 1.14.10（正在使用）；1.15 仍是 `1.15.0-beta.3`，不升级。

**进入条件（全部满足才开始）**

- `v1.15.0` 正式版已发布，且至少观察 7 天没有严重回归（连接失败、崩溃、代理泄露等）；
- 已读 1.15 迁移文档，列出对本项目有影响的破坏性变更与移除功能；
- 7 个 Neko patch 能在 1.15 上重放或找到等价实现（boxapi、nekoutils、selector 回调、vless mux flow、rule-set 本地实现等）；
- 1.14.x 没有未结的 P0 / P1 问题。

**步骤**

1. 从 main 开 `core/sing-box-1.15` 分支（参考现有 `core/sing-box-1.14`），保持 UI 冻结。
2. 以官方 tag 为基线重放并修正 Neko patch，保存为 `buildScript/lib/core/sing-box-<version>-neko.patch`。
3. 适配 `libcore`（`adapter.PlatformInterface` 如有变化）、`ConfigBuilder` 的配置字段与已移除能力；无法等价迁移的功能在界面隐藏并在本文件说明，不能静默降级。
4. 按 v1.7.0 的验证范围全量验证：四 ABI libcore；单测 / lint；`sing-box check` 全样本；本地运行时冒烟；订阅、路由、DNS、WireGuard、TUN、分应用代理、测速、Clash API 的真机回归。
5. 版本号升到 `1.8.0`，更新 README 的系统要求（如需要）与文档，按发布门槛出正式版。

### 维护节奏

| 节奏 | 动作 |
| --- | --- |
| 每周固定一天 | 查看 sing-box 稳定 / 测试发布、Go 工具链与依赖安全公告、用户反馈；有稳定补丁就进入 1.14.x 流程；1.15 进入 beta / 稳定时更新评估 |
| 每个正式版后 | 把本版根因、修复、验证、未验证事项写入本文件；保留 Release、校验和与上一版回退包 |
| 每季度 | 复核平台与工具链要求（targetSdk、AGP / Kotlin / Gradle、NDK、依赖），并入工具链维护版 |
| 事件驱动 | 连接失败、崩溃、隐私 / 安全、发布完整性问题优先；确认后发修复版，不受常规节奏限制 |

### 固定发布门槛

所有正式版：

- `:app:testOssDebugUnitTest`、`:app:lintOssDebug` 通过（当前基线：229 个单测、lint 无问题；设置 `SING_BOX_CLI` 时 229 项全部执行通过，否则 1 项跳过）。
- `:app:assembleOssRelease` 签名构建通过；四个 ABI；versionName 与 `nb4a.properties` 一致，versionCode 只增不减；minSdk 23。
- `apksigner verify` 通过，证书 SHA-256 与 README 中的指纹一致；签名材料不进仓库或聊天记录，禁用已退役的旧 keystore。
- Release 含 4 个 APK 与 `SHA256SUMS.txt`，校验和可复核。
- 本文件有本版记录，发布说明包含根因、改动、验证、**未验证事项**与回退提示。
- 上一正式版 APK 与校验和仍可取得。

涉及核心或 ConfigBuilder 的版本另须：配置回归样本与 `sing-box check` 通过；受影响协议的本地运行时冒烟通过；真机关键路径通过，无法验证的部分明确标注，不得写成已验证。

任一门槛未通过不发版；出现 P0 回归时停在上一已知良好版本（当前 v1.7.3）并回退。

### 明确不做（本阶段）

- 不新增界面功能，不启动设置搜索、工具页合并、历史资源清理、无障碍走查等项目；只修正确性缺陷或做核心升级必需适配。
- 不追 sing-box 1.15 alpha / beta，不把测试版放入正式 Release。
- 不重建或签名上游插件；不改变签名主体、GPL-3.0 许可与原始署名。
- 不在核心升级同一版里夹带大规模依赖或工具链升级。

### 待确认 / 外部依赖

- 真机回归需要可用的 Android 设备（当前环境没有）；短期无法提供时先完成自动化部分，需要真机结论的版本再正式发布。
- 16 KB 页设备或模拟器的测试条件需在 v1.7.10 前确认。
- 1.15 正式版时间由上游决定，不设日历承诺。

**当前基线（2026-12-30，v1.7.22 已发布）**：sing-box `1.14.12-neko-1`（Neko patch 7 个）· 229 个单测（设置 `SING_BOX_CLI` 时全部执行通过；无 CLI 时 1 项跳过）· lint 通过 · minSdk 23 / targetSdk 36 · AGP 8.9.3 / Kotlin 2.1.21 / Gradle 8.11.1 · KSP 2.1.21-2.0.2 · Room 2.8.5 · Go 1.26.12 · NDK 28.2.13676358 · **v1.7.22 为最新已发布版本**（4 个 APK + `SHA256SUMS.txt`）。

---

## 已完成的升级记录（倒序）

### 订阅兼容专项 P0：容错与测试网（2026-12-21，未发布）

- 范围：Route B 订阅兼容专项的 P0 阶段（容错 + 测试网 + 3 个确认 bug），不发正式版；P1（逐条跳过清单与错误可读化、字段补全）待维护者决定。
- 测试网：新增 46 个合成订阅 fixture（Clash YAML 正常/坏节点/未知 type/布尔变体/别名 >50/650 节点大订阅/xhttp/VLESS encryption/ech-opts、sing-box JSON 含旧 DNS 格式、base64 列表、分享链接组、面板 HTML 页等）与解析层单元测试；单测由 54 个增至 108 个。原有缺陷以 KNOWN BUG 断言锁定，修复后逐项转绿。
- P0-1 空结果守卫：`parseRaw` 解析为空时返回 null 而非空列表，`doUpdate` 在对账前拒绝空结果，坏更新不再清空旧节点。
- P0-2 Clash YAML 逐节点容错：每节点独立 try/catch + 安全类型转换（布尔写法 `true/"true"/"True"/1`、数字主机名、文本端口只跳该节点）；SnakeYAML 别名上限 50 → 1000（上游 #1042）；缺失 proxies 列表返回 null 而非崩溃。
- P0-3 幻影节点治理：缺服务器/合法端口/协议凭据的节点导入时跳过（含 TUIC v4、sing-box 不可映射的 xhttp 与 mlkem768x25519plus encryption 节点）；WireGuard 解析启用 ini4j 多段模式，重复 `[Peer]` 不再合并丢失。
- P0-4 写入事务性：订阅对账写入（增/改/删 + 分组更新）包裹 Room 事务，中途失败保留旧组。
- P0-5 嗅探补强：proxies 键正则容忍空格/引号；base64 包裹的 YAML/JSON 完整重解析；未知 JSON 返回 null。
- P0-6 HTTP 健壮性：libcore 客户端 30 秒超时、响应体 10MiB 上限；HTML 登录/错误页以专用文案拒绝。
- P0-7 三个 bug 修复：v2ray-plugin tls 判断（`opts["tls"]`）；Trojan-Go JSON 的 ssl/websocket/shadowsocks 按对象读取、数组密码生效；ShadowTLS 补 TypeMap（通用链接不再导出 `sn://null`）。
- 深链接对齐：注册 vless/hysteria2/hy2/tuic/anytls scheme；修正 socksa/sock5 笔误为 socks4a/socks5。
- 验证：108 个单测本地全绿（含 sing-box check fixture）；`assembleOssDebug` 通过；libcore `go vet` 无新增告警。未验证：真机订阅更新回归（预览包待装机确认）；事务性无 JVM 单测覆盖（Room 依赖 Android 运行时）。
- 遗留（P1 候选）：逐条跳过清单与分阶段报错、ech-opts.config 字段补全（上游 #1174）、sing-box 旧 DNS 格式的弃用报错翻译、SIP008 与 endpoints 支持。

### v1.7.12：Material 3 界面刷新（2026-12-21）

- 版本：`VERSION_NAME=1.7.12`、`PRE_VERSION_NAME=pre-1.7.12-20261221-1`、`VERSION_CODE=63`（实际 315）；sing-box 仍为 `1.14.10-neko-1`。按维护者决定把 Route B 阶段 4 的界面现代化提前（仅视觉层，逻辑与数据流不变）。
- 界面：全应用升级 Material 3（material 1.10.0 → 1.12.0）；19 种主题色 + Black 全部重映射 M3 色彩角色（浅色 primary 700/container 100、深色 primary 200/container 800）；形状尺度（4/8/12/16/28dp）、M3 卡片/标签/抽屉/弹窗样式；节点卡片排版与间距重排，选中卡片 secondaryContainer 底色 + 2dp 主色描边。
- 配色按对比度标准重做：Pink_SSR 主色由 `#fb7299`（白底 2.64:1）改 `pink_700`（5.87:1）；选中底色加深至 200 档；FAB 改主色实心 + onPrimary 图标；延迟/状态文字改主题感知色（浅色 `#2E7D32`/`#C62828`、深色 `#A5D6A7`/`#EF9A9A`，均 ≥4.5:1）；浅色改带紫调浅灰背景 + 白卡片，顶栏/标签栏/抽屉统一 surfaceContainer 框架层；状态栏/导航栏图标明暗由代码按夜间模式设置（`WindowInsetsControllerCompat`，兼容 API 23–26）。
- 修复：工具页与分组页标签栏在主色背景上粉底粉字不可见；分应用代理页旧粉色折叠顶栏与快速滚动字母提示不可见；M3 BottomAppBar 包装 Context 导致启动闪退（新增 `Context.findActivity()` 解包）；TabLayout 引用 M2 的 `tabRippleColor` 在 M3 下解析失败（主题补齐该属性并审计全部布局 attr）。
- 验证：CI 全绿（单测、lint、libcore Go 测试、sing-box check）；真机装机迭代六版预览（小米 2211133C，Android 16）确认启动、连接、抽屉、工具页、深色模式正常；发布 APK 独立复核：arm64 SHA-256 与 `SHA256SUMS.txt` 一致（`7852d940…`）、apksigner 证书 `63f0…7a2a`、1.7.12 / 315 / minSdk 23 / targetSdk 36、`zipalign -P 16` 通过。
- 发布（2026-12-21）：PR #5（M3 刷新，`0155c93`）与 PR #6（版本 bump，`1a8aea9`）合并；Release Build 50754043474 success；Release id `490865180`，tag `v1.7.12`；附件 4 APK + `SHA256SUMS.txt`；发布说明已替换为正式版（含未验证事项与回滚说明）。
- 未验证：界面变更不涉及连接逻辑，未做 Android 16 真机长时连接回归；16KB 页设备/模拟器安装验证仍待完成（阶段 1 收尾项）。

### v1.7.11：本地代理认证与接管基线（2026-12-21）

- 版本：`VERSION_NAME=1.7.11`、`PRE_VERSION_NAME=pre-1.7.11-20261221-1`、`VERSION_CODE=62`（实际 310）；sing-box 仍为 `1.14.10-neko-1`。维护者变更：DeepSeek Harness 维护至 2026-12-21，此后由 AI 维护代理接管（2026-12-25 起明确为 DeepSeek 模型；Route B：立足存量用户与订阅兼容）。
- 安全修复：本地混合入站（127.0.0.1:2080）默认要求用户名/密码认证，修复上游 issue 集群报告的无认证本地代理出口 IP 泄漏（第三方应用借本地代理绕过分应用规则）。密码首次运行自动生成（SecureRandom 18 位），高级设置可查看/修改/关闭；一次性提示对话框；应用内部订阅更新、检查更新、资源下载自动带凭据（libcore `TrySocks5Auth`）；认证开启时跳过无法带凭据的系统 HTTP 代理提示。运行时验证（sing-box 1.14.10-neko-1）：SOCKS5 无凭据/错密码被拒、正确凭据 200；HTTP 无凭据 407、带凭据 200。
- CI 与供应链：CI 真正运行 `sing-box check` 配置样本（构建 libcore 同款 CLI 并设 `SING_BOX_CLI`，含新增 `mixed-inbound-auth.json` 样本）；新增 libcore Go 测试 job；发布校验新增 64 位 APK 的 16KB LOAD 对齐断言（llvm-readelf），发布 tag 固定到构建提交（`--target`）；gomobile 钉死 commit `17d6af34`；geo 资产钉死版本并做 SHA-256 校验（sing-geoip 20261212、sing-geosite 20261220040742）；Dependabot 扩展到 Gradle。发布构建三次失败均由新对齐断言自身触发（构建 job 缺 NDK、`pipefail`+`head` SIGPIPE、NDK 中 llvm-readelf 为符号链接被 `-type f` 过滤），已逐一修复（`e337680`、`a74ad5b`、`c0bba34`），APK 本体构建与签名校验每次均通过。
- 验证：CI 54 项单测（含 4 个 `sing-box check` 样本与认证配置测试）、lint、libcore Go 测试（hy2probe/urltestprobe）通过。发布 APK 独立复核：arm64 SHA-256 与 `SHA256SUMS.txt` 一致、apksigner 证书 `63f0…7a2a`、1.7.11 / 310 / minSdk 23 / targetSdk 36、`zipalign -P 16` 通过。
- 发布（2026-12-21）：PR #1/#2/#3/#4 合并（`fb6a2a6`、`b70b655`、`c10d140`、`f8726c5`）；Release Build 50721668689 success；Release id `490670165`，tag `v1.7.11` → `c0bba34`；附件 4 APK + `SHA256SUMS.txt`；发布说明已替换为正式版（含未验证事项与回滚说明）。README 新增签名指纹校验、Obtainium 跟踪与上游 1.4.2 迁移说明。
- 未验证：本地代理认证未做真机逐项回归（核心层运行时验证已覆盖）；Android 16 真机安装/连接与 16KB 页设备安装仍未验证（与 v1.7.10 相同）；插件 SOCKS 桥（随机本地端口）不在本次认证覆盖内，列入后续。

### v1.7.10：Android 16 工具链、16 KB 页与连接测试收尾（2026-12-21）

- 版本：`VERSION_NAME=1.7.10`、`PRE_VERSION_NAME=pre-1.7.10-20261221-1`、`VERSION_CODE=61`（实际 305）；sing-box 仍为 `1.14.10-neko-1`。
- 连接测试：取消选中出站的 Hysteria2 pending 握手（不再全局 reset）、单请求/单 context 预算、失败只清理 pending、首次超时后**一次界面可见的重试**；新增本地可控 UDP 丢包复现（真实 Hysteria2 服务端，丢包 5 秒→auth 超时；清理并恢复路径→新 socket 立即成功）。见[根因复核](connection-test-root-cause-analysis.md)第六、九、十、十一节。
- Android 16 与工具链：compileSdk/targetSdk 36、build-tools 36.0.0、AGP 8.9.3、Gradle 8.11.1、Kotlin 2.1.21、KSP 2.1.21-2.0.2、Room 2.8.5、OkHttp 5.4.0、NDK 28.2.13676358。arm64-v8a/x86_64 ELF LOAD align `0x4000`，四 APK 通过 `zipalign -P 16`。
- CI/供应链：Actions 全部 commit SHA 固定并开启仓库 SHA pinning 要求；新增 Dependabot 周更；Release 发布改用 runner 自带 `gh` CLI，去掉无校验的 ghr 下载。
- 本地验证：`SING_BOX_CLI=sing-box 1.14.10-neko-1` 时 53 项单测全部执行通过（0 skipped、0 failures）；lint `No issues found.`；clean debug、本地签名 release 构建通过；四 ABI APK 均为 1.7.10 / 305 / minSdk 23 / targetSdk 36 / compileSdk 36，签名指纹 `63f0…7a2a`。
- 发布（2026-12-21）：CI 50703564486 success；Release Build 50704773241 success；Release id `490568127`，tag v1.7.10 → `00bb6d2`。四个 APK 已下载复核签名/元数据/16 KB 对齐与 SHA-256：arm64 `63f93a3ff9abef7c1c360b076f57dde927ccbda8225905ecda08171facf02737`；armeabi-v7a `c1b6eb86c7b19c284f9dc07ad178db59b14a510400ca8bb46027729d86aef752`；x86 `1fe74eedabfac136ac4d6bc5425e9550dbf6f8e6eb9bcc6dbe785e8901d0c922`；x86_64 `431e08f43acc2936bb6f7b409142ddd2cbd665dc64bffebc1ce897a0ab633e28`。发布说明见本地 `.toolchain/release-artifacts/v1.7.10/release-notes.md`。
- 未验证：本轮没有 Android 16 真机安装/连接回归，也没有 16 KB 页设备或模拟器安装结果；未全量追新 AndroidX 与 `material-about-library`（后者无更新稳定版）。详见发布说明。

### v1.7.9：过期 box 防护与 stateless reset 重试（2026-12-20）

- 触发：v1.7.8 发布前（09:00:08 UTC 导出，早于 v1.7.8 的 09:04:09 UTC 发布）用户又提供 1.7.7 的日志 `NB4A 6976361962179676088.log`（1.7.7 / 290，Xiaomi 2211133C / fuxi，Android 16 / API 36）。7 次 BpBinder urlTest：2366 / 905 / 694 / 5015 / 8603 / 1702 / 1149 ms。
- 事件 A（测试中途切节点）：5015ms 的 urlTest 于 16:57:33.5 在 vmess 实例开始；16:57:34.6、16:57:37.6 连续切到 A、C。5 秒超时后 v1.7.7 用旧 box 重试得到 `dns router closed`，随后仍调用 `Libcore.resetAllConnections(true)`——此时 `mainInstance` 已是新的 C 实例，刚从 [0000] 起步 600ms 的 mtalk hysteria2 连接被 `quic: transport closed ... use of closed network connection` 杀掉（[0000] [2479061630 600ms]）。第 3 次仍用旧 box，`dns router closed`，StatsBar 记录 warning（stateGeneration 已变，UI 应丢弃）。根因：`BaseService.urlTest()` 在入口捕获的 `box` 在切换后已过期，超时恢复没有确认还是不是当前 box。
- 事件 B（stateless reset）：8603ms 那次（16:57:41 开始在 C 实例测试）08:57:45 timeout → 不重置重试 → 08:57:48 `timeout awaiting response headers` → reset → [0010] 新连接 → 08:57:49.612 成功（再次证明 reset 后的新连接才通）。之后 [0024]（约 08:58:01，12 个连接）集体 `endpoint not connected`，08:59:54 的测试（1702ms）报 `received a stateless reset`——这是 QUIC 会话被对端重置，不含 timeout/deadline，v1.7.7 直接弹出失败；3.3s 后 16:59:57.87 再点测试 1149ms 成功。
- 修复：`ConnectionTestRetry.run()` 新增 `isCurrent: () -> Boolean` 守卫（`BaseService.urlTest()` 传 `{ data?.proxy?.box === box }`），每次重试 / reset 前检查；过期则抛出原错误交给 StatsBar 的 generation 丢弃，不 reset 新节点、不再拿旧 box 重试。`isTimeout` 扩展为 `isRetryable`：除 timeout/deadline 外，`received a stateless reset` 也走 reset+重试路径。重试日志统一为 `connection test failed (...), reset outbound connections and retry (1/2)`。`ConnectionTestRetryTest` 7 → 10 项（+ stateless reset 重试、stale box 不 retry/reset、reset 后 box 变更停止下一次重试）。
- 版本：`VERSION_NAME=1.7.9`、`PRE_VERSION_NAME=pre-1.7.9-20261220-1`、`VERSION_CODE=60`（实际 300）；sing-box 仍为 `1.14.10-neko-1`。
- 本地验证：60 个 JUnit 测试（59 通过、1 个 `sing-box check` 样本测试跳过）；`:app:lintOssDebug` `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四 APK 均 1.7.9 / 300 / minSdk 23 / targetSdk 35，证书一致。
- 发布（2026-12-20）：commit `5d77f70`；CI [50607111945](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50607111945) success；Release Build [50607742862](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50607742862)（tag=v1.7.9、play=y、publish 留空，head 5d77f70）success。Release id `489879000`，tag `v1.7.9` → `5d77f70`；附件 4 APK + 自动生成 `SHA256SUMS.txt`（369 字节，asset digest `sha256:d4642be8362d8a2f3f4f7b40c9d7cd250228b9723c18ad2a1892577d051a2209`），正文 3259 字符，名称 `NekoBox for Android 1.7.9`。
- 远端复核（下载到 `.toolchain/release-artifacts/v1.7.9/`）：四个 APK 均 versionName 1.7.9 / versionCode 300 / minSdk 23 / targetSdk 35，证书一致，SHA-256 与 API digest、SHA256SUMS.txt 一致：arm64 `7678acc2117296fb8902f327376d06e1fdf8c880fe7e1e57dd6bd0b7a27022b8`；armeabi-v7a `3218fb969ed31c3b0db5fa30406999510b8365ff7b09a7df443c20fc1732649d`；x86 `86ffa56f2db53ad223e16c351cc10b22af70db28af372be16dd27af6fb9e0ac3`；x86_64 `457933bdac3c0d6373368b465db8c14ea3699f5bf319a3c4c986f9315bdf3608`。

### v1.7.8：连接测试超时后立即重置，最多三次新连接尝试（2026-12-20）

- 背景 / 日志：v1.7.7 安装后用户又提供 `NB4A 6576407375845834857.log`（1.7.7 / 290，Xiaomi 2211133C / fuxi，Android 16 / API 36，导出 08:43:14 UTC）。日志里 3 次 BpBinder code=5（urlTest）全部最终返回：16:42:19.830 的 11457ms、16:42:25.924 的 870ms、16:42:36.006 的 736ms；没有 `StatsBar ... 超时`。11457ms 的那次：08:41:59 / 08:42:01 / 08:42:04 连续切 A/B/C 后在 C（hysteria2 192.3.100.44:443）上测；08:42:13 出现 v1.7.7 的第一条 warning `connection test timeout, retry without reset to reuse the in-flight dial`，[0008] 又一条 `outbound connection to cp.cloudflare.com:80`（无重置重试已发生）；08:42:18 出现 `connection test still failed (Get ... context deadline exceeded), reset ...` → `Reset system connections done` → [0013] 第三条 `outbound connection to cp.cloudflare.com:80` → 08:42:19.830 BpBinder 返回成功（约 1.5s 后）。同一时刻（[0013]，13.22s）`mtalk.google.com:5228` 报 `http3: parsing frame failed: quic: transport closed ... use of closed network connection`，说明实例启动 [0000] 起就在进行的共享 QUIC 握手到 13s 时仍未完成、被 reset 取消。随后同一实例两次测试 870 / 736ms 成功。
- 结论：v1.7.7 的「超时后不重置、复用进行中握手」没有奏效——无重置的重试同样 5 秒超时，重置前握手已卡了 13 秒；真正恢复连接的是 reset 后的新连接，且 1.5 秒内成功。因此 v1.7.8 改为：首次超时后**立即** reset 并重试；再超时再 reset 重试；最多 3 次新连接尝试（3×5s=15s 上限），不再做无重置的等待。
- 变更：`ConnectionTestRetry.MAX_ATTEMPTS = 3`；第一次尝试失败若为超时则进入 `reset → attempt` 循环（最多再两次），每轮日志 `connection test timeout, reset outbound connections and retry (1/2)` 或 `connection test still failed (...), reset outbound connections and retry (2/2)`；首次非超时错误仍直接返回。`ConnectionTestRetryTest` 7 项改为断言「每次重试前 reset、最多三次 attempt」的调用序列（测试总数不变）。
- 版本：`VERSION_NAME=1.7.8`、`PRE_VERSION_NAME=pre-1.7.8-20261220-1`、`VERSION_CODE=59`（实际 295）；sing-box 仍为 `1.14.10-neko-1`。
- 本地验证：57 个 JUnit 测试（56 通过、1 个 `sing-box check` 样本测试跳过）；`:app:lintOssDebug` `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四 APK 均 1.7.8 / 295 / minSdk 23 / targetSdk 35，证书一致。
- 发布（2026-12-20）：commit `d6234c1`；CI [50604364453](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50604364453) success；Release Build [50604815735](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50604815735)（tag=v1.7.8、play=y、publish 留空，head d6234c1）success。Release id `489857797`，tag `v1.7.8` → `d6234c1`；附件 4 APK + 自动生成 `SHA256SUMS.txt`（369 字节，asset digest `sha256:5c2d7ac866c07c60a57b554311e42ec13ff8b3e86bea8fe6a2f35d1239c70e9e`），正文 2889 字符，名称 `NekoBox for Android 1.7.8`。
- 远端复核（下载到 `.toolchain/release-artifacts/v1.7.8/`）：四个 APK 均 versionName 1.7.8 / versionCode 295 / minSdk 23 / targetSdk 35，证书一致，SHA-256 与 API digest、SHA256SUMS.txt 一致：arm64 `c8c1985d9a16dcd401a9025d8ca6855a675d7e5f07663d43ea6a6d81c247f7d3`；armeabi-v7a `53d5b8e5329f78824fd06c623c4225b6459f3081b05ccf331593e2fb53295e5f`；x86 `355548dfac4aa2c9b267cb970fbdfa0b9652d6ac354798f638c679f2fc91fa6a`；x86_64 `83d11e720920cf57a939e8504635d0f7502a4e66f70b12cdb6bdf36f640edfe5`。

### v1.7.7：连接测试超时先复用进行中的握手（2026-12-20）

- 触发：用户反馈「又出现了」并提供 `NB4A 4654995309805463413.log`（NekoBox 1.7.6 / 285，Xiaomi 2211133C / fuxi，Android 16 / API 36，导出 07:53:16 UTC）。
- 日志证据：8 次 BpBinder `ISagerNetService code=5`（urlTest）中前 7 次成功（13:38:52 2236ms、13:38:57 807ms、13:39:01 1851ms、13:43:02 1433ms、15:52:45 836ms、15:52:49 939ms、15:52:55 2293ms），唯一一次超时是 15:53:09 的 10015ms。15:52:34 亮屏（DisplayState 1→2）触发了一次 `wakeResetConnections` 的 reset；随后用户依次切 C → A → B → C 并测速，切回 C（hysteria2 192.3.100.44:443，SNI yv3.dpdns.org）后 15:52:58.949 的测试超时：07:53:04 出现 `connection test timeout, reset outbound connections and retry`（v1.7.6 的新逻辑确实触发）→ `Reset system connections done` → 新连接 `outbound connection to cp.cloudflare.com:80`（[0007]）→ 07:53:09 再次 `StatsBar ... 超时`。即 reset 后的第二次尝试是一条新连接，仍 5 秒没有响应。
- 代码检查：sing-quic 的 hysteria2 `Client.offer()` 的共享握手上下文归 client 生命周期所有；`speedtest.UrlTest` 的 5 秒 context 到期只停止等待，并不取消进行中的 QUIC 握手（sing-box 的 TLS 默认握手超时是 `C.TCPTimeout` 15 秒）。v1.7.6 的 `Libcore.resetAllConnections(true)` 会走 `NetworkManager.ResetNetwork` → hysteria2 `Outbound.InterfaceUpdated` → `Client.CloseWithError("network changed")`，把启动时（[0000] 的 `outbound connection to mtalk.google.com:5228` 已开始同一个 client 的 offer）还在进行的握手取消，再从头开始一个新的 5 秒尝试。日志时序吻合：[0002] 的测试加入了这次 offer，5 秒后被 reset 打断。
- 修复：超时恢复移入 `ConnectionTestRetry.run()`。第一次超时后**先不 reset**，立即重试一次，让重试复用进行中的 QUIC 握手；若仍失败，才 `Libcore.resetAllConnections(true)` 并做第三次尝试；仍失败才报错。非超时错误不重试，沿用 `Protocols.genFriendlyMsg`。新增 `ConnectionTestRetryTest` 7 项（成功、非超时失败、超时后不 reset 重试、第二次失败后 reset、最终异常透传、超时判定）。
- 版本：`VERSION_NAME=1.7.7`、`PRE_VERSION_NAME=pre-1.7.7-20261220-1`、`VERSION_CODE=58`（实际 290）；sing-box 仍为 `1.14.10-neko-1`。
- 本地验证：57 个 JUnit 测试（56 通过、1 个 `sing-box check` 样本测试跳过）；`:app:lintOssDebug` `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四 APK 均 1.7.7 / 290 / minSdk 23 / targetSdk 35，证书一致。
- 发布（2026-12-20）：commit `336d128`；CI [50600585868](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50600585868) success（57 tests / 0 failures / 1 ignored，lint 无问题）；Release Build [50601108240](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50601108240)（tag=v1.7.7、play=y、publish 留空，head 336d128）success。Release id `489832519`，tag `v1.7.7` → `336d128`；附件 4 APK + 自动生成 `SHA256SUMS.txt`（369 字节，asset digest `sha256:59b63a092da1cbb03a8fad9ea598807dcc83dfa62e397f1225d8befffbefee25`），正文 2932 字符，名称 `NekoBox for Android 1.7.7`。
- 远端复核（下载到 `.toolchain/release-artifacts/v1.7.7/`）：四个 APK 均 versionName 1.7.7 / versionCode 290 / minSdk 23 / targetSdk 35，证书一致，SHA-256 与 API digest、SHA256SUMS.txt 一致：arm64 `eb7ff0c4311242a13524229d7f09a55c430b34b4bde37aec64ecfd73bbdc2972`；armeabi-v7a `9e89e9d2f234d8a1ad16f28ded946f22973019b7cb1a426c9eca18c5192b415d`；x86 `99586fdafe49e9412dac8e963cad54260a6e909abee316ea66ca374b358d260f`；x86_64 `24b62f6a35fa51419532530944b673556359df6e31e722ad895b44c25943948d`。

### v1.7.6：连接测试超时恢复与状态同步（2026-12-20）

- 背景：v1.7.5 在 Xiaomi 13（Android 16，1.7.5 / 280）多份日志里仍有 5 秒超时（BpBinder 5002–5007ms）；03:15 段超时后还有 28.11s 才结束的连接及 49.95s 后 `endpoint not connected` 的连接。Huawei HMA-AL00 上快速切换节点/停止重连时出现 `dns router closed` / `context canceled` / `Application error 0x0 (local)` / `use of closed network connection`，并且 App 显示「已连接」而系统已无 VPN / tun0。
- 代码检查：(1) `BaseService.preInit()` 的网络回调只在 `LinkProperties.interfaceName` 变化时 reset；`onAvailable` 给同一个 `wlan0` 换了新的 Network 对象（Wi-Fi 重连、路由变化）不会 reset，旧 QUIC/TCP 出站会话会继续被复用。(2) `Binder.urlTest()` 超时后只是报错，不重置出站连接也不重试。(3) `StatsBar.testConnection()` 的终止路径会用过期结果覆盖当前状态（之前无条件写「已连接」，且切节点过程中返回的 canceled/closed 错误也照常弹出）。
- 修复：`BaseService.kt` 对同一个接口的新 Network 对象也执行 `networkChangeResetConnections` 的 reset；`Libcore.urlTest` 超时（错误文本含 timeout/deadline）时 `Libcore.resetAllConnections(true)` 后重试一次、仍超时才报错；`StatsBar.kt` 用 `stateGeneration` 丢弃在状态已切换/停止后返回的旧测试结果，失败仅在 `DataStore.serviceState.connected` 时写回「已连接」。
- 相关提交：`fc845e1`（失败文案按实际 state）、`c469322`（忽略被状态切换打断的测试结果）、`本次发布提交`（network reset + timeout retry + version）。
- 版本：`VERSION_NAME=1.7.6`、`PRE_VERSION_NAME=pre-1.7.6-20261220-1`、`VERSION_CODE=57`（实际 285）；sing-box 仍为 `1.14.10-neko-1`。
- 本地验证：50 个 JUnit 测试通过（未设置 `SING_BOX_CLI` 时 49 通过、1 跳过）；`:app:lintOssDebug` 为 `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四 APK 均 1.7.6 / 285 / minSdk 23 / targetSdk 35，证书一致。
- 发布（2026-12-20）：commit `5851ac7`；CI [50585539705](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50585539705) success；Release Build [50585990650](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50585990650)（tag=v1.7.6、play=y、publish 留空，head 5851ac7）success。Release id `489736806`，tag `v1.7.6` → `5851ac7`；附件 4 APK + 自动生成 `SHA256SUMS.txt`（369 字节，asset digest `sha256:ba3182597f72dc71912f328fdc900de9dec7a79b89f54d4b7433f0571f52f7e0`），正文 2922 字符，名称 `NekoBox for Android 1.7.6`。
- 远端复核（下载到 `.toolchain/release-artifacts/v1.7.6/`）：四个 APK 均 versionName 1.7.6 / versionCode 285 / minSdk 23 / targetSdk 35，证书一致，SHA-256 与 API digest、SHA256SUMS.txt 一致：arm64 `3fc45d58c703725c505ef49fac323284c0b00e13b26f0165ba6055e509a431e6`；armeabi-v7a `c2c688942edf65bcc57faeba3ca198a4d7b830006e41ce3706970c3004c9b42f`；x86 `410799cad3987536347561581c8aeb055a605b1ab9a45c8ffb861e4b0b3289fb`；x86_64 `8c2cc7dda6b11ac6f25cfbc8bdb841fa72ae2a89318db73e4797430a50c654d9`。


### v1.7.5：连接测试超时误报与失败后状态栏残留（2026-12-20）

- 触发：用户反馈「正常使用时，有的时候直接显示超时」，并提供 v1.7.4 日志（Xiaomi 13 / fuxi，Android 16 / API 36，v1.7.4 / 275）。
- 日志证据：5 次 `[StatsBar$testConnection$1] java.lang.IllegalStateException: 超时`（UTC 01:11:02、01:15:10、01:15:19、01:15:51、02:12:21，均为点击底部连接测试）；每次从点击到异常正好 3s，logcat `BpBinder ... time=3003ms interface=...ISagerNetService code=5` 与超时同秒（AIDL code 5 即 `urlTest()`），另有一次成功但耗时 2440ms。连接测试在 `BaseService.urlTest()` 调用 `Libcore.urlTest(..., 3000)`，3000ms context 超时同时覆盖两次 HTTP 请求；分组里的一次性节点延迟测试一直用 5000ms。日志墙钟时间与核心单调 elapsed 在多次超时前相差约 136s 与 40.7min（如 01:11:07 启动到 01:15:10 的 243s 墙钟仅累计 107s elapsed），像设备休眠唤醒；唤醒后握手变慢，撞上 3s 上限。
- 修复：`UrlTest.TIMEOUT_MS = 5000` 作为共享常量，`BaseService.urlTest()` 从 3000ms 改为使用它（与节点延迟测试一致）；`StatsBar.testConnection()` 的失败分支之前把状态栏设为「测试中…」且不恢复，现在恢复为 `vpn_connected` 的「已连接，点击此处测试连接」文字，Snackbar 仍显示失败原因。
- 版本：`VERSION_NAME=1.7.5`、`PRE_VERSION_NAME=pre-1.7.5-20261220-1`、`VERSION_CODE=56`（实际 280）；sing-box 仍为 `1.14.10-neko-1`。
- 本地验证：50 个 JUnit 测试（未设置 `SING_BOX_CLI` 时 49 通过、1 跳过）；`:app:lintOssDebug` 为 `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四个 APK 均 1.7.5 / 280 / minSdk 23 / targetSdk 35，证书一致。
- 发布过程（2026-12-20）：提交 `996317f` 推送后 GitHub 自动停用了本 fork 的 Actions（页面提示 “Workflows are not currently being run on this fork due to the scale of GitHub Actions usage...”），未产生 CI run、dispatch 返回 422；`actions/permissions` 仍显示 enabled/active，PUT enable 无效。维护者在 Actions 页面手动重新启用后，dispatch CI [50572386045](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50572386045)（e5d062c）成功；Release Build [50572878716](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50572878716)（tag=v1.7.5、play=y、publish 留空，head e5d062c）成功。Release id `489657167`，tag `v1.7.5` 指向 `e5d062c`；附件为 4 个 APK + 自动生成 `SHA256SUMS.txt`（369 字节，asset digest `sha256:21b986143b1de37ed18cebe1d0b8e3f1be7c0584250c88e71d2a290dc08ba33d`）。
- 远端复核：四个 APK 均 versionName 1.7.5 / versionCode 280 / minSdk 23 / targetSdk 35，签名证书一致，SHA-256 与 API digest、SHA256SUMS.txt 一致：arm64 `6b0b107783645e65ae056cf6aeb20394a649dcc18f09260f450cef152f46d073`；armeabi-v7a `a3ba83f7d22d067c948ace0399a218eb7cb91e9c15708eb3fa19ddf47e7851e4`；x86 `24bef05ee758befb0151fbfb4ffb8ec9018f5068c0a9292ffdcf5ebdf5e4bd73`；x86_64 `11d8efd1027f4fce8094a20e1b1dbb03de191032cd660cb5cd70933aeb056294`。
- 发布后反馈（2026-12-20 日志 `NB4A 7038257612660387442.log`，1.7.5 / 280）：03:15:21、03:19:00 UTC 仍有两次 5 秒超时（BpBinder 5004 / 5002ms）；03:18:52 的 `operation was canceled` 是测试途中停止／切换服务导致，不算超时。两次超时所在实例都是 Hysteria2 192.3.100.44；同一段日志切到 VMess 的测试 1.88s 成功（用户反馈 VMess 也偶发超时）。03:15:21 后出现 28.11s 才结束的连接及 49.95s 后 `endpoint not connected`，不仅是阈值问题。结论：5s 放宽没有根治，待确认卡住时其它 App 是否能上网、开启 `wakeResetConnections` 是否改善，再决定是否做超时后的重置／重试。
- 继续反馈（2026-12-20，日志 `NB4A 6798673864114861575.log`，1.7.5 / 280，导出 03:28:55 UTC）：`wakeResetConnections` 已改为 true，但 03:23:30、03:25:02、03:28:30、03:28:36 仍有 5s 超时（BpBinder 5006 / 5003 / 5007 / 5005ms），且 03:23:30 等发生在屏幕亮着时；03:25:02 是切到 VMess 节点后的超时，非单独 Hysteria2。03:28:30 超时后用户打开 Edge（com.microsoft.emmx），cn.bing.com / www.bing.com / sentry / edge.microsoft.com 等连接都在 10–17s 后以 `endpoint not connected` 结束，说明当时实际上网也不通。wake 重置未改善；之前 wall-vs-elapsed 的休眠关联不是充分条件；更像手机对外的网络或上游线路整体抖动。
- v1.7.5 真机反馈（Huawei HMA-AL00 / Android 10，2026-12-20 11:48 更新）：11:49:27–11:49:37 VPN 多次连接/断开后，VPN 154 / tun0 在 11:49:37.169 断开并出现 `DeviceStateService: vpn disconnect`；到 11:50:43 没有新的 VPN network，`/proc/net/dev` 无 tun0。11:50:13 界面仍显示「已连接」/ FAB 停止，Snackbar 是 `Get "http://cp.cloudflare.com/": dns router closed`（不是超时）；sing-box 的该错误只会在 DNS router 已关闭后出现。判定为客户端状态／连接竞态（快速切换节点场景），不是节点问题。当时应用日志级别 none，应用内日志只到 01:51–01:54 UTC（旧会话）；已临时改为 debug 供复现。后续修正：`StatsBar.testConnection()` 的 catch 只在 `DataStore.serviceState.connected` 时写「已连接」，否则 `changeState(DataStore.serviceState)`（之前无条件写「已连接」会在服务已停时误报）。

### v1.7.4：回归加固与发布校验自动化（2026-12-20）

- 范围：不新增界面功能，sing-box 核心仍为 `1.14.10-neko-1`；只补 v1.7.0 迁移后的回归验证与发布流程。
- 配置生成：把 `ConfigBuilder` 中 DNS server、入站 sniff / resolve 动作与 TUN 地址的纯构建逻辑提取到 `ConfigBuilderParts.kt`，原调用路径保持不变；新增 `ConfigBuilderPartsTest` 6 项（DNS `type` + `server`、`domain_resolver` 对象、无 `detour`、sniff → resolve 的 action / strategy、TUN 地址随 IPv6 模式）。`V2RayFmtTest` 新增 2 项覆盖完整 VMess + TLS 出站的 `security: aes-128-gcm` 和 VLESS flow；`OutboundBuildersTest` 3 项覆盖 Shadowsocks、SOCKS5、SSH 出站。测试从 38 个增至 50 个。
- 配置样本：新增 3 个固定样本（`dns-routing-tun.json`、`wireguard-endpoint-selector.json`、`outbounds-vmess-vless-ss-socks-ssh.json`），覆盖 DNS 旧写法转换 / FakeIP / 阻断、sniff / resolve、TUN `address`、WireGuard endpoint + selector、VMess / VLESS / Shadowsocks / SOCKS / SSH 出站；`SingBoxConfigFixtureTest` 在设置 `SING_BOX_CLI` 时逐个执行同一核心的 `sing-box check`（CI 无 CLI 时自动跳过）。
- 运行时冒烟：新增 `scripts/smoke-vmess-tls.ps1` 和 `scripts/smoke/vmess-tls/` 测试夹具，本地 Xray 26.11.9 起 VMess + TLS + WebSocket 服务端、sing-box `1.14.10-neko-1` 作客户端，经 mixed 入站实际发一次 HTTP 请求，返回 HTTP 200 且响应体为 `nb4a-smoke-ok`。Xray 26 的 freedom 出站默认拦截私有地址，夹具用仅放行 127.0.0.1 与本次 origin 端口的 `finalRules` allow 规则。
- 发布完整性：`.github/workflows/release.yml` 现在对所有构建（含 dry run）校验 `apksigner` 签名和证书 SHA-256，`aapt2 dump badging` 对照 `nb4a.properties` 的 versionName、versionCode（×5）与 minSdk 23，并自动生成 `SHA256SUMS.txt` 随 APK 上传；publish 前再执行 `sha256sum -c`。不再需要发布后手工补传校验和。
- 文档：新增 [真机回归清单](regression-checklist.md)（安装与生命周期、订阅、DNS / 路由 / TUN、分应用、测速、Clash API、协议表与判定），README 与 docs/README 增加入口。
- 本地验证：50 个 JUnit 测试通过（未设置 `SING_BOX_CLI` 时 49 通过、1 跳过；设置后 50 通过，含 3 个样本的 `sing-box check`）；`:app:lintOssDebug` 为 `No issues found.`；本地签名 `:app:assembleOssRelease` 通过，四个 APK 均为 1.7.4 / versionCode 275 / minSdk 23，证书 SHA-256 仍为既有指纹。版本元数据 `VERSION_NAME=1.7.4`、`PRE_VERSION_NAME=pre-1.7.4-20261220-1`、`VERSION_CODE=55`（实际 275）。
- 发布时未真机验证：当时环境没有 Android 设备或模拟器（`adb devices` 为空）。发布后用户于 2026-12-20 上午接上真机，已按清单补做部分回归（见下）；其余未覆盖项保持「未验证」。
- 远端验证：CI [50510529213](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50510529213)（1bfee38）成功（quality 报告 50 tests / 0 failures / 1 ignored，lint `No issues found.`）。首次 Release Build [50511703172](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50511703172) 在新增的签名指纹解析步骤失败：Linux 的 `apksigner verify --print-certs` 输出未被旧 `sed` 匹配，`actual_cert` 为空；提交 `348aa47` 改为大小写不敏感、兼容冒号格式的 64 位 hex 解析并校验长度，随后 CI [50512319842](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50512319842) 与 Release Build [50513360632](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/runs/50513360632) 成功。
- 发布：Release id `489270333`，tag `v1.7.4` 指向 `348aa47`；附件为 4 个 APK + 自动生成的 `SHA256SUMS.txt`（369 字节，publish 前通过 `sha256sum -c`）。已下载四个 APK 复核：均 `versionName=1.7.4` / `versionCode=275` / `minSdkVersion=23` / `targetSdkVersion=35`，签名证书一致，SHA-256 与 GitHub API digest、`SHA256SUMS.txt` 一致；发布说明已补全（含未真机验证与校验值）。
- 发布后真机回归（2026-12-20）：HUAWEI HMA-AL00（Android 10 / API 29 / arm64-v8a）上全新安装 v1.7.3 后，通过 VIEW intent 导入本地 Xray 26.11.9 的 VMess + TLS + WS + aes-128-gcm 测试节点（`adb reverse` 18444）并开启 allowInsecure；覆盖安装 v1.7.4 后 firstInstallTime 保留，节点与设置仍在，无需重新编辑即可连接。通过：启动 / 停止 VPN（VPN CONNECTED / tun0）、连接测试「连接成功: HTTP 握手耗时 196ms」、切后台返回仍连接、force-stop 后重开节点仍在、日志级别 Snackbar → 返回 →「应用」后 pid 18241→19204 且 logcat 无 FATAL。FakeDNS / DNS 路由 / 流量探测均为默认开启状态下连接测试成功；IPv6 路由改「启用」后 tun0 出现 `fdfe:dcba:9876::1/126`、连接测试 161ms，测后已恢复「禁用」和日志级别 none。未覆盖：订阅、域名阻断、路由规则、分应用代理、Clash API、WireGuard、其余协议与节点删除 / 撤销，均记为未验证。截图、UI dump 与逐项记录在 `.toolchain/release-artifacts/v1.7.4/device-test/`（不提交）。

### v1.7.0：sing-box 1.14 核心升级（2026-12-19）

#### 结果

- 核心从 `MatsuriDayo/sing-box` 的 `1.12.19-neko-1`（2026-02-02）升级到官方 [`v1.14.10`](https://github.com/SagerNet/sing-box/releases/tag/v1.14.10)（2026-12-18）加 Neko 补丁。
- 以官方 `v1.14.10` 提交 `b668747` 为基线，重放并修正 Neko 侧 7 个补丁，版本为 `1.14.10-neko-1`。补丁以可审计的 `buildScript/lib/core/sing-box-1.14.10-neko.patch` 保存，CI 从官方仓库检出 `v1.14.10` 后应用，无需额外维护一个内核 fork。
- Neko 补丁包含 `boxapi`、`nekoutils`、选择器回调、vless mux flow 处理和 rule-set 本地实现；并适配了 1.14 的 `ConnectionTracker.RoutedFlow` 统计接口。
- 工具链升级到 Go `1.26.12`（1.14.6 起要求 Go 1.26）；CI、Preview、Release 工作流同步更新，libcore 产出四 ABI 的 `libcore.aar`。
- **最低系统版本提升到 Android 6.0（API 23）**：不再支持 Android 5.0；Gradle `minSdk`、libcore gomobile API 和构建脚本的 NDK clang 目标同步更新。

#### 必要适配

- **libcore 平台接口**：迁移到 1.14 的 `adapter.PlatformInterface`，保留 TUN、Wi-Fi 状态、进程归属、防回环和连接重置行为；新增证书提供者注册表、DNS 传输的 `ExchangeAsync`/`Reset` 生命周期方法，并适配 1.14 所需的 `gVisor` 版本。1.14 启动时会派发默认接口更新，而 Android 端的默认接口监控仍是 stub，会在启动时把网络置为 paused；libcore 在核心启动成功后检测并 `NetworkWake()`，恢复此前 Android 行为。连接重置改用 `trafficManager.CloseAllConnections()` 与 `Network().ResetNetwork()`。
- **DNS 配置**：设置中的旧 DNS 地址写法在生成配置时转换为 1.14 的 `type` + `server` 新格式；`fakeip` 改为独立服务器类型；DNS 阻断改用 `action: predefined`；移除已废弃的 `outbound` DNS 规则项和顶层 `fakeip`、`independent_cache`，统一设置 `route.default_domain_resolver`。
- **路由与出站配置**：移除 1.13 起已删除的入站 `sniff`/`domain_strategy`/`sniff_override_destination` 字段，改用路由 `sniff` 与 `resolve` 动作；出站 `domain_strategy` 改为 `domain_resolver`；TUN 地址合并到 `address`；**WireGuard 配置由出站迁移为 endpoint，并可继续被 selector、前置/落地代理引用**。
- **上游已移除的能力**：`sniff_override_destination` 在 1.13 被上游移除且没有等价动作。流量探测设置由三档合并为「关闭 / 探测用于路由」，历史值 2 自动归一为 1，不再展示无法兑现的「覆盖目标地址」选项。

#### 验证

- 35 个 JUnit 单元测试全部通过（新增 DNS 地址解析 7 项、WireGuard endpoint 序列化 1 项）。
- 使用本地编译的 `sing-box 1.14.10-neko-1` CLI 对新生成配置做 `check`：迁移后的 DNS/策略/阻断、TUN 地址、sniff/resolve 路由、WireGuard endpoint + selector，以及实际构建器产出的 VMess、VLESS、Shadowsocks、SOCKS、SSH 出站样例均通过。
- `:app:lintOssDebug` 通过（`No issues found.`），本地签名 `:app:assembleOssRelease` 通过；四个 ABI 的 APK 均为 1.7.0 / versionCode 255 / minSdkVersion 23。远端 CI 与 Release Build 由发布流水线复核。
- 当前环境没有 Android 设备或模拟器；真实网络下的协议连接、TUN、订阅更新、分应用代理、测速和 Clash API 仍需灰度安装验证。

### v1.7.1：高级设置返回后的提示按钮崩溃（2026-12-19）

- 用户提供的 v1.7.0 日志显示：在高级设置修改需要重启的选项后返回上一页，再点击仍停留在 Activity 上的「应用」Snackbar 按钮，主线程抛出 `IllegalStateException: Fragment SettingsAdvancedFragment not attached to a context`，调用点为 `needRestart` 的点击回调 `requireContext()`。
- 修复：`Fragment.needRestart()` 在显示 Snackbar 时捕获 `applicationContext`，点击回调不再引用 Fragment；`triggerFullRestart`、`SagerConnection.bindService` 和 `ProcessPhoenix` 均可使用应用上下文。
- 验证：35 个单测通过，`lintOssDebug` 为 `No issues found.`，本地签名 `assembleOssRelease` 通过；版本 `1.7.1`（versionCode `52`，实际 `260`），继续沿用原签名证书。当前环境无 Android 设备/模拟器，未执行真机点击回归。

### v1.7.2：修复 1.14 DNS detour 导致连接无法启动（2026-12-19）

- 连接真机（Xiaomi 13 / fuxi，Android 16 / API 36，arm64-v8a）测试 v1.7.1 时，点击连接后提示：`失败:: start dns-transport: start dns/https[dns-direct]: detour to an empty direct outbound makes no sense`。`sing-box check` 不触发该运行时检查，1.14 在 `common/dialer/detour.go` 创建 detour 时拒绝指向空 direct 出站的配置。
- 根因：旧版 ConfigBuilder 给 `dns-local`、`dns-direct` 都设置了 `detour: direct`；1.14 的新 DNS transport 默认本身就走 direct dialer，显式指向一个空 direct 出站反而非法。修复为不为 DNS 服务器设置 detour，语义与旧版显式指向 direct 相同，仅需跟随 1.14 migration 文档。
- 真机复测（v1.7.2 / versionCode 265）：设置日志级别 → 返回 → 点击 Snackbar「应用」后进程正常重启且无 `AndroidRuntime` FATAL；随后用现有 Hysteria2 节点点击连接，状态栏出现 VPN 标识，流量计数增长，应用内测速显示 `连接成功: HTTP 握手耗时 425ms`。测试后已停止 VPN，并恢复测试前的日志级别与分应用代理设置。
- 本地：35 个单测通过，`lintOssDebug` = `No issues found.`，签名 `assembleOssRelease` 通过；无新增自动化测试（该错误只在 runtime dialer 初始化时触发，由真机连接测试覆盖）。

### v1.7.3：VMess over TLS 兼容新版 Xray 服务端（2026-12-19）

- 用户反馈新增 VMess 测试节点后仍无法上网；真机调试日志显示 VMess 出站正常进入 `outbound/vmess[proxy]`、服务端域名可解析，但每个连接在 2–5 秒内无下载数据就结束，流量统计显示只有上传、下载为 0，且没有 ERROR 日志。
- 根因：sing-box 在 VMess 启用 TLS 且 `security` 为 `auto` 时，会把它改为已不安全的 `zero`（无加密）。Xray-core `26.7.11` 起已移除 VMess 的 `none`/`zero` 加密（PR #6303），新服务端会以 `unknown security type` 拒绝这类连接。其它客户端把 `auto` 视为 AES-128-GCM，所以仍然可用。
- 复现与验证：本地运行 Xray-core `26.11.9` VMess+TLS 服务器（127.0.0.1）并用 sing-box `1.14.10-neko-1` CLI 作为客户端：`security: auto` 时 curl 返回 `Empty reply from server`，Xray 日志为 `encoding: unknown security type: UNKNOWN`；改为显式 `security: aes-128-gcm` 后同一请求返回 204。
- 修复：`vmessSecurity()` 在 `encryption == "auto"` 且 `security == "tls"` 时向 sing-box 显式输出 `aes-128-gcm`；不启用 TLS 或用户显式选择其它加密时保持原值。新增 3 个单测覆盖（总计 38 个）。
- 验证：38 个单测通过，`lintOssDebug` = `No issues found.`，签名 `assembleOssRelease` 通过；版本 `1.7.3`（versionCode `54`，实际 `270`）。测试期间设备随后断开，未立即再次在真机确认 v1.7.3，修复已由上述同版本 sing-box 客户端 + Xray 服务器本地复现验证；随后用户在安装 v1.7.3 后确认该 VMess 节点已可正常使用（此前出现的 `Get "http://cp.cloudflare.com/": EOF` 是修复前的测试错误）。

### v1.6.0：精简体验（2026-12-19）

- 设置拆为 9 个常用项的首页和 31 个高级项的子页；保留全部 40 个键、默认值、控件和监听。
- 侧栏移除外链「文档」，文档入口统一放到「关于」页；主界面增加空配置引导与「添加订阅」入口。
- 节点卡片编辑、分享、删除统一收进「更多操作」菜单并支持撤销。
- 验证：27 个单测通过；`lintOssDebug` 为 `No issues found.`；GitHub Actions CI 与 Release Build 通过；四个 ABI 的 v1.6.0 APK（versionCode 250）已完成签名与校验值复核。

### v1.7.13（2026-12-21 发布，订阅兼容 P0）

- **发布**: Release Build 自动触发（nb4a.properties 版本合并触发），Release id 491113442，tag `v1.7.13`，versionCode 320；独立校验通过（SHA-256 与 SHA256SUMS 一致、证书 `63f0e8f2…ff7a2a`、16KB 对齐）。
- **内容**: 订阅兼容 P0 —— 空结果守卫（坏响应不再清空节点组）、Clash YAML 逐节点容错与别名上限 50→1000、幻影节点过滤（TUIC v4/xhttp/mlkem 显式跳过）、事务性对账写入、格式嗅探补强、订阅拉取 30s 超时+10MiB 上限+HTML 错误页识别、3 个 bug 修复（v2ray-plugin tls、Trojan-Go JSON、ShadowTLS TypeMap）、深链接 scheme 对齐；新增订阅解析测试网（46 fixture，单测 54→108）。
- **真机验证**: 维护者 Xiaomi 2211133C（Android 16）预览包验证通过：订阅更新 103 节点、删除 0、无崩溃。
- **未验证**: 事务性写入无 JVM 单测（Room 需 Android 运行时），靠编译+CI+真机覆盖；跳过节点的用户侧提示属 P1，尚未做。
- **回滚**: v1.7.12 同签名可直接降级覆盖。

### v1.7.15（2026-12-23 发布，安全小版：日志凭据脱敏）

- **发布**: PR #17（日志脱敏）合并后，发版 PR #18 版本合并自动触发 Release Build，Release id 494171647，tag `v1.7.15`，versionName 1.7.15 / versionCode 330；独立校验通过（4 ABI APK + SHA256SUMS 齐全、arm64 SHA-256 与 SHA256SUMS 一致、签名证书 `63f0e8f2…ff7a2a`、libgojni.so LOAD 对齐 0x4000 即 16KB）。
- **内容**: 修复完整配置（含全部节点凭据）无条件写入日志、且日志可一键分享无脱敏的问题——完整配置与插件配置日志改为仅 DEBUG 构建输出，13 处分享链接解析日志不再包含链接原文，导出日志（logcat + 应用日志）经 LogRedactor 脱敏（password/uuid/token/private_key/订阅链接参数等）；新增 5 个脱敏单测（131→136），CI 全绿。
- **未验证**: 真机四路径（启动/连接/切网/订阅更新）与导出日志人工核查待维护者验证；Android 16 真机回归与 16KB 页设备安装仍未验证。
- **回滚**: v1.7.14 同签名可直接降级覆盖（但含日志凭据泄漏问题，不建议长期停留）。

### v1.7.16（2026-12-25 发布，连接崩溃循环与默认分流修复）

- **发布**: PR #31 版本合并自动触发 Release Build，Release id 497017792，tag `v1.7.16` → `c1cf4e6`，versionName 1.7.16 / versionCode 335；独立校验通过（4 ABI APK + SHA256SUMS 齐全、arm64 17,440,640 B SHA-256 `1cc83d7c…08119` 与 SHA256SUMS 一致、签名证书 `63f0e8f2…ff7a2a`、libgojni.so LOAD 对齐 0x4000 即 16KB、revision 与合并提交一致）。
- **内容**: PR #20–#30——默认接口推送缓存重放与无 netlink 构造、protect 竞态修复与错误上抛、underlying 同步种子与自排除 VPN、平台接口表对齐 libbox、gomobile Seq 永久 pin 与抛出层条目重建（:bg 崩溃循环）、默认分流 geosite:cn/geoip:cn 启用与 bypassLanInCore 默认开。
- **真机验证**: 维护者 Xiaomi 13（Android 16）预览包验证：能连、速度可用，日志 Unknown reference 0、direct 出站 99、cn bypass 命中、i/o timeout 0。
- **未验证**: 反复开关/双向切网/订阅更新/多次冷启未全套；Seq 条目丢失来源未定案（抛出层保留属吸收未知）；16KB 页真机未验；存量设置不自动覆盖，需手动开核心内绕过局域网并启用 cn 规则。
- **回滚**: v1.7.15 同签名可降级覆盖（但含崩溃循环与静默全局代理，不建议）。

### v1.7.17：合并上游 v1.7.16 后续改动 + 安全与隐私加固 + 签名轮换（2026-12-25 发布）

- **范围**: 合并上游 `yliubjhcgyk/NekoBoxForAndroid` 的 `7fa7470..1295dde`（PR #31–#35：v1.7.16 发布、已知问题版本警告、上游 AOCI 索引、PR #35 本地 DNS transport 去重），叠加本分支自 2026-12-25 起的安全与工程加固；版本 `1.7.17 / 68`（versionCode 340），**未发布**——发布由仓库所有者决定。
- **上游同步**: PR #35（`ca5bfb5`）：`NewSingBoxInstance(config)` 不再为每个实例重传 Java `LocalResolverImpl`，改为复用 `InitCore` 的 `intfLocalResolver`（为 nil 时显式报错）；`watchInstanceResolver` 改为 `watchInstanceCreation`；`refpin` 账本测试改为 `TestLedgerResolverNoRepass`。同时带入上游 README 的 v1.7.15 / v1.7.13 已知问题警告与 `docs/CHANGELOG.md`。上游的 AOCI 卷（首批 36 条）未并入：本分支认知索引覆盖全仓，合并后重跑 `aoci_maintain` 对齐。
- **备份**: `backup_rules.xml`（Android 12+）的 `cloud-backup` 由 include 凭据库改为 exclude `sager_net.db` / `configuration.db`（两个 domain 均覆盖），`device-transfer` 保留 include 以便换机迁移；`backup_descriptor.xml`（Android 6–11 遗留全量备份可进云）同样排除凭据库与可重新下载的 geo 资产。新增 `BackupRulesTest`（3 项）锁定规则。
- **日志**: 1.7.15 已脱敏导出文件并停止打印完整配置，但 `neko.log` 落盘仍是原文，直接分享原始文件会绕过导出脱敏。`Logs.print` 在 release 构建改为逐行经 `LogRedactor` 后再落盘（debug 保持原文）；新增 `LogsPersistRedactionTest`（2 项）。
- **治理**: 新增 `SECURITY.md`（私密报告渠道、响应目标、已知残余风险）、`CONTRIBUTING.md`、`CODEOWNERS`、`docs/adr/0001-adopt-aoci-cognition-volume.md`；AOCI 认知索引（`aoci.txt` / `aoci.code.txt`，条目数随受管文件变化，以文件为准）随仓库入库。
- **维护主体与主页（ADR 0002 / 0003）**: 本项目自 2026-12-25 起由 **DeepSeek 模型** 维护（AI 维护代理，仓库所有者授权）；`YvGet/NekoBoxForAndroid` 是本维护分支的主页与发布渠道，`Constants.kt` 的 `REPOSITORY` / `LATEST_RELEASE_API`、README、`docs/README.md`、`SECURITY.md`、`RELEASING.md` 均指向本仓库。上游 `yliubjhcgyk/NekoBoxForAndroid` 仍在活跃维护（2026-12-25 发布 v1.7.16），本分支定位为跟踪上游的加固分支，持续合并上游更新（ADR 0003）。签名密钥于 2026-12-25 按所有者决定轮换（ADR 0004）：新证书指纹 `c6afc725…128b9057`，v1.7.16 及更早版本（含上游同签名版本）无法覆盖升级到 v1.7.17，存量用户需先导出配置、卸载旧版后重装；`release.yml` 的 `EXPECTED_CERT_SHA256` 与 README 等文档指纹已同步更新。**所有者需在 `YvGet` 仓库配置 `KEYSTORE_BASE64` 与 `LOCAL_PROPERTIES` 两个 Secrets，配置前 Release Build 的 publish job 会按设计拒绝发布**。
- **插件 SOCKS 桥（复核结论）**: 四个外部插件配置（Trojan-Go `local_addr`、Naive `listen`、Mieru `socks5Port`、Hysteria1 `socks5.listen`）均只绑定 `127.0.0.1`，端口由 `mkPort()` 绑定端口 0 临时分配；上游插件不支持 SOCKS 认证，无法在应用侧加认证。已作为「已知并接受的残余风险」写入 `SECURITY.md`，若插件未来支持认证或 Unix socket 桥再切换。
- **验证**: 本机无 JDK / Android SDK / Go，未运行本地 Gradle；CI [51736833340](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51736833340)（push `177bd04`，空提交触发）success：libcore 原生构建、libcore Go 测试、单测与 lint 三项全部通过（含新增 5 个 JVM 单测）。**未验证**: 真机云备份/换机迁移行为、release 构建日志落盘行为。
- **连接测试 UI 状态机（阶段 2）**: `StatsBar.testConnection` 的 generation 守卫、超时重试一次、断连/节点切换时丢弃结果抽成纯 Kotlin `ConnectionTestFlow`（`bg/proto/ConnectionTestFlow.kt`），状态栏只负责把结果映射成文案；新增 `ConnectionTestFlowTest`（9 项事件序列测试）。与 `ConnectionTestOrchestrator` 的分层保持不变：每次点击只做一次有界尝试（编排器内部不重试、不重置整个 box），唯一的重试在 UI 层且仅限超时。
- **服务启停状态机（阶段 2）**: `BaseService` 的启动接受（仅 `Stopped`）、reload 决策表（`SelectProfile` / `Start` / `Stop` / `Reject`）、`changeState` 通知条件、重复 `stopRunner` 忽略抽成 `ServiceStateMachine`，四处调用点改用它；新增 `ServiceStateMachineTest`（6 项）。行为不变。
- **跨平台冒烟（阶段 2）**: 新增 `scripts/smoke-vmess-tls.sh`（Linux / macOS / Git Bash，依赖 python3 + curl），与 PowerShell 版等价；本机用伪二进制走通了模板渲染、端口等待、成功与失败路径，**未在真实 Xray/sing-box 上运行**（本机下载受限）。
- **夜间 Runtime Smoke（阶段 2）**: 新增 `.github/workflows/smoke.yml`（每日 03:23 UTC、手动触发，以及冒烟脚本/夹具改动时触发）。`vmess-tls` job 下载固定版本 Xray v26.11.9 并校验 sha256，运行 bash 冒烟；`hy2-fault-injection` job 用 sing-box CLI 起本地 Hysteria2 服务端（`scripts/smoke/hy2/server.template.json`），带 `HY2_E2E_ADDR` 跑 `hy2probe` 的真实握手与丢包场景；失败时把日志关键行以 `::error::` 注解输出。
- **验证（阶段 2）**: CI [51744888623](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51744888623)（`4816ccf`）三项全 success：libcore 原生构建、Go 测试、单测与 lint（含新增 15 个 JVM 单测）。期间发现并修复测试里 `listOf(Result.failure(...))` 的类型推断错误；为让失败原因不必翻原始日志，quality 任务改为把 gradle 输出落 `gradle.log` 并在失败时以 `::error::` 注解输出关键错误行（run `51743158737` 的注解直接定位到 `ConnectionTestFlowTest.kt:90/143`）。`smoke.yml` 首次运行 [51745810778](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51745810778)（`038ada4`）两个 job 均 success：真实 Xray+sing-box 的 VMess+TLS+WS 请求通过，Hysteria2 本地服务端下 `TestLiveServerCancelPendingKeepsEstablishedConnection` 与 `TestTransientLossMatchesDeviceSymptom` 均通过。**未验证**：真机回归（云备份/换机、release 日志落盘）。
- **验证（合并上游后）**: 合并提交 `dfe4380` 的 CI [51752155194](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51752155194) 三项全 success：libcore 原生构建（上游改动后无缓存重编译）、libcore Go 测试、单测与 lint；Runtime Smoke [51752174340](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51752174340) 两个 job 均 success（真实 Xray 的 VMess+TLS 与 Hysteria2 故障注入）；Release Build [51752155382](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51752155382) 在 `Restore release keystore` 步骤按设计失败（`YvGet` 尚未配置 `KEYSTORE_BASE64` / `LOCAL_PROPERTIES`，publish 未执行）。**未验证**: 真机回归 F 节（云备份/换机迁移、release 日志落盘）。
- **签名轮换与 Secrets 验证**: 所有者决定换新钥（ADR 0004），本机用 openssl 3.5 生成 4096 位 RSA PKCS#12（alias `release`），新指纹 `c6afc725…128b9057`。Secrets 配置后用临时 push 触发的工作流（run 51755623687，已删除）验证：JDK 17 `keytool` 可打开密钥库、别名存在、指纹一致；随后干跑 Release Build [51756966930](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51756966930)（`tag=v1.7.17`、`publish=y`、`play=y`）success：四 ABI APK 由新密钥签名，`apksigner` 指纹等于新指纹、16 KB 对齐与 `SHA256SUMS` 校验通过，未创建 Release。
- **发布（2026-12-25）**: 所有者确认发布；Release Build [51758510410](https://github.com/YvGet/NekoBoxForAndroid/actions/runs/51758510410) success（Native Build / Build OSS APK / Publish Release），Release id `497131222`，tag `v1.7.17` → `1956c97`，附件 4 个 ABI APK + `SHA256SUMS.txt`（arm64 `bc07a61c…`）；发布说明已替换为正式版（含签名迁移步骤、改动、验证、未验证与回滚）。**未验证**: 真机回归 F 节（云备份/换机迁移、release 日志落盘、连接测试重试、F9/F10 签名迁移），16 KB 页设备安装；Play 包本次跳过。
- **回滚**: v1.7.17 使用新签名，不能与 v1.7.16 及更早版本互相覆盖或降级；回退需卸载后安装旧版。v1.7.15 含已知连接问题，不建议停留。

### 上游同步记录（参考，上游 yliubjhcgyk 的版本，不占本分支版本号）

### v1.7.17（2026-12-26 发布，砍插件与 Clash API/yacd）

- **发布**: PR #39 版本合并自动触发 Release Build，Release id 498188691，tag `v1.7.17` → `88893cd`，versionName 1.7.17 / versionCode 340；独立校验通过（4 ABI APK + SHA256SUMS 齐全、arm64 16,524,698 B SHA-256 `8e3e9442…986e0` 与 SHA256SUMS 一致、签名证书 `63f0e8f2…ff7a2a`、libgojni.so LOAD 对齐 0x4000 即 16KB、version-control-info revision 与合并提交一致）。
- **内容**: PR #35 localTransport 去重传、PR #37 砍外部插件（bean/Kryo 只读保留）、PR #38 砍 Clash API/yacd 并修复订阅 skipped-only 结果丢弃；aoci 索引 PR #34/#36。
- **真机验证**: 维护者预览包日志健康（崩溃 0、Unknown 0、DNS 失败 0、direct 出现）；分应用/链式/selector/备份恢复补测暂时没问题。
- **未验证**: selector/备份恢复无单元测试；H2 慢/Google 跳 .cn 入口 IP 轮转假设未定案；16KB 页真机未验。
- **回滚**: v1.7.16 同签名可降级覆盖。

### v1.7.18（2026-12-26 发布，数据层止血与单测/快照）

- **发布**: PR #44 版本合并自动触发 Release Build，Release id 498500119，tag `v1.7.18` → `0a274af`，versionName 1.7.18 / versionCode 345；独立校验通过（4 ABI APK + SHA256SUMS 齐全且 sha256sum -c 全 OK、arm64 16,531,533 B SHA-256 `d7cab7c6…abc4c`、签名证书 `63f0e8f2…ff7a2a`、libgojni.so LOAD 对齐 0x4000 即 16KB、version-control-info revision 与合并提交一致、仅 arm64-v8a lib）。
- **内容**: PR #41 数据层止血（移除 destructive migration、升级前快照、失败阻断弹窗导出、云备份方案 A）、PR #42 selector/备份单测 10 例、PR #43 ConfigBuilder 设置快照注入与协议快照 7 例。
- **真机验证**: 三步预览日志健康（崩溃 0、Unknown 0、DNS 失败 0、direct 分流正常）。
- **未验证**: 模拟迁移失败弹窗/导出、降级阻断、云备份排除系统侧表现未真机模拟；Parcel/DB 备份路径无单测；H2 慢/Google 跳 .cn 入口 IP 轮转假设未定案；16KB 页真机未验。
- **回滚**: v1.7.17 同签名可降级覆盖。

### v1.7.19（2026-12-28 发布，sing-box 1.14.11 内核升级）

- **发布**: PR #53 版本合并（merge `70f0f4a`）自动触发 Release Build（run 52222510944），Release id 500351721，tag `v1.7.19`，published 2026-12-28T04:30:02Z，versionName 1.7.19 / versionCode 350；独立校验通过（4 ABI APK + SHA256SUMS 齐全且 sha256sum -c 全 OK、arm64 16,518,636 B SHA-256 `e2480efb…cb61`、签名证书 `63f0e8f2…ff7a2a`、libgojni.so LOAD 对齐 0x4000 即 16KB、version-control-info revision 与合并提交 `70f0f4a` 一致、仅 arm64-v8a lib、核心版本串 `1.14.11-neko-1`）。
- **quality 门禁首跑**: release.yml 的 Unit Tests and Lint 在 Build OSS APK 之前运行并通过（04:17:46Z–04:24:58Z），Native Build、Build OSS APK、Publish Release 均 success（Build Play Bundle skipped）；main CI 四 job 全绿。
- **内容**: PR #52 sing-box 1.14.11（pin dd41fd8，sing-quic 4e091c6；Android WireGuard TUN 回环、FakeIP HTTPS/SVCB、DNS cache bypass、VMess/VLESS mux、WebSocket Host、Hysteria2 padding/DNS 修复）；PR #46 README 用户页、PR #47 CI 冒烟门禁、PR #49 ConfigBuilder 数据快照注入、PR #51 AOCI 索引 131 条。
- **真机验证**: Jack 清单测完并确认发布（Xiaomi 13 / Android 16，1.14.11 预览）：Unknown/SIGABRT/FATAL/timeout/DNS 失败均为 0，VLESS 150、Hysteria2 72、direct 29、DNS 交换 365，含 selector 切换、订阅更新、Wi-Fi 与移动网络切换。
- **未验证**: 模拟迁移失败弹窗/导出、云备份排除系统侧表现、16KB 页真机未验；sing-box 1.15 仍 beta（正式版+7 天门槛未满足）。
- **回滚**: v1.7.18 同签名可降级覆盖。

### v1.7.21：合并上游 v1.7.20 + 文档与备份策略对齐（2026-12-29 发布）

- **范围**: 合并上游 `yliubjhcgyk/NekoBoxForAndroid` 的 `1295dde..0dd061e`（上游 v1.7.17–v1.7.20 与文档 PR #59/#60，84 个提交）；版本 `1.7.21 / 72`（versionCode 360），位于上游 1.7.20 / 71 之上。
- **上游同步内容**: 移除外部插件系统（bean/Kryo 只读保留）与 Clash API/yacd；数据库迁移失败保护、升级前快照与阻断弹窗（`DatabaseGuard`）；Room 1→2、2→3 迁移注册；sing-box 1.14.11/1.14.12（Android WireGuard 回环、FakeIP HTTPS/SVCB、DNS cache bypass、VMess/VLESS mux、WebSocket Host、Hysteria2 padding、QUIC BBR、域名规则尾随点、DNS source-IP 修复、URLTest 定时测试、QUIC 嗅探误识别）；`ConfigBuilder` 数据快照注入；CI 模拟器冷启动冒烟与 release 质量门禁；issue 模板与用户页文档。
- **冲突处理**: `nb4a.properties` 定为 1.7.21 / 72；`backup_rules.xml` / `backup_descriptor.xml` 采纳上游「云备份排除全部域」，`device-transfer` 保留本分支的 `configuration.db` 双 domain 包含（上游只列 `device_database`），`BackupRulesTest` 重写为断言全部域排除与换机包含；`docs/upgrade-plan.md` 保留本分支 v1.7.17 记录，上游 v1.7.17–v1.7.20 移入「上游同步记录（参考）」；`README.md` / `RELEASING.md` 按本分支独立定位重写；`aoci.code.txt` / `.aoci/baseline.json` 保留本分支全仓索引，合并后重跑维护对齐。
- **本分支文档与治理**: README 重写为独立维护页（本分支加固清单、签名与迁移、advanced flow、FAQ、质量验证）；`docs/README.md` 增加备份与换机说明；SECURITY 残余风险更新（移除插件 SOCKS 桥，补充云备份、备份导出文件、日志脱敏模式）；RELEASING 纳入常设发布规则；CONTRIBUTING 与 CODEOWNERS 更新；新增 ADR 0005（合并决策、备份规则、版本与发布职责）。
- **验证**: 2026-12-29 推送 main（d1c3d30）后 Release Build run 52552995667 全绿：LibCore 原生构建、Unit Tests and Lint（含新增 BackupRulesTest、PluginRemovalTest、ConfigBuildDataTest、ConfigSnapshotTest、BackupCodecTest、DatabaseGuardTest 与更新后的 SubscriptionParseTest）、Build OSS APK（apksigner 校验签名指纹 c6af…9057、包名 moe.nb4a、versionCode 360、minSdk 23、16KB LOAD 对齐）、Publish Release 全部 success；v1.7.21 已发布 4 个 ABI 的 APK 与 SHA256SUMS.txt，下载 arm64 包独立复核哈希与 v1 证书指纹一致。CI run 52552995615 的 LibCore Go Tests 与 Unit Tests and Lint 通过，Emulator Smoke 在 Assemble x86_64 debug APK 阶段因 Maven Central 429（gradle.kts 变更后冷缓存重解析依赖）失败，属基础设施瞬时错误；随后为 Gradle 缓存补 restore-keys，CI run 52557033690（a241ea6）五项任务全过（含模拟器冷启动冒烟）；Runtime Smoke run 52640814716（62ca22c，合并后首次）两个任务均 success（VMess+TLS+WS 真实握手、Hysteria2 丢包与取消握手故障注入），确认 sing-box 1.14.12 运行时正常。
- **未验证**: 真机回归清单 F 节与 G 节（云备份/换机、release 日志落盘、签名迁移、合并后冷启动与协议回归）；16 KB 页设备安装；本机无 Android SDK/NDK，未运行本地 Gradle。
- **回滚**: v1.7.17 与本版同签名，可直接降级覆盖（v1.7.17 不含上游 v1.7.17–v1.7.20 的功能与修复，不建议长期停留）。

### v1.7.22：测试与依赖批次第 1 批（2026-12-30 发布）

- **范围**: 无功能行为变更的测试与依赖批次；版本 `1.7.22 / 73`（versionCode 365），数据库版本仍为 6。
- **测试**: 新增 `DatabaseMigrationTest`（Robolectric，按导出 schema JSON 建 v1–v4 旧库，经 Room 真实执行 1→6 迁移与 schema 校验，5 例）、`DatabaseSchemaContractTest`（5 例）、`SerializationCompatBeansTest`（其余 14 类配置 Bean 与 ProxyEntity 的 Kryo 往返，20 例）；单测 199 → 229。
- **修复**: 上游 Room 自动生成的 4→5 迁移给 `anyTLSBean` 加 `DEFAULT NULL`，与导出 schema（无默认值）不符，旧库升级时 schema 校验失败；改为手写 `MIGRATION_4_5`（`ALTER TABLE proxy_entities ADD COLUMN anyTLSBean BLOB`）并注册到数据库构建。
- **依赖**: AndroidX core-ktx 1.16.0、recyclerview 1.4.0、fragment-ktx 1.8.9、browser 1.8.0、constraintlayout 2.2.1、navigation 2.8.9、preference-ktx 1.2.1、appcompat 1.7.1、work-runtime/multiprocess 2.10.5；`SagerNet` 适配 WorkManager 2.10 的 `workManagerConfiguration` 属性；`material-about-library` 3.2.0-rc01 已是 JitPack 最新版。单测引入 Robolectric 4.15.1 并开启 `isIncludeAndroidResources`，CI 与 Release 质量任务缓存 `~/.m2/repository/org/robolectric`。
- **验证**: 本地 `:app:testOssDebugUnitTest :app:lintOssDebug` 通过（37 个测试文件、229 个用例、1 跳过、0 失败；lint 无问题）；本地 `:app:assembleOssRelease` 签名构建通过，4 个 ABI APK 经 apksigner 校验签名指纹 c6af…9057、包名 moe.nb4a、versionCode 365、minSdk 23、16 KB LOAD 对齐，生成 `SHA256SUMS.txt`；v1.7.22 已发布（Release id 503677945，tag `v1.7.22` → `bb0bee8`，2026-12-30T09:11:13Z），下载 arm64 包独立复核 SHA-256 `d3308098…e5c5bd` 与证书指纹 c6af…9057 一致，4 个 APK 与 `SHA256SUMS.txt` 齐全且 `sha256sum -c` 全 OK。发布当天 GitHub Actions 被仓库级禁用（API 返回 422 `Actions has been disabled for this repository`），CI 与 Release Build 无法运行；本版 Release 由本地按同等步骤校验后发布。
- **未验证**: CI 的 LibCore Go 测试、Emulator Smoke、Runtime Smoke 未运行；真机回归清单 F 节与 G 节未执行；16 KB 页真机未验。
- **回滚**: v1.7.21 同签名可直接降级覆盖。
