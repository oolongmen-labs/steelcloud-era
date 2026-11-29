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

---

## 8. 社会与市场接口（society 第一批）

### 8.1 PaymentService 新增重载

```java
PaymentResult payToInventory(ServerPlayerEntity payer, Inventory payeeInv,
                             Vec3d payeeDropPos, Identifier currencyId, long amount);
```

原 `PlayerInventory` 版本保留不变（内部委托给新方法）。用途：售货员现金盒、公司现钞箱这类非玩家持有者。
语义完全一致：净转移 + 两阶段 DP，找零由收款方库存出，溢出掉落带 `pickupDelay=10`。

### 8.2 市场与售卖白名单

```java
// api/market/ItemKnowledgeService
boolean isKnown(Item item); void markKnown(Item item); int knownCount();

// api/market/MarketPriceService
int WINDOW = 10;
void recordTrade(Item item, long unitPrice);
OptionalLong averagePrice(Item item);   // 无成交 → empty
OptionalLong priceOf(ItemStack stack);  // 均价 → 村民基准价 → empty
int tradeCount(Item item);

// api/market/SalePolicyService（白名单制，默认不售）
boolean isWhitelisted(ItemStack stack);
boolean isSellable(ItemStack stack);                    // 白名单 && !硬性拒绝
void registerSource(Identifier key, int priority, Predicate<ItemStack> test);
boolean unregisterSource(Identifier key);
void addItem(Identifier itemId);                       // 运行期生效，不持久化
boolean removeItem(Identifier itemId);
Set<Identifier> whitelistedItems();
int reload();                                          // 重读内置名单 + 配置文件
```

约定：
- 成交记录只记**非政府交易**；政府售价不进入均价样本，避免自己影响自己。
- 白名单来源三处合并：内置数据 `data/steelcloud-society/sale_whitelist.json`、配置 `config/steelcloud-society-sale-whitelist.json`、模组 API。三者的 `items` / `tags` / `keywords` 是并集关系，不再有优先级判定。
- 硬性拒绝（货币、钱包、附魔、空气）在核心/社会实现里兜底，任何白名单来源都无法放行。
- 核心不含具体物品，默认名单属于数据。

### 8.3 公司

```java
// api/society/CompanyRecord
record CompanyRecord(UUID id, String name, String description, UUID owner, long createdAt, long assets)

// api/society/CompanyService
UUID create(UUID owner, String name, String description, long initialAssets);
Optional<CompanyRecord> get(UUID companyId);
Collection<CompanyRecord> getAll();
List<CompanyRecord> getByOwner(UUID owner);
boolean isOwner(UUID companyId, UUID player);
boolean nameTaken(String name);
long assets(UUID companyId);
boolean depositAssets(UUID companyId, long amount);
boolean withdrawAssets(UUID companyId, long amount);
int stockOf(UUID companyId, Item item);
boolean addStock(UUID companyId, Item item, int count);
boolean removeStock(UUID companyId, Item item, int count);
OptionalLong priceOf(UUID companyId, Item item);
void setPrice(UUID companyId, Item item, long price);
CompanyWallet walletOf(UUID companyId);
```

约束：一名玩家可建多个公司；名称 2-20 字符、全局唯一（忽略大小写）；`create` 参数非法抛 `IllegalArgumentException`。
`assets` 是账面数字，现钞在 `CompanyWallet` 里，两者不重复计。

### 8.4 虚拟账户

```java
// api/society/VirtualAccountService
UUID create(UUID owner);
Optional<UUID> ownerOf(UUID accountId);
boolean pay(ServerPlayerEntity payer, UUID accountId, Identifier currencyId, long amount);
long balance(UUID accountId);
long settle(UUID accountId);   // 余额 → 归属者账户，然后销毁
void discard(UUID accountId);  // 直接销毁（失败回滚）
```

所有“模拟网络支付”的收款方都应当用虚拟账户：一次性业务创建即销毁，长期业务（公司）按公司 id 建常驻账户。

### 8.5 售货员

```java
// api/society/SalespersonService
UUID spawn(ServerWorld world, BlockPos workstation, BlockPos counter, String department, UUID companyId);
boolean remove(UUID salespersonId);
Optional<SalespersonSnapshot> find(UUID salespersonId);
List<SalespersonSnapshot> list();
boolean restockNow(UUID salespersonId);

// api/society/SalespersonSnapshot
record SalespersonSnapshot(UUID id, String department, UUID companyId, BlockPos workstation,
                           BlockPos counter, boolean restocking, long cashValue, int stockKinds)
```

实体实现属于社会模块，其它模块（结构生成）只依赖这个接口；`department` 取 `treasury` 或 `company`。
