package dev.elytrapath;

import net.minecraft.world.World;

/**
 * 不同维度的可飞行高度边界。用 registry key 的路径名判断，避免硬编码某个 Yarn 常量。
 */
public final class WorldFlightBounds {
    private WorldFlightBounds() {
    }

    public static int minY(World world) {
        return world.getBottomY() + 10;
    }

    /** 下界基岩天花板下的安全飞行高度。 */
    public static int maxYForNether() {
        return 120;
    }

    public static int maxY(World world) {
        int top = world.getTopYInclusive() - 8;
        String path = world.getRegistryKey().getValue().getPath();
        // 下界有基岩天花板，主世界/末地按世界高度处理
        if (path.contains("nether")) {
            top = Math.min(top, maxYForNether());
        }
        return Math.max(minY(world) + 10, top);
    }

    public static int fallbackHeight(World world) {
        String path = world.getRegistryKey().getValue().getPath();
        if (path.contains("nether")) {
            return 40;
        }
        if (path.contains("end")) {
            return 70;
        }
        return world.getSeaLevel();
    }

    public static String dimensionName(World world) {
        return world.getRegistryKey().getValue().toString();
    }
}
