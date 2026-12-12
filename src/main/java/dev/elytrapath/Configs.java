package dev.elytrapath;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * malilib 配置处理器。仅当 malilib 存在时由 MalilibIntegration 加载。
 * 所有值最终同步到纯 Java 的 FlightSettings，核心逻辑不依赖 malilib。
 */
public final class Configs implements IConfigHandler {
    public static final Configs INSTANCE = new Configs();

    // ---- 路径规划 ----
    public final ConfigInteger cruiseAltitude = new ConfigInteger("cruiseAltitude", 60, 16, 320, "巡航时高出地形的基础高度");
    public final ConfigInteger minClearance = new ConfigInteger("minClearance", 24, 8, 120, "距离地形的最小间隙");
    public final ConfigInteger waypointRadius = new ConfigInteger("waypointRadius", 56, 16, 256, "判定到达航点的水平半径");
    public final ConfigInteger cellSize = new ConfigInteger("cellSize", 64, 16, 256, "A* 粗网格边长（格）");
    public final ConfigInteger detourMargin = new ConfigInteger("detourMargin", 768, 64, 4096, "允许绕开直线的搜索边距");
    public final ConfigDouble heightPenalty = new ConfigDouble("heightPenalty", 3.0, 0.0, 20.0, "地形每高出基准 1 格的代价");
    public final ConfigDouble unknownPenalty = new ConfigDouble("unknownPenalty", 220.0, 0.0, 2000.0, "未加载区块的额外代价");
    public final ConfigInteger maxAStarDistance = new ConfigInteger("maxAStarDistance", 4000, 500, 30000000, "超过该距离改用线性规划");
    public final ConfigInteger maxAStarNodes = new ConfigInteger("maxAStarNodes", 80000, 1000, 500000, "A* 节点上限");
    public final ConfigInteger replanSeconds = new ConfigInteger("replanSeconds", 5, 2, 120, "自动重规划间隔（秒）");
    public final ConfigInteger pathLookahead = new ConfigInteger("pathLookahead", 3, 1, 20, "前瞻航点数（越大越切弯）");

    // ---- 种子地形预测 ----
    public final ConfigBoolean predictTerrain = new ConfigBoolean("predictTerrain", false, "用种子预测未生成区块地形（需要正确种子）");
    public final ConfigString seed = new ConfigString("seed", "0", "世界种子（长整型）；0 表示未设置，可用 /elytrapath seed 设置");

    // ---- 火箭与飞行 ----
    public final ConfigInteger rocketCooldown = new ConfigInteger("rocketCooldownTicks", 20, 4, 200, "火箭最小发射间隔（tick）");
    public final ConfigInteger maxRockets = new ConfigInteger("maxRockets", 0, 0, 999, "单次飞行最多火箭数，0 不限");
    public final ConfigDouble targetSpeed = new ConfigDouble("targetSpeed", 22.0, 5.0, 60.0, "目标巡航速度（格/秒）");
    public final ConfigBoolean conserveFireworks = new ConfigBoolean("conserveFireworks", false, "节省火箭：仅在速度不足时点火");
    public final ConfigDouble conserveThreshold = new ConfigDouble("conserveThreshold", 0.85, 0.5, 1.0, "节省模式下速度低于目标的比例才点火");
    public final ConfigInteger boostAltitudeThreshold = new ConfigInteger("boostAltitudeThreshold", 12, 0, 100, "高度差超过该值才允许点火爬升");
    public final ConfigInteger minBoostTicks = new ConfigInteger("minBoostTicks", 12, 0, 100, "火箭推进最短持续 tick");

    // ---- 转向 ----
    public final ConfigDouble maxYawRate = new ConfigDouble("maxYawRate", 4.0, 0.5, 15.0, "每 tick 最大偏航变化（度）");
    public final ConfigDouble maxPitchRate = new ConfigDouble("maxPitchRate", 2.5, 0.5, 15.0, "每 tick 最大俯仰变化（度）");
    public final ConfigDouble launchPitch = new ConfigDouble("launchPitch", 38.0, 5.0, 80.0, "起飞仰角（度）");
    public final ConfigDouble minPitch = new ConfigDouble("minPitch", -32.0, -60.0, 0.0, "俯仰下限（低头）");
    public final ConfigDouble maxPitch = new ConfigDouble("maxPitch", 24.0, 0.0, 60.0, "俯仰上限（抬头）");

    // ---- 起飞与降落 ----
    public final ConfigBoolean standingTakeoff = new ConfigBoolean("standingTakeoff", true, "原地起跳起飞（无需悬崖）");
    public final ConfigInteger standingTakeoffAttempts = new ConfigInteger("standingTakeoffAttempts", 3, 1, 10, "原地起飞最多尝试次数");
    public final ConfigBoolean autoLand = new ConfigBoolean("autoLand", true, "到达后自动降落");
    public final ConfigBoolean allowEmergencyLand = new ConfigBoolean("allowEmergencyLand", true, "耐久/火箭不足时紧急降落");
    public final ConfigInteger minElytraDurability = new ConfigInteger("minElytraDurability", 30, 1, 400, "触发紧急降落的最低鞘翅耐久");
    public final ConfigInteger emergencyRockets = new ConfigInteger("emergencyRockets", 1, 0, 20, "剩余火箭低于该值时紧急降落");
    public final ConfigInteger landingSearchBudget = new ConfigInteger("landingSearchBudget", 256, 32, 4096, "降落点搜索采样数上限");

    // ---- 安全 ----
    public final ConfigInteger collisionProbeDistance = new ConfigInteger("collisionProbeDistance", 60, 16, 256, "前方碰撞探测距离（格）");
    public final ConfigInteger hitboxMargin = new ConfigInteger("hitboxMargin", 3, 1, 16, "命中盒安全余量（格）");
    public final ConfigInteger arrivalHeightTolerance = new ConfigInteger("arrivalHeightTolerance", 14, 4, 64, "到达允许的高度差");

    // ---- 显示 ----
    public final ConfigBoolean showHud = new ConfigBoolean("showHud", true, "显示状态 HUD");
    public final ConfigBoolean detailedHud = new ConfigBoolean("detailedHud", true, "HUD 显示详细信息");

    // ---- 热键 ----
    public final ConfigHotkey toggleHotkey = new ConfigHotkey("toggleAutopilot", "KEY_G", "开始 / 停止鞘翅自动驾驶");
    public final ConfigHotkey configHotkey = new ConfigHotkey("openConfig", "KEY_K", "打开配置界面");

    private final List<IConfigBase> options = Arrays.asList(
            cruiseAltitude, minClearance, waypointRadius, cellSize, detourMargin,
            heightPenalty, unknownPenalty, maxAStarDistance, maxAStarNodes, replanSeconds, pathLookahead,
            predictTerrain, seed,
            rocketCooldown, maxRockets, targetSpeed, conserveFireworks, conserveThreshold,
            boostAltitudeThreshold, minBoostTicks,
            maxYawRate, maxPitchRate, launchPitch, minPitch, maxPitch,
            standingTakeoff, standingTakeoffAttempts, autoLand, allowEmergencyLand,
            minElytraDurability, emergencyRockets, landingSearchBudget,
            collisionProbeDistance, hitboxMargin, arrivalHeightTolerance,
            showHud, detailedHud
    );

    private final List<ConfigHotkey> hotkeys = Arrays.asList(toggleHotkey, configHotkey);

    private final Path configPath = FabricLoader.getInstance().getConfigDir()
            .resolve("elytra-pathfinder.json");

    private Configs() {
    }

    public List<IConfigBase> getOptions() {
        return options;
    }

    public List<ConfigHotkey> getHotkeys() {
        return hotkeys;
    }

    /** 把配置值同步到核心设置对象。 */
    public void applyToSettings() {
        FlightSettings s = FlightSettings.INSTANCE;
        s.cruiseAltitude = cruiseAltitude.getIntegerValue();
        s.minClearance = minClearance.getIntegerValue();
        s.waypointRadius = waypointRadius.getIntegerValue();
        s.cellSize = cellSize.getIntegerValue();
        s.detourMargin = detourMargin.getIntegerValue();
        s.heightPenalty = heightPenalty.getDoubleValue();
        s.unknownPenalty = unknownPenalty.getDoubleValue();
        s.maxAStarDistance = maxAStarDistance.getIntegerValue();
        s.maxAStarNodes = maxAStarNodes.getIntegerValue();
        s.replanSeconds = replanSeconds.getIntegerValue();
        s.pathLookahead = pathLookahead.getIntegerValue();
        s.predictTerrain = predictTerrain.getBooleanValue();
        try {
            s.seed = Long.parseLong(seed.getStringValue().trim());
        } catch (Exception e) {
            s.seed = 0L;
        }
        s.rocketCooldownTicks = rocketCooldown.getIntegerValue();
        s.maxRockets = maxRockets.getIntegerValue();
        s.targetSpeed = targetSpeed.getDoubleValue();
        s.conserveFireworks = conserveFireworks.getBooleanValue();
        s.conserveThreshold = conserveThreshold.getDoubleValue();
        s.boostAltitudeThreshold = boostAltitudeThreshold.getIntegerValue();
        s.minBoostTicks = minBoostTicks.getIntegerValue();
        s.maxYawRate = (float) maxYawRate.getDoubleValue();
        s.maxPitchRate = (float) maxPitchRate.getDoubleValue();
        s.launchPitch = (float) launchPitch.getDoubleValue();
        s.minPitch = (float) minPitch.getDoubleValue();
        s.maxPitch = (float) maxPitch.getDoubleValue();
        s.standingTakeoff = standingTakeoff.getBooleanValue();
        s.standingTakeoffAttempts = standingTakeoffAttempts.getIntegerValue();
        s.autoLand = autoLand.getBooleanValue();
        s.allowEmergencyLand = allowEmergencyLand.getBooleanValue();
        s.minElytraDurability = minElytraDurability.getIntegerValue();
        s.emergencyRockets = emergencyRockets.getIntegerValue();
        s.landingSearchBudget = landingSearchBudget.getIntegerValue();
        s.collisionProbeDistance = collisionProbeDistance.getIntegerValue();
        s.hitboxMargin = hitboxMargin.getIntegerValue();
        s.arrivalHeightTolerance = arrivalHeightTolerance.getIntegerValue();
        s.showHud = showHud.getBooleanValue();
        s.detailedHud = detailedHud.getBooleanValue();
    }

    public void bindHotkeys(IHotkeyCallback toggle, IHotkeyCallback openGui) {
        toggleHotkey.getKeybind().setCallback(toggle);
        configHotkey.getKeybind().setCallback(openGui);
    }

    @Override
    public void load() {
        try {
            JsonObject root = Files.exists(configPath)
                    ? JsonParser.parseString(Files.readString(configPath, StandardCharsets.UTF_8)).getAsJsonObject()
                    : new JsonObject();
            ConfigUtils.readConfigBase(root, "options", options);
            ConfigUtils.readHotkeys(root, "hotkeys", hotkeys);
        } catch (Exception e) {
            ElytraPathMod.LOGGER.warn("读取配置失败，使用默认值: {}", e.getMessage());
        }
        applyToSettings();
    }

    @Override
    public void save() {
        try {
            JsonObject root = new JsonObject();
            ConfigUtils.writeConfigBase(root, "options", options);
            ConfigUtils.writeHotkeys(root, "hotkeys", hotkeys);
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, new GsonBuilder().setPrettyPrinting().create().toJson(root),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            ElytraPathMod.LOGGER.warn("保存配置失败: {}", e.getMessage());
        }
    }

    @Override
    public void onConfigsChanged() {
        applyToSettings();
        save();
    }
}
