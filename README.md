# Elytra Pathfinder（鞘翅寻路）

面向 **Minecraft 1.21.11 + Fabric** 的客户端模组，提供接近 Baritone 的完整鞘翅自动飞行能力：

> **v0.3 重做说明**：本次融合了两套源码的优势——
> ① 从 **Baritone** 源码（已分离到 `../baritone-elytra-extracted/`）深度移植了 elytra 核心：逐 tick 物理模拟（`step`）、多俯仰角搜索（`solvePitch`）、扫掠碰撞盒检测、视线验证（DDA）、火箭 boost 时间窗（`FireworkBoost`）与地形预测缓存，全部用原版/Yarn API 重写为 `FlightSolver`，不依赖 Baritone 的 C++ 光线追踪器；
> ② 配置体系按 **ArrowDodge** 项目（`../ArrowDodge/`）的架构重做：嵌套静态类分组 + MaLiLib `IConfigHandler` 自动序列化 + `Category` 驱动的多标签页 GUI + `ConfigI18n` 双层中文化 + ModMenu 可选集成。配置从 37 项扩展到 **60 项**。

**种子地形预测**、粗网格 A* 寻路、原地起跳起飞、火箭管理、前瞻转向、碰撞生存回退、紧急降落，
以及基于 MaLiLib 的完整配置界面。

## 功能对照 Baritone

| Baritone 能力 | 本模组实现 |
| --- | --- |
| `elytraPredictTerrain` / `elytraNetherSeed` | `SeedTerrainPredictor`：用 `NoiseChunkGenerator.getHeight()` + `NoiseConfig.create(seed)` 预测未生成区块地形；`/elytrapath seed <种子>` + `/elytrapath predict true` |
| 远距离下界/主世界穿行 | 全坐标 `int/long`、世界边界夹取、超远距离线性规划、按维度限制高度（下界天花板） |
| `elytraStandingTakeoff` / `elytraAutoJump` | `standingTakeoff`：原地起跳并在上升段展开鞘翅点火，尝试次数受限 |
| `elytraConserveFireworks` / `elytraFireworkSpeed` | `conserveFireworks` + `conserveThreshold` + `targetSpeed`：只在速度不足时点火 |
| `elytraPathLookahead` | `pathLookahead`：瞄准前方第 N 个航点，高速时更切弯 |
| 火箭自动补货 | 发送 `ClickSlotC2SPacket`(QUICK_MOVE) 从背包搬运火箭到快捷栏，服务端同步 |
| 物理/碰撞生存回退 | `probeCollision` 沿航向探测地形；受阻时抬头并即时重规划 |
| `elytraAllowEmergencyLand` | 耐久或火箭不足时切到 `EMERGENCY_LANDING`，`findSafeLandingSpot` 搜索有净空的安全点 |
| 节点埋入地形重算 | 周期性 + 碰撞触发的从当前位置重规划 |
| `#elytra` / `#elytra reset` | `/elytra <x> <z> [y]` 与 `/elytrapath reset` |
| 飞行 HUD |详细 HUD：状态、坐标、目标、速度、耐久、火箭、种子预测标记 |

## 依赖版本

| 组件 | 版本 |
| --- | --- |
| Minecraft | 1.21.11 |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.141.7+1.21.11 |
| Yarn | 1.21.11+build.6 |
| MaLiLib（可选） | 0.27.21（`libs/` 本地引入） |
| Loom | 1.19.7（需 Gradle 运行在 JDK 25 上） |

> MaLiLib 官方 Maven 未发布 1.21.11 工件，因此 `libs/malilib-fabric-1.21.11-0.27.21.jar` 从 Modrinth 下载后本地引入。
> 删除该文件并注释 `build.gradle` 中的 `modImplementation files(...)` 即可构建无 GUI 版；核心功能不受影响。
> `environment: client`，malilib 以 `suggests` 声明为可选依赖。

## 构建

Loom 1.19.7 要求 Gradle 运行在 JDK 25（`options.release = 21` 保证产物兼容 Java 21）：

```bash
sdk install java 25.0.5.1.2-amzn
sdk use java 25.0.5.1.2-amzn
gradle build
```

产物：`build/libs/elytra-pathfinder-0.1.0.jar`。

## 使用

前提：穿鞘翅，快捷栏放至少一枚烟花火箭。

| 命令 | 说明 |
| --- | --- |
| `/elytrapath go <x> <z> [y]` 或 `/elytra <x> <z> [y]` | 飞往坐标；省略 y 用当前高度 |
| `/elytrapath stop` | 停止并释放输入 |
| `/elytrapath reset` | 保留目标、重置状态机重新起飞 |
| `/elytrapath status` | 状态、耐久、火箭统计 |
| `/elytrapath seed <long>` | 设置世界种子（种子预测的前提） |
| `/elytrapath predict <true\|false>` | 开关种子地形预测 |
| `/elytrapath config` | 打开 MaLiLib 配置界面（需 MaLiLib） |

装了 MaLiLib 时默认 `G` 开始/停止、`K` 打开配置界面。所有参数均可在配置界面分组调整：
路径规划、种子预测、火箭与飞行、转向、起飞降落、安全与显示。

### 种子预测使用流程（类似 Baritone）

1. `/elytrapath seed <世界种子>` —— 输入服务端实际种子（错误种子会导致绕路，与 Baritone 同理）。
2. `/elytrapath predict true` —— 开启预测。此后规划时，未加载区块会用与生成一致的噪声推算高度，
   因此能规划视野之外的长距离航线；下界（主要应用场景）效果最佳。
3. `/elytrapath go <x> <z>` 开始飞行。

## 实现要点

- 核心逻辑在纯 Java 的 `FlightSettings` / `PathPlanner` / `Autopilot` / `SeedTerrainPredictor`，与界面完全解耦。
- `ClientPlayerEntityMixin` 在 `tick()` 头部接管朝向，并在 `Input.tick()` 之后写入 `PlayerInput`，
  支持前进、跳跃（起跳）与冲刺。
- 火箭通过 `PlayerInteractItemC2SPacket` 触发，切槽用 `UpdateSelectedSlotC2SPacket`，
  背包补货用 `ClickSlotC2SPacket`；冷却、上限、节省模式均可配置。
- 每 `replanSeconds` 秒或探测到前方障碍时，从当前位置重规划，适应加载变化与偏离。
- 已做完整构建与 mixin 重映射验证（目标类/方法已转为 intermediary 名）。

> 说明：未进行进游戏实飞测试（沙箱无法启动带 GUI 的客户端）。种子预测依赖服务端与客户端使用相同的
> 生成器设置与版本；自定义世界生成（如自定义地形 gen）可能与预测存在差异。
