# 核心 API 文档修订记录（独立修订）

本文件记录尚未并入 `docs/CORE_API.md` 正文的修订条目。下一轮把正文同步时，按这里的条目原地改写，并删除对应条目。

## 修订 1：3.1 共享材料注册（v0.1 落地时修订）

原文（作废）：

> 只放真正跨三个以上模块、且无明确玩法归属的基础材料：steel_ingot、steel_plate、steel_bearing。
> 其余材料归各自模块：铜缆归 power，焦煤电池归 power，云合金归 gameplay，烧钢归 industry。具体 Item 子类、模型、材质由内容模块提供，核心只声明注册位。

改为：

> 判据是「该物品是否会被两个不同模块的配方/机制同时消费」，满足的由核心 `SteelCloudMaterials` 直接注册（含 Item/Block 实现、模型、贴图、语言、配方、标签）；只有单一模块消费的留在该模块。
>
> 核心 v0.1 实际注册（命名空间 `steelcloud`，8 物品 + 1 方块）：
> - 钢系：`steel_ingot`、`steel_plate`、`steel_bearing`
> - 烧钢系：`scorched_steel_ingot`、`scorched_steel_plate`、`scorched_steel_block`
> - 板材系：`copper_plate`、`iron_plate`、`hardened_copper_mesh`
>
> 归各模块：铜缆、变压器、线圈、焦煤电池归 power；云合金归 gameplay；竹纤维、竹合金归 survival。
>
> 核心另提供创造模式物品栏 `steelcloud:materials`（`SteelCloudMaterials.MATERIALS_GROUP_KEY`），其他模块通过 `ItemGroupEvents.modifyEntriesEvent(...)` 追加物品。

理由：烧钢同时被生存（烧钢防护服）与工业（烧钢锅、烧钢液压机）消费，放在任一模块都会让另一个模块反向依赖内容模块。核心只注册「哑物品」，不带玩法逻辑，仍符合第 0 节原则 1。

影响面：本节不是接口签名变更，`SteelCloudMaterials` 的三个旧静态字段（`STEEL_INGOT` / `STEEL_PLATE` / `STEEL_BEARING`）保留原名，新增字段为增量添加，不破坏既有引用。
