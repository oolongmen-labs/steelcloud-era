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
- `depends` 里声明 `"steelcloud-core": ">=1.0.0"`，否则前置未安装时不会给出清晰报错

## 共享材料的按需注册

核心的钢/烧钢/铝/板材材料只在装了 `steelcloud-survival` 或 `steelcloud-industry` 时注册（见 `SteelCloudMaterials`），避免只装核心时凭空多出一堆物品。相应地，引用这些材料的数据文件必须跟着模块走：

- **配方 / 掉落表**（`data/steelcloud/recipes`、`loot_tables/blocks`）：留在核心，加 `fabric:load_conditions` + `fabric:any_mod_loaded`（survival / industry 任一）。
- **物品标签**：标签不支持加载条件，放在 `steelcloud-core/material-tags`（survival + industry 都打包）与 `steelcloud-core/survival-tags`（只 survival，竹系），由两个模块的 `processResources` 拷进各自 jar。
- `minecraft:mineable/pickaxe`、`minecraft:needs_stone_tool` 这类原版命名空间标签只在**核心**声明一份，用 `fabric:any_mod_loaded` 门控 industry / survival。数据包不合并同路径文件：任何一个模块自己再放一份，都会在装了两个模块时整体覆盖对方，导致另一半方块丢标签。
- 子模块的方块通过 `steelcloud:` 命名空间下的子标签聚合进来（主标签写 `#steelcloud:blocks/pickaxe_industry` 这样的引用）：
  - `steelcloud-industry` → `data/steelcloud/tags/blocks/{pickaxe,stone_tool}_industry.json`（五台机器）
  - `steelcloud-industry` → `.../pickaxe_industry_create.json`、`stone_tool_industry_create.json`（联轴器，`fabric:mod_loaded: create` 门控，没装 Create 时该方块根本不注册）
  - `steelcloud-survival` → `data/steelcloud/tags/blocks/{pickaxe,stone_tool}_survival.json`（竹合金块）
  
  模块没装时子标签文件不存在，主标签里那条引用自然为空，不需要额外的加载条件。
- 每个注册方块的 `Settings` 都显式写了 `requiresTool()`（core 的铝系/烧钢块 + industry 六件 + survival 竹合金块），与标签一一对应：只进标签不写 `requiresTool()` 等于没写，反之只写 `requiresTool()` 不进标签则方块挖了不掉。

因此 `steelcloud-core` + `steelcloud-society` 可以独立启动，只是没有金属材料可交易。

## 物品归属判据

一个物品只属于一个模块 → 注册在那个模块；被两个及以上模块引用、且没有专属玩法归属 → 注册在核心。
