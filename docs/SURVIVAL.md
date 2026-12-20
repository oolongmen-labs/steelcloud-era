# 钢云纪元：生存

Gradle 子项目 `steelcloud-survival`，模组 id `steelcloud-survival`，目标 Minecraft 1.20.1 / Fabric。
命名空间与核心统一为 `steelcloud`（`SteelCloudRegistry.id(...)`），物品 id 全局唯一。

## 1. 模块边界

| 内容 | 归属 | 说明 |
|---|---|---|
| 钢锭 / 钢板 / 钢制轴承 | `steelcloud-core` | 生存线（钢刀、钢盾）与工业线（液压机、水车、转子）共用 |
| 烧钢锭 / 烧钢板 / 烧钢块 | `steelcloud-core` | 终局装备与烧钢锭、烧钢液压机共用 |
| 铜板 / 铁板 / 硬化铜网板 | `steelcloud-core` | 液压机产物，机器与防护服共用 |
| 竹纤维 / 竹合金锭 / 竹合金块 | 本模块 | 生存侧材料 |
| 装备、食物、工具、机器 | 本模块 / 工业模块（后续版本） | 第一阶段不实现 |

判定标准：一件物品若会被两个不同模块的配方同时消费，就注册在核心；只有单一模块消费的留在该模块。
核心只注册「哑物品」，不带任何玩法逻辑。

## 2. 首批注册内容（v0.1）

| 物品 | id | 配方来源 |
|---|---|---|
| 竹纤维 | `steelcloud:bamboo_fiber` | 1 竹子 → 2（无序合成） |
| 竹合金锭 | `steelcloud:bamboo_alloy_ingot` | 3×3：四角石英 ×4 + 中心铁锭 + 四边竹纤维 ×4 |
| 竹合金块 | `steelcloud:bamboo_alloy_block` | 9 锭 → 1 块，1 块 → 9 锭 |

核心侧（本仓库同 PR）：

| 物品 | id | 配方 |
|---|---|---|
| 钢锭 | `steelcloud:steel_ingot` | 铁锭熔炉/高炉烧炼 |
| 钢板 | `steelcloud:steel_plate` | 无（普通液压机 1:1 压制，第二阶补） |
| 钢制轴承 | `steelcloud:steel_bearing` | 3×3：中心钢锭 + 四角钢板 |
| 铜板 / 铁板 | `steelcloud:copper_plate` / `steelcloud:iron_plate` | 无（液压机压制，第二阶补） |
| 硬化铜网板 | `steelcloud:hardened_copper_mesh` | 2 铜板 + 1 线（无序合成） |
| 烧钢锭 | `steelcloud:scorched_steel_ingot` | 无（古城战利品 + 烧钢锭，第三阶补） |
| 烧钢板 | `steelcloud:scorched_steel_plate` | 无（烧钢液压机，第三阶补） |
| 烧钢块 | `steelcloud:scorched_steel_block` | 9 锭 ↔ 1 块 |

## 2.1 附魔「光辉」（`steelcloud:radiance`）
剑专属附魔，单级，稀有度 RARE，可被附魔台/附魔书正常抽到。行为全部由 `RadianceHandler` 结算：

| 场景 | 效果 |
|---|---|
| 手持（主手或副手） | 持续夜视（玩家已有更长夜视时不覆盖） |
| 对空气右键 | 在点击面的相邻格放置亮度 15 的光源方块（`minecraft:light`），消耗 1 点耐久 |
| 击杀发光鱿鱼 | 回复 6 点耐久 |
| 击杀烈焰人 | 回复 24 点耐久 |
| 与经验修补 | 互斥（`canAccept` 拒绝 Mending，双向都拦） |

放置光源的时机很关键：mixin 注入在 `ServerPlayerInteractionManager#interactBlock` 的 **RETURN**，只有这次交互最终结果是 `PASS`（没有任何原版或其它模组操作接手）才放置，然后把结果改成 `SUCCESS`。所以箱子、按钮、工作台、瓶盖模组的「弹瓶盖」等操作都优先执行，不会被附魔抢走。只放相邻格、不替换被点击的方块，目标格不可替换时直接放弃。

## 2.2 随机附魔书（三档独立物品）

三个品阶是三个独立 id，而不是「一个 id + NBT 档位」：贴图、`/give`、战利品表都能直接对上，也不会出现
「NBT 写了档位但客户端模型没切」的错位。

| 品阶 | 物品 id | 附魔等级区间 | 贴图 |
|---|---|---|---|
| 一阶 | `steelcloud:random_enchant_book` | 5–19 | 深紫皮革 `textures/item/random_enchant_book.png` |
| 二阶 | `steelcloud:random_enchant_book_t2` | 20–29 | 青碧 `textures/item/random_enchant_book_t2.png` |
| 三阶 | `steelcloud:random_enchant_book_t3` | 30–39 | 金橙 `textures/item/random_enchant_book_t3.png` |

- 一阶区间大致相当于生物自然装备上会出现的附魔等级；三阶允许宝藏附魔，经验修补落在这一档。
- 右键（`use`）时按品阶在区间内均匀抽一个「附魔等级」，用原版附魔台同样的算法
  `EnchantmentHelper.generateEnchantments(random, BOOK, power, true)` 生成候选，再等概率取一条写进附魔书
  （`EnchantedBookItem.addEnchantment`）。`treasureAllowed = true` 是三阶能出经验修补的前提。
- 转换后原物品消失、手上直接变成生成的那本附魔书；无冷却、不消耗经验。
- 三张贴图都以原版附魔书为骨架重映射色阶，再叠一个同色系对比色的问号；生成脚本 `tools/gen_random_enchant_book.py`
  （一次出三张，`--preview` 额外输出并排预览图 `random_enchant_book_preview.png`）。
- 创造栏三档各一个；**获取方式待定**，暂不做合成、掉落表或战利品注入。

服务端等效验证（无玩家也能跑）：

```mcfunction
summon minecraft:item 0 -59 0 {Item:{id:"steelcloud:random_enchant_book",Count:1b}}
summon minecraft:item 0 -59 1 {Item:{id:"steelcloud:random_enchant_book_t2",Count:1b}}
summon minecraft:item 0 -59 2 {Item:{id:"steelcloud:random_enchant_book_t3",Count:1b}}
data get entity @e[type=item,limit=1,sort=nearest] Item
# 分别返回 Tier I / Tier II / Tier III
```

> 生成附魔书这一步需要玩家右键，服务端无玩家时无法触发。

## 2.3 工具与武器（六套材料 × 五件）

0.1.0 只有盔甲，材料拿到手没有能用的家伙（试玩反馈 ⑨）。1.1.0 补齐剑、镐、斧、锹、锄，注册在 `steelcloud` 命名空间：

| 材质 | 耐久 | 挖掘速度 | 攻击加成 | 挖掘等级 | 附魔 | 修理材料 |
|---|---|---|---|---|---|---|
| 竹纤维 `bamboo_fiber` | 120 | 2.5 | +0.0 | 0（木） | 15 | `steelcloud:bamboo_fiber` |
| 竹合金 `bamboo_alloy` | 320 | 6.5 | +1.5 | 2（铁） | 14 | `steelcloud:bamboo_alloy_ingot` |
| 铝合金 `aluminum_alloy` | 260 | 7.0 | +1.0 | 2（铁） | 16 | `steelcloud:aluminum_alloy_ingot` |
| 石英 `quartz` | 190 | 7.5 | +2.0 | 2（铁） | 20 | `minecraft:quartz` |
| 钢 `steel` | 780 | 8.0 | +2.5 | 3（钻） | 12 | `steelcloud:steel_ingot` |
| 烧钢 `scorched_steel` | 1500 | 8.5 | +3.0 | 4（下界合金） | 12 | `steelcloud:scorched_steel_ingot` |

- id 规则：`steelcloud:<材质>_<sword|pickaxe|axe|shovel|hoe>`，共 30 件；全部进「钢云纪元：材料」创造栏（排在盔甲之后）。
- 数值口径：剑 3 基础伤害 + 材质加成、攻速 -2.4；镐 1 / -2.8；斧 6.0 / -3.2；锹 1.5 / -3.0；锄 -1 / -2.0（与原版同一套骨架）。
- 配方：原版木棍 + 对应材料（竹纤维、竹合金锭、铝合金锭、下界石英、钢锭、烧钢锭），图案与原版一致。
- 贴图：16×16 程序化像素图，材质色阶与盔甲一致；生成脚本 `tools/gen_tool_textures.py`
  （一次生成 30 张 png + 30 个模型 json + 30 个配方 json + 中英语言键，可随时重跑覆盖）。
- 资源位置沿用本模块约定：模型 `assets/steelcloud/models/item/`、贴图 `assets/steelcloud-survival/textures/item/`。

服务端等效验证：

```mcfunction
give @s steelcloud:steel_sword
give @s steelcloud:quartz_pickaxe
give @s steelcloud:scorched_steel_axe
# 石英镐：能挖黑曜石？不能（铁级）；钢镐/烧钢镐可以
execute if items entity @s hotbar.* steelcloud:steel_pickaxe run say ok
```

## 3. 已裁定的文档冲突

| 冲突 | 裁定 | 落地方式 |
|---|---|---|
| 铝块与铝合金锭共用「9 铝锭」配方 | 暂不注册铝合金 | 铝合金族、钛合金族整体延后（钛合金锭配方依赖铝合金锭） |
| 文档要求删除下界石英、统一为「石英」 | 不注册石英物品 | 竹合金锭直接使用原版 `minecraft:quartz`（下界石英），原版矿石与配方不动 |
| 1.20.1 无树脂（Resin Clump 是 1.21.4+） | 树脂改煤炭（代指石墨） | 辉钼润滑脂主配方用 4 钼粉 + 4 煤炭 |
| 装了 VanillaBackport 时补充树脂配方 | 条件注入 | 见下节 |

## 4. VanillaBackport 条件配方（辉钼润滑脂）

- 模组 id：`vanillabackport`（官方仓库 `ItsBlackGear/VanillaBackport` 的 `fabric/src/main/resources/fabric.mod.json`）。
- 该模组已把功能从 `vanillabackport` 命名空间迁移到 `minecraft`，所以树脂物品 id 是 `minecraft:resin_clump`；老版本可能是 `vanillabackport:resin_clump`，两个都要探测。
- 1.20.1 没有数据包条件配方机制，做法是运行时注入：服务端数据重载时判断
  1. `Registries.ITEM.get(new Identifier("minecraft","resin_clump")) != Items.AIR`，否则再试 `vanillabackport:resin_clump`；
  2. 命中则注入「4 钼粉 + 4 树脂 → 1 辉钼润滑脂」，与「4 钼粉 + 4 煤炭」并存，玩家自选。
- 不要只靠 `isModLoaded("vanillabackport")` 判断：命名空间迁移过，老版本物品 id 不同，按物品是否存在判断更稳。
- 该配方随钼系（海王星维度）一起实现，第一阶段不落地。

## 5. 构建与依赖

```bash
./gradlew :steelcloud-survival:build
./gradlew :steelcloud-survival:runServer
```

本模块对核心的依赖必须显式取 `namedElements`：

```groovy
implementation project(path: ':steelcloud-core', configuration: 'namedElements')
```

原因与坑：

- 默认的 `jar` / `remapJar` 产物是 intermediary 命名（`net.minecraft.class_2960`），直接放进开发运行时会出现
  `NoSuchMethodError`、`ClassNotFoundException: net.minecraft.class_xxx`；
- `namedElements`（`build/devlibs/*-dev.jar`）是 named 命名，开发运行时才与本地代码匹配；
- Loom 的项目依赖不会自动串起编译任务，必要时加 `compileJava.dependsOn tasks.getByPath(':steelcloud-core:classes')`；
- 把核心当 `modImplementation` 又带传递依赖时，会把未重映射的 fabric-api 二次带进运行时，触发
  `AccessWidenerFormatException: Namespace (intermediary) does not match current runtime namespace (named)`。
- **入口执行顺序不可依赖**：客户端的入口顺序可能和服务端不同（实测客户端出现过 `steelcloud-survival` 先于 `steelcloud-core` 初始化）。任何在**类初始化阶段**（`static final` 字段）就构造、并依赖别的模块静态物品字段的写法，都会拿到 `null` 并抛 `ExceptionInInitializerError`。护甲材料因此改成在 `ArmorItems.register()` 里延迟构造，并在里面显式调用一次 `SteelCloudMaterials.register()`（幂等）兜底。

## 6. 资源放置约定

- 物品 id 统一在 `steelcloud` 命名空间，因此**数据包**（配方、标签、战利品表）里引用物品时必须写 `steelcloud:xxx`，不能写 `steelcloud-survival:xxx`（后者会让配方加载失败、物品变成 `Unknown item`）；
- 模型与贴图放在本模块自己的命名空间：`assets/steelcloud-survival/models/item/...`、`assets/steelcloud-survival/textures/item/...`，模型的 `layer0` 写 `steelcloud-survival:item/xxx`。贴图命名空间与物品 id 命名空间相互独立，不要一起去改；
- 语言文件放在各模块自己的命名空间下：本模块用 `assets/steelcloud-survival/lang/zh_cn.json`。
  Minecraft 的语言加载按命名空间逐个合并，若两个模块都放 `assets/steelcloud/lang/zh_cn.json`，后加载的会覆盖前者。

## 7. 魔咒「永存」（与瓶盖模组共享）

注册名 **`bottlecapmod:everlasting`**（故意用瓶盖模组的命名空间，不是笔误）。瓶盖模组里本来就有这个魔咒，本模块把同一份内容再实现一遍，两边 id 完全相同，原因只有一个：物品 NBT 里存的是 id，id 一样，换加载方（只装瓶盖 / 只装钢云 / 两个都装）物品上的魔咒才不会变成未知 id 或消失。

| 项目 | 值 | 必须与瓶盖模组逐字一致 |
|---|---|---|
| 稀有度 / 分类 | `RARE` / `EnchantmentTarget.BREAKABLE` | 是 |
| 槽位 | 主手、副手、头、胸、腿、脚 | 是 |
| 等级 | 1 级 | 是 |
| 经验代价 | min 25、max 75 | 是 |
| 宝藏 / 诅咒 | 都是 | 是 |
| 可附魔对象 | 任何有耐久可附魔物品，**鞘翅除外** | 是 |
| 锁定 NBT 键 | `EverlastingLocked` | 是 |
| 解锁阈值 | 总量 1/3，向上取整 | 是 |

**效果**：耐久将被耗尽时拦下（`ItemStack#damage` 返回 true 的那一下），耐久钉在 1 点、物品不销毁并进入锁定；锁定期完全不能用（属性加成为空、挖掘速度按手算、右键使用/放置/拉弓全部失效），耐久条变灰、说明加一行；耐久修到总量 1/3 自动解锁。是诅咒，所以砂轮洗不掉。

**共存时的注册权**：钢云优先。瓶盖模组检测到 `steelcloud-survival` 在场就完全不注册（看模组表，不看加载顺序），锁定注入也全部让位，只有这里生效，说明行不会重复。反向兜底：本模块注册前先查注册表，如果 id 已被旧版瓶盖模组占用，直接复用不重复注册（重复注册会崩服）。

**实现位置**：`content/everlasting/EverlastingEnchantment`（魔咒本体）、`enchant/SteelCloudEnchantments`（与 `steelcloud:radiance` 同一个注册点，含 id 复用兜底）、`enchant/EverlastingState`（NBT 与阈值）、`mixin/ItemStackDamageMixin`、`mixin/ItemStackLockMixin`；语言键 `enchantment.bottlecapmod.everlasting`、`bottlecapmod.tooltip.everlasting_locked`。

**自检**：`./gradlew :steelcloud-survival:runServer -Pselftest`（`debug/EverlastingSelfTest`，起服后跑 19 项断言再自动关服）。
