# 开发与架构

[English README](../README.md) · [中文 README](README_ZHCN.md) · [更新记录](../CHANGELOG.md)

本文保留共享源码、布局模型、扩展分组和多版本构建的开发说明。安装与日常使用见 README。

## 调试数据与绘制

原版文字条目已接入 `DebugRow`，包括位置、内存、系统、帧率、服务器、光照、高度图、渲染、生物生成、目标状态、声音和后处理效果。第三方条目继续通过原版接口采集。保留原版条目开关、简化调试信息限制、区块缓存及性能图表。

Clear F3 文字固定使用相当于 GUI Scale 2 的大小，布局和背景使用同一比例，不随游戏 GUI Scale 或 Auto 放大。缩放入口集中在 `DebugOverlayRenderer.extractAtFixedScale()`，比例由 `TEXT_SCALE` 定义。物品栏、菜单及原版图表继续使用各自的缩放设置。

注视方块、流体和实体的连续标签通过共用接口合并为可折叠行。空间不足时，仅缩短标签并显示省略号；空间恢复后重新显示完整内容。旧版标题前缀集中在 `DebugGroups` 的映射表中维护，新版优先使用原版分组 ID。

区块生成器、生物群系来源及部分渲染器只提供复合文本统计。这些内容完整保存在具名行的值中，不解析其中的缩写或命名空间。远程服务器未提供的测量数据不会以本地估算代替。

## 模块

| 模块 | 内容 | Java 包 |
| --- | --- | --- |
| `common` | 共用初始化、调试数据、分组、布局、渲染、Mixin 和资源 | `io.github.piscescup.mc.clear_f3` |
| `fabric` | Fabric 多版本聚合、客户端入口、数据生成和元数据 | `io.github.piscescup.fabricmc.clear_f3` |
| `neoforge` | NeoForge 多版本聚合、客户端事件、配置入口和元数据 | `io.github.piscescup.neoforgemc.clear_f3` |

模块职责参考 [BetterF3](https://github.com/TreyRuffy/BetterF3)，Fabric 多版本构建参考 [Carpet-Igny-Addition](https://github.com/liuyuexiaoyu1/Carpet-Igny-Addition)。Fabric 使用 Fabric Loom，NeoForge 使用 ModDevGradle。`common` 保持 26.3 的开发环境，两端分别编译和打包共享内容，安装时只需要对应平台和版本的一个模组 JAR。

两端的 mod ID、资源命名空间及翻译键前缀统一为 `clear_f3`。

| 路径 | 用途 |
| --- | --- |
| `gradle/loader.gradle` | 两端共用的构建、安装包汇总与默认客户端任务 |
| `fabric/versions.json`、`neoforge/versions.json` | 各加载器启用的构建节点 |
| `fabric/version.gradle`、`neoforge/version.gradle` | 各加载器共用的版本构建脚本 |
| `fabric/versions/<版本>/gradle.properties` | 游戏版本、兼容范围、Fabric API 和 Java 字节码版本 |
| `fabric/src/main` | 共用的 Fabric 入口和元数据模板 |
| `neoforge/versions/<版本>/gradle.properties` | 游戏版本、NeoForge 构建号、依赖范围和 Java 字节码版本 |
| `neoforge/src/main` | 共用的 NeoForge 入口和元数据模板 |
| `neoforge/src/smokeTest` | 只在无窗口加载测试中启用的客户端检查 |
| `common/src/main` | 共用的功能代码和资源 |
| `fabric/src/main/java/io/github/piscescup/fabricmc/clear_f3/datagen/lang` | 中英文翻译的唯一维护入口 |
| `common/src/generated/resources` | 数据生成器输出的共用语言资源，由两端打包 |

多版本构建沿用 [TeamCraft](https://github.com/Piscescup/TeamCraft) 的版本节点与相邻版本映射结构。`fabric/build.gradle` 为 `fabric/versions.json` 中的版本建立预处理图，`fabric/versions/mainProject` 指定 26.3 为公共源码入口。各相邻版本的补充映射位于 `fabric/versions/mappings/`；类型和方法改名由预处理器结合 Minecraft 映射处理，不再逐行替换 Java 文本。API 签名或行为差异在公共源码中使用 `//#if MC>=...`、`//$$` 维护。旧版生成的源码位于各版本的 `build/preprocessed/main/java`。

NeoForge 复用这张映射图。旧版的 `:fabric:<版本>:exportCommonSources` 只导出预处理后的 `io/github/piscescup/mc/` 源码。对应的 NeoForge 节点通过 Gradle 的 `commonSources` 依赖获取源码，再用 ModDevGradle 在打过补丁的游戏上编译。构建 NeoForge 会触发所需的映射任务，运行时无需 Fabric Loader 或 Fabric API。

两端的 26.3 都直接编译 `common/src/main/java`。NeoForge 旧版入口由 `preprocessLoader` 根据 `MC` 和 `DEBUG_TEXT` 选择 API，1.20.1 的入口单独保存在版本目录。预处理器持有 Gradle 项目引用，因此项目关闭配置缓存，仍可使用任务增量构建。

旧版从原版的左右文字列采集数据；1.21.9 起使用原版调试条目采集接口，保留条目开关。26.3 使用结构化提供者直接采集，其他版本通过 `VanillaDebugText` 将已知原版输出转换为带翻译键的 `DebugRow`。位置、内存、系统、光照、朝向、目标信息和图表快捷键等使用同一套语言资源。无法识别的格式保留原文，复杂统计值保留原版缩写和精度。

26.3 的色条渲染管线由 `DebugOverlayRenderer` 定义。Fabric 通过 `common/src/main/resources/clear_f3.accesswidener` 开放 `GUI_SNIPPET` 和 `RenderPipelines.register`，在客户端初始化时注册。NeoForge 已开放 `GUI_SNIPPET`，通过 `RegisterRenderPipelinesEvent` 注册同一条管线，无需额外的访问转换配置。

## 代码结构

| 类 | 职责 |
| --- | --- |
| `ClearF3References` | 共用初始化、日志及资源标识符 |
| `ClearF3Fabric` | Fabric 客户端入口 |
| `ClearF3NeoForge` | NeoForge 客户端入口 |
| `ClearF3Config` | 保存总开关，以及每条 DebugRow 独立的 Key/Value 颜色，兼容原有配置 |
| `ClearF3KeyMappings` | 可改键的 F8 开关与 F9 设置界面入口 |
| `ClearF3ConfigScreen` | 常规与条目颜色页签，保留各 Group 的折叠和页面滚动状态 |
| `ClearF3ContentList` | 可折叠、可滚动的内容区域与原生控件布局 |
| `ClearF3ColorScreen` | 预设色板、RGB/ARGB 输入和应用前预览 |
| `DebugColorRole` | 单条 DebugRow 的 Key Color 与 Value Color 定义 |
| `DebugRowCatalog` | 原版条目元数据，以及运行中发现的第三方或动态条目 |
| `ClearF3GuiTheme` / `ClearF3Button` | 半透明背景、灰色立体按钮、折叠标题和颜色色块 |
| `ClearF3ModMenu` | Fabric 可选的 Mod Menu 配置界面入口 |
| `DebugGroup` | 保存稳定 ID、可翻译标题、强调色和偏好列位 |
| `DebugRow` | 分开保存行名与带样式的值 |
| `DebugGroupContents` | 收集当前帧的结构化行和原始文本 |
| `DebugAdapter` | 组织分组、转换原版数据并接收第三方原始输出 |
| `VanillaDebugText` | 将已知原版文本格式转换为可翻译的结构化行 |
| `VanillaDebugEntries` | 按原版条目的精确类型分派到提供者实现 |
| `DebugEntryProvider` | 调试条目的统一采集入口 |
| `DebugEntryOutput` | 提供条目输出的具名行接口 |
| `DebugOverlay` | 新老版本共用的采集与绘制入口，切换世界时清理布局状态 |
| `DebugGroupLayout` | 测量组件、准备名称和值的换行、按空间折叠标签 |
| `DebugLayout` | 计算左右列位置、恢复已有列位、输出最终面板坐标 |
| `DebugPanelSize` | 宽度扩大时立即更新、缩小时短暂保留，高度随当前内容立即更新 |
| `DebugOverlayRenderer` | 按布局绘制文字、背景和色条，处理 GUI 缩放及版本间绘制接口差异 |
| `DebugScreenOverlayMixin` | 接入新版原版条目采集并交给统一入口 |
| `LegacyDebugScreenOverlayMixin` | 接入旧版左右文本列并交给同一套展示流程 |

展示模型与适配器位于 `common` 的 `client/debug` 包，原版条目提供者位于 `client/debug/entry` 包，Mixin 位于 `mixin/client` 包。公开成员使用英文 Javadoc。

## 扩展分组

分组通过 `Identifier` 保持身份稳定，每帧创建新的输出容器，再添加结构化行或普通文字：

```java
DebugGroup group = new DebugGroup(
    ClearF3References.id("example"),
    Component.translatable("clear_f3.group.example"),
    OptionalInt.of(0x55FFFF),
    DebugGroup.Column.LEFT
);
DebugGroupContents contents = new DebugGroupContents(group);
contents.addRow(new DebugRow(
    Component.translatable("clear_f3.row.example"),
    Component.literal("42").withStyle(ChatFormatting.WHITE)
));
contents.addLine("Additional information");
```

展示结构参考 [Angelica PR #2301](https://github.com/GTNewHorizons/Angelica/pull/2301) 的职责划分：`DebugOverlay` 调度采集和绘制，`DebugGroupLayout` 测量组件与换行，`DebugLayout` 输出面板坐标，`DebugOverlayRenderer` 完成实际绘制。布局结果先完整计算，再提交绘制。

新老版本共用 `DebugGroups` 的显示顺序和默认列位。游戏版本位于右上角，帧率位于左上角；未知第三方分组保留彼此的输入顺序。分组集合变化时恢复统一顺序，普通数值变化时优先保留已有列位。面板宽度扩大时立即更新，缩小时最多保留两秒；高度始终随当前内容更新，切换指向目标后不会保留上一目标的空白。空间不足时折叠长标签。窗口大小、世界或原版条目配置变化时清理布局历史。

名称与数值使用统一起始位置，手动换行和自动换行遵循同一套布局。组件继续保留翻译和样式；测量每帧使用当前字体，因此切换语言或资源包后不会复用旧的文字换行结果。旧版仍从原版文本采集，新版仍使用原版条目接口，各版本实际提供的数据和菜单能力以对应游戏版本为准。

每个原版提供者实现 `DebugEntryProvider`，通过 `DebugEntryOutput` 输出行；`VanillaDebugEntries` 只维护原版精确类型到提供者的映射。新增原版适配时，添加独立实现并登记对应类型。共享采集流程的条目可以配置同一个提供者实现。

条目的显示开关相互独立：位置、区块坐标、区段坐标、速度和生物群系虽然可显示在同一分组，仍分别遵循原版设置与简化调试信息限制。第三方条目通过 `DebugScreenDisplayer` 接口输出，自定义分组使用原有 ID 保持稳定。

## 开发与构建

完整构建需要安装 JDK 17、21 和 25。项目通过 [Gradle 的 Daemon JVM 配置](https://docs.gradle.org/current/userguide/gradle_daemon.html#sec:daemon_jvm_criteria) 为 Loom 选择本机的 JDK 25，无需改动系统默认 Java。用 `.\gradlew.bat -q javaToolchains` 检查 Gradle 识别出的 JDK。1.20.1、1.20.2 和 1.20.4 的 NeoForge 节点使用 JDK 17，Fabric 节点使用 JDK 21 编译为 Java 17 字节码。其余 1.20/1.21 节点使用 JDK 21，26.x 使用 JDK 25。CI 已配置这三个 JDK。

### Fabric

补丁版本按兼容范围共用一个构建节点：

| 构建节点 | 声明支持的游戏版本 | Java 字节码 |
| --- | --- | --- |
| `1.20.1` | 1.20–1.20.1 | 17 |
| `1.20.2` | 1.20.2 | 17 |
| `1.20.4` | 1.20.3–1.20.4 | 17 |
| `1.20.6` | 1.20.5–1.20.6 | 21 |
| `1.21.1` | 1.21–1.21.1 | 21 |
| `1.21.3` | 1.21.2–1.21.3 | 21 |
| `1.21.4` | 1.21.4 | 21 |
| `1.21.5` | 1.21.5 | 21 |
| `1.21.8` | 1.21.6–1.21.8 | 21 |
| `1.21.10` | 1.21.9–1.21.10 | 21 |
| `1.21.11` | 1.21.11 | 21 |
| `26.1.2` | 26.1–26.1.2 | 25 |
| `26.2` | 26.2 系列 | 25 |
| `26.3` | 26.3 系列 | 25 |

### NeoForge

每个节点单独声明游戏和加载器版本范围。构建号用于编译，最低版本取自安装包的依赖声明。1.x 按表中的游戏版本安装，26.x 的具体范围见各节点的 `minecraft_version_range`。

| Minecraft | NeoForge 构建号 | 声明的最低版本 | F3 接入方式 |
| --- | --- | --- | --- |
| 1.20.1 | 47.1.106 | 47.1.106 | DebugText 事件 |
| 1.20.2 | 20.2.93 | 20.2.93 | 左右列 Mixin |
| 1.20.4 | 20.4.253 | 20.4.167 | 左右列 Mixin |
| 1.20.6 | 20.6.144 | 20.6.115 | 左右列 Mixin |
| 1.21.1 | 21.1.268 | 21.1.1 | DebugText 事件 |
| 1.21.3 | 21.3.100 | 21.3.56 | DebugText 事件 |
| 1.21.4 | 21.4.161 | 21.4.121 | DebugText 事件 |
| 1.21.5 | 21.5.101 | 21.5.74 | DebugText 事件 |
| 1.21.8 | 21.8.57 | 21.8.9 | DebugText 事件 |
| 1.21.10 | 21.10.64 | 21.10.63 | 调试条目 Mixin |
| 1.21.11 | 21.11.48 | 21.11.42 | 调试条目 Mixin |
| 26.1.2 | 26.1.2.130 | 26.1.2.71 | 调试条目 Mixin |
| 26.2 | 26.2.0.95 | 26.2.0.57 | 调试条目 Mixin |
| 26.3 | 26.3.0.26-beta | 26.3.0.26-beta | 调试条目 Mixin 和管线注册事件 |

按键注册、客户端 tick 和模组列表的配置入口使用加载器 API。能取得完整左右列的版本通过 `CustomizeGuiOverlayEvent.DebugText` 读取文字，交给 `DebugOverlay` 绘制后清空原列表以免重复绘制。关闭 Clear F3 时保留原列表。这些版本不打包 Mixin。20.2–20.6 的事件只提供追加文字，沿用共享的左右列 Mixin。1.21.9 起使用共享的调试条目 Mixin，保留原版条目开关。

1.20.1 使用 ModDevGradle 的 LegacyForge 插件与 NeoForge 47 依赖，加载器 ID 为 `forge`，安装包取自 `reobfJar`。1.20.2 的 `metadata.gradle` 从 NeoForge 的 userdev 包补齐 ModDevGradle 所需的依赖信息。1.20.1 至 1.20.4 使用 `META-INF/mods.toml`，从 1.20.6 节点起使用 `META-INF/neoforge.mods.toml`。

### 常用命令

在项目根目录运行：

| 操作 | Windows 命令 |
| --- | --- |
| 构建全部模块 | `.\gradlew.bat buildAndGather` |
| 构建并汇总所有 Fabric 版本 | `.\gradlew.bat :fabric:build` |
| 仅构建 Fabric 1.20.1 | `.\gradlew.bat :fabric:1.20.1:build` |
| 仅构建 Fabric 26.3 | `.\gradlew.bat :fabric:26.3:build` |
| 启动 Fabric 1.21.1 客户端 | `.\gradlew.bat :fabric:1.21.1:runClient` |
| 启动 Fabric 26.3 客户端 | `.\gradlew.bat :fabric:26.3:runClient` |
| Fabric 26.3 数据生成 | `.\gradlew.bat :fabric:26.3:runDatagen` |
| 构建并汇总所有 NeoForge 版本 | `.\gradlew.bat :neoforge:build` |
| 仅构建 NeoForge 1.21.1 | `.\gradlew.bat :neoforge:1.21.1:build` |
| 启动 NeoForge 1.21.1 客户端 | `.\gradlew.bat :neoforge:1.21.1:runClient` |
| 启动 NeoForge 26.3 客户端 | `.\gradlew.bat :neoforge:runClient` |
| 无窗口测试 NeoForge 1.21.1 | `.\gradlew.bat :neoforge:1.21.1:runSmokeTest` |
| 无窗口测试所有 NeoForge 节点 | `.\gradlew.bat :neoforge:smokeTest --continue` |
| 检查全部 NeoForge 安装包（Python 3.11+） | `python .github/scripts/ci.py verify --targets neoforge` |

`:fabric:runClient` 和 `:fabric:runDatagen` 是 26.3 对应任务的快捷入口。Linux/macOS 将 `.\gradlew.bat` 换为 `./gradlew`。

`runSmokeTest` 利用加载器的数据生成环境初始化模组，实际加载 F3 界面类，核对 Mixin、按键注册、修饰键清除、配置工厂和 26.3 的管线注册。使用 DebugText 的节点还会通过游戏事件总线发送带有左右两列文本的测试事件，检查关闭 Clear F3 后原版文字是否保留。

CI 为选中的每个 NeoForge 节点运行该测试。公共回归用例覆盖旧配置继承与备份、跨世界的临时标签、FPS 样式、透明度、滚动条和键盘翻页。测试在节点的 `build/smokeTest` 中使用独立配置，不写入客户端运行目录和共用语言资源。测试源码不会打入安装包。实际绘制效果仍需进入游戏检查。

语言翻译维护在 Fabric 模块的 `datagen.lang.ENUSLanguageProvider` 和 `datagen.lang.ZHCNLanguageProvider`。修改 Provider 后运行 `.\gradlew.bat :fabric:runDatagen`，生成 `common/src/generated/resources/assets/clear_f3/lang/en_us.json` 和 `zh_cn.json`。这些 JSON 是生成结果，普通构建直接打包它们，无需每次启动游戏或执行数据生成；提交代码时应同时保留 Provider 与生成结果。

Fabric 所有版本和 NeoForge 都读取这个共用目录。各个旧版的 `runDatagen` 仍可用于兼容性验证，但输出到自己的 `build/generated/datagen`，不会覆盖共用结果或重复打包语言文件。语言资源由 Fabric 数据生成器维护，NeoForge 不需要加载 Fabric 的 Provider。

各版本安装包位于 `<加载器>/versions/<版本>/build/libs`。Fabric 按 `clean-f3-v<mod_version>-fabric-<fabric_api_version>mc.jar` 命名，例如 `clean-f3-v1.0.0-fabric-0.92.6+1.20.1mc.jar`。NeoForge 按 `clean-f3-v<mod_version>-mc-<mc_version>-neoforge-<neoforge_version>.jar` 命名，例如 `clean-f3-v1.0.0-mc-26.3-neoforge-26.3.0.26-beta.jar`。

根目录运行 `.\gradlew.bat buildAndGather` 后，可安装的 Fabric 和 NeoForge JAR 分别汇总到根目录的 `build/releases/fabric/` 和 `build/releases/neoforge/`。单独运行 `:fabric:build` 或 `:neoforge:build` 也会更新对应的汇总目录。源码包与开发包不参与汇总；`common` 的产物用于开发，安装时使用对应版本的主 JAR。

运行目录为 `<加载器>/run/<版本>`。进入游戏后检查 F3 文字是否只绘制一次，按 F8 切回原版，再用 F9 和模组列表入口打开设置。切换世界、改变 GUI 缩放、打开图表，并在支持条目菜单的版本核对条目开关。

新增游戏版本时，在 `fabric/versions.json`、对应的 `gradle.properties` 和相邻版本映射文件中建立节点。要同时构建 NeoForge，将相同节点加入 `neoforge/versions.json`，填写该端的版本属性，核对加载器事件与元数据格式。共享代码中的版本数字如 1.20.1 为 `12001`，1.21.11 为 `12111`，26.3 为 `260300`。分别构建两端，检查安装包、事件或 Mixin 注入点和游戏内表现。

## 发布

1. 在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 添加两个仓库 Secret，名称为 `CURSEFORGE_TOKEN` 和 `MODRINTH_TOKEN`。CurseForge 使用作者后台生成的上传令牌，Modrinth 令牌需要 **Create versions** 权限。
2. 在同一页的 **Variables** 添加 `CURSEFORGE_PROJECT_ID` 和 `MODRINTH_PROJECT_ID`，分别填写 CurseForge 数字项目 ID 和 Modrinth 项目 ID。待审项目也使用实际项目 ID。
3. 将发布工作流合入默认分支。选择未使用的版本号并更新 `gradle.properties` 的 `version`。在 `CHANGELOG.md` 中将待发布记录归入同一个二级版本标题，中英文分别使用三级标题。运行 `python .github/scripts/ci.py release-info --tag v<版本号>` 检查发布说明，然后在 GitHub **Releases** 创建指向该提交的新标签并点击 **Publish release**。旧标签 `v1.0.0` 只含 1 个 NeoForge 目标，重跑此标签不会补齐新版本。
4. 在 **Actions → Release** 查看进度。构建完成后，工作流会上传 GitHub 附件，再把每个安装包上传到 CurseForge 和 Modrinth。GitHub 预发行版在两个平台上使用 `beta` 类型。

上传任务按平台、加载器和 Minecraft 版本运行。报告上传失败时，先查对应平台是否已收到文件。也可以在 **Actions → Release → Run workflow** 中选择已有的 `tag` 和目标 `platform`，用 `targets` 指定需要补发的包，例如 `fabric:1.20.1,neoforge:26.3`。`targets` 留空会上传该平台的全部构建。手动选择 `github` 会单独更新 GitHub 的全部 Release 附件。
