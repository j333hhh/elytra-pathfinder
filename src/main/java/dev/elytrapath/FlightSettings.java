package dev.elytrapath;

/**
 * 纯 Java 设置对象，核心逻辑不依赖任何界面库。
 * malilib 配置界面（若存在）只负责读写这里的字段。
 * 覆盖 Baritone elytra 的主要可调项。
 */
public final class FlightSettings {
    // ---- 路径规划 ----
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
    /** 前瞻多少个航点作为瞄准目标（Baritone elytraPathLookahead） */
    public int pathLookahead = 3;

    // ---- 种子地形预测 ----
    /** 是否使用种子预测未生成区块地形（Baritone elytraPredictTerrain） */
    public boolean predictTerrain = false;
    /** 世界种子，0 表示未设置；可通过 /elytrapath seed 设置 */
    public long seed = 0L;

    // ---- 火箭与飞行物理 ----
    /** 火箭最小间隔（tick） */
    public int rocketCooldownTicks = 20;
    /** 单次飞行最多消耗火箭数，0 表示不限 */
    public int maxRockets = 0;
    /** 目标巡航速度（格/秒，对应 elytraFireworkSpeed） */
    public double targetSpeed = 22.0;
    /** 节省火箭：只在速度低于阈值时才点火（elytraConserveFireworks） */
    public boolean conserveFireworks = false;
    /** 速度低于目标速度的该比例才点火（节省模式） */
    public double conserveThreshold = 0.85;
    /** 最低高度差超过该值才允许点火爬升 */
    public int boostAltitudeThreshold = 12;
    /** 火箭推进最短持续 tick（用于避免重复点火） */
    public int minBoostTicks = 12;

    // ---- 转向控制 ----
    /** 每 tick 最大偏航变化（度） */
    public float maxYawRate = 4.0f;
    /** 每 tick 最大俯仰变化（度） */
    public float maxPitchRate = 2.5f;
    /** 起飞仰角 */
    public float launchPitch = 38.0f;
    /** 俯仰下限（低头，负值） */
    public float minPitch = -32.0f;
    /** 俯仰上限（抬头） */
    public float maxPitch = 24.0f;

    // ---- 起飞与降落 ----
    /** 原地起跳起飞（elytraStandingTakeoff / elytraAutoJump） */
    public boolean standingTakeoff = true;
    /** 原地起飞最多尝试次数，避免耗尽火箭 */
    public int standingTakeoffAttempts = 3;
    /** 到达后自动降落 */
    public boolean autoLand = true;
    /** 允许紧急降落（耐久/火箭不足） */
    public boolean allowEmergencyLand = true;
    /** 触发紧急降落的最低鞘翅耐久 */
    public int minElytraDurability = 30;
    /** 剩余火箭低于该值时紧急降落 */
    public int emergencyRockets = 1;
    /** 降落点搜索预算（采样点数，防止卡顿） */
    public int landingSearchBudget = 256;

    // ---- 安全 ----
    /** 前方碰撞探测距离（格） */
    public int collisionProbeDistance = 60;
    /** 命中盒安全余量（格） */
    public int hitboxMargin = 3;
    /** 到达高度差多少算作可结束 */
    public int arrivalHeightTolerance = 14;

    // ---- 显示 ----
    /** 显示状态 HUD */
    public boolean showHud = true;
    /** HUD 显示详细信息 */
    public boolean detailedHud = true;

    public static final FlightSettings INSTANCE = new FlightSettings();

    private FlightSettings() {
    }

    public int clampAltitude(int y, int minY, int maxY) {
        return Math.max(minY, Math.min(maxY, y));
    }
}
