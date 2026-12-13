# Elytra Pathfinder（1.21.1 · 无依赖版）

Minecraft **1.21.1 Fabric** 的鞘翅自动驾驶 / 寻路模组，功能对标 Baritone 的 elytra 模式，并支持**基于世界种子的地形预测**（种子寻路）。

> **本次重做**：① 从 Baritone 源码（已分离到 `../baritone-elytra-extracted/`）深度移植了 elytra 核心算法——逐 tick 物理模拟、多俯仰搜索、扫掠碰撞盒、视线验证、火箭 boost 时间窗，用原版 API 重写为 `FlightSolver`（无 C++ 依赖）；② 配置界面按 ArrowDodge（`../ArrowDodge/`）的分组思想重做为**分组标签页 + 中文名 + 悬浮注释**，仍保持零外部依赖。配置项扩展到 **60 项**。

## 核心特点

- **零外部依赖**：只依赖 Fabric Loader，不依赖 Fabric API、不依赖 maLiLib。
  - 事件、HUD、命令、输入接管全部通过 **Mixin** 挂钩实现。
  - 配置界面用原版 `Screen` / `ButtonWidget` / `SliderWidget` 自行绘制。
  - 配置持久化用 Minecraft 自带的 Gson，写入 `config/elytra-pathfinder.json`。
- **信雅互联（Sinytra Connector）兼容**：因为没有 Fabric API / maLiLib 的转译需求，可直接放进信雅互联环境加载。
- **环境**：`client`，仅客户端逻辑，无服务端类。

## 功能

| 类别 | 内容 |
| --- | --- |
| 寻路 | 粗网格 A*（含地形高度与未知区块代价）、长距离线性规划、全坐标与维度高度边界 |
| 种子寻路 | 用世界种子 + `NoiseChunkGenerator.getHeightOnGround` 预测未生成区块地形，规划视野外航线 |
| 飞行控制 | 起飞→爬升→巡航→降落状态机、PD 式高度控制、限幅转向、前瞻瞄准 |
| 火箭 | 冷却 / 上限 / 节省模式 / 背包自动补货（Shift+点击同步包） |
| 安全 | 碰撞探测即时重规划、耐久/火箭不足紧急降落、安全降落点搜索 |
| 界面 | 原版风格分页设置界面（35 项配置自动控件） |
| HUD | 状态、目标、速度、火箭、耐久 |
| 命令 | `/elytrapath ...`（别名 `/elytra`） |

## 安装

1. 安装 Fabric Loader 0.20.1（1.21.1）。
2. 把本模组的 jar 放入 `mods` 目录。
3. **无需** Fabric API、**无需** maLiLib。

在信雅互联环境中：把 jar 放进对应实例的 `mods` 目录即可，由连接器加载。

## 命令

```
/elytrapath help                  查看帮助
/elytrapath go <x> <z> [y]        开始寻路（y 可选，默认 120）
/elytrapath stop                  停止
/elytrapath status                查看状态
/elytrapath reset                 重置状态机
/elytrapath seed <long>           设置世界种子（种子寻路用）
/elytrapath predict <true|false>  开关种子预测
/elytrapath config                打开设置界面
```

`/elytra` 是 `/elytrapath` 的别名。

## 种子寻路用法

1. 用 `/elytrapath seed <世界种子>` 设置与服务器一致的世界种子。
2. `/elytrapath predict true` 开启预测。
3. `/elytrapath go <x> <z>` 开始飞行。

> 主世界按生物群系高度可能有偏差；下界（基岩天花板下）预测最准，与 Baritone 同理。种子设错会绕路。

## 配置界面

`/elytrapath config` 打开，分页显示所有配置项：布尔项用按钮切换，数值项用滑块，改动即时写入 `config/elytra-pathfinder.json`。也可用 "重置默认" 恢复。

## 构建

```bash
# 需要 JDK 25 运行 Gradle（Loom 1.19.7 要求），产物兼容 Java 21
./gradlew clean build
```

产物：`build/libs/elytra-pathfinder-0.2.0.jar`

## 技术说明

- Mixin 目标（1.21.1 Yarn）：`ClientPlayerEntity.tick/tickMovement`、`MinecraftClient.tick`、`InGameHud.render`、`ClientPlayNetworkHandler.sendChatMessage/sendChatCommand/sendCommand`。
- 1.21.1 的滑翔判定是 `isFallFlying()`，选中槽是直接字段 `PlayerInventory.selectedSlot`，世界顶高是 `getTopY()`——均已按该版本校正。
- 命令拦截：在聊天发送方法的 HEAD 注入并 `cancel`，因此不会把 `/elytrapath` 命令发给服务器。
