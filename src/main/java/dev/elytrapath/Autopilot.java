package dev.elytrapath;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;

import java.util.List;

/**
 * 鞘翅自动驾驶状态机（Baritone 风格）：
 * 起飞(原地起跳/悬崖) → 爬升 → 巡航(前瞻瞄准 + 碰撞探测) → 降落/紧急降落。
 * 每 tick 产出 FlightControl，由 mixin 在玩家 tick 中应用朝向与前进输入。
 */
public final class Autopilot {
    public static final Autopilot INSTANCE = new Autopilot();

    public enum State {
        IDLE, TAKEOFF, CLIMB, CRUISE, LANDING, EMERGENCY_LANDING, DONE
    }

    private final FlightControl control = new FlightControl();
    private State state = State.IDLE;
    private BlockPos target;
    private RegistryKey<World> dimension;
    private List<Waypoint> waypoints = List.of();
    private int waypointIndex;
    private long lastRocketTick = Long.MIN_VALUE / 4;
    private int rocketsUsed;
    private int ticks;
    private long lastReplanTick;
    private int takeoffAttempts;
    private boolean launched;
    private boolean jumpIssued;
    private int takeoffHoldTicks;
    private String status = "待命";
    private double speed;
    private int elytraDurability = -1;
    private int rocketCount = 0;
    /** 缓存的地形预测器；仅在预测开启且种子确定时创建一次，避免每 tick 重建噪声配置。 */
    private SeedTerrainPredictor cachedPredictor;
    private long cachedPredictorSeed = -1;
    /** Baritone 风格的飞行求解器，逐 tick 模拟最优俯仰与火箭策略。 */
    private final FlightSolver solver = new FlightSolver(FlightSettings.INSTANCE);
    private final FlightSolver.Context solverCtx = new FlightSolver.Context();
    /** 最近一次求解的模拟轨迹（供 HUD 渲染）。 */
    private List<Vec3d> simulatedPath = List.of();

    private Autopilot() {
    }

    public List<Vec3d> getSimulatedPath() {
        return simulatedPath;
    }

    public FlightControl getControl() {
        return control;
    }

    public State getState() {
        return state;
    }

    public boolean isActive() {
        return state != State.IDLE && state != State.DONE;
    }

    public String getStatus() {
        return status;
    }

    public BlockPos getTarget() {
        return target;
    }

    public int getRocketsUsed() {
        return rocketsUsed;
    }

    public double getSpeed() {
        return speed;
    }

    public int getElytraDurability() {
        return elytraDurability;
    }

    public int getRocketCount() {
        return rocketCount;
    }

    /** 开始一段飞行。返回是否成功启动。 */
    public boolean start(MinecraftClient client, BlockPos target) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return false;
        }
        if (!hasElytra(player)) {
            message(client, "§c请先在胸甲槽装备鞘翅。");
            return false;
        }
        rocketCount = countRockets(player);
        if (rocketCount < 1) {
            message(client, "§c背包中需要烟花火箭。");
            return false;
        }

        this.target = target;
        this.dimension = world.getRegistryKey();
        refreshPredictor(world);
        this.waypoints = PathPlanner.plan(world, player.getBlockPos(), target, FlightSettings.INSTANCE);
        this.waypointIndex = 0;
        this.state = State.TAKEOFF;
        this.ticks = 0;
        this.lastReplanTick = 0;
        this.launched = false;
        this.jumpIssued = false;
        this.takeoffHoldTicks = 0;
        this.takeoffAttempts = 0;
        this.rocketsUsed = 0;
        this.lastRocketTick = world.getTime() - 1000;
        this.control.clear();
        this.status = "起飞中";
        boolean predict = FlightSettings.INSTANCE.predictTerrain && FlightSettings.INSTANCE.seed != 0L;
        message(client, "§a鞘翅寻路启动 → " + target.getX() + ", " + target.getY() + ", " + target.getZ()
                + "（" + waypoints.size() + " 航点" + (predict ? " · 种子预测" : "") + "）");
        return true;
    }

    /** 保留目标、重置内部状态机（对应 Baritone #elytra reset）。 */
    public void resetState(MinecraftClient client) {
        if (target == null) {
            message(client, "§e没有可重置的目标。");
            return;
        }
        BlockPos old = target;
        reset();
        start(client, old);
    }

    public void stop(MinecraftClient client) {
        if (!isActive()) {
            return;
        }
        message(client, "§e鞘翅寻路已停止：" + status);
        reset();
    }

    private void reset() {
        state = State.IDLE;
        control.clear();
        waypoints = List.of();
        waypointIndex = 0;
        target = null;
        status = "待命";
    }

    private void finish(MinecraftClient client) {
        message(client, "§a已抵达目标：" + target.getX() + ", " + target.getZ()
                + " · 消耗火箭 " + rocketsUsed);
        state = State.DONE;
        control.clear();
        status = "已抵达";
    }

    /** 由 ClientTickEvents 在每个客户端 tick 调用。 */
    public void tick(MinecraftClient client) {
        if (!isActive()) {
            control.clear();
            return;
        }
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            reset();
            return;
        }
        if (dimension != null && world.getRegistryKey() != dimension) {
            status = "维度变更，已中止";
            reset();
            return;
        }

        FlightSettings s = FlightSettings.INSTANCE;
        ticks++;
        control.active = true;
        control.forward = true;
        control.sprint = false;
        control.jump = false;

        Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
        speed = player.getVelocity().length() * 20.0;
        rocketCount = countRockets(player);
        ItemStack chest = player.getEquippedStack(EquipmentSlot.CHEST);
        elytraDurability = chest.isEmpty() || !chest.isDamageable() ? -1
                : chest.getMaxDamage() - chest.getDamage();

        // 火箭自动补货：从背包主存储移到快捷栏（每 40 tick 最多尝试一次）
        if (ticks % 40 == 0) {
            ensureRocketInHotbar(client, player);
        }

        // 紧急降落判定（耐久或火箭不足）
        if (s.allowEmergencyLand && state != State.LANDING && state != State.EMERGENCY_LANDING
                && state != State.TAKEOFF) {
            boolean lowDurability = elytraDurability >= 0 && elytraDurability <= s.minElytraDurability;
            boolean lowRockets = rocketCount <= s.emergencyRockets;
            if (lowDurability || lowRockets) {
                state = State.EMERGENCY_LANDING;
                status = lowDurability ? "紧急降落：鞘翅耐久过低" : "紧急降落：火箭不足";
                message(client, "§e" + status);
            }
        }

        if (waypoints.isEmpty()) {
            status = "无可用航线";
            reset();
            return;
        }
        waypointIndex = Math.min(waypointIndex, waypoints.size() - 1);

        if (state == State.TAKEOFF) {
            tickTakeoff(client, player, world, pos, s);
            return;
        }

        // 前瞻瞄准：跳过已到达的航点，并瞄准前方第 N 个
        int targetIndex = advanceWaypoints(pos, s);
        int aimIndex = Math.min(waypoints.size() - 1, targetIndex + Math.max(0, s.pathLookahead - 1));
        Waypoint aim = waypoints.get(aimIndex);
        double dx = aim.x() - pos.x;
        double dz = aim.z() - pos.z;
        double distToTarget = Math.hypot(target.getX() - pos.x, target.getZ() - pos.z);

        // 若鞘翅收起，尝试重新点火（安全网）
        if (!player.isGliding() && state != State.LANDING && state != State.EMERGENCY_LANDING) {
            fireRocket(client, player, world, true);
            status = "鞘翅未展开，尝试重新点火";
        }

        float desiredYaw = yawTo(dx, dz);
        control.yaw = approachAngle(control.yaw, desiredYaw, s.maxYawRate);

        if (state == State.CLIMB) {
            Waypoint wp = waypoints.get(Math.min(waypointIndex, waypoints.size() - 1));
            if (pos.y >= wp.targetY() - 8 || distToTarget < s.waypointRadius) {
                state = State.CRUISE;
            }
        }

        // 周期性重规划 + 前方碰撞探测触发即时重规划
        boolean blocked = probeCollision(world, pos, player, s);
        boolean due = state == State.CRUISE && ticks - lastReplanTick >= Math.max(2, s.replanSeconds) * 20L;
        if ((due || blocked) && state != State.LANDING && state != State.EMERGENCY_LANDING) {
            waypoints = PathPlanner.plan(world, player.getBlockPos(), target, s);
            waypointIndex = 0;
            lastReplanTick = ticks;
            if (blocked) {
                status = "检测到前方障碍，已重规划";
            }
            aim = waypoints.get(Math.min(waypoints.size() - 1, s.pathLookahead - 1));
            dx = aim.x() - pos.x;
            dz = aim.z() - pos.z;
            control.yaw = approachAngle(control.yaw, yawTo(dx, dz), s.maxYawRate);
        }

        // 高度控制
        Waypoint current = waypoints.get(Math.min(waypointIndex, waypoints.size() - 1));
        int targetY = current.targetY();
        boolean landing = state == State.LANDING || state == State.EMERGENCY_LANDING;
        double altError = targetY - pos.y;

        if (landing) {
            // 降落沿用简洁 PD 控制（逐 tick 搜索在此无意义）
            double verticalSpeed = clamp(altError * 0.35, -10.0, 8.0);
            float desiredPitch = (float) Math.toDegrees(Math.atan2(verticalSpeed, Math.max(speed, 6.0)));
            desiredPitch = clamp(desiredPitch, s.minPitch, s.maxPitch);
            control.pitch = clamp(control.pitch + clamp(desiredPitch - control.pitch, -s.maxPitchRate, s.maxPitchRate),
                    s.minPitch, s.maxPitch);
            tickLanding(client, player, world, pos, distToTarget, current, s);
            return;
        }

        // ===== Baritone 风格逐 tick 飞行求解 =====
        solverCtx.position = pos;
        solverCtx.motion = player.getVelocity();
        solverCtx.goal = new Vec3d(aim.x(), aim.targetY(), aim.z());
        solverCtx.yaw = control.yaw;
        solverCtx.hitbox = player.getBoundingBox();
        solverCtx.landing = false;
        solverCtx.passability = FlightSolver.worldPassability(world, s.ignoreLava, WorldFlightBounds.minY(world), WorldFlightBounds.maxY(world));
        // 火箭 boost 时间窗：最近一次点火后剩余的有效推进 tick
        long sinceRocket = world.getTime() - lastRocketTick;
        solverCtx.boost = sinceRocket >= 0 && sinceRocket < s.boostTicks
                ? new FlightSolver.BoostWindow((int) sinceRocket, s.boostTicks)
                : new FlightSolver.BoostWindow(-1, 0);

        FlightSolver.Solution solution = solver.solve(solverCtx);
        boolean solverWantsBoost = false;
        if (solution.valid()) {
            simulatedPath = solution.path;
            // 用求解出的最优俯仰平滑逼近（freeLook 时直接设定）
            if (s.smoothLook) {
                control.pitch = clamp(control.pitch + clamp(solution.pitch - control.pitch, -s.maxPitchRate, s.maxPitchRate),
                        s.minPitch, s.maxPitch);
            } else {
                control.pitch = clamp(solution.pitch, s.minPitch, s.maxPitch);
            }
            solverWantsBoost = solution.boost;
        } else {
            // 求解失败回退：碰撞前抬头，否则维持高度
            simulatedPath = List.of();
            control.pitch = clamp(blocked && altError < 0 ? s.maxPitch : control.pitch, s.minPitch, s.maxPitch);
        }

        // 到达判定
        if (distToTarget < s.waypointRadius && Math.abs(pos.y - current.targetY()) <= s.arrivalHeightTolerance) {
            if (s.autoLand) {
                state = State.LANDING;
                status = "降落中";
            } else {
                finish(client);
            }
            return;
        }

        // 火箭点火逻辑（solver 建议 + 节省模式 + 冷却/数量限制）
        boolean lowSpeed = speed < s.targetSpeed * (s.conserveFireworks ? s.conserveThreshold : 0.7);
        boolean needClimb = altError > s.boostAltitudeThreshold;
        boolean wantBoost = solverWantsBoost || needClimb || lowSpeed;
        if (s.conserveFireworks) {
            // 节省模式：只在确实需要爬升或速度过低时点火
            wantBoost = needClimb || lowSpeed;
        }
        if (wantBoost) {
            fireRocket(client, player, world, false);
        }

        status = (state == State.CLIMB ? "爬升中" : "巡航中")
                + " · 航点 " + (waypointIndex + 1) + "/" + waypoints.size()
                + " · 距离 " + (int) distToTarget
                + " · 速度 " + (int) speed
                + " · 火箭 " + rocketsUsed + (rocketsUsed == 0 ? "" : "/" + rocketCount);
    }

    /** 起飞：原地起跳并在上升时开鞘翅点火；瞄准航线方向。 */
    private void tickTakeoff(MinecraftClient client, ClientPlayerEntity player, ClientWorld world,
                             Vec3d pos, FlightSettings s) {
        FlightSettings set = s;
        int index = Math.min(waypoints.size() - 1, set.pathLookahead - 1);
        Waypoint aim = waypoints.get(index);
        control.yaw = yawTo(aim.x() - pos.x, aim.z() - pos.z);
        control.pitch = set.launchPitch;
        control.forward = true;

        if (!player.isGliding()) {
            // 原地起跳：第一次跳，随后每次落地/计时重试，次数受限
            if (set.standingTakeoff && takeoffAttempts < set.standingTakeoffAttempts) {
                control.jump = true;
                if (player.isOnGround() && !jumpIssued) {
                    jumpIssued = true;
                    takeoffAttempts++;
                    takeoffHoldTicks = 0;
                }
                if (!player.isOnGround()) {
                    jumpIssued = false;
                    takeoffHoldTicks++;
                }
            }
            // 上升一段后点火，模拟原版双击展开鞘翅的时机
            if (takeoffAttempts > 0 && takeoffHoldTicks >= 2 && !launched) {
                fireRocket(client, player, world, true);
                launched = true;
            }
            status = "起飞中 · 尝试 " + takeoffAttempts + "/" + set.standingTakeoffAttempts;
        } else {
            state = State.CLIMB;
            status = "爬升中";
        }
    }

    /** 推进航点索引，返回当前应前往的航点。 */
    private int advanceWaypoints(Vec3d pos, FlightSettings s) {
        while (waypointIndex < waypoints.size() - 1
                && waypoints.get(waypointIndex).distance(pos.x, pos.z) < s.waypointRadius) {
            waypointIndex++;
        }
        return waypointIndex;
    }

    /** 沿当前航向探测前方地形；返回是否可能撞墙。 */
    private boolean probeCollision(ClientWorld world, Vec3d pos, ClientPlayerEntity player, FlightSettings s) {
        if (state == State.CLIMB || state == State.LANDING || state == State.EMERGENCY_LANDING) {
            return false;
        }
        int dist = s.collisionProbeDistance;
        double rad = Math.toRadians(player.getYaw());
        double dirX = -Math.sin(rad);
        double dirZ = Math.cos(rad);
        double vy = player.getVelocity().y * 20.0;
        int steps = Math.max(1, dist / 12);
        for (int i = 1; i <= steps; i++) {
            double t = i * (dist / (double) steps);
            int sx = (int) Math.round(pos.x + dirX * t);
            int sz = (int) Math.round(pos.z + dirZ * t);
            int predictedY = (int) (pos.y + vy * (t / Math.max(speed, 1.0)));
            Waypoint w = waypoints.get(Math.min(waypointIndex, waypoints.size() - 1));
            int floor = Math.min(predictedY, w.targetY());
            int h = terrainHeight(world, sx, sz);
            if (h + s.hitboxMargin > floor) {
                return true;
            }
        }
        return false;
    }

    /** 降落 / 紧急降落：压低高度并在接近目标时结束。 */
    private void tickLanding(MinecraftClient client, ClientPlayerEntity player, ClientWorld world,
                             Vec3d pos, double distToTarget, Waypoint current, FlightSettings s) {
        boolean emergency = state == State.EMERGENCY_LANDING;
        Waypoint spot = emergency ? findSafeLandingSpot(world, player.getBlockPos(), s) : current;
        control.forward = true;
        control.yaw = yawTo(spot.x() - pos.x, spot.z() - pos.z);
        int ground = terrainHeight(world, (int) pos.x, (int) pos.z);
        if (pos.y - ground <= 2.5 && speed < 12.0) {
            finish(client);
            return;
        }
        status = (emergency ? "紧急降落" : "降落中")
                + " · 高度 " + (int) (pos.y - ground)
                + " · 距离 " + (int) distToTarget;
    }

    /** 在当前位置附近搜索一块有足够净空的安全降落点（预算受控）。 */
    private Waypoint findSafeLandingSpot(ClientWorld world, BlockPos origin, FlightSettings s) {
        int bestX = origin.getX();
        int bestZ = origin.getZ();
        int bestScore = Integer.MIN_VALUE;
        int radius = 8;
        int step = 2;
        int budget = 0;
        for (int dz = -radius; dz <= radius; dz += step) {
            for (int dx = -radius; dx <= radius; dx += step) {
                if (++budget > s.landingSearchBudget) {
                    break;
                }
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                int h = terrainHeight(world, x, z);
                // 优先选地面低且上方净空大的点
                int clearance = 0;
                for (int y = h + 1; y <= h + 24; y++) {
                    if (world.getBlockState(new BlockPos(x, y, z)).isAir()) {
                        clearance++;
                    } else {
                        break;
                    }
                }
                int score = clearance - Math.abs(dx) - Math.abs(dz);
                if (score > bestScore) {
                    bestScore = score;
                    bestX = x;
                    bestZ = z;
                }
            }
        }
        int y = terrainHeight(world, bestX, bestZ) + Math.max(6, s.minClearance / 2);
        return new Waypoint(bestX, bestZ, y);
    }

    /** 若种子变化则重建缓存的预测器。 */
    private void refreshPredictor(ClientWorld world) {
        FlightSettings s = FlightSettings.INSTANCE;
        if (!s.predictTerrain || s.seed == 0L) {
            cachedPredictor = null;
            cachedPredictorSeed = -1;
            return;
        }
        if (cachedPredictor == null || cachedPredictorSeed != s.seed) {
            cachedPredictor = SeedTerrainPredictor.create(world, s.seed);
            cachedPredictorSeed = s.seed;
        }
    }

    /** 地形高度：优先真实高度图，预测模式下用缓存的预测器推算。 */
    private int terrainHeight(ClientWorld world, int x, int z) {
        FlightSettings s = FlightSettings.INSTANCE;
        try {
            Chunk chunk = world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
            if (chunk != null) {
                return chunk.getHeightmap(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES).get(x & 15, z & 15);
            }
        } catch (Exception ignored) {
        }
        if (s.predictTerrain && s.seed != 0L) {
            refreshPredictor(world);
            if (cachedPredictor != null) {
                return cachedPredictor.heightAt(x, z);
            }
        }
        return WorldFlightBounds.fallbackHeight(world);
    }

    private void fireRocket(MinecraftClient client, ClientPlayerEntity player, ClientWorld world, boolean force) {
        FlightSettings s = FlightSettings.INSTANCE;
        if (world.getTime() - lastRocketTick < s.rocketCooldownTicks && !force) {
            return;
        }
        if (s.maxRockets > 0 && rocketsUsed >= s.maxRockets) {
            return;
        }
        int slot = findRocketSlot(player);
        if (slot < 0) {
            status = "火箭耗尽";
            if (s.allowEmergencyLand && state != State.EMERGENCY_LANDING && state != State.LANDING) {
                state = State.EMERGENCY_LANDING;
            }
            return;
        }
        if (player.getInventory().getSelectedSlot() != slot) {
            player.getInventory().setSelectedSlot(slot);
            client.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
        client.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(
                Hand.MAIN_HAND, 0, player.getYaw(), player.getPitch()));
        lastRocketTick = world.getTime();
        rocketsUsed++;
        rocketCount = Math.max(0, rocketCount - 1);
    }

    /** 快捷栏没有火箭但背包里有：发送 QUICK_MOVE（Shift+点击）服务端同步包搬运一组。
     *  只在状态转换时尝试一次，避免每 tick 发包。 */
    private void ensureRocketInHotbar(MinecraftClient client, ClientPlayerEntity player) {
        if (findRocketSlot(player) >= 0) {
            return;
        }
        net.minecraft.inventory.Inventory inv = player.getInventory();
        int source = -1;
        for (int i = 9; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(Items.FIREWORK_ROCKET)) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            return;
        }
        // 玩家容器槽位偏移：背包主存储 9..35 对应容器槽 9..35，快捷栏 0..8 对应 0..8
        int slot = source < 36 ? source : source;
        try {
            var handler = player.currentScreenHandler;
            client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket(
                    handler.syncId, handler.getRevision(), (short) slot, (byte) 0,
                    net.minecraft.screen.slot.SlotActionType.QUICK_MOVE,
                    it.unimi.dsi.fastutil.ints.Int2ObjectMaps.emptyMap(),
                    net.minecraft.screen.sync.ItemStackHash.EMPTY));
            status = "正在从背包补充火箭";
        } catch (Exception ignored) {
            // 某些服务器/版本的 revision 不同步会拒绝该包，忽略即可
        }
    }

    private static boolean hasElytra(ClientPlayerEntity player) {
        return player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private static int findRocketSlot(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(Items.FIREWORK_ROCKET)) {
                return i;
            }
        }
        return -1;
    }

    private static int countRockets(ClientPlayerEntity player) {
        int count = 0;
        net.minecraft.inventory.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(Items.FIREWORK_ROCKET)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static float yawTo(double dx, double dz) {
        return MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)));
    }

    private static float approachAngle(float current, float desired, float maxStep) {
        float diff = MathHelper.wrapDegrees(desired - current);
        return MathHelper.wrapDegrees(current + clamp(diff, -maxStep, maxStep));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void message(MinecraftClient client, String text) {
        if (client.player != null) {
            client.player.sendMessage(Text.literal("[鞘翅寻路] " + text), false);
        }
    }
}
