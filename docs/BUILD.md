# 构建说明

## 环境要求

- JDK 17（MC 1.20.1 + Fabric Loom 1.7 要求），用 `JAVA_HOME` 指向它即可
- Python 3（只有构建 `steelcloud-industry` 需要）：`tools/prepare_create_compat.py` 会下载 Create 并重映射成 named 供 `compileOnly` 用。构建脚本自动探测 `python` / `python3` / `py`，也可用 `-PpythonBin=C:/Python312/python.exe` 或环境变量 `PYTHON` 指定
- 无需预装 Gradle，仓库自带 wrapper（Gradle 8.10）
- wrapper 的下载地址必须是官方源 `https://services.gradle.org/distributions/gradle-8.10-bin.zip`；换成国内镜像后本机能跑、但 GitHub Actions 拉不动，PR 会莫名其妙变红

## 构建

```bash
# 全包（所有模块）
./gradlew build

# 只构建某个模块
./gradlew :steelcloud-core:build
./gradlew :steelcloud-survival:build
```

产物在各模块的 `build/libs/`：

- `<module>-<version>.jar`（remap 后的模组 jar）
- `<module>-<version>-sources.jar`

模块列表与职责见 `docs/MODULES.md`。

## 全模块联调（开发运行）

默认每个模块的 `runServer` / `runClient` 只带自己 + `steelcloud-core`。要把全部模组放进同一个进程调试，用聚合模块 `steelcloud-dev`：

```bash
./gradlew :steelcloud-dev:runServer --console=plain
./gradlew :steelcloud-dev:runClient --console=plain
```

- `steelcloud-dev` 不产出可分发模组，只把各模块的 `namedElements` 串进同一运行时 classpath；
- 首次起服务端要先建 `steelcloud-dev/run/eula.txt`（内容 `eula=true`）；
- 服务端与客户端共用 `steelcloud-dev/run/`，不能同时跑；切换前先 `./gradlew --stop`；
- 日志在 `steelcloud-dev/run/logs/latest.log`，启动成功标志是 `Done (x.xxx)!`。

## 多模块约定

附属模组引用核心必须用 `namedElements`：

```groovy
implementation project(path: ':steelcloud-core', configuration: 'namedElements')
```

- 用默认 jar（intermediary 命名）→ 运行时 `NoSuchMethodError` / `ClassNotFoundException`
- 用 `modImplementation`（带传递依赖）→ `AccessWidenerFormatException`
- Loom 不会自动串编译任务，多模块同构建要显式声明：

```groovy
compileJava.dependsOn tasks.getByPath(':steelcloud-core:classes')
```

## 常见问题

### `prepareCreateCompat` 失败：`finished with non-zero exit value 9009`

`9009` 在 Windows 上是“命令未找到”。旧版脚本写死 `python3`，而 Windows 只有 `python` / `py`。现在的构建脚本会按 `-PpythonBin` → `PYTHON` → `python`/`python3`/`py` 顺序自动探测，全部失败说明本机没装 Python 3：

- 安装 [Python 3](https://www.python.org/downloads/)，勾选 “Add python.exe to PATH”；或
- 显式指定：`.\gradlew.bat runClient -PpythonBin="C:/Python312/python.exe"`

### `./gradlew: Permission denied`

`gradlew` 在 git 索引里必须是 `100755`：

```bash
git ls-files -s gradlew   # 期望输出以 100755 开头
git update-index --chmod=+x gradlew   # 是 100644 时的修法
```

### `Plugin [id: 'fabric-loom'] was not found`

根 `settings.gradle` 必须有 `pluginManagement` 块并声明 Fabric maven。子模块自带的 `settings.gradle` 在根构建中不生效，不能依赖它。

### `No matching variant ... plugin api-version 8.8`

wrapper 的 Gradle 版本低于 Loom 1.7 的要求（≥ 8.8）。当前用 8.10，勿降级到 8.5。

### wrapper 下载超时

`networkTimeout` 只有 10 秒且 `retries=0`，境外 runner 上很容易一次就失败。别把 `distributionUrl` 指向国内镜像。

### 映射名对不上

以真实 yarn jar 为准，别凭记忆：

```bash
JAR=$(find ~/.gradle/caches -name "minecraft-merged-*1.20.1*build.10*.jar" | head -1)
javap -cp "$JAR" net.minecraft.item.ArmorMaterial
```

1.20.1 里 `ArmorMaterial` 的方法名是 `getDurability(Type)` / `getProtection(Type)` / `getEnchantability()`，不是 `getDurabilityForType` / `getDefenseForType` / `getEnchantmentValue`。

## CI

- `.github/workflows/build.yml` 只在 `pull_request` 与手动 `workflow_dispatch` 时跑；普通推送分支不触发，不会给你发失败邮件
- 需要一次性生成贴图/资源时，开一个用完自删的工作流：生成步骤 `continue-on-error`，其余步骤 `if: always()`，跑完 `git rm` 自己，这样即使失败也不会产生失败通知

## 材料标签为什么不在核心 jar 里

`steelcloud-core/src/main/resources` 里不再放引用钢/铝/烧钢材料的物品标签，而是放在：

- `steelcloud-core/material-tags/`：survival 与 industry 都会 `processResources.from(...)`，随任意一个模块发布；
- `steelcloud-core/survival-tags/`：只含竹系，随 survival 发布。

原因：材料物品按需注册，而 Fabric 的 `fabric:load_conditions` 对**标签文件**不生效（1.20.1 的 `fabric-resource-conditions-api` 只对配方/掉落表等生效），标签若留在核心，只装 core + society 时会出现几十条 `Couldn't load tag ... missing references`。移动后标签只在材料确实注册时存在。

注意：两个模块同时安装时同一 tag id 会被合并（同一个 tag 的多份文件按 pack 叠加），不要在其中一份里写 `"replace": true`。
