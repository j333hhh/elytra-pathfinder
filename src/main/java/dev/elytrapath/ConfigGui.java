package dev.elytrapath;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** MaLiLib 配置界面。仅在检测到 malilib 时才实例化。 */
public final class ConfigGui extends GuiConfigsBase {

    public ConfigGui(Screen parent) {
        super(10, 74, ElytraPathMod.MOD_ID, parent, "鞘翅寻路配置");
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs() {
        Configs c = Configs.INSTANCE;
        List<ConfigOptionWrapper> list = new ArrayList<>();

        addGroup(list, "路径规划",
                c.cruiseAltitude, c.minClearance, c.waypointRadius, c.cellSize, c.detourMargin,
                c.heightPenalty, c.unknownPenalty, c.maxAStarDistance, c.maxAStarNodes,
                c.replanSeconds, c.pathLookahead);

        addGroup(list, "种子地形预测（类似 Baritone elytraPredictTerrain）",
                c.predictTerrain, c.seed);

        addGroup(list, "火箭与飞行",
                c.rocketCooldown, c.maxRockets, c.targetSpeed, c.conserveFireworks,
                c.conserveThreshold, c.boostAltitudeThreshold, c.minBoostTicks);

        addGroup(list, "转向控制",
                c.maxYawRate, c.maxPitchRate, c.launchPitch, c.minPitch, c.maxPitch);

        addGroup(list, "起飞与降落",
                c.standingTakeoff, c.standingTakeoffAttempts, c.autoLand, c.allowEmergencyLand,
                c.minElytraDurability, c.emergencyRockets, c.landingSearchBudget);

        addGroup(list, "安全与显示",
                c.collisionProbeDistance, c.hitboxMargin, c.arrivalHeightTolerance,
                c.showHud, c.detailedHud);

        list.add(new ConfigOptionWrapper("热键"));
        list.addAll(ConfigOptionWrapper.createFor(c.getHotkeys()));
        return list;
    }

    @SafeVarargs
    private final void addGroup(List<ConfigOptionWrapper> list, String title, IConfigBase... configs) {
        list.add(new ConfigOptionWrapper(title));
        list.addAll(ConfigOptionWrapper.createFor(Arrays.asList(configs)));
    }
}
