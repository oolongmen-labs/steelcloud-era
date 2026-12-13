# 预构建 jar（1.0.0）

这个目录是**可以直接丢进 `mods/` 的构建产物**，用来省掉「先装 JDK 17 + Gradle 再编译」这一步。`build/` 被 `.gitignore` 挡在仓库外，这里不经忽略规则，所以能跟着仓库走。

## 内容

| jar | 模块 | 说明 |
|---|---|---|
| `steelcloud-core-1.0.0.jar` | 核心 | API 契约层、货币、语言桥接（`ConsoleLangCompat`） |
| `steelcloud-industry-1.0.0.jar` | 工业 | 蒸汽机、传动轴、飞轮、液压机、联轴器 |
| `steelcloud-society-1.0.0.jar` | 社会 | 政府经济、售货员、企业 |
| `steelcloud-survival-1.0.0.jar` | 生存 | 材料、盔甲、光辉、附魔书 |
| `steelcloud-transport-1.0.0.jar` | 交通 | 占位模块 |

## 版本与来源

- 版本：`1.0.0`（版本规则见 `docs/VERSIONING.md`）
- 源码：`main` 分支 `3cec229`
- 构建：`JAVA_HOME=<jdk17> ./gradlew build`（Gradle 8.10 wrapper），`BUILD SUCCESSFUL`，39 tasks
- 生成时间：2026-12-13

## 装法

把五个 jar 一起放进服务端 / 客户端的 `mods/`，另外还需要：

- **Fabric API** 0.92.6+1.20.1（必需）
- 想看到控制台中文，再加 **ServerLang 0.2** 和它硬依赖的 **Architectury API 9.2.14**

验证：进服后敲 `/steelcloud compat`，装了 ServerLang 应回「`com.lamian.serverlang.api.ServerLangApi`（API 0.2）／已注册 386 条／自检 → 钱包」。

## 注意

- 这里是**覆盖式更新**：重新构建后直接替换同名 jar，不保留旧版本；要留历史就用 Git 记录。
- 每次代码改动后需要重新构建并更新本目录，否则它和源码会漂移；发版前请以 `main` 上的最新构建为准。
