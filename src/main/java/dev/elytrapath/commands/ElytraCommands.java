package dev.elytrapath.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import dev.elytrapath.Autopilot;
import dev.elytrapath.Configs;
import dev.elytrapath.FlightSettings;
import dev.elytrapath.MalilibIntegration;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** /elytrapath 与 /elytra 命令集（客户端命令）。 */
public final class ElytraCommands {
    private ElytraCommands() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        var root = ClientCommandManager.literal("elytrapath");

        // go <x> <z> [y] —— 也注册为 /elytra
        var go = ClientCommandManager.literal("go")
                .then(ClientCommandManager.argument("x", IntegerArgumentType.integer())
                        .then(ClientCommandManager.argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> {
                                    int x = IntegerArgumentType.getInteger(ctx, "x");
                                    int z = IntegerArgumentType.getInteger(ctx, "z");
                                    int y = ctx.getSource().getPlayer().getBlockY();
                                    return start(ctx.getSource(), x, y, z);
                                })
                                .then(ClientCommandManager.argument("y", IntegerArgumentType.integer())
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "x"),
                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                IntegerArgumentType.getInteger(ctx, "z"))))));

        dispatcher.register(root
                .then(go)
                .then(ClientCommandManager.literal("stop").executes(ctx -> {
                    Autopilot.INSTANCE.stop(MinecraftClient.getInstance());
                    return 1;
                }))
                .then(ClientCommandManager.literal("reset").executes(ctx -> {
                    Autopilot.INSTANCE.resetState(MinecraftClient.getInstance());
                    return 1;
                }))
                .then(ClientCommandManager.literal("status").executes(ctx -> {
                    Autopilot a = Autopilot.INSTANCE;
                    String s = a.isActive()
                            ? a.getStatus() + " · 目标 " + a.getTarget().getX() + ", " + a.getTarget().getZ()
                            + " · 耐久 " + a.getElytraDurability() + " · 火箭 " + a.getRocketsUsed()
                            : "待命";
                    ctx.getSource().sendFeedback(Text.literal("[鞘翅寻路] " + s));
                    return 1;
                }))
                .then(ClientCommandManager.literal("seed")
                        .then(ClientCommandManager.argument("seed", LongArgumentType.longArg())
                                .executes(ctx -> {
                                    long seed = LongArgumentType.getLong(ctx, "seed");
                                    FlightSettings.INSTANCE.seed = seed;
                                    if (MalilibIntegration.isLoaded()) {
                                        Configs.Prediction.SEED.setStringValue(Long.toString(seed));
                                        Configs.INSTANCE.save();
                                    }
                                    ctx.getSource().sendFeedback(Text.literal(
                                            "[鞘翅寻路] 世界种子已设为 " + seed
                                                    + "。使用 /elytrapath predict true 开启地形预测。"));
                                    return 1;
                                })))
                .then(ClientCommandManager.literal("predict")
                        .then(ClientCommandManager.argument("value", BoolArgumentType.bool())
                                .executes(ctx -> {
                                    boolean value = BoolArgumentType.getBool(ctx, "value");
                                    FlightSettings.INSTANCE.predictTerrain = value;
                                    if (MalilibIntegration.isLoaded()) {
                                        Configs.Prediction.PREDICT_TERRAIN.setBooleanValue(value);
                                        Configs.INSTANCE.save();
                                    }
                                    String hint = value && FlightSettings.INSTANCE.seed == 0L
                                            ? "（请先用 /elytrapath seed 设置种子）" : "";
                                    ctx.getSource().sendFeedback(Text.literal(
                                            "[鞘翅寻路] 种子地形预测 " + (value ? "开启" : "关闭") + hint));
                                    return 1;
                                })))
                .then(ClientCommandManager.literal("config").executes(ctx -> {
                    if (!MalilibIntegration.isLoaded()) {
                        ctx.getSource().sendError(Text.literal("[鞘翅寻路] 需要安装 malilib 才能打开配置界面"));
                        return 0;
                    }
                    MalilibIntegration.openConfigGui(MinecraftClient.getInstance().currentScreen);
                    return 1;
                })));

        // Baritone 风格的 /elytra <x> <z> [y]
        dispatcher.register(ClientCommandManager.literal("elytra")
                .then(ClientCommandManager.argument("x", IntegerArgumentType.integer())
                        .then(ClientCommandManager.argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> start(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "x"),
                                        ctx.getSource().getPlayer().getBlockY(),
                                        IntegerArgumentType.getInteger(ctx, "z")))
                                .then(ClientCommandManager.argument("y", IntegerArgumentType.integer())
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "x"),
                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                IntegerArgumentType.getInteger(ctx, "z")))))));
    }

    private static int start(FabricClientCommandSource source, int x, int y, int z) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            source.sendError(Text.literal("[鞘翅寻路] 玩家不存在"));
            return 0;
        }
        long dist = Math.round(Math.hypot(x - client.player.getX(), z - client.player.getZ()));
        if (dist > 30_000_000L) {
            source.sendError(Text.literal("[鞘翅寻路] 目标超出世界边界"));
            return 0;
        }
        Autopilot.INSTANCE.start(client, new BlockPos(x, y, z));
        return 1;
    }
}
