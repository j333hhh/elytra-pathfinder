package dev.elytrapath.config;

import dev.elytrapath.Configs;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.util.StringUtils;

import java.util.Map;

/**
 * 配置界面中文化（采用 ArrowDodge 的双层策略）：
 * 先查语言包 key（elytra-pathfinder.config.<name>），缺失时回退到下方中文名 Map，
 * 再缺失则回退到代码内 comment。注释同理。
 */
public final class ConfigI18n {
    private ConfigI18n() {
    }

    private static final Map<String, String> NAMES = Map.ofEntries(
            // 路径规划
            Map.entry("cruiseAltitude", "巡航高度"),
            Map.entry("minClearance", "最小间隙"),
            Map.entry("waypointRadius", "航点半径"),
            Map.entry("cellSize", "网格边长"),
            Map.entry("detourMargin", "绕行边距"),
            Map.entry("heightPenalty", "高度代价"),
            Map.entry("unknownPenalty", "未知代价"),
            Map.entry("maxAStarDistance", "A*距离上限"),
            Map.entry("maxAStarNodes", "A*节点上限"),
            Map.entry("replanSeconds", "重规划间隔"),
            Map.entry("pathLookahead", "前瞻航点"),
            // 种子预测
            Map.entry("predictTerrain", "种子预测"),
            Map.entry("seed", "世界种子"),
            Map.entry("allowAboveBuildLimit", "飞越高度上限"),
            Map.entry("allowAboveRoof", "飞越下界屋顶"),
            Map.entry("longDistanceThreshold", "长距阈值"),
            Map.entry("cacheCullDistance", "缓存淘汰距离"),
            Map.entry("cacheCullSeconds", "缓存淘汰间隔"),
            // 飞行模拟
            Map.entry("simulationTicks", "模拟步数"),
            Map.entry("pitchRange", "俯仰范围"),
            Map.entry("boostTicks", "推进步数"),
            Map.entry("alwaysAllowBoost", "总是允许推进"),
            Map.entry("ignoreLava", "忽略岩浆"),
            // 火箭
            Map.entry("rocketCooldownTicks", "点火冷却"),
            Map.entry("maxRockets", "火箭上限"),
            Map.entry("targetSpeed", "目标速度"),
            Map.entry("conserveFireworks", "节省火箭"),
            Map.entry("conserveThreshold", "节省阈值"),
            Map.entry("boostAltitudeThreshold", "爬升阈值"),
            Map.entry("minBoostTicks", "最短推进"),
            Map.entry("fireworkSetbackDelay", "回档延迟"),
            // 转向
            Map.entry("maxYawRate", "偏航速率"),
            Map.entry("maxPitchRate", "俯仰速率"),
            Map.entry("launchPitch", "起飞仰角"),
            Map.entry("minPitch", "俯仰下限"),
            Map.entry("maxPitch", "俯仰上限"),
            Map.entry("smoothLook", "平滑视角"),
            Map.entry("freeLook", "自由视角"),
            // 起飞降落
            Map.entry("standingTakeoff", "原地起飞"),
            Map.entry("standingTakeoffAttempts", "起飞尝试次数"),
            Map.entry("autoLand", "自动降落"),
            Map.entry("allowEmergencyLand", "紧急降落"),
            Map.entry("minElytraDurability", "降落耐久阈值"),
            Map.entry("emergencyRockets", "降落火箭阈值"),
            Map.entry("landingSearchBudget", "降落搜索预算"),
            Map.entry("autoSwapElytra", "自动换鞘翅"),
            Map.entry("minDurabilitySwap", "换鞘翅耐久"),
            Map.entry("allowLandOnNetherFortress", "下界堡垒着陆"),
            // 安全
            Map.entry("collisionProbeDistance", "碰撞探测距离"),
            Map.entry("hitboxMargin", "命中盒余量"),
            Map.entry("arrivalHeightTolerance", "到达高度容差"),
            Map.entry("allowTightSpaces", "狭小空间"),
            // 显示
            Map.entry("showHud", "显示HUD"),
            Map.entry("detailedHud", "详细信息"),
            Map.entry("renderSimulation", "模拟轨迹"),
            Map.entry("renderRaytraces", "视线射线"),
            Map.entry("chatSpam", "聊天日志"),
            // 热键
            Map.entry("toggleAutopilot", "开关自动驾驶"),
            Map.entry("openConfig", "打开配置")
    );

    /** 在配置界面初始化时调用，按当前语言刷新所有配置项的显示名与注释。 */
    public static void apply() {
        for (IConfigBase config : Configs.getAllOptions()) {
            String name = config.getName();
            String fallback = NAMES.getOrDefault(name, config.getPrettyName());
            config.setTranslatedName(StringUtils.getTranslatedOrFallback(
                    "elytra-pathfinder.config." + name, fallback));
            config.setComment(StringUtils.getTranslatedOrFallback(
                    "elytra-pathfinder.comment." + name, config.getComment()));
        }
    }
}
