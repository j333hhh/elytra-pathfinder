package dev.elytrapath;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.util.JsonUtils;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.util.List;

/**
 * 模组全部配置，由 MaLiLib 驱动（注册、序列化、GUI）——采用 ArrowDodge 的分组架构：
 * 嵌套静态类按功能分组，每组内聚 OPTIONS；顶层 CATEGORIES 供 GUI 标签页与序列化共用。
 * 所有值最终同步到纯 Java 的 {@link FlightSettings}，核心逻辑不依赖 maLiLib。
 */
public final class Configs implements IConfigHandler {
    private static final String CONFIG_FILE_NAME = "elytra-pathfinder.json";
    public static final Configs INSTANCE = new Configs();

    // ============ 路径规划 ============
    public static class Pathing {
        public static final ConfigInteger CRUISE_ALTITUDE = new ConfigInteger("cruiseAltitude", 60, 16, 320,
                "巡航时高出地形的基础高度");
        public static final ConfigInteger MIN_CLEARANCE = new ConfigInteger("minClearance", 24, 8, 120,
                "任何情况下距离地形的最小间隙");
        public static final ConfigInteger WAYPOINT_RADIUS = new ConfigInteger("waypointRadius", 56, 16, 256,
                "判定到达航点的水平半径");
        public static final ConfigInteger CELL_SIZE = new ConfigInteger("cellSize", 64, 16, 256,
                "A* 粗网格边长（格）");
        public static final ConfigInteger DETOUR_MARGIN = new ConfigInteger("detourMargin", 768, 64, 4096,
                "直线两侧允许绕行的搜索边距");
        public static final ConfigDouble HEIGHT_PENALTY = new ConfigDouble("heightPenalty", 3.0, 0.0, 20.0,
                "地形每高出基准 1 格增加的路径代价");
        public static final ConfigDouble UNKNOWN_PENALTY = new ConfigDouble("unknownPenalty", 220.0, 0.0, 2000.0,
                "未加载区块的额外代价");
        public static final ConfigInteger MAX_ASTAR_DISTANCE = new ConfigInteger("maxAStarDistance", 4000, 500, 30000000,
                "超过该距离改用线性规划，避免搜索爆炸");
        public static final ConfigInteger MAX_ASTAR_NODES = new ConfigInteger("maxAStarNodes", 80000, 1000, 500000,
                "A* 节点上限");
        public static final ConfigInteger REPLAN_SECONDS = new ConfigInteger("replanSeconds", 5, 2, 120,
                "自动重规划间隔（秒）");
        public static final ConfigInteger PATH_LOOKAHEAD = new ConfigInteger("pathLookahead", 3, 1, 20,
                "前瞻多少个航点作为瞄准目标");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                CRUISE_ALTITUDE, MIN_CLEARANCE, WAYPOINT_RADIUS, CELL_SIZE, DETOUR_MARGIN,
                HEIGHT_PENALTY, UNKNOWN_PENALTY, MAX_ASTAR_DISTANCE, MAX_ASTAR_NODES,
                REPLAN_SECONDS, PATH_LOOKAHEAD);
    }

    // ============ 种子预测 ============
    public static class Prediction {
        public static final ConfigBoolean PREDICT_TERRAIN = new ConfigBoolean("predictTerrain", false,
                "用世界种子预测未生成区块的地形（下界最准，种子错误会绕路）");
        public static final ConfigString SEED = new ConfigString("seed", "0",
                "世界种子（长整型）；0 表示未设置，可用 /elytrapath seed 设置");
        public static final ConfigBoolean ALLOW_ABOVE_BUILD_LIMIT = new ConfigBoolean("allowAboveBuildLimit", true,
                "允许飞越世界高度上限（主世界/末地）");
        public static final ConfigBoolean ALLOW_ABOVE_ROOF = new ConfigBoolean("allowAboveRoof", false,
                "允许在下界 y128 屋顶之上飞行");
        public static final ConfigInteger LONG_DISTANCE_THRESHOLD = new ConfigInteger("longDistanceThreshold", 500, 32, 10000,
                "飞行距离超过该值才尝试飞越 build limit");
        public static final ConfigInteger CACHE_CULL_DISTANCE = new ConfigInteger("cacheCullDistance", 5000, 500, 50000,
                "地形缓存淘汰距离（格）");
        public static final ConfigInteger CACHE_CULL_SECONDS = new ConfigInteger("cacheCullSeconds", 180, 30, 3600,
                "地形缓存淘汰间隔（秒）");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                PREDICT_TERRAIN, SEED, ALLOW_ABOVE_BUILD_LIMIT, ALLOW_ABOVE_ROOF,
                LONG_DISTANCE_THRESHOLD, CACHE_CULL_DISTANCE, CACHE_CULL_SECONDS);
    }

    // ============ 飞行模拟（Baritone 核心）============
    public static class Simulation {
        public static final ConfigInteger SIMULATION_TICKS = new ConfigInteger("simulationTicks", 20, 4, 60,
                "每 tick 模拟的飞行步数：越大越精确越耗性能（Baritone elytraSimulationTicks）");
        public static final ConfigInteger PITCH_RANGE = new ConfigInteger("pitchRange", 25, 5, 60,
                "最大俯仰搜索偏移（度）：越大越精确越耗性能（elytraPitchRange）");
        public static final ConfigInteger BOOST_TICKS = new ConfigInteger("boostTicks", 12, 1, 60,
                "单次火箭推进在模拟中的持续 tick 数");
        public static final ConfigBoolean ALWAYS_ALLOW_BOOST = new ConfigBoolean("alwaysAllowBoost", false,
                "总是假设火箭可用（不推荐，可能空放火箭）");
        public static final ConfigBoolean IGNORE_LAVA = new ConfigBoolean("ignoreLava", false,
                "视线/碰撞检测时把岩浆视为可通行");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SIMULATION_TICKS, PITCH_RANGE, BOOST_TICKS, ALWAYS_ALLOW_BOOST, IGNORE_LAVA);
    }

    // ============ 火箭管理 ============
    public static class Rocket {
        public static final ConfigInteger ROCKET_COOLDOWN = new ConfigInteger("rocketCooldownTicks", 20, 4, 200,
                "火箭最小发射间隔（tick）");
        public static final ConfigInteger MAX_ROCKETS = new ConfigInteger("maxRockets", 0, 0, 999,
                "单次飞行最多火箭数，0 表示不限");
        public static final ConfigDouble TARGET_SPEED = new ConfigDouble("targetSpeed", 22.0, 5.0, 60.0,
                "目标巡航速度（格/秒，对应 elytraFireworkSpeed）");
        public static final ConfigBoolean CONSERVE_FIREWORKS = new ConfigBoolean("conserveFireworks", false,
                "节省火箭：仅在速度不足时点火（elytraConserveFireworks）");
        public static final ConfigDouble CONSERVE_THRESHOLD = new ConfigDouble("conserveThreshold", 0.85, 0.5, 1.0,
                "节省模式下速度低于目标的比例才点火");
        public static final ConfigInteger BOOST_ALTITUDE_THRESHOLD = new ConfigInteger("boostAltitudeThreshold", 12, 0, 100,
                "高度差超过该值才允许点火爬升");
        public static final ConfigInteger MIN_BOOST_TICKS = new ConfigInteger("minBoostTicks", 12, 0, 100,
                "火箭推进最短持续 tick");
        public static final ConfigInteger FIREWORK_SETBACK_DELAY = new ConfigInteger("fireworkSetbackDelay", 15, 0, 100,
                "被服务器回档后延迟多少 tick 才允许放火箭");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                ROCKET_COOLDOWN, MAX_ROCKETS, TARGET_SPEED, CONSERVE_FIREWORKS, CONSERVE_THRESHOLD,
                BOOST_ALTITUDE_THRESHOLD, MIN_BOOST_TICKS, FIREWORK_SETBACK_DELAY);
    }

    // ============ 转向 ============
    public static class Steering {
        public static final ConfigDouble MAX_YAW_RATE = new ConfigDouble("maxYawRate", 6.0, 0.5, 15.0,
                "每 tick 最大偏航变化（度）");
        public static final ConfigDouble MAX_PITCH_RATE = new ConfigDouble("maxPitchRate", 4.0, 0.5, 15.0,
                "每 tick 最大俯仰变化（度）");
        public static final ConfigDouble LAUNCH_PITCH = new ConfigDouble("launchPitch", 38.0, 5.0, 80.0,
                "起飞仰角（度）");
        public static final ConfigDouble MIN_PITCH = new ConfigDouble("minPitch", -60.0, -80.0, 0.0,
                "俯仰下限（低头，负值）");
        public static final ConfigDouble MAX_PITCH = new ConfigDouble("maxPitch", 60.0, 0.0, 80.0,
                "俯仰上限（抬头）");
        public static final ConfigBoolean SMOOTH_LOOK = new ConfigBoolean("smoothLook", false,
                "平滑视角变化（elytraSmoothLook）");
        public static final ConfigBoolean FREE_LOOK = new ConfigBoolean("freeLook", true,
                "飞行时允许自由视角（elytraFreeLook）");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MAX_YAW_RATE, MAX_PITCH_RATE, LAUNCH_PITCH, MIN_PITCH, MAX_PITCH, SMOOTH_LOOK, FREE_LOOK);
    }

    // ============ 起飞与降落 ============
    public static class TakeoffLanding {
        public static final ConfigBoolean STANDING_TAKEOFF = new ConfigBoolean("standingTakeoff", true,
                "原地起跳起飞（elytraAutoJump）");
        public static final ConfigInteger STANDING_TAKEOFF_ATTEMPTS = new ConfigInteger("standingTakeoffAttempts", 3, 1, 10,
                "原地起飞最多尝试次数");
        public static final ConfigBoolean AUTO_LAND = new ConfigBoolean("autoLand", true,
                "到达目标后自动降落");
        public static final ConfigBoolean ALLOW_EMERGENCY_LAND = new ConfigBoolean("allowEmergencyLand", true,
                "耐久/火箭不足时紧急降落（elytraAllowEmergencyLand）");
        public static final ConfigInteger MIN_ELYTRA_DURABILITY = new ConfigInteger("minElytraDurability", 30, 1, 400,
                "触发紧急降落的最低鞘翅耐久");
        public static final ConfigInteger EMERGENCY_ROCKETS = new ConfigInteger("emergencyRockets", 5, 0, 20,
                "剩余火箭低于该值时紧急降落（elytraMinFireworksBeforeLanding）");
        public static final ConfigInteger LANDING_SEARCH_BUDGET = new ConfigInteger("landingSearchBudget", 256, 32, 4096,
                "安全降落点搜索采样数上限");
        public static final ConfigBoolean AUTO_SWAP_ELYTRA = new ConfigBoolean("autoSwapElytra", true,
                "耐久过低时自动更换鞘翅（elytraAutoSwap）");
        public static final ConfigInteger MIN_DURABILITY_SWAP = new ConfigInteger("minDurabilitySwap", 5, 1, 100,
                "触发更换鞘翅的耐久阈值（elytraMinimumDurability）");
        public static final ConfigBoolean ALLOW_LAND_NETHER_FORTRESS = new ConfigBoolean("allowLandOnNetherFortress", false,
                "允许在下界砖（堡垒）上着陆");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STANDING_TAKEOFF, STANDING_TAKEOFF_ATTEMPTS, AUTO_LAND, ALLOW_EMERGENCY_LAND,
                MIN_ELYTRA_DURABILITY, EMERGENCY_ROCKETS, LANDING_SEARCH_BUDGET,
                AUTO_SWAP_ELYTRA, MIN_DURABILITY_SWAP, ALLOW_LAND_NETHER_FORTRESS);
    }

    // ============ 安全 ============
    public static class Safety {
        public static final ConfigInteger COLLISION_PROBE_DISTANCE = new ConfigInteger("collisionProbeDistance", 60, 16, 256,
                "前方碰撞探测距离（格）");
        public static final ConfigDouble HITBOX_MARGIN = new ConfigDouble("hitboxMargin", 0.2, 0.0, 4.0,
                "命中盒安全余量（elytraMinimumAvoidance）");
        public static final ConfigInteger ARRIVAL_HEIGHT_TOLERANCE = new ConfigInteger("arrivalHeightTolerance", 14, 4, 64,
                "到达允许的高度差");
        public static final ConfigBoolean ALLOW_TIGHT_SPACES = new ConfigBoolean("allowTightSpaces", false,
                "允许在狭小空间飞行（elytraAllowTightSpaces，危险）");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COLLISION_PROBE_DISTANCE, HITBOX_MARGIN, ARRIVAL_HEIGHT_TOLERANCE, ALLOW_TIGHT_SPACES);
    }

    // ============ 显示 ============
    public static class Display {
        public static final ConfigBoolean SHOW_HUD = new ConfigBoolean("showHud", true,
                "显示状态 HUD");
        public static final ConfigBoolean DETAILED_HUD = new ConfigBoolean("detailedHud", true,
                "HUD 显示详细信息（坐标/速度/耐久/火箭）");
        public static final ConfigBoolean RENDER_SIMULATION = new ConfigBoolean("renderSimulation", false,
                "渲染求解出的模拟飞行轨迹（elytraRenderSimulation）");
        public static final ConfigBoolean RENDER_RAYTRACES = new ConfigBoolean("renderRaytraces", false,
                "渲染视线检测的射线（elytraRenderRaytraces）");
        public static final ConfigBoolean CHAT_SPAM = new ConfigBoolean("chatSpam", false,
                "聊天框输出详细飞行日志（elytraChatSpam）");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SHOW_HUD, DETAILED_HUD, RENDER_SIMULATION, RENDER_RAYTRACES, CHAT_SPAM);
    }

    // ============ 热键 ============
    public static class Hotkeys {
        public static final ConfigHotkey TOGGLE = new ConfigHotkey("toggleAutopilot", "KEY_G",
                "开始 / 停止鞘翅自动驾驶");
        public static final ConfigHotkey OPEN_GUI = new ConfigHotkey("openConfig", "KEY_K",
                "打开配置界面");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(TOGGLE, OPEN_GUI);
    }

    /** 序列化分类（与 ArrowDodge 一致：name + options）。 */
    public record Category(String name, List<IConfigBase> options) {}

    public static final List<Category> CATEGORIES = ImmutableList.of(
            new Category("Pathing", Pathing.OPTIONS),
            new Category("Prediction", Prediction.OPTIONS),
            new Category("Simulation", Simulation.OPTIONS),
            new Category("Rocket", Rocket.OPTIONS),
            new Category("Steering", Steering.OPTIONS),
            new Category("TakeoffLanding", TakeoffLanding.OPTIONS),
            new Category("Safety", Safety.OPTIONS),
            new Category("Display", Display.OPTIONS),
            new Category("Hotkeys", Hotkeys.OPTIONS));

    private static final ImmutableList<IConfigBase> ALL_OPTIONS = buildAllOptions();
    private static final ImmutableList<ConfigHotkey> ALL_HOTKEYS = ImmutableList.of(
            Hotkeys.TOGGLE, Hotkeys.OPEN_GUI);

    private static ImmutableList<IConfigBase> buildAllOptions() {
        ImmutableList.Builder<IConfigBase> b = ImmutableList.builder();
        for (Category c : CATEGORIES) b.addAll(c.options());
        return b.build();
    }

    public static ImmutableList<IConfigBase> getAllOptions() {
        return ALL_OPTIONS;
    }

    public static ImmutableList<ConfigHotkey> getAllHotkeys() {
        return ALL_HOTKEYS;
    }

    public void bindHotkeys(IHotkeyCallback toggle, IHotkeyCallback openGui) {
        Hotkeys.TOGGLE.getKeybind().setCallback(toggle);
        Hotkeys.OPEN_GUI.getKeybind().setCallback(openGui);
    }

    /** 把全部配置值同步到核心设置对象。 */
    public void applyToSettings() {
        FlightSettings s = FlightSettings.INSTANCE;
        // 路径规划
        s.cruiseAltitude = Pathing.CRUISE_ALTITUDE.getIntegerValue();
        s.minClearance = Pathing.MIN_CLEARANCE.getIntegerValue();
        s.waypointRadius = Pathing.WAYPOINT_RADIUS.getIntegerValue();
        s.cellSize = Pathing.CELL_SIZE.getIntegerValue();
        s.detourMargin = Pathing.DETOUR_MARGIN.getIntegerValue();
        s.heightPenalty = Pathing.HEIGHT_PENALTY.getDoubleValue();
        s.unknownPenalty = Pathing.UNKNOWN_PENALTY.getDoubleValue();
        s.maxAStarDistance = Pathing.MAX_ASTAR_DISTANCE.getIntegerValue();
        s.maxAStarNodes = Pathing.MAX_ASTAR_NODES.getIntegerValue();
        s.replanSeconds = Pathing.REPLAN_SECONDS.getIntegerValue();
        s.pathLookahead = Pathing.PATH_LOOKAHEAD.getIntegerValue();
        // 种子预测
        s.predictTerrain = Prediction.PREDICT_TERRAIN.getBooleanValue();
        try {
            s.seed = Long.parseLong(Prediction.SEED.getStringValue().trim());
        } catch (Exception e) {
            s.seed = 0L;
        }
        s.allowAboveBuildLimit = Prediction.ALLOW_ABOVE_BUILD_LIMIT.getBooleanValue();
        s.allowAboveRoof = Prediction.ALLOW_ABOVE_ROOF.getBooleanValue();
        s.longDistanceThreshold = Prediction.LONG_DISTANCE_THRESHOLD.getIntegerValue();
        s.cacheCullDistance = Prediction.CACHE_CULL_DISTANCE.getIntegerValue();
        s.cacheCullSeconds = Prediction.CACHE_CULL_SECONDS.getIntegerValue();
        // 飞行模拟
        s.simulationTicks = Simulation.SIMULATION_TICKS.getIntegerValue();
        s.pitchRange = Simulation.PITCH_RANGE.getIntegerValue();
        s.boostTicks = Simulation.BOOST_TICKS.getIntegerValue();
        s.alwaysAllowBoost = Simulation.ALWAYS_ALLOW_BOOST.getBooleanValue();
        s.ignoreLava = Simulation.IGNORE_LAVA.getBooleanValue();
        // 火箭
        s.rocketCooldownTicks = Rocket.ROCKET_COOLDOWN.getIntegerValue();
        s.maxRockets = Rocket.MAX_ROCKETS.getIntegerValue();
        s.targetSpeed = Rocket.TARGET_SPEED.getDoubleValue();
        s.conserveFireworks = Rocket.CONSERVE_FIREWORKS.getBooleanValue();
        s.conserveThreshold = Rocket.CONSERVE_THRESHOLD.getDoubleValue();
        s.boostAltitudeThreshold = Rocket.BOOST_ALTITUDE_THRESHOLD.getIntegerValue();
        s.minBoostTicks = Rocket.MIN_BOOST_TICKS.getIntegerValue();
        s.fireworkSetbackDelay = Rocket.FIREWORK_SETBACK_DELAY.getIntegerValue();
        // 转向
        s.maxYawRate = (float) Steering.MAX_YAW_RATE.getDoubleValue();
        s.maxPitchRate = (float) Steering.MAX_PITCH_RATE.getDoubleValue();
        s.launchPitch = (float) Steering.LAUNCH_PITCH.getDoubleValue();
        s.minPitch = (float) Steering.MIN_PITCH.getDoubleValue();
        s.maxPitch = (float) Steering.MAX_PITCH.getDoubleValue();
        s.smoothLook = Steering.SMOOTH_LOOK.getBooleanValue();
        s.freeLook = Steering.FREE_LOOK.getBooleanValue();
        // 起飞降落
        s.standingTakeoff = TakeoffLanding.STANDING_TAKEOFF.getBooleanValue();
        s.standingTakeoffAttempts = TakeoffLanding.STANDING_TAKEOFF_ATTEMPTS.getIntegerValue();
        s.autoLand = TakeoffLanding.AUTO_LAND.getBooleanValue();
        s.allowEmergencyLand = TakeoffLanding.ALLOW_EMERGENCY_LAND.getBooleanValue();
        s.minElytraDurability = TakeoffLanding.MIN_ELYTRA_DURABILITY.getIntegerValue();
        s.emergencyRockets = TakeoffLanding.EMERGENCY_ROCKETS.getIntegerValue();
        s.landingSearchBudget = TakeoffLanding.LANDING_SEARCH_BUDGET.getIntegerValue();
        s.autoSwapElytra = TakeoffLanding.AUTO_SWAP_ELYTRA.getBooleanValue();
        s.minDurabilitySwap = TakeoffLanding.MIN_DURABILITY_SWAP.getIntegerValue();
        s.allowLandOnNetherFortress = TakeoffLanding.ALLOW_LAND_NETHER_FORTRESS.getBooleanValue();
        // 安全
        s.collisionProbeDistance = Safety.COLLISION_PROBE_DISTANCE.getIntegerValue();
        s.hitboxMargin = Safety.HITBOX_MARGIN.getDoubleValue();
        s.arrivalHeightTolerance = Safety.ARRIVAL_HEIGHT_TOLERANCE.getIntegerValue();
        s.allowTightSpaces = Safety.ALLOW_TIGHT_SPACES.getBooleanValue();
        // 显示
        s.showHud = Display.SHOW_HUD.getBooleanValue();
        s.detailedHud = Display.DETAILED_HUD.getBooleanValue();
        s.renderSimulation = Display.RENDER_SIMULATION.getBooleanValue();
        s.renderRaytraces = Display.RENDER_RAYTRACES.getBooleanValue();
        s.chatSpam = Display.CHAT_SPAM.getBooleanValue();
    }

    // ============ IConfigHandler ============
    @Override
    public void load() {
        loadFromFile();
        applyToSettings();
    }

    @Override
    public void save() {
        saveToFile();
    }

    @Override
    public void onConfigsChanged() {
        saveToFile();
        applyToSettings();
    }

    private static File configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME).toFile();
    }

    private static void loadFromFile() {
        File f = configFile();
        if (f.exists() && f.isFile() && f.canRead()) {
            var element = JsonUtils.parseJsonFile(f);
            if (element != null && element.isJsonObject()) {
                readAll(element.getAsJsonObject());
            }
        }
    }

    private static void readAll(com.google.gson.JsonObject root) {
        for (Category c : CATEGORIES) {
            ConfigUtils.readConfigBase(root, c.name(), c.options());
        }
        ConfigUtils.readHotkeys(root, "Hotkeys", ALL_HOTKEYS);
    }

    private static void saveToFile() {
        File dir = FabricLoader.getInstance().getConfigDir().toFile();
        if ((dir.exists() && dir.isDirectory()) || dir.mkdirs()) {
            var root = new com.google.gson.JsonObject();
            for (Category c : CATEGORIES) {
                ConfigUtils.writeConfigBase(root, c.name(), c.options());
            }
            ConfigUtils.writeHotkeys(root, "Hotkeys", ALL_HOTKEYS);
            JsonUtils.writeJsonToFile(root, new File(dir, CONFIG_FILE_NAME));
        }
    }
}
