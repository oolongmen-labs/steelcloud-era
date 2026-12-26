# 链路状态与实机测试清单

这份文档回答两件事：

1. **各条链路现在做到哪了**——按「产物 → 传输/结算 → 消费端」拆开，每一环标注状态与证据。
2. **哪些必须真人客户端测**——服务端能验证的（注册、命令、NBT、启动日志）不重复列。

状态口径：

| 标记 | 含义 |
|---|---|
| ✅ 已实现 | 代码完整，且服务端已跑过（注册/命令/日志） |
| 🟡 待实机 | 代码完整，只能靠客户端玩家验证（渲染、GUI、交互、包往返） |
| 🟠 部分 | 主体可用，但明确少了某一段 |
| ⛔ 未实现 | 只在文档/讨论里出现过 |

> 约定：每次功能改动，除了 README 的变更记录，这里的状态列也要跟着改；新增链路补一行，测完把 🟡 改 ✅ 并在「证据」里写实测环境。

---

## 一、链路状态

### 1. 机械能链路（工业）

```
燃料 + 水 ──[蒸汽机核心]──> kJ 缓冲 ──[传动轴段]──> 负载（液压机）
                              │                        ↑
                           [飞轮储能] ───红石放行──────┘
```

| 环节 | 状态 | 说明 / 缺口 |
|---|---|---|
| 取水：炼药锅 | ✅ 已改（1.1.0） | 炼药锅改为**可视水箱**：结算时先挖锅、再扣内部水，锅空即真没水；内部水只由取水口补 |
| 取水：铜水管 + 开放水域判定 | ✅ 已实现 | 水源 3 格深 + 上方 2 格通透 + 附近 3×3 纯水窗口；2×2 水坑不合格；1.1.0 起管道正下方隔一格的水也算取水口 |
| 蒸汽机核心（燃料→kJ） | ✅ 已实现 | 每圈 250 kJ × η(N)，缓冲 10,000 kJ，超阈值损耗 |
| 锅炉绑定（熔炉/高炉/烟熏炉） | ✅ 已实现 | 一炉只归一个核心，拆核心自动解绑 |
| 传动轴：段模型（首尾 BE） | ✅ 已实现 | 两端对称，朝外面由 `peer` 推出；中间格无 BE；两端都可接产出/耗能装置（修 ①③） |
| 传动轴：只从轴端取能 / 不可转向 | ✅ 已实现 | 侧面不检测；要转向只能另接（转向齿轮箱未做） |
| 传动轴：段长 ≤ 64、0.2%/格损耗 | ✅ 已实现 | 每端暂存 200 kJ，吞吐 200 kJ/s |
| 传动轴：运转可见 | ✅ 已实现（1.1.0） | `running` 方块状态 + 4 帧滚动贴图；转速每 tick 跟随上游，停转即归零 |
| 传动轴：链条重绘 | 🟡 待实机 | 方块更新触发，非实时；拆/补/换向的表现要人看 |
| 飞轮储能 | ✅ 已实现 | 20,000 kJ，0.5 kJ/s 自放电，红石锁能 |
| 液压机（拉能 + 加工） | ✅ 已实现 | 漏斗输入（上/背），输出（下/正），配方 `steelcloud-industry:pressing` |
| 转速（RPM） | 🟡 部分 | 蒸汽机/飞轮只在 `energy > 0` 时报 32 RPM，轴每 tick 跟随；参与加工节拍与联轴器换算；**变速齿轮箱未做** |
| 检测仪 HUD | 🟡 待实机 | 自定义包往返，服务端只能确认发包；1.1.0 起无 BE 的方块（水管/轴中段/炼药锅/熔炉）也能读 |
| 水车 / 太阳能电池板 | ⛔ 未实现 | 只讨论过（以及“原料只给机械造”的方案） |
| 磨盘 / 锯 / 锻锤 / 水泵 / 烟囱 | ⛔ 未实现 | `docs/INDUSTRY.md` §10 后续清单 |

### 2. 机械动力兼容链路（工业 × Create）

| 环节 | 状态 | 说明 |
|---|---|---|
| 条件注册（装 Create 才注册） | ✅ 已实现 | 反射进入，未装时类不解析；日志「未检测到 Create，跳过」 |
| 联轴器：无输入不输出转速（1.1.0） | ✅ 已实现 | `getGeneratedSpeed()` 按有无输入返回 32 / 0，状态翻转 `updateGeneratedRotation()`；Create 侧不会再「贴着联轴器自己转」 |
| 联轴器（kJ → SU 单向） | ✅ 已实测 | 开发服 + Create 6.0.8.1：25 kJ/s 锅炉 → `Input 24.4/100 kJ/s`、`Output 112 SU @ 32 RPM`；拆掉锅炉 1 秒后 `Capacity` 归 0。数值换算见 `docs/INDUSTRY.md` §9.2 |
| 联轴器客户端观感（朝向、护目镜读数） | 🟡 待实机 | 服务端只验到转换与容量，渲染与护目镜要人看 |
| 配方门槛（联轴器需机械制作） | ✅ 已实现 | 见 §9.3 |
| 与原版镐标签冲突 | ✅ 已修 | 改用掉落表 `match_tool`，不再写 `mineable/pickaxe` |

### 3. 政府经济链路（社会）

```
玩家卖货 ──> 政府收购（=售价90%）──> 政府账户
玩家买货 <── 政府售卖（固定价）  <── 补货选品（8 卖 8 收）
                    │
              每日限额（件数封顶）/ 每日拨款（0~200×在线人数）
```

| 环节 | 状态 | 说明 |
|---|---|---|
| 固定价（不再随成交记录浮动） | ✅ 已实现 | `prices.json` v2.1.0：77 项 + 10 组标签 + 8 项显式收购价 |
| 探索门槛（曾持有过才能卖） | ✅ 已实现 | `Known` 集合，存档里 |
| 收购价 = 售价 90% | ✅ 已实现 | 显式 `sell` 覆盖；`-1` 哨兵 = 该方向不成交 |
| 每日限额（每人每物品） | ✅ 已实现 | 条目 `daily_cap` 优先，否则按 `limit.daily_value ÷ 价格` 算件数 |
| 每日限额的界面表现（红叉） | 🟡 待实机 | 箭头变灰 + 画叉 + 点击无效 |
| 政府初始资金 2500 / 每日拨款 | ✅ 已实现 | 仅新存档；旧档仍是旧值 |
| 定时解锁（36,000 tick） | ✅ 已实现 | 命令可改周期；候选 = 配方原料已获取其一 |
| 铁傀儡掉落改粗铁 | ✅ 已实现 | 抑制刷铁机 |
| 各子模块登记价格/白名单 | ✅ 已实现 | `PriceTableExtension` + `SteelCloudServices.onAvailable`；白名单外部来源 3 |
| 企业贸易（企业自己定价买卖） | ⛔ 未实现 | 执照面板目前空白，只到档案/资金 |

### 4. 售货员与交易链路（社会）

| 环节 | 状态 | 说明 |
|---|---|---|
| 售货员实体 / 绑定工作方块 + 柜台 | 🟡 待实机 | 渲染、绑定位置的 tracked data 同步 |
| 每日补货（黎明跨日） | ✅ 已实现 | `clerk.restock_ticks`、`dawn_tick` |
| 每轮随机 8 卖 + 8 收 | 🟡 待实机 | 配置 `clerk.item_kinds` / `clerk.purchase_kinds`；`debug sell on` 可看日志 |
| GUI：左侧上卖下收、免潜行 | 🟡 待实机 | 本周刚改的布局 |
| 成交：扣款 → 交货 → 计数 | ✅ 已实现 | `SocietyActions` 命令与 GUI 共用 |
| 补货后原地换班 | 🟡 待实机 | 旧实体消失、新实体接位 |
| 高亮调试（附魔光泽） | 🟡 待实机 | 客户端开关 + 下行包 |

### 5. 货币链路（核心 + 社会）

| 环节 | 状态 | 说明 |
|---|---|---|
| 钢云铸币 `steelcloud:cast_coin` 6 档面额 + 无面额兜底 + CustomModelData 贴图 | 🟡 待实机 | 视觉验收（0 面额、阶梯外面额两个老 bug 的回归）；1.1.2 改名后贴图/模型全在 `assets/steelcloud/` |
| 钱包（箱格界面） | 🟡 待实机 | 存取币、按面额反查货币 |
| 支付找零（前缀可达 + 回溯） | ✅ 已实现 | 修过越界；多付找零走同一套 |
| 辉夜石 / 绿宝石 / 钢云铸币互不兑换 | ✅ 已实现 | 三套货币体系隔离 |
| 货币 id 归本模组、不再兼容彩虹市 | ✅ 已实现 | 1.1.2：删 `RainbowCurrency` 的 caihongcity-currency 检测/复用，改注册 `steelcloud:cast_coin`；无初始化顺序问题 |
| 货币注册不依赖初始化顺序 | ✅ 已实现 | 12-06 修：先注册货币再挂标签/贴图，模块初始化顺序颠倒不影响 |

### 6. 附魔链路（生存）

| 环节 | 状态 | 说明 |
|---|---|---|
| 「光辉」注册 / 剑专属 / RARE | ✅ 已实现 | `/enchant` 实测可写入 |
| 与经验修补双向互斥 | ✅ 已实现 | 双向实测被拒 |
| 手持夜视 | 🟡 待实机 | 服务端无玩家，触发不了 |
| 右键放光（让位其它交互） | 🟡 待实机 | mixin 在 `interactBlock` RETURN，只在 `PASS` 时放光 |
| 击杀发光鱿鱼 +6 / 烈焰人 +24 耐久 | 🟡 待实机 | 逻辑在 `AFTER_DEATH` 事件 |
| 随机附魔书（三档） | 🟡 待实机 | 三个 id + 三张贴图；右键生成随机书 |

### 7. 模块注册链路（核心）

| 环节 | 状态 | 说明 |
|---|---|---|
| 共享材料按需注册（装 survival/industry 才注册钢/铝系） | ✅ 已实现 | `MATERIAL_CONSUMERS` |
| 材料标签分包（core / survival 各自打包） | ✅ 已实现 | 解决 solo society 启动 |
| 跨模块配方/掉落表加载条件 | ✅ 已实现 | 22 个资源文件加 `fabric:load_conditions` |
| 仅 core / core+society 单独启动 | ✅ 已实现 | 服务端实测通过，仅剩原版 `No data fixer` 提示 |
| 方块标签归属（核心一份 + 子模块子标签） | ✅ 已实现 | 原版方块标签收归核心，子模块只挂自己命名空间的子标签（12-06） |
| `requiresTool()` 与挖掘标签成对 | ✅ 已实现 | 竹合金块 + 五台工业机器显式 `requiresTool()`，与 `mineable/*` 标签对齐（12-06） |

### 8. 存档链路（社会）

| 环节 | 状态 | 说明 |
|---|---|---|
| 按域拆四份 `.dat`（meta/accounts/market/companies） | ✅ 已实现 | 损坏隔离；跨域写入无事务，是已知取舍 |
| 开发期存档兼容 | ⛔ 不做 | 0.x 任意改布局，旧测试档读不了就当新档 |
| 正式版之后向前兼容 | ⛔ 未开始 | 正式版落地时才写 `SchemaVersion` |
| 版本号与版本策略 | ✅ 已实现 | 全模块 bump 到 1.0.0；MAJOR/MINOR/PATCH 口径见 `docs/VERSIONING.md` |

### 9. 客户端呈现链路

| 环节 | 状态 | 说明 |
|---|---|---|
| 交易界面（`TradeScreen`） | 🟡 待实机 | 布局、红叉、点击 |
| 检测仪 HUD | 🟡 待实机 | 包往返 |
| 执照面板（创建企业 / 领取执照） | 🟠 部分 | 两个按钮可用，面板本体空白 |
| 全部方块/物品/盔甲/货币贴图（12-05 重绘） | 🟡 待实机 | 查缺模型、命名空间、原始键 |
| 语言文件中英双语 | 🟡 待实机 | 切英文查漏翻 |

### 10. 交通模块

| 环节 | 状态 | 说明 |
|---|---|---|
| MTR / OPanel / 线路图网页 | ⛔ 未实现 | 模块已建、无内容注册 |

### 11. 控制台语言链路（核心 × ServerLang）

| 环节 | 状态 | 说明 |
|---|---|---|
| 检测 serverlang 并注册语言表 | ✅ 已实现 | `ConsoleLangCompat`：`isModLoaded("serverlang")` + 反射 `ServerLangApi.registerAll` |
| 适配 ServerLang 0.2 改包名 | ✅ 已实现 | 0.2 把包名迁到 `com.lamian.serverlang.api`（Architectury 双平台，`API_VERSION=0.2`）。入口类改成候选列表：新包优先、旧包 `io.github.railwayloverlm...` 兜底，`registerAll(String, Map)` 签名未变，纯反射无编译期依赖 |
| API 版本读取与回显 | ✅ 已实现 | 反射读 `ServerLangApi.API_VERSION`：新包回 `0.2`，只装旧包时回 `0.1`；`/steelcloud compat` 第二行直接给出 |
| 注册后自检 | ✅ 已实测 | 反射调 `translate("item.steelcloud.wallet", Object[])`，真服务端回「钱包」；接口缺失或调用失败时显示「自检跳过」，不影响注册 |
| `reload` 后注册是否还在 | 🟠 部分 | 上游 `LanguageStore.reload()` 只清 bundled/external，API 注册层保留（代码层确认）；尚未实跑 `/serverlang reload` 回归 |
| 上游构建方式变更（Architectury 单源双构建） | ✅ 已实现 | 0.2 起上游用 Architectury 出双平台产物、`fabric.mod.json` 依赖 `architectury`；我们只走反射调 API，自身构建链路不变，本地用上游 `:fabric:build` 产物验证 |
| 注册内容 | ✅ 已实现 | 五个命名空间 × `en_us`/`zh_cn`，各 193 条、合计 386 条；从 jar 内 `assets/<ns>/lang/*.json` 读 |
| 未装 serverlang 时的行为 | ✅ 已实现 | 不打日志、不改行为；`recommends` 非硬前置 |
| 部署前置（服主视角） | ℹ️ 外部 | serverlang 0.2 在 `fabric.mod.json` 里硬依赖 `architectury: "*"`：Fabric 侧要把 Architectury API 9.2.14 一起放进 `mods/`，缺了是它启动失败，我们这边仍是软依赖 |
| 控制台文案实际变中文 | ✅ 已实测 | 12-13 真服务端（Fabric 1.20.1 + Loader 0.16.10 + Fabric API 0.92.6 + Architectury 9.2.14 + 从源码构建的 serverlang 0.2）：启动与命令输出全中文，`/steelcloud industry steam here` 回「坐标 0, -60, 0 上不是蒸汽机核心」、`flywheel` 回「这里没有飞轮：0, -60, 0」，`/serverlang missing` 报「没有记录到缺失的翻译键」，`/serverlang status` 报「已加载 909 条」 |
| `/steelcloud compat` 状态输出 | ✅ 已实现 | 多行：未装 / 桥接失败（异常摘要）/ 入口类全名 + API 版本 + 已注册 N 条 + 自检结果 |
| 原版名称覆写键（`assets/minecraft/lang`） | ⛔ 不注册 | 有意跳过：注册进去会顶掉控制台里的原版文案 |
| 社会模块调试命令 | 🟠 部分 | 仍是「中文 + 灰英文」双语硬编码，第一段即中文；不依赖 ServerLang |
| 日志行（`LOGGER`）、崩溃报告 | ⛔ 不支持 | ServerLang 只翻译命令输出链，日志类输出进不去 |

服务端已验证据：12-13 **真服务端实测**（Fabric Loader 0.16.10 + Minecraft 1.20.1 + Fabric API 0.92.6 + Architectury API 9.2.14 + 由上游源码 `:fabric:build` 出来的 serverlang 0.2，Linux 无头，JDK 17）：`/steelcloud compat` 回「`com.lamian.serverlang.api.ServerLangApi`（API 0.2）／已注册 386 条／自检 item.steelcloud.wallet → 钱包」；`/serverlang status` 回「控制台语言 zh_cn（已加载 909 条）」，`/serverlang missing` 回「自启动以来没有记录到缺失的翻译键」。同一份类在只有旧包名桩的环境里自动退回 `io.github.railwayloverlm...`（`ver=0.1`，自检显示「跳过」）。**玩家客户端侧仍未联调**。

---

### 12. 仓库协作与推送链路（GitHub）

| 环节 | 状态 | 说明 |
|---|---|---|
| main 的仓库规则 | ✅ 生效 | ruleset 覆盖 `refs/heads/main`：改动必须经 PR，禁删除、禁强推（12-13 换用与 `CaihongCity` 同款规则后复验）。`bypass_actors` 只有 Repository admin（`actor_id: 5`），GitHub Actions 集成（`actor_id: 15368`）不在名单里 |
| GitHub Actions（`GITHUB_TOKEN`，提交署名 `steelcloud-docs-bot`） | ⛔ 不能直推 main | 可建分支、可推分支；推 main 一律 `GH013: Changes must be made through a pull request`。（探针分支 `probe-main-push` 曾留存原始日志，该分支已于 12-13 清理，结论以本节为准） |
| GitHub 连接器（OAuth，仓库 admin 身份） | ✅ 可直推 main | 12-13 实测：新建文件、删除文件、多文件 `push_files`、写 `.github/workflows/` 四种写操作全部落到 main（提交作者 RailwayLoverLM） |
| 浏览器网页上传 | ✅ 可直推 main | 走本人登录会话，属于 bypass 身份；这也是"本地无凭据时只能网页提交"却仍能更新的原因。`Add file → Upload files` 可直接选本地文件（不必把正文贴进对话）、提交时勾「Commit directly to the main branch」，150 KB 级文档也走得通（12-13 用它一次性更新 7 个文件） |
| 改已存在文件的前提 | ⚠️ 注意事项 | 连接器的 `create_or_update_file` 必须带当前 blob SHA（先 `get_file_contents` 取），否则直接被拒；批量改优先 `push_files`；网页上传会自动覆盖同名文件，无需 SHA |
| 二进制文件（贴图 / jar） | ⛔ 连接器不支持 | JSON 文本通道传不了二进制，仍走本地 git 推送或网页上传 |
| 构建校验 | ✅ 可用 | `build.yml` 在 main 每次 push 上跑（checkout → wrapper 校验 → JDK 17 → `./gradlew build`）；`da594b1` 起全部通过。偶发失败多是 Maven Central 返回 429 限流，重跑即可 |
| 遗留清理 | ✅ 已完成 | 12-13 已删除 `docs-serverlang`、`probe-main-push`、`docs-probe` 三个分支；仓库现只剩 `main`（1 Branch / 0 Tags），无遗留一次性工作流 |

> 结论一句话：分支能推、main 不能直推，是「规则按 ref 判定 + 推送身份在不在 bypass 名单」的结果，不是权限不足；机器人要直推 main，得把 GitHub Actions 或 Repository admin 加进 bypass，否则只能开 PR。

---

## 二、实机测试清单

> 只列客户端才能验证的项；服务端已验的（注册、命令输出、NBT、solo 启动日志）不重复。

### P0 不测就可能坏 / 影响核心体验

**工业**
- [ ] 传动轴只从轴线两端供能：侧面贴液压机不工作
- [ ] 单格段（1 格长）能正常传输
- [ ] 64 格链通、65 格拒绝
- [ ] 拆中间一格 → 下游停；补回 → 自动恢复（不重登）
- [ ] 飞轮：无红石信号时下游无能量；给信号后放出
- [ ] 液压机：漏斗输入、断能停机、产物从下方/正面出
- [ ] 检测仪 HUD：指向蒸汽机/轴/飞轮/液压机各显示一次
- [ ] 联轴器（装 Create）：放置、转换、朝向

**社会**
- [ ] GUI 左侧上卖下收，免潜行能看到收购区
- [ ] 点击买卖：扣款、交货、政府账户变动正确
- [ ] 买到每日限额 → 箭头变灰 + 红叉 + 点击无效；次日恢复
- [ ] 售罄与限额两种状态视觉可区分
- [ ] `debug sell on` 后换班，货架确实换成另一批（8 卖 8 收）

**生存**
- [ ] 光辉：主手/副手夜视，收剑后消退
- [ ] 光辉：对箱子/按钮/工作台右键不抢交互、不扣耐久
- [ ] 光辉：装瓶盖模组时「弹瓶盖」优先
- [ ] 光辉：击杀发光鱿鱼 +6、烈焰人 +24，不超上限
- [ ] 光辉：附魔台候选里不会和经验修补同时出现
- [ ] 随机附魔书：三档各右键几次，等级区间正确，三阶能出经验修补
- [ ] 随机附魔书：三张贴图在物品栏可一眼区分；创造栏三档齐全

### P1 边界与回归

- [ ] 五种模块组合分别启动：core / +society / +survival / +industry / 全装，均无 `Failed to load datapacks`
- [ ] 新档政府 2500；`/time set` 快进到清晨，拨款 = 0~200×在线人数
- [ ] `price` 显示的每日上限与实际能买到的件数一致
- [ ] `sell=-1` 的工业产物只出现在收购区
- [ ] 定时解锁：`unlock interval 100` 后能抽到新物品
- [ ] 钱包存取币、7 种面额模型
- [ ] 售货员补货后原地换班、旧实体消失；右键打印货架
- [ ] 12-05 重绘的方块/物品/盔甲贴图无缺模型、无原始键
- [ ] 辉夜石最终视觉
- [ ] 装 serverlang 的服务端：`/steelcloud compat` 回 386 条，控制台里本模组文案显示为中文
- [ ] 中英切换无漏翻

### P2 顺手看

- [ ] 执照：创建企业 / 领取执照两张按钮流程，重复领取指向同一企业
- [ ] 旧测试档加载后的表现（按约定可以不兼容，只要不崩世界）
- [ ] `debug highlight` 重连后保持
- [ ] 只装 core+society 时，政府能否收购 survival/industry 物品（`price` 报未知是预期）

---

## 三、实测记录（测完往这里填）

| 日期 | 环境（模块 / 是否 Create / 是否瓶盖） | 结果 | 备注 |
|---|---|---|---|
| 2026-12-13 | 真服务端：MC 1.20.1 + Fabric Loader 0.16.10 + Fabric API 0.92.6 + Architectury 9.2.14 + serverlang 0.2（由上游源码 `:fabric:build` 构建），Linux 无头，JDK 17；五模块 1.0.0 全装，无 Create / 无瓶盖 | ✅ 通过 | `/steelcloud compat` 回「`com.lamian.serverlang.api.ServerLangApi`（API 0.2）／已注册 386 条钢云文案（en_us/zh_cn）／自检 item.steelcloud.wallet → 钱包」；`/serverlang status` 回「控制台语言 zh_cn（已加载 909 条），回退 en_us，共 3 种语言」；`/serverlang missing` 回「自启动以来没有记录到缺失的翻译键」；`/steelcloud industry steam here`、`flywheel` 均回中文 |
| 2026-12-13 | 离线桩：classpath 只有新包 `com.lamian.serverlang.api.ServerLangApi` | ✅ 通过 | `available=true keys=386 api=com.lamian… ver=0.2` |
| 2026-12-13 | 离线桩：classpath 只有旧包 `io.github.railwayloverlm.serverlang.api.ServerLangApi` | ✅ 通过 | 自动退回旧入口，`ver=0.1`，自检显示「跳过」 |
| 2026-12-13 | VM 全量构建 `./gradlew --no-daemon build`（五模块） | ✅ 通过 | 39 tasks BUILD SUCCESSFUL |
| 2026-12-13 | GitHub Actions `build.yml`，commit `da594b1`（main） | ✅ 通过 | 1m29s，产物 1020 KB；同日 #53 / #55 两次失败是 Maven Central 返回 429 限流，重跑即可 |
| 2026-12-20 | 用户 Windows 实机（0.1.0 jar）：报出 10 条现象 | 🟠 已修待复测 | ①轴不可见转动 ②水读数不一致 ③轴转速/缓存 0、核心不放能 ④飞轮无贴图 ⑤竖管隔一格取不到水 ⑥空锅仍工作 ⑦联轴器无条件出转速 ⑧检测仪方块种类少 ⑨无工具武器 ⑩液压机无配方 → 逐条修复见 `docs/INDUSTRY.md` §11；需换 1.1.0 jar 复测 |
| | | | |
