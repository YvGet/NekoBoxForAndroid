# VMess + TLS + WebSocket 本地冒烟

这个目录是 `scripts/smoke-vmess-tls.ps1` 使用的测试夹具，只用于 127.0.0.1 回环测试：

- `cert.pem` / `key.pem` 是 2026-12-20 生成、CN=localhost 的自签测试证书，**不是**发布签名材料，也不得用于任何正式服务。
- `server.template.json` 是 Xray-core 26.11.9 的 VMess + TLS + WebSocket 服务端配置模板。
- `client.template.json` 是 sing-box 1.14.10-neko-1 的客户端配置模板，`security` 固定为 `aes-128-gcm`——这是 v1.7.3 起 App 在「VMess + TLS + 加密 auto」时生成的取值。

脚本会把模板里的 `__VMESS_PORT__`、`__MIXED_PORT__`、`__WS_PATH__`、`__CERT_PATH__`、`__KEY_PATH__`、`__ORIGIN_PORT__` 替换成运行时值，实际发出一次 HTTP 请求并校验响应体。Xray 26 的 freedom 出站默认会拦截来自 VMess 入站的私有地址，所以模板用一条只放行「127.0.0.1 + 本次 origin 端口 + tcp」的 `finalRules` 规则来允许回环测试目标。

用法（在仓库根目录）：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-vmess-tls.ps1 `
  -SingBoxCli .toolchain\tmp\sing-box-11410.exe `
  -XrayCli .toolchain\tmp\xray-26.11.9\xray.exe
```

Linux / macOS / Git Bash 使用等价脚本 `scripts/smoke-vmess-tls.sh`（需要 python3 与 curl；CI 的夜间 Runtime Smoke 就是用它）：

```bash
bash scripts/smoke-vmess-tls.sh --sing-box /path/to/sing-box --xray /path/to/xray
```

这不是自动化测试的替代品：`sing-box check` 只做配置静态校验，这个脚本才会真正启动进程、经过 VMess + TLS 握手并发起请求。发版候选版本仍需按真机回归清单做设备验证。
