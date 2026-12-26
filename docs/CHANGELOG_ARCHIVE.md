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

### 2026-12-05 机械能模型重写 + 液压机

- **传动轴几何重做**：去掉六面互连和六个布尔属性，改成 `axis` + `end`；只从两端接轴、四侧忽略、不能转向（转向留给转向齿轮箱）。一段最多 64 格。
- **每段只有首尾两个方块实体**：`createBlockEntity` 在中段返回 null，端点降级时手动 `WorldChunk.removeBlockEntity`；端点升级由 `setBlockState` 自动补建。一条 100 段轴从 100 个 BE 降到 2 个。
- **链条结构**：不存方块列表，只在方块更新时从该格沿 `axis` 双向重扫首尾（`ShaftSegments`，带重入保护）；每格只记自己的上游（端点存 `peer`）。
- **能量改成拉力式**：新增 `MechanicalEnergyProvider`；蒸汽机不再主动推送（`ShaftNetwork` 推送逻辑删除），改为被下游 `provideEnergy` 索取。传动轴尾端向对端要、对端向产出装置要，损耗 `0.2% × 段长` 在交付时一次扣掉。
- **飞轮**：支持红石锁能（充能时不放出），改为从相邻上游拉能量。
- **液压机**：新方块 + 方块实体 + `steelcloud-industry:pressing` 配方类型；漏斗进料/出料、必须接传动轴、单件耗能与转速缩放；贴图 `hydraulic_press.png`。
- **新命令**：`/steelcloud industry shaft <pos>`、`/steelcloud industry press <pos>`。
- 服务端实测（dev server）：4 段轴 → 中段 `data get` 报「不是方块实体」、两端 `peer/length 4`；蒸汽机 25 kJ/s → 4 段轴 → 液压机，5 个钢锭全部压成钢板；飞轮灌 20,000 kJ 供能同样通过。

### 2026-12-05 机械动力兼容第一件：机械联轴器（单向 kJ → SU）

- 新增兼容模块 `steelcloud-industry` 内的 `compat.create` 包：`CreateCompat`（注册）、`MechanicalCouplingBlock`、`MechanicalCouplingBlockEntity`。
- 新增方块 `steelcloud-industry:mechanical_coupling`（机械联轴器）+ 16×16 贴图（`tools/gen_industry_textures.py` 增加 `mechanical_coupling()`，可重跑覆盖）。
- 换算口径：单台 **100 kJ/s 上限** → `100 × 5.12 = 512 SU/s`，扣 **10%** 机械损耗，固定 **32 RPM**（`capacity = 461 ÷ 32 ≈ 14.4 SU/RPM`）；输入按 20 tick 窗口结算，避免钢云脉冲式供能导致应力跳变。
- 单向保证：联轴器只实现 `MechanicalEnergyConsumer`（吃 kJ），不提供任何把 Create 应力转成 kJ 的路径；钢云侧断料 → 应力容量归零 → Create 网络超载停摆，两边的门槛都不被越过。
- 条件注册：`SteelCloudIndustry#onInitialize` 先 `FabricLoader.isModLoaded("create")`，再用 `Class.forName` 反射进入 `CreateCompat`；未装 Create 时日志打印「跳过联轴器等兼容内容」，`/setblock` 该方块失败但不报错。
- 新增主模块标记接口 `MechanicalPortBlock`，`DriveShaftBlock` 只认接口不认 Create 类，避免主模块被兼容代码污染。
- 构建：新增 `tools/prepare_create_compat.py` + Gradle 任务 `prepareCreateCompat`，下载钉死的 Create `6.0.8.1+build.1744-mc1.20.1`（MIT），用 tiny-remapper 把外层 jar 与 22 个内嵌 JiJ 依赖从 intermediary 重映射到 yarn named，输出 `build/create-compat/named` 作 `compileOnly`；产物不进 jar、不分发。
- 配方门槛：钢板 ×2 + 钢制轴承 ×2 + `create:andesite_casing`；掉落表与配方均挂 `fabric:mod_loaded create`。
- 命令新增 `/steelcloud industry coupling <x y z>`，与右键读表同源（走主模块的 `MechanicalPort` 接口，命令层不认识 Create 类）。
- 工程版本随之上调：`loader_version` 0.15.11 → **0.17.2**、`fabric_version` 0.92.2 → **0.92.6+1.20.1**（Create 6.0.8.1 的硬性要求，低于它 Create 直接拒绝加载）。
- 实测（dev 服务端 + Create 6.0.8.1）：单锅炉 25 kJ/s → 联轴器 `Input 24.4/100 kJ/s`、`Output 112 SU @ 32 RPM`，Create 网络 `Capacity 112.4`；拆掉锅炉一秒后窗口清零、`Capacity` 归 0。
- 踩坑：应力容量必须同时写 BE 的 `capacity` 字段再 `notifyStressCapacityChange`，只 notify 的话 Create 的 NBT / 护目镜仍读 0。
- 踩坑：蒸汽机按 10 秒一圈脉冲供能，1 秒采样会让容量在 460/0 之间跳；改成 10 秒滑动平均后稳定在 112 SU。
- 修掉一条启动噪音：不再把联轴器写进原版 `mineable/pickaxe` 标签（未装 Create 时会刷 `missing references`），改用掉落表的 `match_tool -> #minecraft:pickaxes`，行为不变、控制台干净。
- 文档：`docs/INDUSTRY.md` 新增 §9「机械动力（Create）兼容」，含三条红线、换算表、条件注册原理与双环境验收命令。
- 踩坑：Create 发布 jar 是 JiJ 大包，Loom 只重映射外层，内层仍是 intermediary，javac 会逐层报缺类（`CustomRenderBoundingBoxEntity` → `VirtualBlockEntity` → `RenderDataBlockEntity`）；必须把内嵌 jar 也重映射。
- 踩坑：Gradle 8 下 `remapSourcesJar` 会隐式读取 `compileOnly` 文件树，需显式 `dependsOn prepareCreateCompat`。

### 2026-12-06 传动轴取能口收紧 + 单格段修复

- `MechanicalEnergyProvider` 增加 `canConnect(face)` / `provideEnergy(face, …)`：传动轴端点只在自己朝外的那一面供能，四侧与对端一律拒绝；液压机、飞轮、联轴器都按面取能。侧着贴一台液压机不再能蹭能量（实测 `0.0 RPM`、`0 / 0 tick`）。
- 修 `ShaftSegments.refreshAround` 不处理“自己这一格”的问题：单独一根 1 格轴以前 `peer` 为空、下游拉不到能量。
- 段内损耗的不足 1 kJ 零头改为 `lossCarry` 累积，避免每 tick 取整把 2.5 kJ 的需求饿死；同时去掉无条件的 2 kJ/tick 预取（改成“下游最近 10 tick 要过才预取”），杜绝空转掉能量。

### 2026-12-06 检测仪 + 直贴供能确认

- 新增 `steelcloud-industry:detector`（钢云检测仪）：手持并对准装置，HUD 右上角显示其实时数据。数据由服务端 `DiagnosticProvider` 生成，经 `probe_request` / `probe_result` 回包（每玩家 4 tick 限流），客户端缓存 600 ms 后绘制。
- 已接入检测仪：蒸汽机核心、飞轮、传动轴端点、液压机、机械联轴器；新装置只要实现 `DiagnosticProvider` 就自动支持。
- 新增 `/steelcloud industry probe <x y z>`：与 HUD 同源的服务端读表命令。
- 确认并实测：液压机**直接贴蒸汽机核心**（中间没有传动轴）可以工作——产出装置本身也是 `MechanicalEnergyProvider`，下游照常拉取，3 个钢锭压成 3 块钢板。

### 2026-12-06 社会：政府物价表 + 收购 + 定时解锁

- 新增 `PriceTableService` 实现（`PriceTableServiceImpl`）与数据 `data/steelcloud/prices.json`（37 项，v1.0.0）：政府柜台买卖都只认这张表，**价格不再由近期成交均价生成、也不再随成交变化**。表项 `{buy, sell}` 两个价，`banned` 列表强制禁售；表里没有的物品政府不买不卖。
- 政府柜台成交不再回写 `MarketPriceService.recordTrade`（政府直营不管市场）；企业自定价柜台仍按市场价样本走。
- 新增政府收购：售货员**潜行 + 右键**卖出手中整组，或 `trade sell`。收购价 = 物价表 `sell`；门槛是「该物品曾经出现在玩家背包里」（新增 `ItemOwnershipService`，与配方书解锁无关）；货款从政府账面支出，账上不够则拒收；扣货后付款失败会把货和政府款都退回。
- 新增定时解锁：`UnlockScheduler` 每 `unlock.interval_ticks`（默认 12000）随机把一个「白名单内、有价、未解锁、配方里已有已知原材料」的物品标为已知，让货架慢慢铺开；`unlock.enabled=false` 可关。
- 售货员补货选品的价格判定改为「政府看物价表、企业看市场价」，与成交口径一致。
- 新增调试命令：`society price|unlock|debug know`、`trade sell|price`，全部登记进本节上方「调试命令」。
- 实测（开发服）：物价表加载 37 项 / 禁售 6 项；`trade price` 走表；把 `coal` 标为已知后定时器自动解锁 `minecraft:torch`（候选 1 项）。

### 2026-12-06 售货员交易界面 + 收购清单 + 价格表补全

- 右键售货员直接打开交易界面：左栏上方纵向排售卖（点买 1 / Shift 买 8），下方纵向排收购（点卖 1 / Shift 卖整组）；不再需要潜行右键。
- 每个售货员实体每轮补货抽 **8 种售卖（`clerk.item_kinds`）+ 8 种收购（新增 `clerk.purchase_kinds`）**，收购只收清单内物品；两个清单都随实体 NBT 存档。
- 收购价统一为买价的 **90%**（`buy × 90 / 100`，向下取整），改规则只需改代码常量；数据文件只填 `buy`。
- 物价表补全：白名单 39 件逐件定价，并支持 `tag_prices`（原木 8 / 木板 4 / 羊毛 10 / 煤炭类 18 / 基础石 2 / 树苗 6）兜底整族价格；`prices.json` 升到 v1.1.0（49 项 + 6 组标签价）。
- 定时解锁默认周期改为 **36000 tick**，新增 `/steelcloud society unlock interval <ticks>` 写回配置并立即生效。
- 实测（开发服）：物价表 `49 项 + 6 组标签价`；`iron_ingot` 买 40 / 收 36，`oak_log` 8/7（标签价），`white_wool` 10/9；`unlock interval 5000` 写入后 `config` 立即显示 5000。

### 2026-12-06 交易界面：达上限画红叉

- 售卖 / 收购条目右侧加了一个箭头（自绘，不依赖字体），成交方向更直观。
- 当某物品**今日额度用完**（或售卖侧库存为 0）时，箭头变灰并盖一个红叉，点击不再发交易包；和原版村民界面「不可交易」的观感一致。
- 服务端在推货架时一并下发每项的今日剩余额度，成交后立即重推，所以叉会在同一屏刷新出来。
- Shift 批量买入会按剩余额度自动收窄（不浪费一次点击）。

### 2026-12-06 每日限额 + 财政 2500 + 拨款随在线人数 + 铁傀儡改掉粗铁

- 新增 `TradeQuotaService`：**每个玩家、每种物品、每个游戏日**都有买卖上限，额度按金额折算（`limit.daily_value.buy/sell`，默认各 5000 CHB），超限返回 `LIMIT_REACHED` 且不动背包 / 不扣钱。计数在存档 `Limits` 段，跨日清零。铁锭每天约 156 件、钻石约 6 件。
- 政府起始资金 1000 → **2500**（仅新存档）；每日清晨拨款改为 **0 ~ 200 × 在线玩家数**，无人在线不拨。
- 覆盖铁傀儡战利品表：3~5 铁锭 → **1~2 粗铁**，必须再烧炼，刷铁机的产量与利润同时被压低。
- 新增 `/steelcloud society limits <itemId>` 查当日额度。
- 实测：`loot spawn … entities/iron_golem` 掉落 `minecraft:raw_iron ×2`；`limit.daily_value.buy/sell=5000`、`treasury.daily_income_per_player=200` 生效；0 人在线时推时间到清晨不拨款。

### 2026-12-06 物价表 v2.0：只卖不收 / 只收不卖 + 按获得难度重定价 + 政府每日拨款

- 物价表支持哨兵：`buy: -1` = 政府**只收不卖**（工业产物就是这种），`sell: -1` = **只卖不收**；`sell` 缺省仍是 `buy×90%`。
- 钢云工业产物改为「只收不卖」：钢锭收 45、钢板 52、轴承 260、烧钢锭 120、烧钢板 128、铜板 22、铁板 44、硬化铜网 48；政府货架不会出现它们。
- 全表按「出现率 + 燃料 + 加工步数」重定价（v2.0.0，77 项 + 10 组标签价 + 8 项显式收购价）：木头 6/木板 2、石 2~3、玻璃 5、砖 15、煤 24（8 次烧炼 × 3）、铁锭 36、铜锭 18、桶 108（3 铁）、灯笼 38、面包 18（3 麦）、干草块 54、书 30。
- **绿宝石、辉夜石从物价表移除**，并删掉「村民报价 × 绿宝石汇率」的整段兜底：三套货币体系互不兑换，政府既不收也不卖。
- 政府每个游戏日清晨（`clerk.dawn_tick`）随机进账 1~200 CHB（`treasury.daily_income_min/max`），作为收购资金来源；已发款日记录在存档，重启不重发。
- 实测：`steel_ingot` 不卖 / 收 45；`iron_ingot` 36/32；`emerald` 不卖不收；`bucket` 108/97；连续两日清晨分别拨款 75 / 56 CHB。

### 2026-12-06 白名单扩容到 75 件 + 模组补价接口

- 白名单从 39 件扩到 **75 件 / 11 组标签**：补了建筑石料（石砖、深板岩、凝灰岩、方解石、玄武岩、砂岩、泥砖……）、木制楼梯/台阶、陶瓦、作物与杂物（甘蔗、竹、海带、南瓜、蜂蜜块、粘液球、火药、骨头、墨囊……）。
- 物价表升到 v1.2.0：**89 项 + 10 组标签价**，白名单 75 件全部有价，低价物品统一不低于 2 CHB（避免 90% 向下取整后收购价为 0）。
- 新增 `PriceTableExtension`：其它模组可在初始化时 `addItemPrice` / `addTagPrice` 给自带物品补价，收购价仍自动 ×90%，且不随数据文件重载丢失。
