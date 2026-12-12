package dev.elytrapath;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * 鞘翅航线规划器（Baritone 风格）：
 * - 短距离：粗网格 A*，代价包含地形高度与未加载区块惩罚，绕开山体。
 * - 长距离：沿直线采样并向低地形局部偏移，保持线性复杂度。
 * - 种子预测：启用后未加载区块用 SeedTerrainPredictor 推算，从而规划视野外航线。
 * 所有坐标使用 int/long 运算，支持负坐标与世界边界夹取（全纬度）。
 */
public final class PathPlanner {
    private PathPlanner() {
    }

    private record HeightSample(int height, boolean known) {
    }

    /** 规划上下文：聚合世界、设置与可选预测器。 */
    private static final class Ctx {
        final ClientWorld world;
        final FlightSettings s;
        final SeedTerrainPredictor predictor;
        final int fallback;

        Ctx(ClientWorld world, FlightSettings s, SeedTerrainPredictor predictor) {
            this.world = world;
            this.s = s;
            this.predictor = predictor;
            this.fallback = predictor != null ? predictor.fallback() : WorldFlightBounds.fallbackHeight(world);
        }

        /** 优先读真实高度图；未加载时若启用种子预测则推算。 */
        HeightSample sample(int x, int z) {
            try {
                Chunk chunk = world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
                if (chunk != null) {
                    int h = chunk.getHeightmap(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES).get(x & 15, z & 15);
                    return new HeightSample(Math.max(world.getBottomY(), h), true);
                }
            } catch (Exception ignored) {
                // 落到下面的预测/回退逻辑
            }
            if (predictor != null) {
                return new HeightSample(predictor.heightAt(x, z), true);
            }
            return new HeightSample(fallback, false);
        }
    }

    public static List<Waypoint> plan(ClientWorld world, BlockPos from, BlockPos to, FlightSettings s) {
        SeedTerrainPredictor predictor = null;
        if (s.predictTerrain && s.seed != 0L) {
            predictor = SeedTerrainPredictor.create(world, s.seed);
        }
        Ctx ctx = new Ctx(world, s, predictor);
        return plan(ctx, from, to);
    }

    private static List<Waypoint> plan(Ctx ctx, BlockPos from, BlockPos to) {
        FlightSettings s = ctx.s;
        ClientWorld world = ctx.world;
        WorldBorder border = world.getWorldBorder();
        int tx = clamp(to.getX(), (int) Math.ceil(border.getBoundWest()) + 2, (int) Math.floor(border.getBoundEast()) - 2);
        int tz = clamp(to.getZ(), (int) Math.ceil(border.getBoundNorth()) + 2, (int) Math.floor(border.getBoundSouth()) - 2);
        BlockPos target = new BlockPos(tx, to.getY(), tz);

        double dist = Math.hypot(tx - from.getX(), tz - from.getZ());
        List<int[]> cells;
        if (dist <= s.maxAStarDistance) {
            cells = planAStar(ctx, from, tx, tz, dist);
        } else {
            cells = planDirect(ctx, from, tx, tz, dist);
        }
        return withAltitudes(ctx, cells, target);
    }

    private static List<int[]> planAStar(Ctx ctx, BlockPos from, int tx, int tz, double dist) {
        FlightSettings s = ctx.s;
        int cell = Math.max(16, s.cellSize);
        int margin = Math.max(cell * 4, s.detourMargin);
        int minGX = Math.floorDiv(Math.min(from.getX(), tx) - margin, cell);
        int maxGX = Math.floorDiv(Math.max(from.getX(), tx) + margin, cell);
        int minGZ = Math.floorDiv(Math.min(from.getZ(), tz) - margin, cell);
        int maxGZ = Math.floorDiv(Math.max(from.getZ(), tz) + margin, cell);

        long area = (long) (maxGX - minGX + 1) * (maxGZ - minGZ + 1);
        if (area > s.maxAStarNodes) {
            return planDirect(ctx, from, tx, tz, dist);
        }

        int sx = Math.floorDiv(from.getX(), cell);
        int sz = Math.floorDiv(from.getZ(), cell);
        int gx = Math.floorDiv(tx, cell);
        int gz = Math.floorDiv(tz, cell);
        long startKey = key(sx, sz);
        long goalKey = key(gx, gz);

        double baseAltitude = Math.max(from.getY(), ctx.fallback + s.cruiseAltitude / 2);

        Map<Long, Double> gScore = new HashMap<>();
        Map<Long, Long> cameFrom = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        gScore.put(startKey, 0.0);
        open.add(new Node(sx, sz, heuristic(sx, sz, gx, gz, cell)));

        final int[][] dirs = {
                {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };

        boolean found = false;
        int expanded = 0;
        while (!open.isEmpty()) {
            Node cur = open.poll();
            long curKey = key(cur.x, cur.z);
            double curG = gScore.getOrDefault(curKey, Double.MAX_VALUE);
            if (cur.f > curG + heuristic(cur.x, cur.z, gx, gz, cell) + 1e-6) {
                continue; // 过期条目
            }
            if (curKey == goalKey) {
                found = true;
                break;
            }
            if (++expanded > s.maxAStarNodes) {
                break;
            }

            for (int[] d : dirs) {
                int nx = cur.x + d[0];
                int nz = cur.z + d[1];
                if (nx < minGX || nx > maxGX || nz < minGZ || nz > maxGZ) {
                    continue;
                }
                long nKey = key(nx, nz);
                int wx = nx * cell + cell / 2;
                int wz = nz * cell + cell / 2;

                HeightSample hs = ctx.sample(wx, wz);
                double penalty = hs.known ? 0.0 : s.unknownPenalty;
                if (hs.height > baseAltitude) {
                    penalty += (hs.height - baseAltitude) * s.heightPenalty;
                }

                double step = (d[0] != 0 && d[1] != 0) ? cell * 1.41421356 : cell;
                double tentative = curG + step + penalty;
                if (tentative < gScore.getOrDefault(nKey, Double.MAX_VALUE)) {
                    gScore.put(nKey, tentative);
                    cameFrom.put(nKey, curKey);
                    open.add(new Node(nx, nz, tentative + heuristic(nx, nz, gx, gz, cell)));
                }
            }
        }

        if (!found) {
            return planDirect(ctx, from, tx, tz, dist);
        }

        Deque<int[]> path = new ArrayDeque<>();
        long k = goalKey;
        while (true) {
            int x = (int) (k >> 32);
            int z = (int) k;
            path.addFirst(new int[]{x * cell + cell / 2, z * cell + cell / 2});
            if (k == startKey) {
                break;
            }
            Long prev = cameFrom.get(k);
            if (prev == null) {
                break;
            }
            k = prev;
        }

        List<int[]> result = new ArrayList<>();
        result.add(new int[]{from.getX(), from.getZ()});
        result.addAll(path);
        return result;
    }

    /** 长距离或 A* 失败时的线性规划：沿直线采样，向低地形做局部偏移。 */
    private static List<int[]> planDirect(Ctx ctx, BlockPos from, int tx, int tz, double dist) {
        FlightSettings s = ctx.s;
        List<int[]> cells = new ArrayList<>();
        cells.add(new int[]{from.getX(), from.getZ()});
        if (dist < 1) {
            return cells;
        }

        int cell = Math.max(16, s.cellSize);
        int spacing = Math.max(cell * 2, 128);
        int steps = Math.max(1, (int) Math.ceil(dist / spacing));
        int probe = Math.min(s.detourMargin, 512);
        double nx = -(tz - from.getZ()) / dist;
        double nz = (tx - from.getX()) / dist;

        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            int bx = (int) Math.round(from.getX() + (tx - from.getX()) * t);
            int bz = (int) Math.round(from.getZ() + (tz - from.getZ()) * t);

            int bestOffset = 0;
            double bestCost = Double.MAX_VALUE;
            for (int off = -probe; off <= probe; off += cell / 2) {
                int sx = (int) Math.round(bx + nx * off);
                int sz = (int) Math.round(bz + nz * off);
                HeightSample hs = ctx.sample(sx, sz);
                double cost = hs.height + (hs.known ? 0.0 : s.unknownPenalty / 3.0) + Math.abs(off) * 0.05;
                if (cost < bestCost) {
                    bestCost = cost;
                    bestOffset = off;
                }
            }
            cells.add(new int[]{
                    (int) Math.round(bx + nx * bestOffset),
                    (int) Math.round(bz + nz * bestOffset)
            });
        }
        return cells;
    }

    /** 为网格路径计算每一段的巡航高度，并在末尾追加精确目标点。 */
    private static List<Waypoint> withAltitudes(Ctx ctx, List<int[]> cells, BlockPos target) {
        FlightSettings s = ctx.s;
        int minY = WorldFlightBounds.minY(ctx.world);
        int maxY = WorldFlightBounds.maxY(ctx.world);
        List<Waypoint> result = new ArrayList<>();

        int prevX = cells.get(0)[0];
        int prevZ = cells.get(0)[1];
        for (int[] c : cells) {
            int maxHeight = ctx.fallback;
            double d = Math.hypot(c[0] - prevX, c[1] - prevZ);
            int samples = Math.max(1, (int) Math.ceil(d / 24.0));
            for (int i = 0; i <= samples; i++) {
                double t = i / (double) samples;
                int sx = (int) Math.round(prevX + (c[0] - prevX) * t);
                int sz = (int) Math.round(prevZ + (c[1] - prevZ) * t);
                maxHeight = Math.max(maxHeight, ctx.sample(sx, sz).height());
            }
            int y = Math.max(maxHeight + s.minClearance, ctx.fallback + s.cruiseAltitude);
            result.add(new Waypoint(c[0], c[1], s.clampAltitude(y, minY, maxY)));
            prevX = c[0];
            prevZ = c[1];
        }

        int ground = ctx.sample(target.getX(), target.getZ()).height();
        int landingY = Math.max(ground + Math.max(6, s.minClearance / 2), minY);
        result.add(new Waypoint(target.getX(), target.getZ(), s.clampAltitude(landingY, minY, maxY)));
        return result;
    }

    private static double heuristic(int x, int z, int gx, int gz, int cell) {
        return Math.hypot((x - gx) * (double) cell, (z - gz) * (double) cell);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static int clamp(int v, int min, int max) {
        return min <= max ? Math.max(min, Math.min(max, v)) : v;
    }

    private record Node(int x, int z, double f) {
    }
}
