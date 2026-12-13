package dev.elytrapath.config;

import com.google.common.collect.ImmutableList;
import dev.elytrapath.Configs;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 鞘翅寻路配置界面（ArrowDodge 风格），基于 MaLiLib GuiConfigsBase。
 * 按功能分为 路径 / 预测 / 模拟 / 火箭 / 转向 / 起飞降落 / 安全显示 / 热键 标签页，
 * 每页内用分组标题组织，中文名由 {@link ConfigI18n} 注入。
 */
public class ConfigGui extends GuiConfigsBase {
    private static Tab tab = Tab.PATHING;

    public ConfigGui(@Nullable Screen parent) {
        super(10, 50, "elytra-pathfinder", parent, "鞘翅寻路配置");
        ConfigI18n.apply();
    }

    public ConfigGui() {
        this(MinecraftClient.getInstance().currentScreen);
    }

    public static void refresh() {
        if (MinecraftClient.getInstance().currentScreen instanceof ConfigGui gui) {
            gui.initGui();
        }
    }

    @Override
    public void initGui() {
        ConfigI18n.apply();
        super.initGui();
        this.clearOptions();

        int x = 10;
        int y = 26;
        for (Tab t : Tab.values()) {
            ButtonGeneric button = new ButtonGeneric(x, y, -1, 20, t.display, t.comment);
            button.setEnabled(ConfigGui.tab != t);
            this.addButton(button, new ButtonListener(t, this));
            x += button.getWidth() + 2;
        }
    }

    public void reset() {
        Objects.requireNonNull(getListWidget()).resetScrollbarPosition();
        initGui();
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs() {
        ImmutableList.Builder<ConfigOptionWrapper> builder = ImmutableList.builder();
        for (ConfigOptionWrapper w : tab.configs()) {
            builder.add(w);
        }
        return builder.build();
    }

    private static ConfigOptionWrapper label(String text) {
        return new ConfigOptionWrapper(text);
    }

    private static void one(List<ConfigOptionWrapper> out, IConfigBase c) {
        out.add(new ConfigOptionWrapper(c));
    }

    private static void all(List<ConfigOptionWrapper> out, List<IConfigBase> configs) {
        for (IConfigBase c : configs) {
            out.add(new ConfigOptionWrapper(c));
        }
    }

    /** 每个枚举是一个标签页。 */
    public enum Tab {
        PATHING("§a路径规划", "A* 寻路与航点"),
        PREDICTION("§b种子预测", "未生成区块地形预测"),
        SIMULATION("§c飞行模拟", "Baritone 核心飞行求解算法"),
        ROCKET("§e火箭", "火箭点火与速度控制"),
        STEERING("§d转向", "偏航俯仰控制"),
        TAKEOFF("§9起飞降落", "起飞、降落与换鞘翅"),
        SAFETY("§6安全显示", "碰撞安全与 HUD 显示"),
        HOTKEYS("§f热键", "自动驾驶与配置热键");

        final String display;
        final String comment;

        Tab(String display, String comment) {
            this.display = display;
            this.comment = comment;
        }

        List<ConfigOptionWrapper> configs() {
            List<ConfigOptionWrapper> out = new ArrayList<>();
            switch (this) {
                case PATHING -> {
                    out.add(label("—— 航线 ——"));
                    all(out, Configs.Pathing.OPTIONS);
                }
                case PREDICTION -> {
                    out.add(label("—— 种子地形预测 ——"));
                    all(out, Configs.Prediction.OPTIONS);
                }
                case SIMULATION -> {
                    out.add(label("—— 飞行求解（越精确越耗性能）——"));
                    all(out, Configs.Simulation.OPTIONS);
                }
                case ROCKET -> {
                    out.add(label("—— 火箭与速度 ——"));
                    all(out, Configs.Rocket.OPTIONS);
                }
                case STEERING -> {
                    out.add(label("—— 视角控制 ——"));
                    all(out, Configs.Steering.OPTIONS);
                }
                case TAKEOFF -> {
                    out.add(label("—— 起飞降落与鞘翅管理 ——"));
                    all(out, Configs.TakeoffLanding.OPTIONS);
                }
                case SAFETY -> {
                    out.add(label("—— 碰撞安全 ——"));
                    all(out, Configs.Safety.OPTIONS);
                    out.add(label("—— HUD 显示 ——"));
                    all(out, Configs.Display.OPTIONS);
                }
                case HOTKEYS -> {
                    out.add(label("—— 热键 ——"));
                    all(out, Configs.Hotkeys.OPTIONS);
                }
            }
            return out;
        }
    }

    public record ButtonListener(Tab tab, ConfigGui parent) implements IButtonActionListener {
        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton) {
            ConfigGui.tab = this.tab;
            this.parent.reset();
        }
    }
}
