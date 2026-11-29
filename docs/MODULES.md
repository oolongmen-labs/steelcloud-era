# 模块地图

整个整合包拆成一个核心（API）加若干内容模块，全部多模块同构建（Gradle composite build）。
附属模组一律以 `steelcloud-core` 为前置。

| 模块 | id | 职责 |
| --- | --- | --- |
| 核心 | `steelcloud-core` | API 契约层：注册工具、服务发现、共享材料、纹饰、死亡/血量/槽位/经济等接口 |
| 生存 | `steelcloud-survival` | 竹系材料、盔甲与防护服、工具、食物 |
| 工业 | `steelcloud-industry` | 矿物加工、板材与机械（烧钢锅、液压机、水车、转子） |
| 社会 | `steelcloud-society` | 进行中：启动资金、售货员与补货、市场价/售卖白名单、公司档案与执照 |
| 交通 | `steelcloud-transport` | 列车、线路、车站与调度 |
| 开发运行 | `steelcloud-dev` | 不产出模组，仅供联调：把上述全部模块放进同一个 `runServer` / `runClient` |

## 新增一个模块的步骤

1. 复制任一现有模块目录（如 `steelcloud-industry`）为新目录，改 `base { archivesName }`。
2. 改 `src/main/resources/fabric.mod.json` 的 `id`、`name`、`entrypoints.main`。
3. 改 `src/main/java/com/steelcloud/<包名>/<入口类>` 的包名、类名、`MOD_ID`。
4. 重命名 `assets/<id>/lang` 目录。
5. 在根 `settings.gradle` 里加 `include '<新模块>'`。

## 模块骨架必须保留的三处

- 依赖：`implementation project(path: ':steelcloud-core', configuration: 'namedElements')`（默认 jar 是 intermediary 命名，会 `NoSuchMethodError`）
- `compileJava.dependsOn tasks.getByPath(':steelcloud-core:classes')`（Loom 不会自动串编译任务）
- `depends` 里声明 `"steelcloud-core": ">=0.1.0"`，否则前置未安装时不会给出清晰报错

## 物品归属判据

一个物品只属于一个模块 → 注册在那个模块；被两个及以上模块引用、且没有专属玩法归属 → 注册在核心。
