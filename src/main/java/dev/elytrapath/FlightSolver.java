package dev.elytrapath;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * 鞘翅飞行求解器 —— 从 Baritone 的 ElytraBehavior 深度移植核心算法，
 * 用原版 / Yarn API 重写，不依赖 Baritone 的 C++ 光线追踪器与内部上下文。
 *
 * <p>核心能力：</p>
 * <ul>
 *   <li>{@link #step}：复刻原版鞘翅每 tick 的速度/重力/俯仰物理公式</li>
 *   <li>{@link #simulate}：逐 tick 模拟飞行轨迹，带扫掠碰撞盒检测</li>
 *   <li>{@link #solvePitch}：在多个俯仰角中搜索最优解（点积 / 降落距离评分）</li>
 *   <li>{@link #boostVelocity}：复刻 EntityFireworkRocket 的火箭加速度</li>
 *   <li>{@link #clearView}：视线可达性验证（DDA 体素遍历）</li>
 *   <li>{@link #solve}：综合偏航 + 俯仰 + 火箭策略，产出最优操控解</li>
 * </ul>
 *
 * <p>此类为纯求解逻辑，不直接改玩家状态；由 Autopilot 每 tick 调用并把结果写入 FlightControl。</p>
 */
public final class FlightSolver {

    /** 一次求解的输出：目标俯仰、是否点火、本次模拟轨迹、评分。 */
    public static final class Solution {
        public final float pitch;
        public final boolean boost;
        public final List<Vec3d> path;
        public final double goodness;

        public Solution(float pitch, boolean boost, List<Vec3d> path, double goodness) {
            this.pitch = pitch;
            this.boost = boost;
            this.path = path;
            this.goodness = goodness;
        }

        public boolean valid() {
            return path != null && !path.isEmpty();
        }
    }

    /** 火箭 boost 时间窗（对应 Baritone FireworkBoost）。 */
    public static final class BoostWindow {
        private final int ticksExisted;
        private final int minBoostTicks;

        public BoostWindow(int ticksExisted, int minBoostTicks) {
            this.ticksExisted = ticksExisted;
            this.minBoostTicks = minBoostTicks;
        }

        public boolean boosted() {
            return ticksExisted >= 0;
        }

        /** 保证剩余的 boost tick 数（保守估计）。 */
        public int guaranteedTicks() {
            return boosted() ? Math.max(0, minBoostTicks - ticksExisted) : 0;
        }

        public int maximumTicks() {
            return boosted() ? Math.max(0, minBoostTicks + 11 - ticksExisted) : 0;
        }
    }

    /** 可通行判定接口：给定世界坐标方块，返回是否可穿过。 */
    @FunctionalInterface
    public interface Passability {
        boolean passable(int x, int y, int z);
    }

    /** 飞行状态快照，由 Autopilot 每 tick 填充。 */
    public static final class Context {
        public Vec3d position = Vec3d.ZERO;
        public Vec3d motion = Vec3d.ZERO;
        public Vec3d goal = Vec3d.ZERO;
        public float yaw;
        public Box hitbox = new Box(-0.3, 0, -0.3, 0.3, 1.8, 0.3);
        public BoostWindow boost = new BoostWindow(-1, 0);
        public boolean landing;
        public Passability passability;
    }

    private final FlightSettings s;

    public FlightSolver(FlightSettings settings) {
        this.s = settings;
    }

    /**
     * 主入口：对当前状态求解最优俯仰角与是否点火。
     * 对应 Baritone ElytraBehavior.calculateSolution 的核心循环。
     */
    public Solution solve(Context ctx) {
        Vec3d goalDelta = ctx.goal.subtract(ctx.position);
        float targetYaw = yawTo(goalDelta.x, goalDelta.z);

        // 先尝试严格解（不做大的俯仰偏离），再逐步放宽（try for a strict solution, then relax）
        for (int relaxation = 0; relaxation < 3; relaxation++) {
            int[] heights = ctx.boost.boosted()
                    ? new int[]{20, 10, 5, 0}   // 有火箭时先尝试爬升，充分利用推进
                    : new int[]{0};
            int lookahead = relaxation == 0 ? 2 : 3;

            // 是否点火的两个分支：不点火 / 点火
            boolean[] boostChoices = {false, true};
            for (boolean boostChoice : boostChoices) {
                if (boostChoice && !canBoost(ctx)) {
                    continue;
                }
                for (int height : heights) {
                    float basePitch = relaxation == 0
                            ? pitchForHeight(goalDelta, height)
                            : pitchForHeight(goalDelta, height);
                    // 在目标俯仰周围扫描多个角度
                    Solution best = scanPitches(ctx, targetYaw, goalDelta, basePitch,
                            boostChoice, lookahead, relaxation);
                    if (best != null && best.valid()) {
                        return best;
                    }
                }
            }
        }

        // 全部严格解失败：放宽视线验证，返回最优可用解
        Solution fallback = scanPitches(ctx, targetYaw, goalDelta, 0f, canBoost(ctx), 3, 2);
        return fallback;
    }

    /** 在一段俯仰范围内扫描，选出评分最高的可行解。 */
    private Solution scanPitches(Context ctx, float targetYaw, Vec3d goalDelta,
                                 float basePitch, boolean boost, int lookahead, int relaxation) {
        int range = Math.max(1, s.pitchRange);
        int step = Math.max(1, range / 6);
        Solution best = null;

        for (int delta = -range; delta <= range; delta += step) {
            float pitch = MathHelper.clamp(basePitch + delta, s.minPitch, s.maxPitch);
            List<Vec3d> path = simulate(ctx, goalDelta, pitch, boost, s.simulationTicks);
            if (path == null || path.isEmpty()) {
                continue;
            }

            Vec3d goalDirection = goalDelta.normalize();
            Vec3d last = path.get(path.size() - 1);
            double goodness;
            if (ctx.landing) {
                // 降落模式：越接近目标越好（距离越小评分越高）
                goodness = -goalDelta.subtract(last).length();
            } else {
                // 巡航：末速度方向与目标方向越一致越好
                goodness = goalDirection.dotProduct(last.normalize());
            }

            // 视线验证：严格模式下要求整条模拟路径都通视
            if (relaxation < 2 && !pathVisible(ctx, path, targetYaw)) {
                continue;
            }

            if (best == null || goodness > best.goodness) {
                best = new Solution(pitch, boost, path, goodness);
            }
        }
        return best;
    }

    /** 按期望爬升高度估算基础俯仰角。 */
    private float pitchForHeight(Vec3d goalDelta, int height) {
        double horiz = Math.hypot(goalDelta.x, goalDelta.z);
        double vert = goalDelta.y + height;
        return (float) Math.toDegrees(Math.atan2(vert, Math.max(horiz, 1.0)));
    }

    /** 检查模拟路径是否大致通视（采样若干点做碰撞检测）。 */
    private boolean pathVisible(Context ctx, List<Vec3d> path, float yaw) {
        int stride = Math.max(1, path.size() / 5);
        for (int i = path.size() - 1; i >= 1; i -= stride) {
            Vec3d p = ctx.position.add(path.get(i));
            if (!clearView(ctx, p, ctx.goal)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 逐 tick 模拟飞行轨迹（核心，移植自 Baritone simulate）。
     * 每步：算朝向 → step 物理 → 扫掠碰撞盒检测 → 可选火箭加速。
     */
    private List<Vec3d> simulate(Context ctx, Vec3d goalDelta, float pitch,
                                 boolean boost, int ticks) {
        Vec3d delta = goalDelta;
        Vec3d motion = ctx.motion;
        Box hitbox = ctx.hitbox;
        List<Vec3d> displacement = new ArrayList<>(ticks + 1);
        displacement.add(Vec3d.ZERO);

        int remainingBoost = boost ? Math.max(1, s.boostTicks) : 0;

        for (int i = 0; i < ticks; i++) {
            if (delta.lengthSquared() < 1.0) {
                break;
            }
            // 朝向：水平指向目标，俯仰为待测角
            Vec3d look = lookDirection(delta.x, delta.y, delta.z, pitch);
            motion = step(motion, look, pitch);
            delta = delta.subtract(motion);

            // 扫掠碰撞盒：从当前盒沿 motion 扩张，检测途经方块
            Box swept = hitbox.stretch(motion).expand(0.01);
            if (!boxClear(ctx, swept)) {
                return null;
            }

            hitbox = hitbox.offset(motion);
            displacement.add(displacement.get(displacement.size() - 1).add(motion));

            // 火箭加速（EntityFireworkRocket）
            if (remainingBoost-- > 0) {
                motion = boostVelocity(motion, look);
            }
        }
        return displacement;
    }

    /**
     * 鞘翅每 tick 物理公式（逐行移植 Baritone step / 原版 LivingEntity）。
     */
    public static Vec3d step(Vec3d motion, Vec3d lookDirection, float pitch) {
        double mx = motion.x, my = motion.y, mz = motion.z;
        float pitchRad = pitch * MathHelper.RADIANS_PER_DEGREE;
        double pitchBase2 = Math.sqrt(lookDirection.x * lookDirection.x + lookDirection.z * lookDirection.z);
        double flatMotion = Math.sqrt(mx * mx + mz * mz);
        double len = lookDirection.length();
        float pitchBase3 = (float) (Math.cos(pitchRad) * Math.cos(pitchRad) * Math.min(1.0, len / 0.4));

        my += -0.08 + (double) pitchBase3 * 0.06;
        if (my < 0 && pitchBase2 > 0) {
            double speedModifier = my * -0.1 * (double) pitchBase3;
            my += speedModifier;
            mx += lookDirection.x * speedModifier / pitchBase2;
            mz += lookDirection.z * speedModifier / pitchBase2;
        }
        if (pitchRad < 0) {
            double another = flatMotion * (-Math.sin(pitchRad)) * 0.04;
            my += another * 3.2;
            mx -= lookDirection.x * another / pitchBase2;
            mz -= lookDirection.z * another / pitchBase2;
        }
        if (pitchBase2 > 0) {
            mx += (lookDirection.x / pitchBase2 * flatMotion - mx) * 0.1;
            mz += (lookDirection.z / pitchBase2 * flatMotion - mz) * 0.1;
        }
        mx *= 0.99;
        my *= 0.98;
        mz *= 0.99;
        return new Vec3d(mx, my, mz);
    }

    /** 火箭加速度（逐行移植 EntityFireworkRocket 的推进公式）。 */
    public static Vec3d boostVelocity(Vec3d motion, Vec3d look) {
        return new Vec3d(
                motion.x + (look.x * 0.1 + (look.x * 1.5 - motion.x) * 0.5),
                motion.y + (look.y * 0.1 + (look.y * 1.5 - motion.y) * 0.5),
                motion.z + (look.z * 0.1 + (look.z * 1.5 - motion.z) * 0.5)
        );
    }

    /** 依据目标方向与指定俯仰，构造朝向单位向量。 */
    private static Vec3d lookDirection(double dx, double dy, double dz, float pitch) {
        double horiz = Math.hypot(dx, dz);
        double pitchRad = MathHelper.RADIANS_PER_DEGREE * pitch;
        double horizScale = Math.cos(pitchRad) * (horiz > 1e-6 ? 1.0 : 0.0);
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) {
            return new Vec3d(0, 0, 1);
        }
        // 水平分量指向目标，垂直分量由 pitch 决定
        double hx = dx / len, hz = dz / len;
        return new Vec3d(hx * horizScale, Math.sin(pitchRad), hz * horizScale).normalize();
    }

    /** 检测一个世界坐标盒内是否存在不可通行的方块。 */
    private boolean boxClear(Context ctx, Box box) {
        Passability p = ctx.passability;
        if (p == null) {
            return true;
        }
        int xmin = MathHelper.floor(box.minX), xmax = MathHelper.ceil(box.maxX);
        int ymin = MathHelper.floor(box.minY), ymax = MathHelper.ceil(box.maxY);
        int zmin = MathHelper.floor(box.minZ), zmax = MathHelper.ceil(box.maxZ);
        for (int x = xmin; x < xmax; x++) {
            for (int y = ymin; y < ymax; y++) {
                for (int z = zmin; z < zmax; z++) {
                    if (!p.passable(x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** DDA 视线检测：从 start 到 end 逐体素判断是否通视。 */
    private boolean clearView(Context ctx, Vec3d start, Vec3d end) {
        Passability p = ctx.passability;
        if (p == null) {
            return true;
        }
        Vec3d diff = end.subtract(start);
        double distance = diff.length();
        int steps = Math.max(1, (int) Math.ceil(distance / 0.5));
        BlockPos.Mutable bp = new BlockPos.Mutable();
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double x = start.x + diff.x * t;
            double y = start.y + diff.y * t;
            double z = start.z + diff.z * t;
            bp.set(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z));
            if (!p.passable(bp.getX(), bp.getY(), bp.getZ())) {
                return false;
            }
        }
        return true;
    }

    private boolean canBoost(Context ctx) {
        return ctx.boost.boosted() || ctx.boost.maximumTicks() > 0 || s.alwaysAllowBoost;
    }

    private static float yawTo(double dx, double dz) {
        return MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)));
    }

    /** 用真实世界构造可通行判定（空气/非固体可通行）。上下限由调用方给出以兼容不同 MC 版本。 */
    public static Passability worldPassability(ClientWorld world, boolean ignoreLava, int minY, int maxY) {
        return (x, y, z) -> {
            if (y > maxY || y < minY) {
                return true;
            }
            BlockPos bp = new BlockPos(x, y, z);
            var state = world.getBlockState(bp);
            if (state.isAir()) {
                return true;
            }
            if (ignoreLava && state.getFluidState().isOf(net.minecraft.fluid.Fluids.LAVA)) {
                return true;
            }
            return state.getCollisionShape(world, bp).isEmpty();
        };
    }
}
