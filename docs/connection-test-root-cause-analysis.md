# 连接测试超时：为什么五个补丁没有收敛

日期：2026-12-20  
范围：NekoBox for Android v1.7.5–v1.7.9 的连接测试超时，以及产生这些补丁的排查方法。

> 实施更新（2026-12-20 晚）：已落地最小候选修复（见第六节）并完成两轮真机测试（第七、九节）。首轮 15 次 13 成 2 败；第二轮 47 次 43 成、3 条切换中断、1 条移动网络新握手超时。随后按约定由 AI 负责收尾，完成“失败后清理 pending + 一次可见重试”（第十节），并用本地真实 Hysteria2 服务端 + 可控 UDP 丢包复现了同型现象（第十一节）：**瞬时丢包足以解释该形状**。版本号未改、未发布。

> 发布更新（2026-12-21）：上述修复已随 **v1.7.10** 发布（tag `v1.7.10` → commit `00bb6d2`，versionName 1.7.10 / versionCode 305）。本文其余章节保留发布前的分析与验证记录；正式发布与复核结果见[升级计划](upgrade-plan.md) v1.7.10 记录。

## 结论先行

**目前不能把连接测试标为“已修复”。** v1.7.5–v1.7.9 没有消除连接停顿，只改变了它在什么情况下抛异常、等多久才恢复、恢复时破坏多少其它连接。最新一份 v1.7.9 日志里，3 次测试的 Binder 总耗时分别是 **6437 ms、806 ms、11365 ms**。第 1、3 次都先发生了 5 秒超时，再靠全局 reset 后的新连接成功；“界面最终没有报超时”不等于问题消失。

这次复核发现至少四层问题叠在一起：

1. **直接的回归机制**：v1.7.0 带入的 sing-quic 0.7.2 把 Hysteria2 拨号改成了“共享的一次进行中握手”。请求自己的 5 秒 context 到期只让该请求停止等待，**不会取消共享握手**。一个卡住的握手会被后续请求反复加入；v1.7.7 的“不 reset 重试”因此必然再次超时。
2. **超时不是一层，而是多层且互相矛盾**：外层 context 是 5 秒、要覆盖两次 HTTP 请求；`boxapi.CreateProxyHttpClient` 里还硬编码了 3 秒 `ResponseHeaderTimeout` / `TLSHandshakeTimeout`；Hysteria2 自己还有 15 秒握手超时。v1.7.5 只改了最外层，后来日志里的 `timeout awaiting response headers` 就可能是内层 3 秒超时。
3. **冷路径确实可能超过 5 秒**：v1.7.5 的 VMess 日志有代理域名的一次 DoH 解析耗时 5.34 秒；v1.7.9 的 Hysteria2 每次新建实例后，首个握手也常超过 5 秒。超时既可能是测量问题，也可能是真的连不上。现有证据不足以把后者归因于节点、运营商或 ChromeParrot。
4. **修法本身有副作用**：恢复手段是 `trafficManager.CloseAllConnections()` + `Network().ResetNetwork()`，会拆掉整个实例的全部连接。最新日志里，连接测试的 reset 把 Google Play Services 正在使用的连接以 `network changed` 杀掉了。测试从“观察者”变成了“破坏者”，又产生了 stale box、误杀新节点、stateless reset 等下一层问题。

更深一层，**连续五个版本不收敛的原因在方法**：每个版本都由一份新日志里的单个现象触发，改一个重试顺序或阈值就发版；没有可重复的复现、没有对照组、没有成功耗时的统计，甚至把“最坏 15 秒后仍会超时”“没有真机复测”写进了正式版发布说明。单测只验证“按什么顺序调用 reset”，不能证明网络会恢复。这正说明需要停止补丁循环，而不是发第 6 个补丁。

---

## 一、v1.7.9 最新日志实际发生了什么

证据：用户导出的 v1.7.9（300）日志，导出时间 2026-12-20 09:47:00 UTC，Xiaomi 13 / Android 16。以下时间来自 Binder 计时、应用 Warning 与核心日志的相对耗时，不使用节点地址或凭据。

| 测试 | Binder 总耗时 | 内部发生的事 | 最终结果 |
| --- | ---: | --- | --- |
| 第 1 次，实例刚启动 | 6437 ms | 约 5 秒后 `context deadline exceeded` → log 1/2 → reset；reset 后第二次拨号约 1.4 秒返回 | 成功，无最终错误日志 |
| 第 2 次，紧接第 1 次 | 806 ms | 没有超时和 reset，复用已建立的会话 | 成功 |
| 第 3 次，切回 Hysteria2 节点后 | 11365 ms | 5 秒超时 → reset → 再 5 秒超时 → reset → 第三次约 1.4 秒返回 | 成功，无最终错误日志 |

具体日志证据：

- 第 1 次：核心 `[0000]` 时 Google Play Services 的 `mtalk.google.com:5228` 先发起 Hysteria2 连接；`[0003]` 测试发起 `cp.cloudflare.com:80`，两者等待同一个 Hysteria2 客户端。09:46:19 出现 `connection test failed (... context deadline exceeded), reset outbound connections and retry (1/2)` 和 `Reset system connections done`；随后旧的 mtalk 连接报 `network changed`（存续 7.86 秒）。Binder 在 09:46:20.672 以 6437 ms 返回。之后没有 2/2 的警告，因此是第二次尝试成功。
- 第 2 次：Binder 以 806 ms 返回，期间没有任何超时或 reset 日志。
- 第 3 次：新实例 `[0000]` 同样先由 mtalk 发起握手，`[0004]` 测试加入。09:46:45 出现 1/2、reset；09:46:50 出现 2/2、reset；随后 `[0014]` 又有新的 `outbound connection to cp.cloudflare.com:80`。Binder 最终于 09:46:52.136 返回，总计 11365 ms。mtalk 旧连接被 reset 拆除时报 `use of closed network connection`（9.8 秒）。

判断“最终成功”的依据：`StatsBar.testConnection()` 只在 `catch` 中写 `Logs.w(e.toString())`；成功路径不写日志。这份日志中没有任何 `StatsBar` 错误，却有三次 Binder 返回，因此三次都成功返回（第 2 次直接成功，第 1、3 次经重试）。这也暴露了另一个观测缺口：**成功没有日志，更没有总耗时和重试次数日志**。

这说明：

- 问题不是“3 秒太短”。5 秒之后首个尝试仍超时。
- 问题也不是“重置一次就能恢复”。第 3 次在第一次 reset 后仍然又耗了完整的 5 秒，第二次 reset 后才成功。
- 问题仍然存在于每一次新建 Hysteria2 实例后的冷启动。第 2 次 806 ms 只证明“会话已经建立后很快”，不能证明冷启动路径已修好。
- 把最多三次尝试都包在同一个 Binder 调用里，使界面只看到“最终成功”，但用户实际等 6.4–11.4 秒，并在此期间失去正常代理连接。**这是把失败改成等待，不是消除失败。**

---

## 二、技术根因链

### 2.1 共享 pending 握手与调用方超时的所有权错位

这是本次复核发现的最强技术线索。

版本对照：

- v1.7.0 升级前的 `github.com/sagernet/sing-quic v0.5.2`：`Client.offer(ctx)` 持有 `connAccess` 锁并调用 `offerNew(ctx)`；握手认证使用调用方传入的 `ctx`（再包一层 15 秒超时）。发起握手的调用方 context 到期时，本次 offer 会随 RoundTrip 返回错误而结束，之后的调用方重新开始一次 offer。
- v1.7.0 起 `libcore/go.mod` 使用 `sing-quic v0.7.2-...` 和 `quic-go v0.61.0-sing-box-mod.16`。`hysteria2/client.go` 的 `offer(ctx)` 现在会创建 `c.pending` 并以**客户端生命周期 context** `c.ctx` 运行 `completeOffer`；调用方的 `ctx` 只参与第 184–189、210–214 行的 `select`，到期就返回 `ctx.Err()`，**不会取消 pending 握手，也不会释放它**。等待者可以各自被 context 唤醒，但共享的 pending 只有 `CloseWithError()`（会置 discarded 并取消 pending）或握手自身结束才会结束。

这不是只靠读代码得来的猜测。[hy2probe/probe_test.go](../libcore/internal/hy2probe/probe_test.go) 用本地一个永不回包的 UDP socket 构造了确定性实验（不需要真机、真实节点或凭据）：第一次调用用 250 ms context 超时、打开 1 个 UDP socket；第二次调用同样超时，但**没有打开新 socket**——它加入了第一次留下的 pending；在显式 `CloseWithError()` / `CancelPending()` 之后，下一次调用才立即新建第 2 个 socket（不再需要等后台异步清 pending）。第一个测试固定共享 pending 的事实，第二个测试固定修复后的“只取消 pending”契约。运行方式见 [README](../libcore/internal/hy2probe/README.md)。

这不是说 sing-quic 的新语义本身一定是错的——避免某个前台请求超时就把后台仍在进行的共享 QUIC 握手拆掉，有其设计理由。问题在于本应用的连接测试和恢复逻辑仍按“调用方超时 = 本次握手结束”的旧语义设计：

1. 打开 VPN 或切换节点会新建整个 box。Android 上的 GMS 几乎立刻向 `mtalk.google.com:5228` 发起连接，于是它先创建了一个 Hysteria2 pending offer（最新日志的 `[0000]`）。
2. 用户点连接测试，测试通过 `boxapi.CreateProxyHttpClient(box)` 走**同一个生产 outbound 的同一个 Hysteria2 Client**，调用 `offer` 时看到 pending，就加入等待（最新日志的 `[0003]`）。
3. 5 秒后测试的 HTTP context 到期，测试得到 `context deadline exceeded`；但共享握手还在。后续“不 reset 直接 retry”的请求会再次加入同一个 pending，再次等满 5 秒——v1.7.7 的重试顺序从机制上就不会有效。
4. `Libcore.resetAllConnections(true)` 最终走到 `Network().ResetNetwork()`，对 Hysteria2 调 `InterfaceUpdated()` → `client.CloseWithError("network changed")`，这才把 pending 标成 discarded 并开新的 UDP socket。新握手约 1.4 秒成功。v1.7.8 把这套动作变成每次超时后的自动流程，所以日志里看起来“reset 能修好”。

**reset 之后成功，只证明旧的 pending/旧会话被放弃后能建立新连接；不证明 reset 是最小修复，更不证明握手慢是 reset 治好的。** 第 3 次需要两次 reset 才成功，就是反例：至少有一次 reset 后新握手仍在 5 秒内没完成。可能还有源端口、路由、服务端或线路的瞬时因素。

另一个直接后果：连接测试和真实流量共享同一个 Hysteria2 Client 的 pending。一个测试超时留下的坏 pending 会挡住之后的 GMS/浏览器流量；反之任何后台连接发起的慢握手也会挡住测试。**这不是连接测试 URL 的问题，更不是 `UrlTest.TIMEOUT_MS` 一个常量的问题。**

### 2.2 “5 秒统一超时”并没有真的统一

相关代码：

- [UrlTest.kt](../app/src/main/java/io/nekohasekai/sagernet/bg/proto/UrlTest.kt) 的 `TIMEOUT_MS = 5000`，被 [BaseService.kt](../app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt) 的 `urlTest()` 传给 `Libcore.urlTest`。
- `libneko/speedtest/speedtest.go` 的 `UrlTest()` 创建一个**只创建一次**的 5 秒 `context.WithTimeout`，然后循环 `times = 2` 对同一 URL 做两次 GET。**两次请求共享这 5 秒**，不是各 5 秒。
- `boxapi.CreateProxyHttpClient()` 创建的 `http.Transport` 上固定了 `TLSHandshakeTimeout: 3s` 和 `ResponseHeaderTimeout: 3s`。v1.7.5 只改 `UrlTest.TIMEOUT_MS`，没有改这两个内层超时。
- Hysteria2 的认证还有自己的握手超时：TLS 默认 `C.TCPTimeout = 15s`，`authenticateAndWrap` 用该值包 `authCtx`；QUIC 层也有自己的 idle timeout。

所以实际预算至少是：

```text
外层 5s（含两次 HTTP GET）
  ├─ TCP/TUN 入站握手 / 代理拨号：可能等共享 Hysteria2 pending，外层 5s 只停止等待
  │    └─ Hysteria2 自己的认证/QUIC 超时最长可到 15s/30s，不随外层 5s 取消
  └─ HTTP 响应头：内层固定 3s（ResponseHeaderTimeout）
```

项目记录中 v1.7.7 的日志出现过 `timeout awaiting response headers`；这个错误文案正是 `ResponseHeaderTimeout` 到期时 net/http 返回的，不是 Hysteria2 握手失败。把它并入“握手需要更久”的叙事，会掩盖真正耗时的阶段。

另外，`speedtest.UrlTest` 返回的是最后一次请求 `time_end - hsk_end`，即发送完请求头到首字节的区间，不是从点击到结束的总耗时。因此即使内部已经花了 11 秒、发生两次超时和两次 reset，界面仍可能显示一个很小的“握手耗时”。**成功指标从根上就不能代表用户等待时间。**

### 2.3 冷路径本身确实可能超过 5 秒

不能把所有超时都归给客户端 bug；日志里有真实的慢阶段：

- v1.7.5（1.7.5 / 280）一份日志的 03:24:56 UTC 段，切到 VMess 域名节点后，`dns: lookup domain gearclaw.top` 从实例启动时开始；到 `[0005]` 才返回，日志标明 `dns: exchanged gearclaw.top NOERROR ... 5.34s`。Binder 本次测试是 5003 ms，在 DNS 返回后约 1.3 秒就以超时结束。也就是说，冷 DNS 已经吃掉了 5 秒预算的大部分，随后 TLS/WebSocket 来不及完成。之后 DNS 缓存热了，测试就能在 837 ms 内完成。这类超时是“5 秒端到端预算包含冷 DNS”造成的，不是 Hysteria2 pending 造成的；只改重试顺序对域名节点没有帮助。
- 最新 v1.7.9 日志的 Hysteria2 服务器是 IP（不走本地 DNS），但每次新建实例后的第一次握手仍超过 5 秒，reset 后新 socket 约 1.4 秒成功。这可能是 Wi-Fi/运营商丢包、NAT、服务端处理、ChromeParrot 指纹或抖动。现有应用日志没有记录 UDP socket、发送/确认包、握手阶段或服务端日志，**无法判定第一跳是哪一个**。
- 已有唯一一次 ChromeParrot 对照是在 PC 上对同一节点各做 6 次（开启/关闭 `disable_chrome_parrot`），全部 HTTP 204，耗时约 0.75–2.29 秒。它只能说明 PC 路径没有必现差异，不能排除手机网络或 Android 特有实现的问题；不能据此认定 ChromeParrot 有罪或无罪。
- “received a stateless reset” 是 QUIC 对端/路径状态丢失的信号，可以来自对端重启、连接空闲过久、路径变化或伪造包。把它直接归为“需要多 reset 一次”的同类超时，证据同样不足。

因此根因判断应写成：**冷路径存在超过 5 秒的真实停顿；sing-quic 的 pending 共享语义把一次停顿放大为后续所有请求共同等待；外层超时/全局 reset 又在错误层处理它。** 至于最初那一次停顿的来源，仍需要用 4.3 节的实验定位；在此之前不应再宣称某个节点、某个协议参数或“休眠唤醒”是全部根因。

### 2.4 全局 reset 作为恢复手段的代价和新问题

`libcore/box.go` 的 `ResetAllConnections(system=true)` 做两件事：

1. `instance.trafficManager.CloseAllConnections()`：关闭全部被跟踪的用户连接；
2. `networkManager.ResetNetwork(context.Background())`：对所有 endpoint/inbound/outbound 调 `InterfaceUpdated`。Hysteria2 的处理是 `client.CloseWithError("network changed")`，同时清掉 active conn 和 pending offer。

这解释了为什么 reset 能解除卡住的 pending，也解释了它为什么危险：

- 最新日志第 1 次测试 reset 时，mtalk 连接报 `network changed`（已持续 7.86 秒）；第 3 次 reset 时，mtalk 报 `use of closed network connection`（9.8 秒）。**一次诊断动作直接杀死了非测试连接。**
- v1.7.9 的 stale-box 守卫 `isCurrent = { data?.proxy?.box === box }` 只检查 reset 前的瞬间。检查与 `resetAllConnections(true)` 不同步、不是原子操作；如果恰在两者之间切节点，`Libcore.resetAllConnections` 仍然读取全局 `mainInstance`（新 box）并 reset 新节点。它只是缩小了竞态窗口，没有建立 box 级别的所有权。
- 重试顺序里的 `isRetryable` 依赖错误字符串（`timeout` / `deadline` / `stateless reset`），而日志、UI 和 Go 错误可能是不同语言或包装层；这种匹配不是状态机。
- 全局 reset 也把“测一次网速/连通性”变成了“断掉全部连接再重建”。如果实际用户正在看视频或收消息，这会让一次原本只是“慢”的连接变成可感知的断线。

### 2.5 其它已看到但证据不足以称为根因的事项

- 每次启动都出现 `ERROR[0000] network: missing default interface`。libcore 的 [platform_box.go](../libcore/platform_box.go) 里 `CreateDefaultInterfaceMonitor()` 返回的是 stub，默认接口永远是 nil；sing-box 1.14 的 `route/network.go` 遇到 nil 会 `NetworkPause()`。当前用 `BoxInstance.Start()` 返回后的 `NetworkWake()` 补丁恢复暂停状态。这个补丁与 `dialer.DoNotSelectInterface = true` 组合，意味着自动选路基本被放弃，出站依赖 Android `VpnService.protect(fd)`。它可能是网络切换/多网络下更脆弱的结构性原因，但目前日志没有证明它导致本回归。
- `Libcore.ResetAllConnections` 由桌面/熄屏、网络变化和用户手动 reset 多处调用；新版 v1.7.6 又让同接口换 Network 也 reset。它们会放大断连，但不是“为什么冷启动第一次握手慢”的答案。
- 早期记录把 `endpoint not connected` 当成“当时用户其它 App 也上不了网”的独立证据。这个错误文本来自 gVisor 的 TCP 端点（`ErrNotConnected`），表示 TUN 端一个已接受连接被关闭，并不等于代理协议返回“节点不可达”；同一秒的 logcat 里也有用户点击、返回、切换或停止 VPN 的操作。它不能单独作为上游网络故障的证据。对 `docs/upgrade-plan.md` 中 v1.7.5 的相应推断应降级为“未证实”。

---

## 三、为什么五个版本没有收敛

### 3.1 事实时间线

| 版本 | 当次判断 | 实际改动 | 下一份日志说明什么 |
| --- | --- | --- | --- |
| v1.7.5 | 3 秒太短、休眠唤醒后握手慢 | 外层 `UrlTest.TIMEOUT_MS` 3s→5s；失败后恢复状态栏 | 03:15、03:19 仍有 5 秒超时；还出现 DNS 5.34 秒、VMess 超时。内层 3 秒 ResponseHeaderTimeout 未改 |
| v1.7.6 | 超时后不 reset 会卡住；同接口换 Network 也需 reset | 超时 reset+重试一次；增加 network change reset；状态 generation | 后续日志有 10015 ms 仍失败；切换过程中 old box reset 新节点 |
| v1.7.7 | 应先复用进行中的握手，不该立刻 reset | 超时先不 reset 重试；仍失败才 reset | 后续日志无 reset 重试同样超时（`timeout awaiting response headers`），最后仍由 reset 后成功；与上一版结论相反 |
| v1.7.8 | 无 reset 重试无效，应立即 reset，最多 3 次新连接 | 每次超时立即 reset，最多 3 次、15 秒上限 | 项目记录 11457 ms 后“成功”，并把它当作修复结果；随后 1.7.9 日志仍有 5 秒超时，只是被吞掉后第 2/3 次成功 |
| v1.7.9 | stale box 误 reset 新节点；stateless reset 不重试 | 重试前加 isCurrent 检查；扩展错误字符串 | 最新日志：6437 / 806 / 11365 ms；两次冷启动首次均超时并 reset，mtalk 被杀；没有真机复测 |

这五个版本在约 7 小时内发布。它们的共同点是：**每次只改可观测症状附近的一层（阈值、重试次数、重试顺序、reset 时机），没有一次去验证“pending 握手到底归谁所有、被谁取消、卡在哪一阶段”。**

### 3.2 方法上的五个具体问题

1. **成功标准被版本悄悄改写。** 用户说“超时”，本意是“点击连接测试要等很久/失败”。v1.7.5 用 5 秒，v1.7.6 允许 2 次，v1.7.7 允许 3 次，v1.7.8 允许 3×5 秒。最后把“第 3 次成功了，界面没报错”计为通过。标准和现象不是同一个东西；这必然会得到“发布了 5 次、用户仍说没解决”。

2. **没有基线、分母和对照。** 只有出问题时的日志，没有总测试次数、成功率、耗时分布，也没有“同样操作在 PC/另一个网络/另一个节点上会怎样”的对照。无法回答“这是回归还是偶发”“变好了还是变差了”“是节点线路还是客户端”。例如 PC 上 6 次 ChromeParrot 开关测试全成功，既不能洗清也不能坐实手机上的怀疑。

3. **把相关当因果。** “reset 后成功了”就被写成“reset 后新连接才通，证明 reset 是恢复原因”。但同一次成功也发生在时间流逝、新 UDP socket、新握手、服务端状态变化之后。v1.7.7 的“无 reset 重试无效”和 v1.7.8 的“reset 立即成功”都来自同类日志，却支持了相反的重试策略；没有随机化、对照组或预先写下的预测来区分它们。

4. **验证与故障不在同一层。** 60 个单测全过，测的是 `ConnectionTestRetry` 在给定 fake attempt/reset 回调时调用几次；它无法发现真实 Hysteria2 的 pending 永远不会结束、DNS 会耗 5 秒、reset 会关掉 mtalk。lint、签名、APK SHA 校验、CI 全绿都是发布完整性，不是用户连通性。v1.7.9 发布说明自己写了“没有真机复测”“最坏 15 秒后仍会超时”。这些绿勾不能支持“根因已修复”的标题。

5. **补丁本身扩大了系统面。** 每加一个重试/reset，就新增一个并发状态（旧 box 指向新 box、generation 竞态、stateless reset、网络变化 reset）。结果一部分日志中的新异常其实是被 recovery 引入的。治疗的副作用被当成新的病，继续加补丁。这正是“多个版本迭代仍未解决本身就是问题”的含义。

---

## 四、先停止补丁循环，再做能证伪的实验

### 4.1 立即行动（不再发试探性补丁）

- 把 v1.7.5–v1.7.9 定性为**未验证的缓解**，不是已经修复。v1.7.9 的“失败后最多三次新连接”不应再作为最终方案。
- **暂停 v1.7.10 工具链/依赖升级和任何连接测试阈值、重试、reset 改动**，直到下面验收门槛满足。一次只验证一个机制，不开第 6 个“顺手修一下”的补丁。
- v1.7.9 的正式 Release 已发布，不撤回历史；但文档中“根因”措辞应加复核注记，指向本报告。除非有证据，不再让用户用“安装下一版”代替复现。

### 4.2 先测量，再改代码

不改行为前先加只读观测，至少每个测试记录一行结构化日志（含 `test_id`）：

- 用户点击到 Binder 返回的总耗时；最终结果；是否经过重试与被吞掉的重试次数。
- 每阶段耗时：获取 TUN 会话 → 本地 DNS / DoH（域名节点）→ `offer` 是否复用 pending 以及 pending 的年龄 → UDP socket 创建 → QUIC 握手 → Hysteria2 认证 → 请求头发送 → 首字节 → 第二次请求。
- 当次 `box`/generation、出站协议与 tag、目标是否是域名、网络接口与网络回调事件、是否发生 reset、reset 杀掉了多少其它连接。
- **成功路径也必须记日志**。当前只有失败进 `catch` 记日志，导致“成功耗时 11 秒”在日志中完全不可见。
- 采集同一时刻的服务端日志或包捕获（至少 UDP 源端口、重传、ACK、stateless reset），以及直接网络基准（同一手机的直连 DoH 延迟、其它 TCP 连接）。否则只能继续猜。

### 4.3 最低限度的对照实验（每个都要能推翻当前假设）

| 编号 | 做法 | 用来判定什么 |
| --- | --- | --- |
| E1 共享 pending | 冷启动一个 Hysteria2 box：一组立即点测试；另一组先等几分钟或临时排除会先连 mtalk 的 GMS，再点测试；记录 pending 的创建者与年龄 | 若“等一会儿/不让 GMS 先发起”使测试立刻成功，则首次慢的是共享握手；若测试自己发起也必超 5 秒，则另有路径问题 |
| E2 reset 因果 | 首次 5 秒超时后，随机分两组：A 立即 reset，B 不 reset 只等待/观察原 pending 到自然结束；同时记录原 pending 是否后来成功 | 若 B 等待一段可接受时间后原握手也成功，则 reset 不是恢复原因；若只有 reset + 新 socket 能成功，则问题在旧 socket/旧会话，需要定位源端口/路由而不是再加 reset 次数 |
| E3 域名 DNS | 对 VMess/VLESS 域名节点，A 正常冷启动；B 先预热/缓存 DNS 或测试 IP 节点；记录 5.34 秒是否复现 | 若预热后测试从 5003 ms 降到 <1 秒，该项根因是冷 DNS 预算，不应算到 Hysteria2 pending 上 |
| E4 手机上的 ChromeParrot | 同一部手机、同一网络、同一时段，用测试构建交替开启/关闭 `disable_chrome_parrot`，每次冷启动重复足够多次 | 才能判断指纹相关；PC 的 6+6 全成功只能作为阴性对照 |
| E5 网络/服务端 | 同一节点换 Wi-Fi/蜂窝；同时抓手机直连和经代理的请求、服务端日志/丢包；观察是否只有一个源端口或一个实例卡住 | 区分“客户端等待 bug”与“路径/NAT/服务端丢包”；在此之前不写“节点问题”或“客户端根因”定论 |

每个实验先写预测与判定规则，再做。单次日志只作为线索，不作为结论。

### 4.4 实验确认后，修复应落在哪一层

在 E1–E5 出结果前不下最终结论；但可以明确不能再做的是“在外层再加一次重试/reset”。若结果与当前证据一致，候选最小改动是：

1. **Hysteria2 握手的归属**：在 sing-quic 的客户端里区分“共享后台握手”与“用户显式发起的连接测试”；超时后要么能被测试显式取消该 pending，要么测试不能加入一个已被前一个请求遗留的 pending。重连时只关闭/重建 Hysteria2 这个 outbound 的握手和连接，不调用全局 `trafficManager.CloseAllConnections()` / `Network().ResetNetwork()`。
2. **连接测试本身**：把 DNS、代理握手、HTTP 首字节拆成可显示的阶段；使用一次清晰的总预算；不要用 3 秒内层 `ResponseHeaderTimeout` 偷偷截断 5 秒外层；两次 HTTP GET 不以“外层只有一次 5 秒”共享预算。失败显示真实卡在哪一步，不再用一个“超时”吞掉全部信息。
3. **禁止把全局 reset 作为自动重试**：它应只是用户明确选择的“重置全部连接”动作，并需显式提示会断开所有现有连接。stale-box 守卫要从“检查后再 reset”改成 reset 操作本身以目标 box 为参数并在其锁内确认。
4. **如果 E5 显示是外部路径的真实停顿**：正确修复可能是如实显示“线路握手超时/正在重连”，或提示换节点，而不是用代码把 5 秒变成 15 秒再宣布成功。若某参数（如 ChromeParrot）只在手机路径触发，再针对它做协议级修复并保留开关。

### 4.5 下一次发版前的验收门槛（建议）

- 先在测试构建里稳定复现一个**修复前必失败、修复后必通过**的回归用例：模拟一个卡住的 Hysteria2 pending，使第二次请求在没有 reset 时仍只能等同一个 pending；再证明修复只取消/重建该 pending，测试成功且不关闭无关连接。
- 真机（至少一台 Android 16、一台 Android 10，以及 Wi-Fi/蜂窝各一种）做冷启动/节点切换连续 ≥20 次的基线；记录 P50/P95 总耗时、超时次数、内部重试次数和“真正失败但最终报成功”的次数。建议先与用户约定可接受阈值（例如已连接状态下点击到结果 P95 ≤ 2 秒，且不允许把经过内部超时重试的调用记成“正常成功”）；阈值未定前不设时间承诺。
- 验收必须同时检查真实流量：同一时刻访问普通网页/其它 App 是否成功；不能只看 `cp.cloudflare.com` 的测试返回。
- 验收必须确认连接测试不增加其它连接的中断（reset 次数为 0，或只有用户主动点的那项连接受影响）。
- 发布说明只写已验证的事实；单测、lint、签名通过不再和“网络问题已修复”混写。未完成上述门槛，不发“修复版”。

---

## 五、给文档读者的最短版

- v1.7.9 仍需要 5 秒超时 + reset + 再试；第 3 次甚至要两次 reset，总 11.4 秒。界面没报错是因为重试成功，不是问题不存在。
- 根因不是单一的超时阈值：sing-quic 0.7.2 的共享 pending 握手不随 5 秒请求超时取消，旧请求卡住后，新请求和测试都只能排在它后面；reset 只是强行毁掉这个 pending 和所有连接。
- 5 秒外层、3 秒 `ResponseHeaderTimeout`、Hysteria2 15 秒握手超时互相打架；冷 DNS 实测 5.34 秒。超时值该由阶段耗时决定，而不是全局再加几秒。
- 五个版本不收敛不是巧合：单条日志驱动、没有对照和复现、把“重试后成功”改定义成修复、把仅能证明调用顺序的单测当成网络验证。继续按同样方式发 v1.7.10 或第六个连接测试补丁，只会重演。
- 下一步是暂停、加观测、做 E1–E5 的对照实验；先证明是哪一层卡住，再在握手归属/单 outbound reset/测试分阶段做最小修复。

---

## 六、已实施的候选修复（2026-12-20 晚）

复核后已经落了一个**只改握手生命周期、超时归属和自动恢复，不增加重试次数**的候选。没有改版本号，没有发布会，没有推送远端。没有真机的情况下又完成了两项不依赖设备的修复：请求上下文成为唯一超时来源，以及连接测试真正只发一次 HTTP 请求。

### 6.1 改动

- **sing-quic（本地可审计 patch）**：[sing-quic-0.7.2-neko.patch](../buildScript/lib/core/sing-quic-0.7.2-neko.patch) 在 `hysteria2.Client` 上新增 `CancelPending(err)`：在 `connAccess` 锁内把 `c.pending` 从 client 上摘除、标 discarded/cause，再取消它的 context；**不碰 `c.conn` 或已经建立的流**。下一次拨号立即创建新的 offer。同时 `CloseWithError` 也会同步摘除 pending，避免 reset 后立即重拨时又加入一个已经作废的 pending。
- **sing-box patch**：Hysteria2 `Outbound` 增加 `CancelPendingHandshake(err)`，把上面这个能力暴露给 libcore。[sing-box-1.14.10-neko.patch](../buildScript/lib/core/sing-box-1.14.10-neko.patch) 已重新生成并验证能干净应用到 `v1.14.10` 基线。
- **移除内层 3 秒截断**：同一个 sing-box patch 中，`boxapi.CreateProxyHttpClient` 不再硬编码 `TLSHandshakeTimeout: 3s` / `ResponseHeaderTimeout: 3s`。现在传给 HTTP client 的 request context 是唯一超时来源，不再出现外层还剩余 5 秒、内层 3 秒先报 `timeout awaiting response headers` 的情况。
- **构建获取来源可复现**：[get_source_env.sh](../buildScript/lib/core/get_source_env.sh) 锁定 sing-quic commit `a512d100...`；[get_source.sh](../buildScript/lib/core/get_source.sh) 像 sing-box 一样检出并应用 patch；[libcore/go.mod](../libcore/go.mod) 用 `replace github.com/sagernet/sing-quic => ../../sing-quic`。不再修改 Go module cache。
- **libcore**：[box.go](../libcore/box.go) 新增 `CancelPendingHandshake(box)`。它从 `box.Outbound().Default()` 开始，如果遇到 selector/URLTest 就沿 `Selected("tcp")` 下钻，只调用选中 Hysteria2 出站的 `CancelPendingHandshake`；**不读全局 `mainInstance`，不调用 `trafficManager.CloseAllConnections()`，也不调用 `Network().ResetNetwork()`**。非 Hysteria2 出站返回 false，无副作用。
- **单请求模式**：`libcore` 新增 `UrlTestOnce(box, link, timeout)`，调用 `speedtest.UrlTest` 的单次请求模式（`UrlTestStandard_FisrtHandshake`）；它的返回值是从发起请求到首字节的总耗时。节点列表原有的 `UrlTest` 两请求 RTT 逻辑保持不变。
- **应用层**：[BaseService.kt](../app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt) 的 `urlTest()` 改为：先调用一次 `cancelPendingHandshake(box)`（只丢弃之前别人留下的 pending），再做且只做一次 `Libcore.urlTestOnce(..., 5000)`。旧的 `ConnectionTestRetry` 和它的 3 次尝试/自动全局 reset 已删除。
- **观测**：新增 [ConnectionTestOrchestrator.kt](../app/src/main/java/io/nekohasekai/sagernet/bg/proto/ConnectionTestOrchestrator.kt)；成功和失败都记录 `totalMs`（点击到返回）、`resultMs`（UrlTest 返回值）、`discardedPendingHandshake`。成功不再静默，也不再只有失败才有日志。

### 6.2 已验证的内容

- 确定性 Go probe（[probe_test.go](../libcore/internal/hy2probe/probe_test.go)）两项通过：
  - `TestPendingOfferOutlivesCallerTimeout`：两次 250 ms 超时中第二次没有新建 socket（旧共享语义仍在，作为对照）；`CloseWithError` 后立即重试必须用新 socket（不再需要等它异步清 pending）。
  - `TestCancelPendingStartsFreshOffer`：在未打补丁的 sing-quic 上不能通过；应用 patch 后，`CancelPending` 后下一次尝试立即创建第 2 个 UDP socket。这个用例验证的是“不调用 `CloseWithError`、不关闭已建立连接”的窄契约。
- 确定性 URL-test probe（[urltest_probe_test.go](../libcore/internal/urltestprobe/urltest_probe_test.go)）三项通过：transport 的 TLS/响应头超时为 0（交给 request context）；单请求模式只发 1 次 GET；本地 server 故意延迟 3.2 秒才回头时，在 5 秒 caller timeout 内能成功（旧的硬编码 3 秒 ResponseHeaderTimeout 会在这里失败）。
- 本地真实 Hysteria2 回路（不会提交测试私钥）：启动 `sing-box 1.14.10` 的 Hysteria2 inbound 监听 `127.0.0.1:24443`，通过真实 QUIC 握手建立连接；`CancelPending` 此时返回 false，下一次 `DialConn` 复用同一连接且仍只有 1 个 UDP socket。这验证了 pending-only 取消不会把已建立的会话一起关掉。该用例默认跳过，接口见 [hy2probe README](../libcore/internal/hy2probe/README.md)。
- Android JVM 单测：`ConnectionTestOrchestratorTest` 3 项通过；全套共 **53 项（52 通过、1 个需 `SING_BOX_CLI` 的样本测试跳过，0 失败）**。新增测试断言：正好一次 discard → 一次 attempt；失败不重试、不 reset；耗时和 discarded 状态进入日志。
- `:app:lintOssDebug`：`No issues found.`。
- 本地重新构建 `libcore.aar`（四个 ABI）并确认生成的 `Libcore.cancelPendingHandshake(BoxInstance)`、`Libcore.urlTestOnce(BoxInstance, String, int)` 存在；`:app:assembleOssDebug` 和 `:app:assembleOssRelease` 成功。
- 两个 patch 均在对应的干净上游 commit 上通过 `git apply --check`。

### 6.3 还没验证、因此还不能称“修好”

- 第六节完成时尚无真机结果；随后第七节记录了首轮真机结果（13/15 成功，2 次新握手仍超时）。E1–E5 没有做；首次握手为什么在手机上超过 5 秒（线路/服务端/ChromeParrot）仍未定位。
- 这个候选修的是已验证的放大链：用户点测试时不再等别的请求留下的 pending，也不会再触发全实例 reset；它**不保证**首次拨号本身一定在 5 秒内成功。若新握手仍超时，界面会如实失败，不再靠第 3 次成功掩盖。
- 没有真机验证“取消旧 pending 后新握手能稳定在 5 秒内建立”这个核心假设；本地 probe 只验证了 pending 生命周期和超时归属。线路/服务端的真实慢阶段仍需设备或网络级数据。
- 版本仍为 v1.7.9，未制作正式 Release，也未恢复 v1.7.10。下一步仍是接真机，按 4.3 的 E1–E5 和 4.5 的门槛验证；通过前不把本候选写成“已修复”。

---

## 七、候选版本首轮真机结果（2026-12-20 21:12 本地时间导出）

证据：`NB4A 5174756164333702236.log`，Xiaomi 13 / Android 16。日志中首次出现 `connection test succeeded: totalMs=..., resultMs=..., discardedPendingHandshake=...`，确认安装的是候选版本，不是旧 v1.7.9。

结果：**15 次连接测试，13 次成功，2 次在 5 秒后如实失败。**

- 成功 13 次的总耗时：393 / 397 / 482 / 621 / 1001 / 1003 / 1014 / 1071 / 1085 / 1521 / 1541 / 1855 / 2382 ms；中位数 1014 ms。
- `discardedPendingHandshake=true` 的 7 次：5 次成功（1001–1085 ms），2 次失败（5001 / 5002 ms）。
- `discardedPendingHandshake=false` 的 8 次：全部成功，393–2382 ms。
- 日志中没有 `Reset system connections done`，没有 `reset outbound connections and retry`；成功和失败各只有一次尝试。候选确实不再以重试掩盖失败，也不再杀整个实例的连接。
- 两次失败都发生在切换到 `hysteria2:443` 节点后的第一次测试（13:11:23 UTC 和 13:12:01 UTC）；本轮该节点 8 次测试中 6 成 2 败。另一 Hysteria2 节点（2053，3 次）和 VMess 节点（4 次）本轮全部成功。只能记为“疑似与这个节点/线路有关”，样本不足以定因。

第一次失败的关键时序（第二次同型，但日志在 5 秒超时后即导出结束）：

1. 新实例 `[0000]` 启动，GMS 的 `mtalk.google.com:5228` 先发起 Hysteria2 握手。
2. 测试立即到来，先取消旧 pending（`discardedPendingHandshake=true`），旧连接的 `mtalk` 以 `connection test: restart pending handshake` 结束；测试与随后 GMS 重试一起进入**新的** pending。
3. 5 秒后测试如实报 `context deadline exceeded`；这个新 pending 没有结束。
4. `[0009]` `play.googleapis.com:443` 加入同一个 pending；`[0015]` mtalk 与 play 均以 `context deadline exceeded` 失败（15 秒边界）。在用户 13:11:36 切到另一节点之前，代理路径约 18 秒没有可用握手。

这组数据的结论：

- **取消旧 pending 是有作用的**：旧版冷启动首次测试通常卡满 5 秒；现在有 pending 的 7 次中 5 次在约 1 秒内完成。它消除了“等别人留下的 pending”这一层放大。
- **但它不是完整根因**：2 次在取消旧 pending 后，**新发起的握手自己**也没在 5 秒内完成，并继续挡住后续真实流量到 15 秒。不能再用“pending 共享”解释全部超时；也不应再调大 5 秒阈值来掩盖它。
- 下一步必须定位“新的 Hysteria2 握手为何有时会卡住 15 秒”：候选侧尚未在 sing-quic 内打点，无法从这份日志区分 UDP 包没发出、QUIC Initial 没收到回包、TLS/认证没完成，还是服务端/线路本身。需要对这一个节点做 A/B（换网络、关闭 ChromeParrot）并给 `offerNew`/QUIC 增加阶段日志或抓包，而不是再改重试策略。

---

## 八、第二轮诊断候选（2026-12-20 21:27 本地时间）

针对第七节暴露的两个事实——失败后新 pending 会继续挡住正常流量约 10 秒，以及日志没有阶段信息——做了只增诊断/清理、不改协议参数的改动：

1. **失败后释放卡住的 pending，但不重试**：`ConnectionTestOrchestrator` 在 `attempt()` 失败后会再调用一次 `discardPendingHandshake()`，记录 `discardedPendingAfterFailure=true/false`，然后把原错误原样交给 UI。这样卡住的新握手不会继续拖住 GMS/其它连接到 15 秒；连接测试仍如实失败，不把第二次机会算成功。成功路径不会多调这一次。
2. **pending 年龄与握手的阶段日志**（均走 sing-quic debug 日志，不影响正常功能）：
   - `hysteria2: start new offer`
   - `hysteria2: join pending offer age=...`
   - `hysteria2: UDP socket ready after ... local=...` / `UDP socket failed ...`
   - `hysteria2: auth round trip succeeded after ...` / `failed after ... err=...`
   - `hysteria2: offer finished after ... err=...`
   - `hysteria2: cancel pending offer age=... err=...`
   其中 `offer finished` 会揭示那次卡住的 pending 是在 5 秒后就被取消、还是拖到 15 秒认证超时；`UDP socket ready` 与 `auth round trip` 的差值可区分卡在本地 socket 创建还是 QUIC+认证往返。
3. **测试**：`ConnectionTestOrchestratorTest` 更新为断言失败路径是 `discard → attempt → discard`、成功后不再多 discard；53 项 Android 单测（52 过、1 跳过）、lint、Go probe 仍全过；重新构建 AAR 与签名候选 APK。

第二轮候选 APK（arm64-v8a，同签名证书，版本仍 1.7.9 / 300）：桌面 `NekoBox-1.7.9-connection-test-candidate2-arm64-v8a.apk`，SHA-256 `6a20d603088d4483d648e07aa3787566c7741062e4cd8bac9e1a2ab546a9bd6c`。尚未有第二轮真机结果。

下一轮只看三件事：失败日志是否出现 `discardedPendingAfterFailure=true`；失败后 GMS/其它流量是否不再等到 15 秒；`offer finished`/`UDP socket ready`/`auth round trip` 的时间差说明新握手到底卡在哪一段。仍然不能仅凭“更少报错”宣布修复。

---

## 九、第二轮真机结果：移动网络切换后的一次新握手卡住（2026-12-20 21:32 本地时间导出）

证据：`NB4A 2501142774532390365.log`，Xiaomi 13 / Android 16。日志里已有 `hysteria2: start new offer`、`UDP socket ready`、`auth round trip`、`discardedPendingAfterFailure` 等新字段，确认安装的是第二轮诊断候选。用户反馈：Wi-Fi 下反复切换没出现，切到移动网络后来回切换几次出现一次，“过几秒再测又可以了”。

### 9.1 先把“失败”分类

全日志共 **47 次测试：43 成功，4 条失败**。其中 **3 条不是超时**：

- 13:30:41、13:31:00、13:31:41 的 `use of closed network connection` 都在同一秒紧接着新的 `ProxyInstance` 配置（用户已在测试返回前切了节点，旧 box 被关闭）。这是切换中断，不应混入“连接测试超时”。
- 真正由 5 秒预算到期的超时只有 **1 次**：13:31:50 UTC（本地 21:31:50）的 `connection test failed after 5002ms, discardedPendingHandshake=true, discardedPendingAfterFailure=true: ... context deadline exceeded`。

按 WiFi/移动网络分段（由阶段日志的本地地址与 13:31:36 的 `Network changed: wlan0 -> rmnet_data2` 划分）：

| 网络 | 测试数 | 成功 | 切换中断 | 真正超时 |
| --- | ---: | ---: | ---: | ---: |
| Wi-Fi，`192.168.1.6`（13:29:57–13:31:33） | 39 | 37 | 2 | 0 |
| 移动网络，`10.42.230.116`（13:31:40–13:32:00） | 8 | 6 | 1 | 1 |

移动网络这 8 次的成功耗时：2352 / 1091 / 615 / 619 / 1136 / 629 ms；Wi-Fi 成功中位 577 ms。**样本只有移动网络 8 次、真正超时 1 次，不能据此宣布“移动网必然有问题”，但和用户“Wi-Fi 没出现、移动网出现”的观察方向一致。**

### 9.2 唯一一次超时的精确阶段

实例 19 是 13:31:44 在移动网络下新建的 Hysteria2:443 box：

1. `[0000]` GMS 先发起 `mtalk` 握手，`UDP socket ready after 414µs local=10.42.230.116:43965`。
2. 测试到来，取消这个 pending（年龄 509 ms），旧 `auth round trip` 以 `context canceled` 结束；
3. 测试发起的**新 offer**：`UDP socket ready after 1.187ms local=10.42.230.116:44821`；
4. `[0001]` GMS 重试，`join pending offer age=666ms`；
5. 5 秒内没有任何认证完成日志；`[0005]` 测试超时，随后 `cancel pending offer age=5.000337s`，`auth round trip failed after 5.000338s err=connection test: restart pending handshake`，`offer finished after 5.00319s`；
6. 第二次清理（`discardedPendingAfterFailure=true`）没有让等待者拖到 15 秒。
7. `[0010]`（同一 box、同一 H2:443 节点，未换节点）新发一次 offer：UDP socket 本地端口 41723，`auth round trip succeeded after 762.9ms`，`offer finished after 765.2ms`；结果 `totalMs=1136, discardedPendingHandshake=false`。

由此可以排除/确认：

- **不是本地 UDP socket 创建卡住**（新 socket 1.2 ms 就绪）；卡点在 `UDP socket ready` 之后的 `http3Transport.RoundTrip` 认证往返（QUIC 握手/TLS/认证）。
- **不是全局 reset 或 pending 旧对象阻塞**：旧 pending 在 509 ms 已被摘除，新 pending 是独立 44821 socket；5 秒后 `discardedPendingAfterFailure` 也把它正常摘除。
- **不是该节点永久不可用**：几秒后同一实例、同一节点新开 socket 在 763 ms 内认证成功，正是“过几秒再测又可以”。
- 移动网络从 13:31:36 切换后已有多笔成功（含 2352 ms、1091 ms、615 ms、619 ms），所以也不是移动网完全不通。

### 9.3 当前判断与下一步

现在剩下的现象是：**移动网络下偶尔一次全新的 QUIC/TLS 握手在 5 秒内没有完成；这是网络路径/服务端/UDP 瞬时丢包层面的停顿，还是 ChromeParrot 等握手特征在移动网上的影响，现有日志仍分不清。**

第二轮证明了两件有价值的事：

- 第一轮的 pending 共享确实是放大链，取消后多数冷启动约 1 秒成功；
- `discardedPendingAfterFailure` 生效，失败后不再把正常流量拖到 15 秒，所以用户能“过几秒再测又可以”。

但不能把“重试后好了”算修复。下一步应在这个精确阶段继续：

1. 在同一声称可复现的移动网络、同一 H2:443 节点下，做 **Wi-Fi / 移动网对照各 10–20 次冷启动**，不要中途切节点（避免把切换中断误当超时）；
2. 增加 QUIC 层诊断：记录一个 offer 的出站 UDP 包/TLS 握手阶段（是否收到 Initial 回包、是否进入 handshake/confirmed、connection_closed 原因），可用 quic-go qlog/tracer 或系统抓包；当前 `auth round trip failed after5s` 只知等待超时，不知包到了哪里；
3. 在移动网络上对同一节点做 ChromeParrot 开/关 A/B，以及另一移动网络或另一个 H2 节点对照；
4. 如果确认是移动网络/线路的瞬时丢包，就不应该再改连接测试逻辑，而应让 UI 明确提示“线路握手超时，可稍后重试”，或建议在移动网使用 TCP 协议节点（本次移动网络下 VMess 1 次成功，但样本很少）。

### 9.4 当前版本状态

候选 2 仍为本地测试包（版本 1.7.9 / 300，未发布）。这份日志已经验证：

- 首轮“取消旧 pending”和本轮“失败后清理”按设计工作；
- 没有全局 reset、没有重复尝试；3 条切换中断和 1 条 5 秒超时被正确区分；
- 真正超时只剩在移动网络下的一次新握手等待，仍需包级/网络级数据才能定位并决定是否需要改 ChromeParrot、握手参数或仅改文案。

---

## 十、按用户反馈完成的最终收尾：一次可见重试

用户指出，项目由 AI 维护、用户只反馈问题，不应让用户继续承担一轮轮真机测试与费用。基于现有两份真机日志（不再要求新测试），完成最后一个应用层收尾：

- **只在首次失败是超时时**，`StatsBar.testConnection()` 把状态栏改成 `connection_test_retrying`（“首次握手超时，正在重试一次…”），调用 `urlTest()` **再一次且仅一次**；成功时显示 `connection_test_available_after_retry`（“重试后连接成功：总耗时 %dms”），失败则和以前一样显示错误。
- 每次 `urlTest()` 仍走第二轮的 `ConnectionTestOrchestrator`：开始时只取消 pending、单请求、失败后清理 pending、从不全局 reset；两次尝试在日志中各自有独立的 `connection test failed/succeeded` 行与总耗时，不把重试伪装成第一次就成功。
- 重试只由超时文案触发，非超时错误不重试；节点切换/停止（generation 改变）期间不重试、不覆盖新状态。
- 全流程仍不改变 5 秒预算，不要求用户再测；这次改动是基于“清理后同一节点新握手 763ms 成功”的已有证据做的产品层降级策略，而不是对移动网络瞬时丢包的根因宣称。

本地验证：Android 单测 53 项（52 通过、1 跳过）、`:app:lintOssDebug` = `No issues found.`、`:app:assembleOssRelease` 成功，签名证书仍为 `63f0…7a2a`。最终收尾包为桌面 `NekoBox-1.7.9-connection-test-candidate3-arm64-v8a.apk`，SHA-256 `cff7e7006f16f3100bca7f0a9585d6afb255207659c61c80ebe79ae14f36434c`。**未发布、未推送、版本号未改；不再要求用户安装或测试**。

---

## 十一、本地可控丢包复现：移动网络现象已有充分解释（2026-12-20 22:02）

不再依赖用户测试。用本地真实 Hysteria2 服务端（`sing-box 1.14.10` inbound，`127.0.0.1:24443`）和可控 UDP 丢弃代理做实验 `TestTransientLossMatchesDeviceSymptom`（[loss_test.go](../libcore/internal/hy2probe/loss_test.go)）：

1. 在测试客户端与真实 Hysteria2 服务端之间放一个 UDP relay，第一轮调用期间屏蔽所有客户端→服务端数据报；
2. 第一次 `DialConn` 在 UDP socket 就绪后等待 **5 秒**，以 `context deadline exceeded` 超时；代理累计丢弃 **10 个**客户端数据报；
3. 调用 `CancelPending`（返回 true）并恢复路径；
4. 随后 5 秒 context 的立即重试成功，并新建了第 2 个 UDP socket。

结果（本地 loopback，时间比手机短，不用于比较绝对延迟）：

```text
loss probe: dropped 10 client datagrams; restoring path
first attempt: 5s timeout with 10 datagrams dropped; immediate fresh attempt succeeded in 6.6482ms (2 UDP sockets)
```

这条复现直接说明：**只要移动路径在一段时间里丢掉客户端发出的 UDP 握手数据报，不依赖任何应用代码 bug，就足以产生真机日志中一模一样的形状**——“UDP socket ready → 5 秒无 auth 完成 → CancelPending → 新 socket 快速成功”。它把此前“疑似移动网络丢包”的模糊判断变成了有对照的机理：同一真实服务端、同一客户端代码，唯一变化的是 UDP 路径是否丢包。

边界：这证明移动网络瞬时丢包是**充分解释**且与全部日志一致；手机那次具体是空口、运营商 NAT 还是其它移动路径设备造成的，仍无法仅凭此实验断定，也不影响处置结论。ChromeParrot 不是解释该现象所必需的因素（本次复现直接使用 ChromeParrot: true）。

**处置**：第十节的一次可见重试正是针对这一已复现的恢复路径；它不是伪装根因，而是处理“瞬时丢包会让一次握手超时”的产品措施。连接测试不再声称还需用户测试；后续不再为这个现象做盲猜补丁。剩余项目维护按原计划继续。
