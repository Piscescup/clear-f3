# Changelog

This file summarizes the features and configuration of each Clear F3 version.

## Unreleased

### Changes

- Extend NeoForge support to the same 14 Minecraft targets as Fabric.
- Preserve legacy row colors and unknown settings. Back up damaged settings before the next save.
- Keep color drafts and keyboard focus when resizing. Fix scrolling in small windows, left-button dragging on 26.3, cursor blinking on 1.20.1 and single-key rebinding on NeoForge.
- Keep the original GPU warning color, recognize older debug text formats and avoid a spurious zero allocation rate after garbage collection on 26.3.
- Shorten long tag lists before omitting other panels. Show the number of hidden panels when there is room and clear unedited temporary labels when changing worlds.

### 更新

- NeoForge 扩展到与 Fabric 相同的 14 个 Minecraft 构建目标。
- 继承旧版条目配色，保留未知设置，保存前备份损坏的配置文件。
- 调整窗口大小时保留颜色草稿和键盘焦点。修复小窗口滚动、26.3 左键拖动、1.20.1 输入光标闪烁和 NeoForge 单键改绑问题。
- 保留 GPU 警告色，兼容旧版调试文本格式，修复 26.3 垃圾回收后内存分配速率误显示为零的问题。
- 优先缩短过长的标签列表，在有空位时提示未显示的面板数量。切换世界时清理未改色的临时标签。

## 1.0.0

### Features

#### Debug overlay

- Introduces a grouped F3 overlay inspired by Minecraft 26.4.
- Aligns row labels and values, wraps long content, and supports continuation lines.
- Keeps panel widths stable during ordinary value changes and shortens eligible tag lists when space is limited.
- Uses a fixed overlay scale equivalent to GUI Scale 2 while preserving the applicable vanilla debug options, restrictions, and charts.
- Supports switching between Clear F3 and vanilla F3 with F8; F3 continues to show or hide the debug screen.

#### Customization

- Adds General and Row colors settings pages with collapsible groups and scrolling.
- Allows independent Key Color and Value Color settings for each debug row.
- Provides 16 color presets, RGB/ARGB hex input, and a preview before applying a change.

#### Platforms and builds

- Runs on the client in singleplayer and multiplayer.
- Includes 14 Fabric build targets from 1.20.1 through 26.3, plus NeoForge 26.3.

---

### 功能

#### 调试界面

- 提供参考 Minecraft 26.4 设计的分组式 F3 界面。

#### 自定义配置

- 增加“常规”和“条目颜色”设置页，支持分组折叠与滚动浏览。
- 每条 DebugRow 可分别设置 Key Color 与 Value Color。
- 提供 16 种预设颜色、RGB/ARGB 十六进制输入，以及应用前预览。

#### 平台与构建

- 仅在客户端运行，可用于单人游戏和多人服务器。
- 提供从 1.20.1 到 26.3 的 14 个 Fabric 构建目标，以及 NeoForge 26.3。
