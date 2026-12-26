钢云纪元：核心 API 文档
 
文档版本：1.0.0（随 `mod_version` 同步，规则见 `docs/VERSIONING.md`）
目标平台：Minecraft 1.20.1 / Fabric Loader + Fabric API
维护者：拉面、乌龙
更新规则：任何接口签名变更必须先改本文档，再改代码；提交信息中引用本文档章节号。版本说明：1.x 期间文档版本与 `mod_version` 保持一致（当前 1.0.0），接口语义变更按 `docs/VERSIONING.md` 递增；修订直接在本文档内进行，不维护历史副本。
 
0. 设计原则
1. 核心只放契约，不放玩法实现。 接口在这里定义，实现由各模组提供。
2. 核心不依赖 Create、MTR、TACZ、Aether 等外部模组。 外部模组只出现在 compat 或对应功能模块。train 模组作为 Create 附属，由它负责与 Create 的适配，核心不感知 Create。
3. 服务端权威。 经济、死亡、限额、列车状态等关键数据以服务端为准，客户端只做展示。
4. 所有接口通过服务注册表获取，不直接 new 实现类。
5. YAGNI。 只把"除实现模块外还有其他模块需要调用"的契约放进核心。内部使用的概念（如列车线路、站点、时刻表）留在实现模块，不预先抽象。 
 
1. 包结构
com.steelcloud.core.api
├── SteelCloudServices              // 服务注册表入口
├── ServiceUnavailableException
├── SteelCloudRegistry              // 注册辅助
├── NbtKeys                         // NBT 键常量
├── train
│   ├── TrainService
│   ├── TrainSpec
│   ├── TrainSnapshot
│   ├── TrainLifecycleListener
│   ├── TrainStorageService
│   └── StoredTrain
├── economy
│   ├── EconomyService
│   ├── NoSuchAccountException
│   ├── TransferResult
│   ├── DailyLimit
│   └── PriceTableService
├── trade
│   ├── TradeCounter
│   ├── TradeQuote
│   ├── TradeStatus
│   ├── TradeOutcome
│   └── TradeService
├── currency
│   ├── Denomination
│   ├── CurrencySpec
│   ├── CurrencyService
│   ├── PaymentResult
│   └── PaymentService
├── health
│   ├── HealthService
│   ├── HealthThreshold
│   └── HealthChangeListener
├── death
│   ├── DeathPipeline
│   ├── DeathHandler
│   └── DeathResult
├── item
│   ├── ItemOriginService
│   └── ItemOrigin
├── slot
│   ├── SlotService
│   ├── SlotDefinition
│   └── SlotOperationResult
├── dimension
│   ├── DimensionTravelService
│   └── DimensionTravelRule
├── compat
│   └── ModCompatService
├── data
│   ├── DataTableService
│   ├── DataTableCodec
│   └── DataTableException
├── persistence
│   └── SteelCloudPersistentState
├── network
│   └── NetworkChannels
└── util
    └── ServerThreadAssert

com.steelcloud.core.impl
├── registry
├── network
├── config
├── persistence
├── command
├── test
├── currency
├── trade
└── content.materials
 
 
2. 接口清单
 
2.1 TrainService
 
定位：列车实体的统一查询与生成入口。
解决什么问题：玩法、经济、交通内容模块不应该直接 import Create 或 train 模组的 Create contraption 类。它们只通过这个接口说"给我生成一列车""这节车现在在哪"。
由谁实现：Create 附属的 train 模组。
由谁调用：掠夺者专车、收缩球、交通内容、经济运输。

    public interface TrainService {
    // 在指定位置生成一列车；失败（无轨道、位置非法、实现层未加载）返回 empty
    Optional<UUID> spawnTrain(ServerWorld world, BlockPos pos, TrainSpec spec);

    boolean despawnTrain(UUID trainId);

    Optional<TrainSnapshot> getTrain(UUID trainId);

    // radius 单位为方块（blocks）
    List<TrainSnapshot> getTrainsNear(ServerWorld world, BlockPos pos, double radius);

    void addListener(TrainLifecycleListener listener);

    // 模块卸载时必须调用，防止监听器泄漏
    void removeListener(TrainLifecycleListener listener);

    // 返回 train 模组支持的列车类型 id 集合；无类型概念时返回空集
    default Set<Identifier> getAvailableBodyTypes() { return Set.of(); }
    }
 
边界：
• 不定义调度算法、时刻表、信号系统。调度、仪表板、线路、站点属于 train 模组内部，不进入核心。
• 不直接暴露 Create 的 contraption / 实体类型。
• TrainSpec 是核心定义的数据对象，包含车体类型、车厢数、初始速度等抽象字段。
• 到站事件通过 TrainLifecycleListener.onArrive(snapshot, stationName) 提供站名字符串，不暴露站点对象。 
Fabric 1.20.1 提示：实体生成走 world.spawnEntity，具体实体类型由 train 模组决定；跨维度查询需遍历 MinecraftServer.getWorlds()。 
 
2.2 TrainStorageService
 
定位：列车收纳/放出的抽象接口。
解决什么问题：收缩球需要"把一节列车存进球里，再在铁轨上放出来"，但不应该知道 Create contraption 的内部结构。
由谁实现：Create 附属的 train 模组。
由谁调用：收缩球物品、未来的列车复制/迁移工具。

    public interface TrainStorageService {
    // 收纳一节车厢/车头。传入整列编组 UUID 时返回 empty
    Optional<StoredTrain> capture(ServerWorld world, UUID trainId);

    boolean release(ServerWorld world, BlockPos railPos, StoredTrain stored);

    // 校验快照是否仍可放出（格式版本兼容、车体存在）
    boolean validate(StoredTrain stored);
    }
 
边界：
• StoredTrain 必须可序列化为 NBT，支持跨维度携带。
• 一次只收纳一节车厢或一个车头，不处理整列编组。
• 不负责收缩球的物品逻辑和 GUI，只负责列车快照。 
Fabric 1.20.1 提示：StoredTrain 建议用 NbtCompound 实现 writeNbt/readNbt，不要依赖 1.20.5+ 的 Data Components。 
 
2.3 EconomyService
 
定位：玩家账户余额与转账的统一入口。这是数字余额系统，与物理货币（2.28–2.30）是两套独立系统，桥接由业务模块（银行）完成。
解决什么问题：政府账户结算、转账税、限额查询、成就奖励都可能改余额，必须走同一套服务端权威逻辑。
由谁实现：economy 模块（当前仓库尚无实现；调用方请用 `SteelCloudServices.find()` 并容忍缺失，tick 内直接 `get()` 会崩服）。
由谁调用：政府 NPC、转账命令、成就系统、调试命令。

    public interface EconomyService {
    // 未注册 UUID 抛 NoSuchAccountException
    long getBalance(UUID playerId);

    boolean withdraw(UUID playerId, long amount, String reason);
    boolean deposit(UUID playerId, long amount, String reason);

    // 语义：从发送方扣 amount，收款方收 (amount - tax)，tax = 5% * amount（向下取整）
    TransferResult transfer(UUID from, UUID to, long amount);

    DailyLimit getDailyLimit(UUID playerId);

    // 返回是否实际发生了重置
    boolean resetDailyLimitsIfNeeded();
    }
 
边界：
• 不实现税率规则、禁售表、物价计算，这些属于 economy 实现层。
• 所有方法必须在服务端线程调用。
• reason 用于审计日志，不参与业务判断。
• amount 为负值时视为非法参数，withdraw/deposit 返回 false，transfer 返回 Rejected。 
Fabric 1.20.1 提示：数据持久化用 PersistentState 子类，存在主世界 overworld 的 PersistentStateManager 中。 
 
2.4 PriceTableService
 
定位：物价表读取接口。
解决什么问题：政府购买/售出、成就"我全都要"估值、调试命令都需要查价，但物价数据不应硬编码在多个模块。
由谁实现：核心自带 `PriceTableServiceImpl`（`com.steelcloud.core.impl.economy`），数据来自 data/steelcloud/prices.json（内置资源，随 jar 走）。
由谁调用：政府 GUI、交易逻辑、测试。

    public interface PriceTableService {
    OptionalLong getBuyPrice(ItemStack stack);   // 政府卖给玩家的价格
    OptionalLong getSellPrice(ItemStack stack);  // 政府从玩家收购的价格
    boolean isTradeable(ItemStack stack);        // 价格 > 0 且不在禁售状态
    String getTableVersion();                    // 语义版本号，如 "1.0.3"，与 xlsx 源文件对应
    OptionalInt getDailyCap(ItemStack stack, boolean buy); // 可选：条目级每日件数上限，empty = 未配
    }
 
边界：
• 只读，不提供修改价格的方法。
• 禁售状态由 economy 实现层结合 ItemOriginService 判断，接口只暴露结果。
• 物价表版本必须与 xlsx 源文件版本对应。
• 对空栈（stack.isEmpty()）：getBuyPrice/getSellPrice 返回 OptionalLong.empty()，isTradeable 返回 false。
• `PriceTableExtension` 是运行期补价的唯一入口：`addItemPrice(id, buy)` 只补买价（收购价 = 90%）；`addItemPrice(id, buy, sell)` 可显式指定收购价，`sell=-1` 表示政府不收（只卖不收）。补价不随数据重载丢失。
• `getDailyCap` 是限额服务选用的可选信息：返回 empty 表示该物品没配件数上限，由限额实现按金额折算。 
• 政府定价就是这张表，不参考市场成交价，成交也不会反过来改表（政府直营不管市场）。

数据格式（`data/steelcloud/prices.json`）：

    {
      "version": "1.0.0",
      "items": {
        "minecraft:iron_ingot": { "buy": 24, "sell": 12 },
        "steelcloud:steel_ingot": { "buy": 60, "sell": 30 }
      },
      "banned": ["minecraft:bedrock"]
    }

• `buy` = 政府卖价；写 `-1` 表示「政府不卖、只收」。
• `sell` 可选：缺省按 `buy × 90 / 100`；写 `-1` 表示「政府不收、只卖」；写正数则覆盖默认比例。
• `daily_cap` 可选：该物品每个玩家、每个游戏日的成交件数上限。写数字 = 买卖同额；写对象可分别设 `buy` / `sell`，
  例如 `"daily_cap": { "sell": 96 }`。配了的方向直接按件数生效，没配的方向仍由 `limit.daily_value.*` 按金额折算；
  `0` 表示该方向禁止成交。完整规则见 `docs/SOCIETY.md` §5.5。
• `tag_prices` 是整族兜底价（按物品标签匹配），用于原木/木板/羊毛这类同价物品。
• `banned` 里的物品不论价格一律不可交易。
• 改表后需重启（实现类在构造时读表，另有 `reload()` 供后续接 `/steelcloud reload`）。

2.4.1 ItemOwnershipService 

定位：「曾经拥有过」记录，供政府收购设门槛。
与 ItemKnowledgeService 分开：知识库会把配方书里见过的产物也算进去，收购只认背包里真的出现过。
实现方：society 模块（落在统一存档的 `Owned` 段，单调只增）。
 
2.5 HealthService
 
定位：健康值（0%–100%）的读写与阈值事件。
解决什么问题：雨衣、细雪、饥饿、金苹果、幸运药水、死亡优先级都涉及健康值，需要统一入口。
由谁实现：health 模块（或 gameplay 内的健康子模块）。
由谁调用：环境伤害逻辑、食物效果、死亡管线、HUD。

    public interface HealthService {
    float getHealth(ServerPlayerEntity player);          // 0.0–100.0
    void setHealth(ServerPlayerEntity player, float value);
    void addHealth(ServerPlayerEntity player, float delta, String reason);
    HealthThreshold getThreshold(ServerPlayerEntity player); // NORMAL / WEAK / CRITICAL / DEAD
    void addListener(HealthChangeListener listener);
    void removeListener(HealthChangeListener listener);
    }
 
边界：
• 不处理饥饿、细雪、淋雨的具体伤害来源，由调用方计算 delta。
• =0% 时触发死亡由 DeathPipeline 统一处理，不在这里直接 kill。
• 仅生存/冒险模式生效，创造模式 getHealth 返回 100。
• 写操作约定：创造模式 / 已死亡玩家调用 setHealth、addHealth 静默忽略，不抛异常；数值钳制到 [0, 100]；setHealth 和 addHealth 均触发监听器（setHealth 在值实际变化时触发）。 
Fabric 1.20.1 提示：玩家附加数据用 Cardinal Components API 的 Component，或自己用 PersistentState + UUID 映射。前者更方便同步到客户端。 
 
2.6 DeathPipeline
 
定位：统一死亡触发管线。
解决什么问题：灵魂绑定、死亡不掉落图腾、原版不死图腾、keepInventory、/kill、健康值归零，这些触发顺序如果分散在各模块，必然冲突。
由谁实现：core.impl.death。
由谁调用：ServerPlayerEntity 死亡事件、健康值归零、/kill 命令钩子。

    public interface DeathPipeline {
    void registerHandler(DeathHandler handler);
    DeathResult process(ServerPlayerEntity player, DamageSource source);
    }

    public interface DeathHandler {
    int priority(); // 数值越小越先执行
    Optional<DeathResult> handle(ServerPlayerEntity player, DamageSource source);
    }
 
process 返回值消费方式：
• 若管线结果或任意 handler 返回 DeathResult.Cancelled(hp)：取消死亡事件，将玩家血量置为 hp。
• 若最终为 DeathResult.Proceed()：走正常死亡掉落。
• 管线按 priority 升序调用每个 handler，遇到第一个返回 Optional.of(...) 的 handler 就终止并返回其结果；若全部返回 empty，返回 Proceed()。 
建议优先级顺序（文档锁定，代码实现可调）：
1. keepInventory 检查（直接取消掉落，灵魂绑定休眠）。
2. 原版不死图腾（副手优先）。
3. 死亡不掉落图腾（取消死亡事件，血量置 1）。
4. 灵魂绑定（对每件物品做耐久三层判定）。
5. 正常死亡掉落。 
边界：
• 不实现具体物品逻辑，只编排顺序。
• 每个 handler 返回 Optional.empty() 表示"我不处理，交给下一个"。
• 所有判定必须在服务端完成。 
 
2.7 ItemOriginService
 
定位：物品来源追踪。
解决什么问题：经济规则要求"村民交易获得的物品不得卖给政府"，但物品栈本身不带来源信息，需要核心统一记录。
由谁实现：core.impl.item。
由谁调用：economy 的售卖逻辑、调试命令、审计日志。

    public interface ItemOriginService {
    ItemOrigin getOrigin(ItemStack stack);           // 未知时返回 UNKNOWN
    void markOrigin(ItemStack stack, ItemOrigin origin);
    boolean isSellableToGovernment(ItemStack stack); // 综合来源与禁售表
    }

    public enum ItemOrigin {
    CRAFTED, VILLAGER_TRADE, WANDERING_TRADE, LOOT, MOB_DROP, UNKNOWN
    }
 
打标时机（实现层必须覆盖以下事件）：
• 合成完成事件 → CRAFTED
• 村民交易完成事件 → VILLAGER_TRADE
• 流浪商人交易完成事件 → WANDERING_TRADE
• 战利品箱打开、怪物掉落拾取 → LOOT / MOB_DROP 
边界：
• 只记录来源，不判断价格。
• 来源标记不通过工作台复制传播，合成产物强制 CRAFTED，无论原料来源。
• 对空栈：getOrigin 返回 UNKNOWN，markOrigin 为 no-op，isSellableToGovernment 返回 false。 
Fabric 1.20.1 提示：1.20.1 没有原生 Data Components，用 Cardinal Components 的 ItemStack 组件，或 NBT 子标签 steelcloud:origin。前者更干净，后者更省依赖。 
 
2.8 SlotService
 
定位：扩展槽位注册与查询。
解决什么问题：短刃专属槽、旗帜槽、雨衣槽都需要"额外槽位"，但每个槽的规则不同，核心只提供注册和查询框架。
由谁实现：core.impl.slot。
由谁调用：战斗模块（短刃槽）、装饰模块（旗帜/雨衣槽）、GUI。

    public interface SlotService {
    void registerSlot(SlotDefinition definition);
    Optional<SlotDefinition> getSlot(Identifier id);
    Collection<SlotDefinition> getAllSlots();

    // 返回副本，调用方修改不影响内部存储
    ItemStack getSlotItem(ServerPlayerEntity player, Identifier slotId);

    boolean setSlotItem(ServerPlayerEntity player, Identifier slotId, ItemStack stack);

    // 返回详细结果；原 setSlotItem 等价于 trySetSlotItem(...).isSuccess()
    SlotOperationResult trySetSlotItem(ServerPlayerEntity player, Identifier slotId, ItemStack stack);
    }
 
边界：
• 核心只定义"槽位存在、能存什么、是否可见"，不定义短刃缩回动画、旗帜渲染。
• 槽位数据必须随玩家 NBT 持久化。
• 互斥规则（短刃槽 vs 主手、旗帜 vs 雨衣）由对应模块监听 setSlotItem 实现。 
Fabric 1.20.1 提示：Fabric 没有 Forge 的 IItemHandler 槽位系统，需要自己维护玩家附加数据；GUI 同步用 ServerPlayNetworking 发包。 
 
2.9 DimensionTravelService
 
定位：跨维度传送统一入口。
解决什么问题：海王星 Y=500、冰溪雪原蓝冰门、未来更多维度入口，都需要"传送到某维度某坐标"，但不应各写各的 player.teleport。
由谁实现：core.impl.dimension。
由谁调用：维度模块、传送门方块、调试命令。

    public interface DimensionTravelService {
    boolean teleport(ServerPlayerEntity player, RegistryKey<World> dimension, Vec3d targetPos);

    // 玩家无坐骑时退化为普通 teleport
    boolean teleportWithMount(ServerPlayerEntity player, RegistryKey<World> dimension, Vec3d targetPos);

    void registerRule(DimensionTravelRule rule); // 例如 Y=500 触发
    }
 
边界：
• 不生成维度，不注册传送门方块。
• 只负责"安全地把玩家送过去"，包括加载目标区块、避免卡墙。
• 规则（何时触发）由调用方注册。 
Fabric 1.20.1 提示：自定义维度需要 fabric-dimensions 或数据包 dimension_type + dimension JSON；传送用 player.teleport 或 FabricDimensions.teleport。 
 
2.10 ModCompatService
 
定位：外部模组存在性与版本检查。
解决什么问题：所有模块都可能需要"Create 在不在""MTR 版本够不够"，但不应各自写 FabricLoader.getInstance().isModLoaded。
由谁实现：core.impl.compat。
由谁调用：所有需要软依赖外部模组的模块；train 模组用它检查 Create 是否加载（isLoaded("create")）。

    public interface ModCompatService {
    boolean isLoaded(String modId);
    Optional<String> getVersion(String modId);
    boolean isVersionAtLeast(String modId, String minimum);

    // 未满足时记 WARN 日志，返回是否满足；不抛异常
    boolean requireOrWarn(String modId, String minimumVersion, String featureName);
    }
 
边界：
• 只检查，不加载类。真正调用外部 API 的代码必须放在独立的 compat 类中，且用 isLoaded 保护。
• 不负责解决依赖冲突，只报告。 
 
2.11 DataTableService
 
定位：JSON/CSV 数据表的统一加载框架。
解决什么问题：物价表、禁售表、成就条件、列车路线、纹饰效果都可以是数据驱动，但不应每个模块写一套加载器。
由谁实现：core.impl.data。
由谁调用：economy、gameplay、train 等。

    public interface DataTableService {
    // 重复注册同一 id 抛 IllegalStateException；注册时记录 type 泛型签名用于后续校验
    <T> void registerTable(Identifier id, Class<T> type, DataTableCodec<T> codec);

    // 类型不符抛 ClassCastException，附带注册 type 与实际请求 type 的诊断信息
    <T> Optional<T> getTable(Identifier id, Class<T> type);

    void reloadAll(MinecraftServer server);

    Set<Identifier> getLoadedTables();

    // 表版本号，每次成功 reload 递增；调用方可据此判断缓存是否陈旧
    long getRevision(Identifier id);

    // reload 后通知参数为本次实际发生变化的表 id 集合
    void addReloadListener(Consumer<Set<Identifier>> listener);
    void removeReloadListener(Consumer<Set<Identifier>> listener);
    }
 
边界：
• 只提供加载、校验、重载框架，不定义具体表结构。
• 数据文件放 data/steelcloud/tables/<id>.json。
• 加载失败必须记录日志并阻止服务器启动（或按配置降级）。
• reload 语义：旧 getTable 返回值是不可变快照，reload 后仍可继续使用（内容为旧数据），不会失效；调用方如需最新数据应重新调用 getTable 或通过 addReloadListener 收到通知后刷新。 
Fabric 1.20.1 提示：Fabric 的 ResourceManagerHelper 可以监听数据包重载；服务端启动时手动加载一次。 
 
2.12 TrainSpec

    public record TrainSpec(
        Identifier bodyType,
        int carCount,
        double initialSpeed,
        Direction facing,
        NbtCompound customData) {

    public TrainSpec {
        if (bodyType == null) throw new IllegalArgumentException("bodyType must not be null");
        if (carCount < 1) throw new IllegalArgumentException("carCount must be >= 1");
        if (initialSpeed < 0) throw new IllegalArgumentException("initialSpeed must be >= 0");
        if (facing == null) throw new IllegalArgumentException("facing must not be null");
        customData = customData == null ? new NbtCompound() : customData.copy();
    }

    public static TrainSpec of(Identifier bodyType, int carCount);
    }
 
 
2.13 TrainSnapshot

    public record TrainSnapshot(
        UUID trainId,
        Identifier bodyType,
        RegistryKey<World> dimension,
        Vec3d position,
        float yaw,
        double speed,
        TrainState state) {

    public enum TrainState { IDLE, MOVING, ARRIVED, DESPAWNED }
    }
 
 
2.14 TrainLifecycleListener

    public interface TrainLifecycleListener {
    default void onSpawn(TrainSnapshot snapshot) {}
    default void onArrive(TrainSnapshot snapshot, String stationName) {}
    default void onDespawn(TrainSnapshot snapshot) {}
    }
 
约定：任何 addListener 必须配对 removeListener。模块卸载时清理，防泄漏。 
 
2.15 StoredTrain

    public interface StoredTrain {
    NbtCompound writeNbt(NbtCompound nbt);
    void readNbt(NbtCompound nbt);
    Identifier getTrainType();

    // 格式版本，单调递增；validate 时与 train 模组支持的 [MIN_SUPPORTED, CURRENT] 范围比对
    int getFormatVersion();
    }
 
 
2.16 TransferResult

    public sealed interface TransferResult {
    record Success(long sent, long tax, long received) implements TransferResult {}
    record InsufficientFunds(long required, long available) implements TransferResult {}
    record Rejected(String reason) implements TransferResult {}

    static TransferResult success(long sent, long tax, long received);
    }
 
不变式：sent = received + tax。 
 
2.17 DailyLimit

    public record DailyLimit(
        long purchaseLimit,
        long purchaseUsed,
        long saleLimit,
        long saleUsed) {

    public long purchaseRemaining();
    public long saleRemaining();
    public boolean purchaseExhausted();
    public boolean saleExhausted();
    }
 
 
2.18 HealthThreshold

    public enum HealthThreshold { NORMAL, WEAK, CRITICAL, DEAD }
 
具体阈值（如 WEAK < 30%、CRITICAL < 10%）由 health 实现层定义，文档不锁定。 
 
2.19 HealthChangeListener

    public interface HealthChangeListener {
    void onHealthChanged(ServerPlayerEntity player, float oldValue, float newValue, String reason);
    }
 
约定：任何 addListener 必须配对 removeListener。 
 
2.20 DeathResult

    public sealed interface DeathResult {
    record Cancelled(float remainingHealth) implements DeathResult {}
    record Proceed() implements DeathResult {}

    static DeathResult cancel(float hp);
    static DeathResult proceed();
    }
 
 
2.21 SlotDefinition

    public record SlotDefinition(
        Identifier id,
        Predicate<ItemStack> validator,
        boolean visible,
        int order,
        Text displayName) {

    public boolean accepts(ItemStack stack);
    }
 
 
2.22 SlotOperationResult

    public sealed interface SlotOperationResult {
    record Success() implements SlotOperationResult {}
    record UnknownSlot(Identifier slotId) implements SlotOperationResult {}
    record InvalidItem(ItemStack stack) implements SlotOperationResult {}
    record Conflict(Identifier conflictingSlot) implements SlotOperationResult {}

    default boolean isSuccess() { return this instanceof Success; }
    }
 
 
2.23 DimensionTravelRule

    public interface DimensionTravelRule {
    Identifier getId();
    boolean shouldApply(ServerPlayerEntity player, ServerWorld from, Vec3d pos);
    Target resolve(ServerPlayerEntity player, ServerWorld from, Vec3d pos);

    record Target(RegistryKey<World> dimension, Vec3d position) {}
    }
 
 
2.24 DataTableCodec

    public interface DataTableCodec<T> {
    T decode(JsonObject json) throws DataTableException;
    JsonObject encode(T value);
    }
 
 
2.25 DataTableException

    public class DataTableException extends RuntimeException {
    public DataTableException(String message);
    public DataTableException(String message, Throwable cause);
    }
 
 
2.26 Denomination
 
定位：单一面额的货币定义。
由谁实现：currency 模块。

    public record Denomination(int value, Item item) {
    public Denomination {
        if (value <= 0) throw new IllegalArgumentException("value must be positive");
        if (item == null) throw new IllegalArgumentException("item must not be null");
    }
    }
 
边界：value 必须为正整数。面额不强制规范（允许 1/5/20/50/100 共存），支付算法使用动态规划而非贪心。 
 
2.27 CurrencySpec
 
定位：一种货币的完整定义（显示名、符号、面额集合）。
由谁实现：currency 模块。

    public record CurrencySpec(
        Identifier id,
        Text displayName,
        String symbol,
        List<Denomination> denominations,
        /* nullable */ String nbtDenominationKey) {

    public CurrencySpec {
        // 构造时按 value 降序排序、校验唯一性
        denominations = List.copyOf(denominations);
    }
    }
 
边界：
• 面额集合按 value 降序排序后存储，调用方可直接依赖此顺序。
• 面额 value 不可重复。
• 至少包含一个面额。
• 面额值不强制规范，但实现层应在注册时记录 WARN，提示"非规范面额可能增加找零复杂度"。 
 
2.27.1 NBT 面额模式（v3.39 追加）

定位：让“同一种物品承载多种面额”，面额由物品栈 NBT 决定，而不是“一物品一面额”。

规则：
• nbtDenominationKey == null：固定面额模式，行为与旧版完全一致；同一 Item 不得对应多个面额（构造器校验）。
• nbtDenominationKey != null：NBT 面额模式，denominations 里的 value 变成“允许的面额阶梯”（仍要求 value 唯一），item 字段只用来标记该货币使用的物品，同一 Item 可以出现多次。
• 读数统一走 CurrencySpec#denominationValueOf(ItemStack)：不属于该货币返回 0；NBT 模式下缺键视为未知面额（返回 0），不猜默认值。
• 造栈统一走 CurrencySpec#createStack(int value, int count)：NBT 模式自动写入面额键。
• 堆叠：Minecraft 的 ItemStack.canCombine 用 Objects.equals 比较 NBT，不同面额的纸币天然不会合并，无需 mixin。
• 面额键用 "Denomination"（NbtKeys.DENOMINATION）。本模组的钢云铸币（steelcloud:cast_coin）就是这套；1.1.2 起不再为彩虹市 caihongcity:chb 做兼容，货币 id 由 CurrencyIds 统一给出。

2.28 CurrencyService
 
定位：货币注册与查询入口。
解决什么问题：物品注册时需要声明"这个物品是人民币 100 元"，交易模块需要按货币 id 查找面额。
由谁实现：currency 模块。
由谁调用：物品注册模块、交易模块、GUI、调试命令。

    public interface CurrencyService {
    // 重复 id 抛 IllegalStateException
    void registerCurrency(CurrencySpec spec);

    Optional<CurrencySpec> getCurrency(Identifier id);
    Collection<CurrencySpec> getAllCurrencies();

    // 按物品查找其所属货币及面额；非货币物品返回 empty
    Optional<Denomination> getDenomination(Identifier currencyId, Item item);

    // 读取物品栈的面额（NBT 面额模式的入口）；不属于该货币返回 0
    int getDenominationValue(Identifier currencyId, ItemStack stack);

    // 该货币的面额阶梯（降序）；未注册返回空列表
    List<Integer> getDenominationValues(Identifier currencyId);

    // 扫描物品栏求和；只读操作，客户端调用返回客户端侧观测值
    long getBalance(PlayerEntity player, Identifier currencyId);
    }
 
边界：
• 只负责注册与查询，不执行支付。
• getBalance 只做物品栏扫描求和，不涉及账户余额。
• 货币物品可以是任意 Item，核心不要求特定物品类型。 
 
2.29 PaymentResult
 
定位：支付操作的统一返回类型。

    public sealed interface PaymentResult {
    record Success(long amount) implements PaymentResult {}
    record InsufficientFunds(long required, long available) implements PaymentResult {}
    record CannotMakeChange(long amount, long maxPayable) implements PaymentResult {}
    record AmountTooLarge(long amount, long limit) implements PaymentResult {}
    record CurrencyNotRegistered(Identifier id) implements PaymentResult {}
    record InvalidAmount(long amount) implements PaymentResult {}
    }
 
语义：
• CannotMakeChange：买家能凑出 ≥ amount，但与卖家库存联合求解后仍无法找零。
• AmountTooLarge：金额超过 MAX_AMOUNT（默认 100,000，可配置）。
• maxPayable：买家当前库存能凑出的最大可找零金额，用于提示玩家。 
 
2.30 PaymentService
 
定位：物理货币支付的核心入口。采用净转移模型：对每种面额计算净转移量，一次性完成双方物品栏变更，不采用"先付再找"的迭代流程。
解决什么问题：玩家 ↔ 玩家、玩家 ↔ 虚拟商人、玩家 ↔ 系统的支付需要统一的找零算法和原子性保证。
由谁实现：currency 模块。
由谁调用：交易模块、政府 NPC、村民交易 mixin、调试命令。

    public interface PaymentService {
    // 玩家 ↔ 玩家
    PaymentResult pay(ServerPlayerEntity payer, ServerPlayerEntity payee,
                      Identifier currencyId, long amount);

    // 玩家 ↔ 任意物品栏（NPC、交易站职员、虚拟商人）
    // 溢出物掉在 payeeDropPos；payer 溢出物掉在 payer 位置
    PaymentResult payToInventory(ServerPlayerEntity payer, Inventory payeeInv,
                                 Vec3d payeeDropPos, Identifier currencyId, long amount);

    // 玩家 → 系统（钱消失）
    PaymentResult payToVoid(ServerPlayerEntity payer, Identifier currencyId,
                            long amount, String reason);

    // 系统 → 玩家（凭空生成）
    PaymentResult refund(ServerPlayerEntity payee, Identifier currencyId,
                         long amount, String reason);

    boolean canPay(ServerPlayerEntity payer, Identifier currencyId, long amount);
    }
 
算法（实现层契约，不对外暴露）：
1. 扫描双方物品栏，按面额统计可用张数。
2. 阶段 1：精确支付 DP（多重背包），有解则直接执行。
3. 阶段 2：超额找零 DP，按超额金额升序遍历，找第一个"买家能凑出 V 且卖家能凑出 V - amount"的方案。
4. 阶段 3：返回 CannotMakeChange。
5. 执行：按净转移量直接从双方物品栏扣除/给予，溢出物 world.spawnEntity 在接收方位置，owner = 接收方 UUID，pickupDelay = 10。 
边界：
• 不假设面额规范。
• 不假设商人库存充足；商人每种面额各一组 64 张是业务层约定，核心不感知。
• MAX_AMOUNT 默认 100,000，通过配置文件可改。
• payToInventory 的 payeeInv 可以是任意 Inventory 实现（NPC、虚拟商人、箱子）。
• 所有方法必须在服务端线程调用，实现层入口应调用 ServerThreadAssert.check。
• 原子性：要么全部成功，要么双方物品栏不变。实现层需在扣除前完成全部求解。 
 
2.31 ItemKnowledgeService

定位：记录「这个存档里玩家见过/解锁过什么」，用于售货员选品过滤。
由谁实现：society 模块。
由谁调用：售货员补货逻辑、调试命令。

    public interface ItemKnowledgeService {
    boolean isKnown(Item item);
    void markKnown(Item item);      // 单调只增
    int knownCount();
    }

来源：玩家已解锁配方的产物、玩家背包出现过的物品（采样周期由配置 knowledge.sample_period_ticks 决定）。
 
2.32 MarketPriceService

定位：给政府售货员提供售价参考。
由谁实现：society 模块。
由谁调用：售货员补货、交易结算、命令。

    public interface MarketPriceService {
    int window();                                   // 均价窗口（配置 market.window，默认 10）
    void recordTrade(Item item, long unitPrice);
    void recordTrade(Identifier itemId, long unitPrice);
    OptionalLong averagePrice(Item item);
    OptionalLong priceOf(ItemStack stack);
    OptionalLong priceOf(Item item);
    int tradeCount(Item item);
    }

定价链路：近期非政府成交均价 → 村民基准价（1 绿宝石 = 配置 market.chb_per_emerald，默认 10 SCC）→ 无价。
约定：只记录非政府交易，政府售价不进样本。
 
2.33 SalePolicyService

定位：售卖白名单策略，默认不售。
由谁实现：society 模块。
由谁调用：售货员补货、其它模组的兼容性登记、命令。

    public interface SalePolicyService {
    boolean isWhitelisted(ItemStack stack);
    boolean isSellable(ItemStack stack);                 // 白名单 && !硬性拒绝
    void registerSource(Identifier key, int priority, Predicate<ItemStack> test);
    boolean unregisterSource(Identifier key);
    void addItem(Identifier itemId);                     // 运行期，不持久化
    boolean removeItem(Identifier itemId);
    Set<Identifier> whitelistedItems();
    int reload();                                        // 重读内置名单 + 配置文件
    }

白名单三来源（并集，无优先级覆盖）：
1. 内置数据 data/steelcloud-society/sale_whitelist.json
2. 配置 config/steelcloud-society-sale-whitelist.json
3. 其它模组 registerSource / addItem

`registerSource` 注册的判定器在 `reload()`（重读内置名单与配置）后仍然保留，适合模组在初始化阶段长期登记自己的物品；`addItem` 只加到运行期集合，会被重载清掉，适合调试。子模块登记示例：

    SteelCloudServices.find(PriceTableExtension.class)
            .ifPresent(t -> t.addItemPrice(id, buy, sell));
    SteelCloudServices.onAvailable(SalePolicyService.class,
            p -> p.registerSource(id("mymod", "items"), 30,
                    stack -> !stack.isEmpty() && MY_ITEMS.contains(stack.getItem())));

硬性拒绝（任何来源都放不过）：已注册货币物品、路径以 wallet 结尾、附魔物品/附魔书、空气。
详见 docs/SALE_WHITELIST.md。
 
2.34 CompanyRecord

    public record CompanyRecord(UUID id, String name, String description, UUID owner,
                                long createdAt, long assets) {}

assets 是账面数字，实体现钞在 CompanyWallet 里，两者不重复计。
 
2.35 CompanyService

定位：公司档案与账面资产。
由谁实现：society 模块。
由谁调用：营业执照、公司设置面板、售货员（公司部门）、命令。

    public interface CompanyService {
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
    }

约束：一名玩家可拥有多个公司；名称长度与起始资金下限由配置决定（company.name_min_length / company.name_max_length / company.min_capital）；名称全局唯一（忽略大小写），非法参数抛 IllegalArgumentException。
 
2.36 CompanyWallet

    public interface CompanyWallet {
    Inventory inventory();     // 公司现钞箱，交给 PaymentService.payToInventory 使用
    Vec3d dropPos();
    }
 
2.37 VirtualAccountService

定位：一次性/常驻虚拟收款方。所有「模拟网络支付」都走这里。
由谁实现：society 模块。
由谁调用：创建公司、政府收费、其它模组的一次性业务。

    public interface VirtualAccountService {
    UUID create(UUID owner);
    Optional<UUID> ownerOf(UUID accountId);
    boolean pay(ServerPlayerEntity payer, UUID accountId, Identifier currencyId, long amount);
    long balance(UUID accountId);
    long settle(UUID accountId);       // 余额 → 归属者账户，然后销毁
    void discard(UUID accountId);
    }

流程：现场创建 → 玩家付款 → settle 进归属者账户 → 销毁。长期业务（公司）按公司 id 建常驻账户。
 
2.38 SalespersonService / SalespersonSnapshot

    public interface SalespersonService {
    UUID spawn(ServerWorld world, BlockPos workstation, BlockPos counter,
               String department, UUID companyId);
    boolean remove(UUID salespersonId);
    Optional<SalespersonSnapshot> find(UUID salespersonId);
    List<SalespersonSnapshot> list();
    boolean restockNow(UUID salespersonId);
    }

    public record SalespersonSnapshot(UUID id, String department, UUID companyId,
                                      BlockPos workstation, BlockPos counter,
                                      boolean restocking, long cashValue, int stockKinds) {}

department 取 treasury / company；实体实现属于 society 模块，其它模块（结构生成）只依赖该接口。

2.39 TradeCounter

定位：柜台交易的对象契约——交易引擎只认这个接口，不认具体实体或方块。
由谁实现：任何想卖东西的模块（society 的售货员实体、未来的自动售货机/火车餐车）。
由谁调用：TradeService 实现。

    public interface TradeCounter {
    UUID id();                              // 柜台标识，仅用于流水与日志
    Map<Item, Integer> stock();             // 活引用：引擎直接读它生成货架
    int stockOf(Item item);
    void setStock(Item item, int count);    // 件数 <= 0 即下架
    OptionalLong companyPrice(Item item);   // 柜台自定价；空则交市场价兜底
    Identifier currencyId();                // 收款币种
    void receiveRevenue(long amount, String reason);  // 收入归属
    Text shelfOwner();                      // 货架标题里的归属名
    }

约定：实现方决定「钱进谁的账」——售货员的政府柜台记政府账面、企业柜台记企业资产，引擎不假设归属方。实现方须保证 stock() 返回活引用，所有调用在服务端线程。

2.40 TradeService

定位：柜台交易引擎：玩家付钱 → 扣货 → 交货 → 入账 → 回写市场价。
由谁实现：核心自身（`impl.trade.TradeServiceImpl`，无状态）。
由谁调用：售货员实体与 GUI、命令；任何模块拿到柜台后都可直接下单。

    public interface TradeService {
    long MAX_ORDER_VALUE = 100_000L;        // 与 PaymentServiceImpl.MAX_AMOUNT 一致
    List<TradeQuote> quotes(TradeCounter counter);
    long unitPrice(TradeCounter counter, Item item);
    TradeOutcome buy(ServerPlayerEntity buyer, TradeCounter counter, Item item, int count);
    void sendShelf(ServerPlayerEntity player, TradeCounter counter);
    Text describe(PaymentResult result);
    }

    public record TradeQuote(Item item, long unitPrice, int stock) {}
    public record TradeOutcome(TradeStatus status, Item item, int count,
                               long total, long unitPrice, Text detail) {}
    public enum TradeStatus { SUCCESS, NO_STOCK, NO_PRICE, TOO_EXPENSIVE, PAYMENT_FAILED }

定价链：柜台自定价 → 市场价（近期成交均价 → 村民基准价）→ 无价。
资金模型：现收现熔——`payToVoidWithChange` 直接收款（找零由系统铸造），柜台不存现金；成交后按 `receiveRevenue` 入账，因此「现金消失」等价于「转成虚拟资产」。
顺序约定：先算后扣——库存、价格、金额上限全部校验完才动物品栏；付款失败库存不动，付款成功库存必减。
成交价回写：每笔成功交易写入 MarketPriceService（`recordTrade`）。
文案：`steelcloud.trade.*`（货架/失败原因）与 `steelcloud.pay.*`（支付失败描述）在核心语言文件，各模块共用。柜台归属名（如「政府柜台」）由实现方提供。

3. 非接口但属于核心的共享内容
 
3.1 共享材料注册
 
判据：该物品是否会被两个不同模块的配方/机制同时消费。满足的由核心 SteelCloudMaterials 直接注册（含 Item/Block 实现、模型、贴图、语言、配方、标签）；只有单一模块消费的留在该模块。

**按需注册**：核心不无条件注册这批材料——只有装了需要它们的子模块时才注册，避免只装核心时凭空多出一堆没人用的物品、方块与矿物生成。

| 分组 | 内容 | 触发条件 |
| --- | --- | --- |
| 钢系 | steel_ingot、steel_plate、steel_bearing | 装了 `steelcloud-survival` 或 `steelcloud-industry` |
| 烧钢系 | scorched_steel_ingot、scorched_steel_plate、scorched_steel_block | 同上 |
| 板材系 | copper_plate、iron_plate、hardened_copper_mesh | 同上 |
| 铝系 | aluminum_ore、deepslate_aluminum_ore、aluminum_ingot、aluminum_block、aluminum_alloy_ingot、aluminum_alloy_block | 同上 |
| 辉夜石 | glorynight_stone | **永远注册**（核心标识性材料，不属于任何子模块） |

触发条件由 `SteelCloudMaterials.MATERIAL_CONSUMERS` 决定，判定用 `FabricLoader.isModLoaded`。新增一个消费方模块时，把它的 mod id 加进这个数组即可。

铝系按需注册后，`SteelCloudWorldGen` 必须跟着关：`AluminumMaterials.isRegistered()` 为 false 时直接跳过 `BiomeModifications.addFeature`，否则生物群系会挂上指向未注册方块的矿脉（启动即崩）。

子模块自己调 `SteelCloudMaterials.register()` 即可，幂等；入口顺序不可依赖（客户端上出现过 survival 先于 core 初始化），所以先在方法里确保依赖材料就绪再构造 Ingredient。

注册 ID 一律在 `steelcloud` 命名空间，与设计文档、配方、标签一致；模型与贴图放在核心模块的 `assets/steelcloud`（生存线的盔甲模型也放这里，因为它们注册的是 `steelcloud:*`）。语言键同样用 `item.steelcloud.*` / `block.steelcloud.*`，不要写成 `item.steelcloud-survival.*`。

归各模块：铜缆、变压器、线圈、焦煤电池归 power；云合金归 gameplay；竹纤维、竹合金归 survival。

核心另提供创造模式物品栏 steelcloud:materials（SteelCloudMaterials.MATERIALS_GROUP_KEY），其它模块通过 ItemGroupEvents.modifyEntriesEvent(...) 追加物品。只装核心时该页签只有辉夜石，图标随之退回辉夜石；装了消费方后图标用钢锭。

新增字段一律是增量添加，不破坏既有引用。

**模组图标**：每个模块在 `assets/<mod id>/icon.png` 放 128×128 图标，并在自己的 `fabric.mod.json` 里写 `"icon": "assets/<mod id>/icon.png"`。核心的 mod id 是 `steelcloud-core`，与物品命名空间 `steelcloud` 不同，别把图标放进 `assets/steelcloud`。

3.2 共享数据组件 / NBT 键
 
Fabric 1.20.1 下统一 NBT 命名空间。以下键是 NbtCompound 的字符串键，不是 Identifier：
public final class NbtKeys {
    public static final String ORIGIN     = "steelcloud:origin";     // ItemOrigin
    public static final String TRAIN_LINK = "steelcloud:train_link"; // 收缩球内列车快照
    public static final String HEALTH     = "steelcloud:health";     // 玩家健康值（若不用 Cardinal Components）
    public static final String SLOTS      = "steelcloud:slots";      // 扩展槽位数据
    public static final String DENOMINATION = "Denomination";   // 货币面额（int），键名不带命名空间，其它模组可照用
}
 
3.3 共享标签
#steelcloud:steel_ingots
#steelcloud:train_rails
#steelcloud:government_blacklist   （历史遗留：售卖已改为白名单制，不再读取该标签）
 
3.4 注册辅助
 
Fabric 没有 DeferredRegister，核心提供：
public final class SteelCloudRegistry {
    public static final String MOD_ID = "steelcloud";

    public static <T> T register(Registry<T> registry, String path, T value);
    public static Identifier id(String path);
}
 
register 对重复 ID 抛异常，这是期望行为（与 Fabric Registry.register 一致）。
 
3.5 网络通道
 
统一通道：steelcloud:core。子通道由各模块注册。
public final class NetworkChannels {
    public static final String CORE    = "steelcloud:core";
    public static final String POWER   = "steelcloud:power";
    public static final String ECONOMY = "steelcloud:economy";
    public static final String TRAIN   = "steelcloud:train";
    public static final String HEALTH  = "steelcloud:health";
    public static final String CURRENCY = "steelcloud:currency";
}
 
核心提供 PacketCodec 工具和 ServerPlayNetworking 包装，不定义具体包。
 
3.6 持久化
 
核心提供 PersistentState 基类：
public abstract class SteelCloudPersistentState extends PersistentState {
    public abstract Identifier getId();
}
 
经济账户、怪物死亡计数、每日限额刷新时间、列车收纳记录都继承它。
 
getId() 建议与 PersistentStateManager.getOrCreate(...) 的 name 参数保持一致，便于核心注册表与调试命令定位。
 
3.7 调试命令
/steelcloud debug economy <player>
/steelcloud debug train list
/steelcloud debug health <player>
/steelcloud debug currency <player> <currencyId>
/steelcloud reload tables
/steelcloud compat                          （ServerLang 桥接状态：未装 / 失败原因 / 入口类 + API 版本 + 已注册条数 + 自检示例键）
 
/steelcloud society config                     （打印社会模块当前生效配置）
/steelcloud society reload                     （重读社会配置 + 白名单）
/steelcloud society policy add|remove <itemId> | list | reload
/steelcloud society clerk spawn|list|restock
/steelcloud society company create|list|license
 
3.8 测试工具
• GameTest 入口：com.steelcloud.core.impl.test.SteelCloudGameTest，在 fabric.mod.json 中以 fabric-gametest entrypoint 注册（需独立 source set 与 fabric-gametest-api-v1 依赖）。
• 服务端集成测试脚本放 run/ 下，CI 用 ./gradlew runServer + 超时检查。
• 单元测试覆盖：税收、限额、耐久三层、功率计算、食物溢出。‌耐久三层、功率计算、食物溢出属于各功能模块（combat / power / gameplay）的测试项，核心只提供 GameTest 入口与断言工具。支付算法的测试项见 3.11。 
3.9 服务注册表
 
整个核心的入口。所有接口通过它获取实现，不直接 new。
public final class SteelCloudServices {
    // 必需依赖：fail-fast。服务未注册时抛 ServiceUnavailableException
    public static <T> T get(Class<T> type);

    // 可选依赖：调用方自行降级
    public static <T> Optional<T> find(Class<T> type);

    public static boolean isRegistered(Class<?> type);

    // 显式注册 stub（仅限 dev/测试环境，核心不自动调用）
    public static <T> void registerStub(Class<T> type, T stub);

    // 整合包启动自检：缺任一服务则 abort 并输出缺失列表
    public static void requireAll(Class<?>... types);

    // 服务注册前排队，注册成功那一刻按注册顺序回调；已注册则立即执行
    public static <T> void onAvailable(Class<T> type, Consumer<T> callback);

    // 仅测试/关机清理用
    public static void clear();
}
 
调用方规范：
• 必需依赖 → get()，fail-fast，错误清晰可诊断。
• 可选依赖 → find()，自行降级；需要在「服务出现时自动登记」的用 onAvailable()（典型：子模块把物品登记进社会模块的白名单，但不知道该模块是否安装、谁先初始化）。
• 任何 addListener 必须配对 removeListener，模块卸载时清理。 
stub 策略：核心不自动注册任何 stub。开发环境如需 stub，在 impl 模块显式调用 registerStub；生产环境由整合包启动自检 requireAll 保证所有必需服务就位。
 
3.10 线程断言
public final class ServerThreadAssert {
    public static void check(MinecraftServer server); // 非服务端线程抛 IllegalStateException
}
 
文档中所有标注"服务端线程调用"的接口方法，实现层应在入口调用 ServerThreadAssert.check(server)。
 
3.11 货币系统与账户系统的关系
 
EconomyService（2.3）是数字余额系统，PaymentService（2.30）是物理货币系统。两者独立：
• 数字余额用于政府账户结算、转账税、每日限额等不需要实物货币的场景。
• 物理货币用于玩家手持货币交易、虚拟商人交易等需要物品转移的场景。
• 两者的桥接（如"银行：存入货币 → 账户余额增加"）由业务模块实现，核心不提供桥接接口。 
支付算法测试项（实现层）：
• 精确支付：金额可由买家库存恰好凑出。
• 超额找零：买家凑出 V > amount，卖家凑出 V - amount。
• 库存不足：买家总价值 < amount，返回 InsufficientFunds。
• 无法找零：买家能凑 ≥ amount，但与卖家库存联合求解失败，返回 CannotMakeChange。
• 面额非规范：面额 {1, 3, 4}，应付 6，验证 DP 选择 3 + 3 而非贪心的 4 + 1 + 1。
• 金额上限：amount > MAX_AMOUNT，返回 AmountTooLarge。 
 
4. Fabric 1.20.1 特别说明
需求 Fabric 1.20.1 方案 注意
数据组件 Cardinal Components API 或 NBT 1.20.1 无原生 Data Components
网络 ServerPlayNetworking / ClientPlayNetworking 需要 fabric-networking-api-v1
持久化 自写 PersistentState 子类 没有 Forge SavedData
配置 JSON + FabricLoader.getConfigDir()，或 Cloth Config 核心不强制依赖 Cloth
维度 fabric-dimensions + 数据包 JSON 自定义维度注册较繁琐
事件 ServerLifecycleEvents、ServerTickEvents、ServerPlayerEvents 优先用 Fabric API 事件
测试 fabric-gametest-api-v1 需要单独 source set
 
与之前 NeoForge 讨论的差异：DeferredRegister、IEnergyStorage、SavedData、Data Components 这些在 Fabric 1.20.1 都不直接可用，实现层需要按上表替换。核心接口本身不变。 
 
5. AI 使用说明
 
把本文档作为 AI_CONTEXT.md 的一部分喂给 AI 时，附上以下约束：
• 本项目使用 Minecraft 1.20.1 + Fabric Loader + Fabric API。
• 核心接口定义在 com.steelcloud.core.api，实现不得直接依赖 Create/MTR/TACZ/Aether。
• 不要使用 NeoForge 的 DeferredRegister、IEnergyStorage、SavedData、Data Components。
• 物品来源用 NBT 键 steelcloud:origin，玩家数据用 PersistentState 或 Cardinal Components。
• 服务通过 SteelCloudServices.get()（必需）或 find()（可选）获取，不直接 new 实现类。
• train 模组是 Create 附属，核心不感知 Create；不要试图在核心中抽象线路、站点、时刻表。
• 支付算法使用动态规划，不使用贪心。
• 生成的代码必须编译通过，并通过对应模块的 GameTest。 
 
6. 变更流程与版本
 
6.1 变更流程
1. 新增/修改接口：先改本文档，PR 标题带 [core-api]。
2. 实现模块负责人 review 签名兼容性。
3. 版本号在 gradle.properties 中 core_api_version 递增。
4. 破坏性变更必须提供迁移说明，并在 CHANGELOG.md 标注。 
6.2 版本号规则
 
gradle.properties：
core_api_version=1.0.0
 
格式：语义版本 MAJOR.MINOR.PATCH。
• PATCH：javadoc、注释、文档措辞修正，不改签名。
• MINOR：新增接口方法（提供 default 实现）、新增类型、新增可选方法。1.x 起不允许 MINOR 含破坏性变更。
• MAJOR：破坏性签名变更、删除接口、语义不兼容变更。 
当前状态：1.0.0 开发线，版本与 `mod_version` 同步；破坏性变更必须走 MAJOR 并提前一个 MINOR 公告。
 
6.3 修订记录
 
构思阶段的修订直接在本文档内进行，不维护历史版本。以下为本次整理中确认的关键决策，供实现层参考：
• train 子包定位为"Create 附属 train 模组的唯一入口"，不抽象 MTR 适配，不抽象线路/站点/时刻表。
• spawnTrain 返回 Optional<UUID>，失败可诊断。
• getBalance 对未注册 UUID 抛 NoSuchAccountException。
• transfer 税额从 amount 中扣除，收款方得 amount - tax。
• getSlotItem 返回副本，避免外部篡改内部存储。
• DataTableService.reloadAll 后旧表快照继续有效，不失效。
• HealthService 写操作在创造模式/已死亡时静默忽略，值钳制 [0, 100]。
• ItemOrigin 打标时机固定为合成/村民交易/流浪商人交易/拾取事件。
• 支付算法使用动态规划（精确 → 超额找零 → 失败三阶段），不使用贪心。
• 货币面额不强制规范，支持 1/5/20/50/100 共存。
• PaymentService 采用净转移模型，一次性完成双方物品栏变更。
• 售卖策略改为白名单制（默认不售），三来源并集；黑名单 / registerRule / verdict 已移除。
• 社会模块的可调参数全部走配置（company.* / clerk.* / market.* / knowledge.* / grant.* / society.day_length_ticks），实现类不再写死数值。
• MarketPriceService 不再暴露 WINDOW 常量，改由 window() 返回实现层配置值。
• MAX_AMOUNT 默认 100,000，配置文件可改。

7 与 ServerLang（汉化控制台）的兼容

7.1 为什么需要主动注册
ServerLang 翻译的是「走到服务端命令输出链（MinecraftServer#sendMessage(Text)）的可翻译组件」。它的语言表三层是：API 注册 → config/serverlang/lang/*.json → 它自己内置的包，**不包含其它模组 jar 里的 assets/<ns>/lang**。所以本模组的键如果只放在自己的语言文件里，控制台永远查不到，会退化成英文。

7.2 本模组的做法
• 实现在 com.steelcloud.core.impl.compat.ConsoleLangCompat，由核心初始化时调用一次（各附属模块无需感知）。
• 只依赖 fabricloader 的 isModLoaded("serverlang") 判断，反射拿 ServerLangApi.registerAll(String, Map)，注册失败只 warn，不抛异常。
• **ServerLang 0.2（2026-12-13）之后**：Java 包从 io.github.railwayloverlm.serverlang 迁到 **com.lamian.serverlang**，构建改成 Architectury（Fabric + Forge 同源），API_VERSION 升到 0.2。模组 id 仍是 serverlang，配置路径 config/serverlang.json 与资源路径 assets/serverlang/lang/ 未变。registerAll(String, Map) 签名不变，所以本桥只需换入口类名，没有编译期依赖（纯反射）。
• 入口类按候选顺序探测：先 com.lamian.serverlang.api.ServerLangApi（0.2），失败再退回 io.github.railwayloverlm.serverlang.api.ServerLangApi（0.1），两者都在时用新包。装老版本的人不会因为这次上游改名而失去汉化。
• 注册时机与 LanguageStore.reload() 无关：API 注册写进独立的 registered 层，先注册后重载也不会被清掉（0.2 明确保证 reload 不清 API 注册）。
• 语言表来源是各模块自己的资源：assets/{steelcloud, steelcloud-survival, steelcloud-industry, steelcloud-society, steelcloud-transport}/lang/{en_us, zh_cn}.json，用 ClassLoader 读取，dev 与打包成 jar 行为一致。
• 跳过 assets/minecraft/lang：那里的键是覆写原版名称用的，注册进 ServerLang 会连带改掉控制台上的原版文案，超出兼容范围。
• 没有用 0.2 新增的 registerProvider：我们注册的是完整静态表，键在执行前全部已知，动态 provider 只在文本依赖运行时状态时才有用。

7.3 状态与边界
• /steelcloud compat 打印多行：未装 / 已装但失败（带异常摘要）/ 已接上：入口类全名 + API 版本 + 已注册条数 + 自检结果。
• 自检：注册完成后调 ServerLangApi.translate("item.steelcloud.wallet") 反查，正常输出「钱包」；返回原始键或 null 说明表没进去，命令里直接能看到。0.1 没有这个方法，显示「跳过」而不是判失败。
• 不覆盖的部分：社会模块调试命令是「中文 + 灰英文」双语硬编码（有意的日志友好设计）；LOGGER 直接打的日志行不经过命令输出链，ServerLang 也不翻译。
• 新增模块要接入，只需把资源放在 assets/<mod 命名空间>/lang/ 并把命名空间加进 ConsoleLangCompat NAMESPACES；文案写成 Text.translatable 即可，调用点不用改。
