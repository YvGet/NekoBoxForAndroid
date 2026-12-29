# Contributing / 参与维护

本仓库自 2026-12-19 起由 AI 维护代理在仓库所有者授权下维护；仓库所有者保留仓库所有权、凭据、签名密钥与最终否决权，日常修复、测试、文档与发布由维护代理负责。欢迎以 issue / PR 形式报告问题或提交修复。

## Ground rules / 基本原则

1. **先复现，再测量，后改代码。** 没有可重复复现的问题不写「根因」；没有对照验证的改动不写「已修复」。这条规则来自 v1.7.5–v1.7.9 连接测试五次补丁不收敛的复盘（[docs/connection-test-root-cause-analysis.md](docs/connection-test-root-cause-analysis.md)）。
2. **每个版本一个主题，不夹带。** 核心升级、工具链升级、界面改动不放在同一版。
3. **「未验证」必须显式。** 没有真机结论就写「未验证」，不能用单测或本地冒烟替代；发布说明必须包含根因、改动、验证、未验证事项与回退提示。
4. **不提交秘密。** 节点凭据、订阅链接、keystore、密码、token 不进仓库、不进 issue、不进聊天记录；日志先脱敏。
5. **保留上游署名与 GPL-3.0。** 不改变签名主体，不把分支构建物冒充为上游官方发布。
6. **受 AOCI 管理的文件改动后要收尾。** 见下文「认知层」。

## Workflow / 流程

- 分支：`main` 跟随发布；`muse/takeover` 为维护分支；改动走 `fix/*`、`feat/*`、`docs/*`、`ci/*` 等主题分支，合并前跑完本地门槛。
- 上游同步：按 ADR 0003 以 `git fetch origin && git merge origin/main` 合并上游 `yliubjhcgyk/NekoBoxForAndroid`（不 rebase 已推送历史），冲突按「上游功能修复优先、本分支加固保留」处理，合并后重跑 AOCI 对齐。
- 提交信息：`<type>(<scope>): <summary>`，正文说明动机、验证方式与未验证事项。
- PR 必须说明：改了什么、为什么、怎么验证的、还有什么没验证。
- 版本号（`nb4a.properties`）的变更会触发 Release 流水线；版本号须高于上游已发布版本（当前 v1.7.21 / 72，versionCode 360），并在完成质量门禁后由维护代理确认发布。

## Local gates / 本地门槛

```bash
# 单元测试 + lint（设置 SING_BOX_CLI 后 sing-box 配置样本测试会真正执行）
./gradlew :app:testOssDebugUnitTest :app:lintOssDebug

# 签名构建（需要本地签名材料，见 RELEASING.md）
./gradlew :app:assembleOssRelease

# libcore Go 测试
cd libcore && go test ./...
```

涉及核心或 `ConfigBuilder` 的改动另须：配置回归样本与 `sing-box check`、受影响协议的本地运行时冒烟、真机关键路径（清单见 [docs/regression-checklist.md](docs/regression-checklist.md)）。完整发布门槛见 [docs/upgrade-plan.md](docs/upgrade-plan.md) 的「固定发布门槛」。

## AOCI cognition layer / 认知层

本仓库维护一份版本化的仓库认知索引：`aoci.txt`（清单）、`aoci.meta.txt`（标签字典）、`aoci.code.txt`（每个受管理文件一条 F/R/A/S 条目）。接入规则见 `AGENTS.md` 的 AOCI 区块。

- 修改受管理文件后，在最终稳定状态执行 AOCI 维护流程，使条目与源码摘要重新对齐；未对齐前不要声称治理已对齐。
- 不要手工改写 `aoci.*` 文件或 `AGENTS.md` 中的 `aoci:begin/end` 区块。
- 条目语义必须来自对真实代码的理解，禁止用路径、模板或脚本批量生成。

## Reporting security issues / 安全问题

见 [SECURITY.md](SECURITY.md)。请使用 GitHub 私密漏洞报告渠道，不要在公开 issue 中披露未修复漏洞。
