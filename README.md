# Eastern

基于 Dsj's RemixClient 的 Minecraft 作弊客户端（Fabric）。

## 简介

Eastern 是一个 Minecraft 1.21.11 的 Fabric 修改客户端，提供丰富的 PvP 和辅助功能模块。

## 功能模块

| 分类 | 模块 |
|------|------|
| **Combat（战斗）** | Aura、AutoClicker、Velocity、SuperKnockback |
| **Exploit（漏洞利用）** | Disabler、Regen |
| **Move（移动）** | Sprint、KeepSprint |
| **Player（玩家）** | ChestStealer、InventoryManager、AutoArmor、AntiBot、Teams、Targets、LightningTracker |
| **Render（渲染）** | ESP、Chams、HUD、ClickGui、ModuleList、Brightness、NoHurtCam、NoFog、Animation、ItemPhysics、DamageTint、MoreParticles |
| **World（世界）** | WorldTweaks |

## 特性

- **ClickGUI** - 可视化图形界面配置模块
- **HUD** - 可拖拽的屏幕信息显示
- **配置系统** - 支持模块配置的保存与加载
- **命令系统** - 内置 `.bind`、`.toggle`、`.config` 等命令
- **事件系统** - 基于注解的事件总线
- **数据包管理** - Blink、FakeLag、Backtrack、LagRange 等
- **Rotation 管理** - 瞄准旋转控制
- **好友系统** - 好友管理
- **通知系统** - 模块开关通知（支持 Exhibition 样式）
- **歌词显示** - 游戏内歌词展示
- **代理支持** - 内置代理管理界面
- **自定义字体** - TrueType 字体渲染
- **自定义主菜单** - 替换原版主菜单

## 构建

### 环境要求

- **JDK 21**
- **Gradle**（使用项目内置的 Gradle Wrapper）

### 构建步骤

```bash
# Windows
.\gradlew.bat build

# Linux / macOS
./gradlew build
```

构建产物位于 `build/libs/` 目录下。

## 技术栈

- **Minecraft** 1.21.11
- **Fabric Loader** 0.19.3+
- **Fabric API** 0.141.4+
- **Mixin** 注入框架
- **Lombok** 代码简化
- **Netty** 代理支持（SOCKS/HTTP）

## 许可证

本项目基于 MIT 许可证开源。详见 [LICENSE](LICENSE) 文件。

## 致谢

- 基于 Dsj's Remix Client
- Minecraft Fabric 社区
- 某个群聊里的10个人（偷懒扫码了）