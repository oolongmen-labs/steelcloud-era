# 最近变更归档（钢云纪元）

README「最近变更」只保留最近 20 条，更早的整段移到这里，按年份分段。新增归档时往对应年份末尾追加。

## 2026

### 2026-12-05（蒸汽机：核心 + 铜水管）

- 新增工业模块第一批内容：`steam_engine_core`（方块 + 方块实体 + 状态读数）与 `copper_water_pipe`（六面自动连接的水管）。
- 熔炉改造走 Mixin（`AbstractFurnaceBlockEntityMixin`）：在 `tick` 的 HEAD 判断绑定关系，命中则接管整套燃烧/进度逻辑。原因是原版 `canAcceptRecipeOutput` 是静态方法、拿不到方块实体，且空输入槽直接返回 false——不接管的话进度条永远不动。燃料消耗、岩浆桶返还仍照抄原版规则。
- 水耗从「1,000 kJ 1 级」下调到 **2,500 kJ 1 级**，并引入水管从开放水域自动补水（1 级/秒/核心）；水不再是需要频繁手动维护的资源。
- 「开放水域」按原版钓鱼的 open water 口径落地为：水源方块 + 向下 3 格水源 + 上方 2 格通透 + 附近存在 3×3 纯水源窗口。第 4 条是必须的：取水口天然贴岸，若要求「接触格四周 3×3 都是水」则永远判定失败。
- 管道不能用 `nonOpaque()`：它会把方块标成非固体，流动水会当成空位直接覆盖。改为保留 solid、只关遮光与窒息，并实现 `FluidFillable` 返回 false，让水绕开管道。
- 新增 `tools/gen_industry_textures.py` 生成两张 16×16 方块贴图；`docs/INDUSTRY.md` 记录结构、数值、判定规则、NBT 与验收命令。
- 服务端实测：单炉 25 kJ/s；加第二台炉子后 η=1.15、57.5 kJ/s；拆核心后锅炉自动解绑回到原版行为；2×2 水坑取水口数为 0。

### 2026-12-05（贴图全量重做：物品 / 盔甲 / 方块）

- **全部物品贴图改为原版骨架 + 本模组配色**。新增 `tools/gen_item_textures.py`：从原版客户端 jar 里取出锭、盔甲、纸、绳等贴图当模板，按亮度把像素重映射到各材质色阶，形状/描边/明暗结构因此都是原版的。重新生成：
  ```bash
  unzip -o -q <minecraft-client>.jar 'assets/minecraft/textures/item/*.png' \
    'assets/minecraft/textures/models/armor/*.png' -d /tmp/vanilla
  python3 tools/gen_item_textures.py --vanilla /tmp/vanilla/assets/minecraft/textures
  ```
- 锭：`steel_ingot`/`aluminum_ingot` 用原版铁锭轮廓，`aluminum_alloy_ingot` 用金锭轮廓（和铝锭区分外形），`bamboo_alloy_ingot` 用铜锭轮廓，`scorched_steel_ingot` 用下界合金锭轮廓压黑。
- 板材（`steel_plate`/`scorched_steel_plate`/`copper_plate`/`iron_plate`）：原版没有对应形状，手绘带倒角的薄板 + 一道斜向反光，四种材质只换色阶。
- 零件：`steel_bearing` 手绘圆环（内外倒角 + 左上来光 + 轴孔）；`hardened_copper_mesh` 手绘 12×12 编织网片。
- `glorynight_stone` 用紫晶碎片轮廓改成夜紫→冷白；`bamboo_fiber` 用原版线团轮廓改竹绿；`wallet` 手绘对折皮夹（缝线 + 金扣）；`business_license` 手绘竖版文书（米色纸面 + 四行字 + 右下红章）。
- **盔甲物品图标**全部用原版同部位图标重上色：竹纤维=皮革甲、竹合金=锁链甲、铝合金=铁甲、石英=钻石甲、铜=铁甲改铜、防护服=皮革胸甲、烧钢防护服=下界合金胸甲。
- **穿戴模型贴图**（`textures/models/armor/*_layer_1/2.png`）改用原版 `leather`/`iron`/`diamond`/`netherite` 的护甲 UV 重上色，替换掉原来那几条纯色横带。
- 删掉 `assets/steelcloud-survival/textures/item/copper_*` 四张重复贴图（铜盔甲实际用 `minecraft:item/copper_*`）。
- **辉夜石重做（深靛玉髓版）**：先前两版分别套了紫水晶碎片和燧石的轮廓，都会和原版物品撞形。现在完全手绘：椭圆垫形弧面（通透深靛，边缘收暗、左上来光），内部两层发光斑——大范围柔光晕 + 偏下的近白亮核；底边留一圈透光、左上三像素高光。`tools/gen_item_textures.py` 的 `glorynight()` 不再依赖任何原版模板，16px 下与紫水晶碎片、燧石都不会混。
- 货币 `caihongcity:chb*` 面额贴图未动：那套由 `tools/gen_currency_textures.py` 生成且上一轮已验收，改动会牵连彩虹市仓库。

### 2026-12-05

- **方块贴图重做（原版风格）**：此前的 `aluminum_block` / `aluminum_alloy_block` / `scorched_steel_block` 是"灰底＋一条白斜线"，矿石是"灰底＋斜线"，完全不像原版。现在全部以原版贴图为骨架重绘，16×16、无抗锯齿、无渐变：
  - `aluminum_ore` / `deepslate_aluminum_ore`：直接沿用原版 `iron_ore` / `deepslate_iron_ore` 的石头（深板岩）底与矿斑形状，只把矿斑颜色换成铝锭的青银配色 → 摆进矿洞和原版矿石同一套观感
  - `aluminum_block` / `aluminum_alloy_block`：以原版 `iron_block` 的金属条纹结构为底，做色调＋对比度调整，铝偏亮冷银、铝合金偏深钢蓝，两块放一起能分清
  - `scorched_steel_block`：以原版 `netherite_block` 结构压黑，留三粒暗橙火星，像烧过一遍的钢
  - `bamboo_alloy_block`：以原版 `gold_block` 结构改竹绿金属色，叠竖向竹节纹
  - 生成脚本思路留在提交说明里：取原版贴图 → 结构保留、按亮度重映射到本模组物品的配色（配色直接从 `aluminum_ingot` 等物品贴图采样，保证方块与锭同色系）

### 2026-12-04

- **共享材料改为按需注册**：核心不再无条件塞一堆材料。钢系 / 烧钢系 / 板材系 / 铝系只在装了 `steelcloud-survival` 或 `steelcloud-industry` 时注册（`SteelCloudMaterials.MATERIAL_CONSUMERS`，判定走 `FabricLoader.isModLoaded`）；只装核心时创造页签只剩辉夜石，图标也随之退回辉夜石。
- **辉夜石 `steelcloud:glorynight_stone` 补注册**：模型与贴图早就在 `assets/steelcloud`，但 Java 里从未注册、语言文件也没有键。现在永远注册（不依赖任何子模块），补上中英文名。
- **铝矿脉跟着开关**：铝系不注册时 `SteelCloudWorldGen` 直接跳过 `addFeature`，避免生物群系挂上指向未注册方块的矿脉。
- **生存线 12 件盔甲/防护服的模型命名空间纠正**：`ArmorItems` 注册的是 `steelcloud:*`，模型却放在 `assets/steelcloud-survival/models/item/`、语言键写成 `item.steelcloud-survival.*`，游戏内会缺模型并显示原始键。模型已搬到 `assets/steelcloud/models/item/`，语言键统一为 `item.steelcloud.*`。
- **补两件穿戴贴图**：`protection_suit` 与 `scorched_suit` 只有物品图标，没有 `textures/models/armor/*_layer_1/2.png`，穿上会是紫黑格。已按既有配色补 64×32 两套。
- **每个模块加图标**：`assets/<mod id>/icon.png`（128×128）+ `fabric.mod.json` 的 `icon` 字段，共 core / survival / industry / society / transport 五个。核心 icon 放在 `assets/steelcloud-core/`（mod id）而不是 `assets/steelcloud/`（物品命名空间）。
- 审计脚本口径：注册 id ↔ `assets/*/models/item/*.json` ↔ `layer0` 贴图 ↔ 语言键，全部对上；`docs/CORE_API.md` 3.1 已按新规则改写。

### 2026-12-05 传动轴与飞轮：机械能开始能「送出去」

- 新增 `steelcloud-industry:drive_shaft`（钢制传动轴）：六面自动互连，无方块实体，右键无交互。
- 新增 `steelcloud-industry:flywheel`（飞轮）：20,000 kJ 容量、0.5 kJ/s 轴承自放电，右键读储能/充满度/输入速率。
- 能量传输由**核心单点驱动**：结构变化时 BFS 缓存「轴段数 + 负载坐标」，每 tick 按缓存推送 200 kJ/s，损耗 2% + 0.2%/段（上限 20%）。铺 100 段轴也只有核心一个 tick 源。
- 抽出 `ConnectorBlock` 基类，水管与传动轴共用六向连接与形状缓存（64 份位掩码缓存，避免每次射线检测做并集）。水管逻辑行为不变，仅重写为继承基类。
- 新增 `MechanicalEnergyConsumer` 接口与 `ShaftNetwork` 扫描；飞轮同时实现存储与负载两个接口。
- 踩坑：飞轮「输入速率」最初按 tick 累计，蒸汽机按圈结算是脉冲式产出，峰值被报成 180 kJ/s；改为一秒净增量后显示 55~65 kJ/s，与实测均值一致。
- 命令新增 `/steelcloud industry flywheel <x y z>`，并补进 README「调试命令」章节（该章节此前只列了社会模块，工业的 steam 命令一直缺登记）。
- 实测（dev 服务端，2 段轴 + 1 飞轮）：`Drive: 2 shafts, 1 loads, loss 2.4%`，核心能量长期贴近 0，飞轮 15 秒从 7,474 涨到 8,307（≈56 kJ/s），与 57.5 kJ/s × 97.6% 理论值吻合。
