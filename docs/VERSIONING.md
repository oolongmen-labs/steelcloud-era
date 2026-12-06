# 版本号规则

适用于本仓库的全部模块：**所有模块锁步同号**，不存在“core 1.2 + society 1.0”这种组合。

## 1. 格式

```
MAJOR.MINOR.PATCH          1.0.0
预发布：1.0.0-beta.1 / 1.0.0-rc.1
```

- 版本号里**不带 Minecraft 版本**：MC 版本写在 `fabric.mod.json` 的 `depends` 与产物文件名里。
- 产物命名：`steelcloud-core-1.0.0+1.20.1.jar`（Gradle 构建时追加 `+<mc>`）。
- 模组元数据（`fabric.mod.json` 的 `version`）与 `gradle.properties` 的 `mod_version` 必须一致。

## 2. 开发线规则（最重要的一条）

**开发中的版本号 = 下一个正式版的版本号。** 不用 `-SNAPSHOT`，不用 `0.x`。

- 现在全部模块 = `1.0.0`，含义是“1.0.0 正在开发”。
- `1.0.0` 正式发布之后，下一个测试版直接改成 `1.1.0`（由维护者通知，不自动跟着提交改）。
- 开发期每个构建不必改号；要让玩家区分测试包时，才临时加 `-beta.N`。

## 3. 递增规则

| 段 | 何时 +1 | 说明 |
|---|---|---|
| MAJOR | 存档/API 语义不兼容 | 正式版起承诺存档兼容，原则上不动；真要做，提前一个 MINOR 公告并写迁移说明 |
| MINOR | 进入下一轮功能开发（正式版发布后 / 大功能批次） | `1.0.0 → 1.1.0` |
| PATCH | 同一 MINOR 内的 bugfix 热修 | `1.1.0 → 1.1.1`，不夹带新功能 |

预发布后缀：

- `-beta.N`：允许改存档布局，不保证兼容；
- `-rc.N`：内容冻结，只修崩溃/数据丢失。

## 4. 模块锁步 + core API 版本

- `mod_version` 全仓库共用；`core_api_version` 在 1.x 期间与 `mod_version` **保持相同**（都是 `1.0.0`）。
- 各模块 `fabric.mod.json` 的前置声明写 `"steelcloud-core": ">=1.0.0"`，随版本一起改。
- 为什么锁步：玩家装的是“一套”，独立版本会让问题无法复现；等真的需要“模块单独发版”时再解耦，并在此文档补规则。

## 5. 与存档版本解耦

`SchemaVersion`（写在 `meta.dat`）只随**存档格式**变化递增，与 mod 版本无关：mod 从 1.0 到 1.9，SchemaVersion 可以一直是 1。

## 6. 发版检查清单

1. `gradle.properties`：`mod_version`、`core_api_version`
2. 四个子模块 `fabric.mod.json` 的 `depends` 下界
3. `README.md` 变更记录、`docs/STATUS.md` 状态列
4. `./gradlew build` 通过，产物名 `模块-版本+MC-加载器.jar`
5. `docs/CORE_API.md` 的接口版本说明
6. 打 tag `v1.0.0`；Release 正文写清存档兼容性（SchemaVersion）与前置版本

## 7. 历史

- `0.x`（至 2026-12-06）：构想与快节奏迭代期，不承诺存档兼容。
- `1.0.0`：第一个目标正式版，自此按本文规则执行；正式版发布后所有新版本必须能读旧正式版存档。
