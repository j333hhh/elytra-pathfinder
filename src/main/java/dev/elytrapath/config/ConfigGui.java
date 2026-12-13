package dev.elytrapath.config;

import dev.elytrapath.FlightSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 完全自主的配置界面：仅用原版 Screen / ButtonWidget / SliderWidget，不依赖 maLiLib 或 Fabric API。
 * 采用 ArrowDodge 的分组思想：顶部功能标签页切换，页内用分组标题 + 中文名 + 注释呈现。
 */
public final class ConfigGui extends Screen {
    private int group = 0;

    public ConfigGui(Screen parent) {
        super(Text.literal("鞘翅寻路 · 设置"));
    }

    /** 每个分组 = 标题 + 字段名列表（ArrowDodge 的 Category 思想，反射驱动）。 */
    private record Group(String title, String... fields) {}
    private static final List<Group> GROUPS = List.of(
            new Group("路径规划", "cruiseAltitude", "minClearance", "waypointRadius", "cellSize",
                    "detourMargin", "heightPenalty", "unknownPenalty", "maxAStarDistance",
                    "maxAStarNodes", "replanSeconds", "pathLookahead"),
            new Group("种子预测", "predictTerrain", "seed", "allowAboveBuildLimit", "allowAboveRoof",
                    "longDistanceThreshold", "cacheCullDistance", "cacheCullSeconds"),
            new Group("飞行模拟", "simulationTicks", "pitchRange", "boostTicks", "alwaysAllowBoost", "ignoreLava"),
            new Group("火箭管理", "rocketCooldownTicks", "maxRockets", "targetSpeed", "conserveFireworks",
                    "conserveThreshold", "boostAltitudeThreshold", "minBoostTicks", "fireworkSetbackDelay"),
            new Group("转向控制", "maxYawRate", "maxPitchRate", "launchPitch", "minPitch", "maxPitch",
                    "smoothLook", "freeLook"),
            new Group("起飞降落", "standingTakeoff", "standingTakeoffAttempts", "autoLand",
                    "allowEmergencyLand", "minElytraDurability", "emergencyRockets", "landingSearchBudget",
                    "autoSwapElytra", "minDurabilitySwap", "allowLandOnNetherFortress"),
            new Group("安全", "collisionProbeDistance", "hitboxMargin", "arrivalHeightTolerance", "allowTightSpaces"),
            new Group("显示", "showHud", "detailedHud", "renderSimulation", "renderRaytraces", "chatSpam")
    );

    @Override
    protected void init() {
        this.clearChildren();
        int center = this.width / 2;

        // 顶部：分组标签按钮（自动换行，每行最多 4 个）
        int tabW = 96;
        int perRow = Math.max(1, Math.min(4, (this.width - 20) / (tabW + 4)));
        int rows = (GROUPS.size() + perRow - 1) / perRow;
        for (int i = 0; i < GROUPS.size(); i++) {
            int row = i / perRow;
            int col = i % perRow;
            int rowCount = Math.min(perRow, GROUPS.size() - row * perRow);
            int startX = center - (rowCount * (tabW + 4) - 4) / 2;
            int x = startX + col * (tabW + 4);
            int y = 26 + row * 24;
            final int idx = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal(GROUPS.get(i).title()), btn -> {
                this.group = idx;
                this.rebuild();
            }).dimensions(x, y, tabW, 20).build();
            if (i == this.group) {
                b.active = false;
            }
            this.addDrawableChild(b);
        }

        int contentTop = 26 + rows * 24 + 8;
        int rowH = 24;
        Group g = GROUPS.get(Math.min(this.group, GROUPS.size() - 1));
        int y = contentTop;

        for (String name : g.fields()) {
            Field f = fieldByName(name);
            if (f == null) {
                continue;
            }
            if (y + rowH > this.height - 34) {
                break;
            }
            addFieldWidget(f, center, y, rowH);
            y += rowH;
        }

        // 底部按钮
        int by = this.height - 28;
        addDrawableChild(ButtonWidget.builder(Text.literal("重置默认"), btn -> {
            resetDefaults();
            rebuild();
        }).dimensions(center - 154, by, 74, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("种子/命令设置"), btn -> {
            ConfigStore.save();
        }).dimensions(center - 76, by, 148, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("完成"), btn -> close())
                .dimensions(center + 80, by, 74, 20).build());
    }

    private void rebuild() {
        this.clearChildren();
        this.init();
    }

    private static Field fieldByName(String name) {
        for (Field f : ConfigStore.fields()) {
            if (f.getName().equals(name)) {
                return f;
            }
        }
        return null;
    }

    private void addFieldWidget(Field f, int centerX, int y, int rowH) {
        String label = LABELS.getOrDefault(f.getName(), f.getName());
        String comment = COMMENTS.getOrDefault(f.getName(), "");
        Class<?> t = f.getType();

        if (t == boolean.class) {
            boolean value = (Boolean) ConfigStore.read(f);
            ButtonWidget b = ButtonWidget.builder(Text.literal(label + "：" + (value ? "开" : "关")), btn -> {
                boolean cur = (Boolean) ConfigStore.read(f);
                ConfigStore.write(f, !cur);
                btn.setMessage(Text.literal(label + "：" + (!cur ? "开" : "关")));
            }).dimensions(centerX - 150, y, 300, 20).build();
            b.setTooltip(comment.isEmpty() ? null : net.minecraft.client.gui.tooltip.Tooltip.of(Text.literal(comment)));
            this.addDrawableChild(b);
        } else if (t == int.class || t == long.class || t == float.class || t == double.class) {
            Number num = (Number) ConfigStore.read(f);
            double min = minFor(f.getName(), t);
            double max = maxFor(f.getName(), t);
            double current = num == null ? min : num.doubleValue();
            SliderWidget slider = new ValueSlider(centerX - 150, y, 300, 20,
                    Text.literal(label + "：" + format(current, t)), clamp01((current - min) / (max - min)),
                    f, min, max, label);
            slider.setTooltip(comment.isEmpty() ? null : net.minecraft.client.gui.tooltip.Tooltip.of(Text.literal(comment)));
            this.addDrawableChild(slider);
        } else {
            ButtonWidget b = ButtonWidget.builder(
                    Text.literal(label + "：" + String.valueOf(ConfigStore.read(f))), btn -> {}
            ).dimensions(centerX - 150, y, 300, 20).build();
            b.active = false;
            this.addDrawableChild(b);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 8, 0xFFFFFF);
    }

    @Override
    public void close() {
        ConfigStore.save();
        MinecraftClient.getInstance().setScreen(null);
    }

    private void resetDefaults() {
        try {
            FlightSettings defaults = FlightSettings.class.getDeclaredConstructor().newInstance();
            for (Field f : ConfigStore.fields()) {
                f.set(FlightSettings.INSTANCE, f.get(defaults));
            }
            ConfigStore.save();
        } catch (Exception ignored) {
        }
    }

    private static double clamp01(double v) {
        return MathHelper.clamp(v, 0.0, 1.0);
    }

    private static String format(double v, Class<?> t) {
        if (t == int.class || t == long.class) {
            return String.valueOf((long) Math.round(v));
        }
        return String.format("%.2f", v);
    }

    private static double minFor(String name, Class<?> t) {
        return switch (name) {
            case "minPitch" -> -90;
            case "maxPitch", "launchPitch", "maxYawRate", "maxPitchRate", "pitchRange", "boostTicks" -> 0;
            case "conserveThreshold", "hitboxMargin" -> 0.0;
            case "heightPenalty", "unknownPenalty" -> 0.0;
            default -> 0;
        };
    }

    private static double maxFor(String name, Class<?> t) {
        return switch (name) {
            case "maxYawRate", "maxPitchRate" -> 15;
            case "launchPitch" -> 80;
            case "minPitch" -> 0;
            case "maxPitch" -> 80;
            case "pitchRange" -> 60;
            case "boostTicks", "minBoostTicks", "simulationTicks" -> 60;
            case "conserveThreshold" -> 1.0;
            case "heightPenalty" -> 20.0;
            case "unknownPenalty" -> 2000;
            case "cruiseAltitude" -> 320;
            case "minClearance" -> 120;
            case "waypointRadius" -> 256;
            case "cellSize" -> 256;
            case "detourMargin" -> 4096;
            case "collisionProbeDistance" -> 256;
            case "hitboxMargin" -> 4;
            case "arrivalHeightTolerance" -> 64;
            case "maxAStarNodes" -> 500000;
            case "maxAStarDistance" -> 100000;
            case "replanSeconds" -> 120;
            case "pathLookahead" -> 20;
            case "rocketCooldownTicks" -> 200;
            case "maxRockets" -> 999;
            case "targetSpeed" -> 60;
            case "boostAltitudeThreshold" -> 100;
            case "standingTakeoffAttempts" -> 10;
            case "minElytraDurability" -> 400;
            case "emergencyRockets" -> 20;
            case "landingSearchBudget" -> 4096;
            case "minDurabilitySwap" -> 100;
            case "longDistanceThreshold" -> 10000;
            case "cacheCullDistance" -> 50000;
            case "cacheCullSeconds" -> 3600;
            case "fireworkSetbackDelay" -> 100;
            case "seed" -> 0;
            default -> 100;
        };
    }

    private static final class ValueSlider extends SliderWidget {
        private final Field field;
        private final double min;
        private final double max;
        private final String label;
        private final Class<?> type;

        ValueSlider(int x, int y, int w, int h, Text text, double value,
                    Field field, double min, double max, String label) {
            super(x, y, w, h, text, value);
            this.field = field;
            this.min = min;
            this.max = max;
            this.label = label;
            this.type = field.getType();
        }

        @Override
        protected void updateMessage() {
            double v = min + this.value * (max - min);
            setMessage(Text.literal(label + "：" + format(v, type)));
        }

        @Override
        protected void applyValue() {
            double v = min + this.value * (max - min);
            Object boxed;
            if (type == int.class) {
                boxed = (int) Math.round(v);
            } else if (type == long.class) {
                boxed = (long) Math.round(v);
            } else if (type == float.class) {
                boxed = (float) v;
            } else {
                boxed = v;
            }
            ConfigStore.write(field, boxed);
        }
    }

    private static final Map<String, String> LABELS = labels();
    private static final Map<String, String> COMMENTS = comments();

    private static Map<String, String> labels() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("cruiseAltitude", "巡航高度"); m.put("minClearance", "最小间隙");
        m.put("waypointRadius", "航点半径"); m.put("cellSize", "网格边长");
        m.put("detourMargin", "绕行边距"); m.put("heightPenalty", "高度代价");
        m.put("unknownPenalty", "未知代价"); m.put("maxAStarDistance", "A*距离上限");
        m.put("maxAStarNodes", "A*节点上限"); m.put("replanSeconds", "重规划间隔");
        m.put("pathLookahead", "前瞻航点");
        m.put("predictTerrain", "种子预测"); m.put("seed", "世界种子");
        m.put("allowAboveBuildLimit", "飞越高度上限"); m.put("allowAboveRoof", "飞越下界屋顶");
        m.put("longDistanceThreshold", "长距阈值"); m.put("cacheCullDistance", "缓存淘汰距离");
        m.put("cacheCullSeconds", "缓存淘汰间隔");
        m.put("simulationTicks", "模拟步数"); m.put("pitchRange", "俯仰范围");
        m.put("boostTicks", "推进步数"); m.put("alwaysAllowBoost", "总是允许推进");
        m.put("ignoreLava", "忽略岩浆");
        m.put("rocketCooldownTicks", "点火冷却"); m.put("maxRockets", "火箭上限");
        m.put("targetSpeed", "目标速度"); m.put("conserveFireworks", "节省火箭");
        m.put("conserveThreshold", "节省阈值"); m.put("boostAltitudeThreshold", "爬升阈值");
        m.put("minBoostTicks", "最短推进"); m.put("fireworkSetbackDelay", "回档延迟");
        m.put("maxYawRate", "偏航速率"); m.put("maxPitchRate", "俯仰速率");
        m.put("launchPitch", "起飞仰角"); m.put("minPitch", "俯仰下限");
        m.put("maxPitch", "俯仰上限"); m.put("smoothLook", "平滑视角"); m.put("freeLook", "自由视角");
        m.put("standingTakeoff", "原地起飞"); m.put("standingTakeoffAttempts", "起飞尝试次数");
        m.put("autoLand", "自动降落"); m.put("allowEmergencyLand", "紧急降落");
        m.put("minElytraDurability", "降落耐久阈值"); m.put("emergencyRockets", "降落火箭阈值");
        m.put("landingSearchBudget", "降落搜索预算"); m.put("autoSwapElytra", "自动换鞘翅");
        m.put("minDurabilitySwap", "换鞘翅耐久"); m.put("allowLandOnNetherFortress", "下界堡垒着陆");
        m.put("collisionProbeDistance", "碰撞探测距离"); m.put("hitboxMargin", "命中盒余量");
        m.put("arrivalHeightTolerance", "到达高度容差"); m.put("allowTightSpaces", "狭小空间");
        m.put("showHud", "显示HUD"); m.put("detailedHud", "详细信息");
        m.put("renderSimulation", "模拟轨迹"); m.put("renderRaytraces", "视线射线"); m.put("chatSpam", "聊天日志");
        return m;
    }

    private static Map<String, String> comments() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("simulationTicks", "每 tick 模拟步数，越大越精确越耗性能");
        m.put("pitchRange", "俯仰搜索范围（度），越大越精确越耗性能");
        m.put("predictTerrain", "用世界种子预测未生成区块地形，下界最准");
        m.put("seed", "用 /elytrapath seed <值> 设置");
        m.put("hitboxMargin", "命中盒安全余量，越小越贴边但越危险");
        m.put("conserveFireworks", "只在速度不足或需爬升时点火");
        return m;
    }
}
