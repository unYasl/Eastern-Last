# Eastern

Minecraft 1.21.11 Fabric 客户端（PvP / 辅助 / 自绘 UI）。基于 Dsj's RemixClient 重构，UI 全面换用 Skia 自绘。

> 这份 README 主要写给接手人（开发者或 AI）。重点不是介绍功能，而是「项目怎么跑起来」和「哪些地方是坑、哪些东西别再动」。

## 快速开始

### 环境要求

- **JDK 21+**：`gradle.properties` 里 `org.gradle.java.home` 显式指向了本机的 JDK 22（`C:/Program Files/Java/jdk-22`）。换机器必须改这个路径，否则 `compileJava` 会报 `does not provide the required capabilities: [JAVA_COMPILER]`。
- **Gradle**：用项目自带 Wrapper，不要单独装。

### 构建 / 运行

```bash
# Windows
.\gradlew.bat build      # 打包，产物在 build/libs/
.\gradlew.bat runClient  # 开发运行
```

开发运行用 **DevAuth** 走微软 OAuth 登录（自动弹浏览器），token 缓存在 `.devauth_cache`，长期有效。以前 `gradle.properties` 里的手动账号注入（`mc_username` 等）已删除，只走 DevAuth。

## 代码结构

源码在 `src/main/java/com/eastern/`：

| 目录 | 作用 |
|------|------|
| `Eastern.java` | 主入口：初始化 Manager、onRenderSkia 总调度 |
| `module/` | 模块系统。`impl/` 下按分类：combat / move / player / render / world / hud / exploits |
| `module/value/` | 值系统：`BoolValue` / `NumberValue` / `ModeValue` / `ColorValue` / `StringValue` / `MultiBoolValue` |
| `event/` | 事件总线：`EventBus` + `Event` + `@EventTarget`（注解式） |
| `config/` | 配置序列化：`Config` / `ConfigManager` / `ModuleConfig` |
| `command/` | 聊天栏命令（`.bind` / `.toggle` / `.config` 等） |
| `ui/` | **全部自绘 GUI（Skia）**，见下 |
| `mixin/` | Mixin 注入（含 accessor） |
| `netease/` | 网易登录 / MITM 代理 / 加密（Yggdrasil、X19、ChaCha8、Skip32） |
| `management/` | 发包管理 `packet/`（SubCore + Backtrack/Blink/Delay/FakeLag/LagRange）、Rotation、好友、目标 |
| `util/` | 工具：skia 渲染、字体、玩家/旋转/移动计算、动画库、misc |
| `gui/` | 主菜单 / 启动画面 / Splash |

### ui/ 下的 GUI 全家桶（每个风格一套独立渲染）

| 目录 | 风格 | 说明 |
|------|------|------|
| `clickgui/` | Eastern（原生） | Panel 式下拉面板 |
| `nitrogui/` | Nitro | Nitro 移植 |
| `opalgui/` | Opal | Opal 移植，7 个专属外观配置项 |
| `zengui/` | Zen / Eastern2 | Zen 移植 + Eastern2（Material 3 三栏） |
| `navengui/` | Naven | Naven 移植 |
| `staraingui/` | Starain | Starain 移植 |
| `hud/` | - | HUD 设计器（`HUDDesignerScreen` / `HUDSettingsPanel` / `HudEditOverlay`） |
| `font/` | - | TrueType 字体渲染 |
| `oneconfig/` | OneConfig | OneConfig 风格（含音乐页） |
| `risegui/` | - | **只剩 `RiseFonts` + `RiseThemes`**（Rise ClickGUI 已删，主题被 Rise ArrayList 复用） |
| `screen/` | - | 代理 / 令牌设置界面 |
| `store/` | - | 商店界面 |

## 核心约定（重点，别踩坑）

### 渲染管线

- 所有自绘 UI 走 **Skia**：`Eastern.onRenderSkia()` → 各 Screen 的 `renderSkia(Canvas)`。
- `SkiaRenderer` 负责离屏渲染贴回 GL。**不要在 render() 里直接调 `SkiaRenderer.render()`**，会搞乱 GL 管线状态。
- GUI 坐标统一用 **framebuffer 物理像素**，不是缩放后的 GUI 坐标。

### 字体约定

- CJK 必须用 **HarmonyOS Sans SC**，Latin 必须用 **Inter**，混排不出问题。
- 每个 GUI 用独立图标字体：Starain=`starain-symbols.ttf`、Naven=`icon_naven.ttf`、Zen=`zen-icon.ttf`、Opal=`opal-icon.ttf`（缺字形时回退）。新加 GUI 别复用别人的字体。

### 配置系统

- 保存时机（4 个触发点，改这里要小心）：游戏退出 `Eastern.shutdown()`、EditHUD 关闭、3 个 ClickGUI 的 `removed()`、`.bind` 命令。
- ClickGUI 面板拖拽位置存在 `ClickGui.layoutData`（"layout" 字段）；各风格 GUI 各自持久化位置（格式如 `"STARAIN=x,y"`）。
- `ThemeColorUtil.getThemeColor()` 从 ClickGui 模块的「Theme Color」读；模块管理器没就绪（主菜单）时回退默认色。

### ClickGui 风格切换

- ClickGui 模块的「GUI Style」选项：Eastern / Nitro / Opal / Zen / Naven / Starain / Eastern2。
- 部分风格用 **RightShift** 开关。Opal 风格带专属外观设置（圆角、面板宽、透明度、动画等）。

### HUD 模块

- 都继承 `HUDModule` 基类，「Show In GUI」开关 + `isHudVisible()` 统一判断显隐。**别在 HUD 模块里再写 per-GUI instanceof 白名单**。
- `ArrayListModule` 多风格：Eastern / Nitro / Opal / Rise，各自独立设置项（Rise 风格隐藏基类 Shadow/Blur）。

### 发包管理

- 发包拦截全挂在 `management/packet`：`SubCore` 是基类（active 时把包吞进队列，release 时一次性补发），Backtrack/Blink/Delay/FakeLag/LagRange 都是它的实现。
- **禁止**加入「扣 KeepAlive / 吞 sprint 包」类逻辑（详见下文已删除的 Disabler）。

### 网易登录 / 代理（netease）

- 网易服务器不走 Mojang 正版流程：`YggdrasilClient` → `X19ApiClient` 换密钥 → `GameConnection` 起 MITM 代理。
- 客户端↔代理：明文、无压缩；代理↔服务器：AES/CFB8 加密 + zlib 压缩。包格式编解码在 `FrameCodec`，加密在 `util/crypto`（ChaCha8 / Skip32 / HttpCipher / NeteaseBinary / X19TokenSigner）。

## 已删除的东西（别再加回来）

- **SpotifyModule / SpotifyAPI**：一开就崩端，且崩前自动保存把 `enabled=true` 写进配置 → 重启加载再崩，形成崩溃死循环。连带删掉了 build.gradle 里的 spotify/okhttp 依赖整块。
- **Disabler**：吞 START_SPRINTING 包 + 扣 KeepAlive/Pong 包，导致 GrimAC Simulation 判定 vl 爆表（搭路时 2 格级偏移）。**禁止再引入扣 KeepAlive / 吞 sprint 包逻辑**。
- **RiseClickGui**：用户嫌丑删除。`RiseFonts` / `RiseThemes` 保留（Rise ArrayList 在用）。
- 未使用的旧模块（已删或不在注册列表）：TabGUI、DisablerDisplay、Chams、NoFog、假格挡 / Use Item 格挡模式、FailSwing、Crosshair、JumpCircle、Particles、Trajectory。

## 参考源码（重要）

同目录 `D:\Project2\` 下放了一堆上游源码，本项目的多数 UI / 模块是 **1:1 移植**：

`Nitro源码-部分`、`Opal-V2`、`Rise-6.9.5-main`、`Starain`（Starain-*）、`Naven`（NavenAlpha）、`Zen-master`、`OneConfig-1`、`PVPUtils-main`、`Southside-sell-source-main`、`ssng`、`Prism` 等。

**改任何移植来的代码前，先翻对应的上游源文件**，很多公式、动画参数、坐标是照搬的，改一个数字可能破坏整体手感。

## 技术栈 / 依赖

- **Minecraft 1.21.11** + Fabric Loader 0.19.3 + Fabric API 0.141.4+1.21.11 + Yarn 映射 `1.21.11+build.6`
- **Skija 0.143.9**（Skia 的 Java 绑定，Windows x64）+ humbleui `types`
- **JavaCV / FFmpeg 6.1.1**（视频播放，Windows x86_64）
- **Netty** handler-proxy / codec-socks（代理）
- **DevAuth 1.2.2**（开发环境微软登录，只运行时，不打进发布 jar）
- `commons-lang3 / commons-codec / jopt-simple`：**只编译期引用**（`compileOnly`），运行时用 MC classpath 自带的版本。**不要改成 include**，否则 `jar-in-jar` 会优先加载旧版、屏蔽 MC 版本 → `NoSuchMethodError` 崩溃。
- Lombok（freefair 插件）。

## 构建产物

`build/libs/eastern-1.0-SNAPSHOT.jar`（含 jar-in-jar 依赖）。

## 遗留注意

- `gradle.properties` 里的 `org.gradle.java.home` 是本机路径，**换机器必须改**。
- `.devauth_cache` 是本地登录缓存，别提交。
- 这个仓库的默认分支是 `main`（已把 master 合并进来），开发直接推 master 或提 PR 都行。
