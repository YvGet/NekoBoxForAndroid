# NekoBox for Android (maintenance fork)

> **维护分支 / Maintenance fork**
>
> 本仓库是 [yliubjhcgyk/NekoBoxForAndroid](https://github.com/yliubjhcgyk/NekoBoxForAndroid)，基于已归档的
> [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) 最后版本 `1.4.2` 继续维护。
> 上游已于 2026 年归档；本分支的构建、修复和发布以本仓库的
> [Actions](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions) 与
> [Releases](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases) 为准。

[![CI](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml/badge.svg)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions/workflows/ci.yml)
[![API](https://img.shields.io/badge/API-21%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=21)
[![Releases](https://img.shields.io/github/v/release/yliubjhcgyk/NekoBoxForAndroid)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)

sing-box / universal proxy toolchain for Android.

一款使用 sing-box 的 Android 通用代理软件.

## 下载 / Downloads

[![GitHub All Releases](https://img.shields.io/github/downloads/yliubjhcgyk/NekoBoxForAndroid/total?label=downloads-total&logo=github&style=flat-square)](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)

[GitHub Releases 下载](https://github.com/yliubjhcgyk/NekoBoxForAndroid/releases)

构建产物可在 [Actions](https://github.com/yliubjhcgyk/NekoBoxForAndroid/actions) 中查看；请只安装带有有效签名的正式 Release APK。

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。**

**The Google Play version has been controlled by a third party since May 2024 and is a non-open
source version. Please do not download it.**

## 上游更新日志 & Telegram 发布频道（归档参考）/ Upstream Changelog & Telegram Channel

https://t.me/Matsuridayo

## 项目主页 & 文档 / Homepage & Documents

https://matsuridayo.github.io

## 支持的代理协议 / Supported Proxy Protocols

* SOCKS (4/4a/5)
* HTTP(S)
* SSH
* Shadowsocks
* VMess
* Trojan
* VLESS
* AnyTLS
* ShadowTLS
* TUIC
* Hysteria 1/2
* WireGuard
* Trojan-Go (trojan-go-plugin)
* NaïveProxy (naive-plugin)
* Mieru (mieru-plugin)

请到[这里](https://matsuridayo.github.io/nb4a-plugin/)下载插件以获得完整的代理支持.

Please visit [here](https://matsuridayo.github.io/nb4a-plugin/) to download plugins for full proxy
supports.

## 支持的订阅格式 / Supported Subscription Format

* 一些广泛使用的格式 (如 Shadowsocks, ClashMeta 和 v2rayN)
* sing-box 出站

仅支持解析出站，即节点。分流规则等信息会被忽略。

* Some widely used formats (like Shadowsocks, ClashMeta and v2rayN)
* sing-box outbound

Only resolving outbound, i.e. nodes, is supported. Information such as diversion rules are ignored.

## 捐助 / Donate

以下为上游作者的捐赠信息，不是本维护分支的收款方式。

<details>

如果这个项目对您有帮助, 可以通过捐赠的方式帮助我们维持这个项目.

捐赠满等额 50 USD 可以在「[捐赠榜](https://mtrdnt.pages.dev/donation_list)」显示头像, 如果您未被添加到这里,
欢迎联系我们补充.

Donations of 50 USD or more can display your avatar on
the [Donation List](https://mtrdnt.pages.dev/donation_list). If you are not added here, please
contact us to add it.

USDT TRC20

`TRhnA7SXE5Sap5gSG3ijxRmdYFiD4KRhPs`

XMR

`49bwESYQjoRL3xmvTcjZKHEKaiGywjLYVQJMUv79bXonGiyDCs8AzE3KiGW2ytTybBCpWJUvov8SjZZEGg66a4e59GXa6k5`

</details>

## Credits

Core:

- [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI:

- [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)
- [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)

Web Dashboard:

- [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta)
