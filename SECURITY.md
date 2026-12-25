# Security Policy / 安全策略

本仓库是 `yliubjhcgyk/NekoBoxForAndroid` 的维护分支（由 DeepSeek 模型维护），按 GPL-3.0 分发，按「现状」提供、不附带担保。

## Supported versions / 支持范围

只有 [GitHub Releases](https://github.com/YvGet/NekoBoxForAndroid/releases) 中带有效签名的最新正式版接受安全修复。旧版本请先升级到最新版再复现问题。

## Reporting a vulnerability / 漏洞报告

**请不要在公开 issue 中披露未修复的漏洞。**

请通过 GitHub 的私密渠道报告：

1. 打开仓库 **Security → Report a vulnerability**（GitHub Security Advisory），填写受影响版本、复现步骤、影响与（如适用）最小 PoC；
2. 不要附带真实节点地址、UUID、密码、订阅链接或签名材料；日志请先自行脱敏（应用内「日志 → 导出调试信息」已做自动脱敏，但仍请人工检查）；
3. 如无法使用 Advisory，可开一个**不含细节**的 issue，说明「有安全问题需要私密渠道」，由维护者建立私下联系。

### 响应目标（非法律承诺）

| 阶段 | 目标 |
| --- | --- |
| 确认收到 | 3 个工作日内 |
| 初步定级与影响面 | 7 个工作日内 |
| 高危修复 / 缓解 | 14 个工作日内发布补丁版；无法立即修复时给出缓解建议 |
| 公开披露 | 修复发布后与报告者协商时间，默认修复版发布 7 天后 |

## Scope / 范围

- `app/` 与 `libcore/` 的代码、配置生成、订阅解析、本地代理与 VPN 行为；
- `.github/workflows/` 与发布流程（签名、校验和、16 KB 对齐断言）；
- 发布产物的签名与完整性；
- 文档中给出的安全承诺（如本地代理认证、日志脱敏）。

不在范围：上游 `sing-box` / 插件自身的漏洞（请同时报告给上游）；用户自建节点或第三方订阅源的问题；设备已 root / 已被物理控制的场景。

## Known accepted risks / 已知并接受的残余风险

这些是当前版本**已知且尚未闭环**的风险，报告前请先确认是否已被本清单覆盖：

| 项 | 现状 | 缓解 | 后续 |
| --- | --- | --- | --- |
| **插件 SOCKS 桥** | 需要外部插件的协议（Trojan-Go / Naive / Mieru / Hysteria1）由插件进程在 `127.0.0.1:<临时端口>` 提供**无认证** SOCKS5 入站；同设备的其他应用若发现该端口，可在插件节点激活期间借道代理 | 仅绑定回环地址；端口每次启动随机分配（`mkPort()` 绑定端口 0）；进程只在选中插件节点时存活 | 上游插件不支持 SOCKS 认证；若插件未来支持认证或 Unix socket 桥，优先切换 |
| **明文流量** | `network_security_config.xml` 全局允许明文：代理协议本身可能是明文（HTTP/SOCKS/VMess 无 TLS），部分订阅为 `http://` | 本地混合入站默认要求用户名/密码认证（v1.7.11）；http 订阅由用户显式添加 | 订阅默认提示优先 https；评估按域名收紧 |
| **无遥测 / 无崩溃上报** | 设计上不收集、不上传任何数据 | 依赖用户主动导出已脱敏日志 | 仅提供可选的本地诊断包，不引入服务端 |
| **签名密钥托管** | 私钥仅存于 GitHub Actions Secrets 与离线备份，指纹见 [RELEASING.md](RELEASING.md)；本分支主页与发布渠道为 `YvGet/NekoBoxForAndroid`（上游 `yliubjhcgyk/NekoBoxForAndroid` 仍在维护） | 发布流水线强制 `apksigner` 指纹与 16 KB 对齐校验；2026-12-19 与 2026-12-25 两次轮换，旧证书均已退役（v1.7.17 起为新签名，存量用户需卸载重装）；新主页未配置两个 Secrets 前发布 job 拒绝运行 | 所有者在 `YvGet` 仓库配置 `KEYSTORE_BASE64` 与 `LOCAL_PROPERTIES`；妥善离线备份当前密钥；定期轮换演练；双人托管 |

## Verifying a release / 校验发布

1. 核对 `SHA256SUMS.txt` 与 APK 的 SHA-256；
2. 用 `apksigner verify --print-certs` 核对证书 SHA-256 指纹为 `C6:AF:C7:25:…:90:57`（v1.7.17 起；完整值见 [RELEASING.md](RELEASING.md)）；
3. 核对 `versionName` / `versionCode` 与发布说明一致；
4. 任何一步不符，请勿安装并立即报告。
