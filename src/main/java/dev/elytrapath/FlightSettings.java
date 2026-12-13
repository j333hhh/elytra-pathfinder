package dev.elytrapath;

/**
 * 纯 Java 设置对象，核心逻辑不依赖任何界面库。
 * maLiLib 配置界面（若存在）只负责读写这里的字段。
 *
 * <p>配置项融合 Baritone elytra 的完整集：飞行模拟、俯仰搜索、火箭管理、
 * 种子预测、起飞降落、缓存淘汰等；按功能分组，便于 ArrowDodge 风格界面呈现。</p>
 */
public final class FlightSettings {
    // ============ 路径规划 ============
    /** 巡航时高出地形的基础高度 */
    public int cruiseAltitude = 60;
    /** 任何情况下距离地形的最小间隙 */
    public int minClearance = 24;
    /** 判定到达一个航点的水平半径 */
    public int waypointRadius = 56;
    /** A* 粗网格边长 */
    public int cellSize = 64;
    /** 直线两侧允许绕行的搜索边距 */
    public int detourMargin = 768;
    /** 每高出基准高度 1 格增加的路径代价 */
    public double heightPenalty = 3.0;
    /** 未加载区块（地形未知）的额外代价 */
    public double unknownPenalty = 220.0;
    /** 超过该距离改用线性规划，避免搜索爆炸 */
    public int maxAStarDistance = 4000;
    /** A* 节点上限 */
    public int maxAStarNodes = 80000;
    /** 自动重规划间隔（秒） */
    public int replanSeconds = 5;
    /** 前瞻多少个航点作为瞄准目标 */
    public int pathLookahead = 3;

    // ============ 种子预测（Baritone elytraPredictTerrain / NetherSeed）============
    /** 是否使用种子预测未生成区块地形 */
    public boolean predictTerrain = false;
    /** 世界种子，0 表示未设置 */
    public long seed = 0L;
    /** 允许飞越世界高度上限（elytraAllowAboveBuildLimit） */
    public boolean allowAboveBuildLimit = true;
    /** 允许在下界 y128 屋顶之上飞行（elytraAllowAboveRoof） */
    public boolean allowAboveRoof = false;
    /** 长距离飞行阈值，超过才尝试飞越build limit（elytraLongDistanceThreshold） */
    public int longDistanceThreshold = 500;
    /** 区块缓存最大距离（elytraCacheCullDistance） */
    public int cacheCullDistance = 5000;
    /** 缓存淘汰间隔（秒） */
    public int cacheCullSeconds = 180;

    // ============ 飞行模拟（Baritone elytraSimulationTicks / PitchRange）============
    /** 每 tick 模拟的飞行步数：越大越精确越耗性能 */
    public int simulationTicks = 20;
    /** 允许的最大俯仰搜索偏移（度）：越大越精确越耗性能 */
    public int pitchRange = 25;
    /** 单次火箭推进模拟的 tick 数 */
    public int boostTicks = 12;
    /** 是否总是允许假设有火箭可用（不推荐，可能导致空放） */
    public boolean alwaysAllowBoost = false;
    /** 视线/碰撞检测是否忽略岩浆 */
    public boolean ignoreLava = false;

    // ============ 火箭与速度（elytraFireworkSpeed / ConserveFireworks）============
    /** 火箭最小间隔（tick） */
    public int rocketCooldownTicks = 20;
    /** 单次飞行最多消耗火箭数，0 表示不限 */
    public int maxRockets = 0;
    /** 目标巡航速度（格/秒） */
    public double targetSpeed = 22.0;
    /** 节省火箭：只在速度低于阈值时才点火 */
    public boolean conserveFireworks = false;
    /** 速度低于目标速度的该比例才点火（节省模式） */
    public double conserveThreshold = 0.85;
    /** 最低高度差超过该值才允许点火爬升 */
    public int boostAltitudeThreshold = 12;
    /** 火箭推进最短持续 tick */
    public int minBoostTicks = 12;
    /** 服务器回档后延迟多少 tick 才允许放火箭（elytraFireworkSetbackUseDelay） */
    public int fireworkSetbackDelay = 15;

    // ============ 转向控制 ============
    /** 每 tick 最大偏航变化（度） */
    public float maxYawRate = 6.0f;
    /** 每 tick 最大俯仰变化（度） */
    public float maxPitchRate = 4.0f;
    /** 起飞仰角 */
    public float launchPitch = 38.0f;
    /** 俯仰下限（低头，负值） */
    public float minPitch = -60.0f;
    /** 俯仰上限（抬头） */
    public float maxPitch = 60.0f;
    /** 平滑视角（elytraSmoothLook） */
    public boolean smoothLook = false;
    /** 飞行时自由视角（elytraFreeLook） */
    public boolean freeLook = true;

    // ============ 起飞与降落 ============
    /** 原地起跳起飞（elytraAutoJump） */
    public boolean standingTakeoff = true;
    /** 原地起飞最多尝试次数 */
    public int standingTakeoffAttempts = 3;
    /** 到达后自动降落 */
    public boolean autoLand = true;
    /** 允许紧急降落（耐久/火箭不足） */
    public boolean allowEmergencyLand = true;
    /** 触发紧急降落的最低鞘翅耐久 */
    public int minElytraDurability = 30;
    /** 剩余火箭低于该值时紧急降落（elytraMinFireworksBeforeLanding） */
    public int emergencyRockets = 5;
    /** 降落点搜索预算（采样点数） */
    public int landingSearchBudget = 256;
    /** 自动更换低耐久鞘翅（elytraAutoSwap） */
    public boolean autoSwapElytra = true;
    /** 触发更换的耐久阈值（elytraMinimumDurability） */
    public int minDurabilitySwap = 5;
    /** 允许在着陆时考虑下界砖（elytraAllowLandOnNetherFortress） */
    public boolean allowLandOnNetherFortress = false;

    // ============ 安全 ============
    /** 前方碰撞探测距离（格） */
    public int collisionProbeDistance = 60;
    /** 命中盒安全余量（elytraMinimumAvoidance） */
    public double hitboxMargin = 0.2;
    /** 到达高度差多少算作可结束 */
    public int arrivalHeightTolerance = 14;
    /** 允许在狭小空间飞行（elytraAllowTightSpaces） */
    public boolean allowTightSpaces = false;

    // ============ 显示 ============
    /** 显示状态 HUD */
    public boolean showHud = true;
    /** HUD 显示详细信息 */
    public boolean detailedHud = true;
    /** 渲染求解出的模拟轨迹（elytraRenderSimulation） */
    public boolean renderSimulation = false;
    /** 渲染视线检测的射线（elytraRenderRaytraces） */
    public boolean renderRaytraces = false;
    /** 聊天框详细日志（elytraChatSpam） */
    public boolean chatSpam = false;

    public static final FlightSettings INSTANCE = new FlightSettings();

    private FlightSettings() {
    }

    public int clampAltitude(int y, int minY, int maxY) {
        return Math.max(minY, Math.min(maxY, y));
    }
}
