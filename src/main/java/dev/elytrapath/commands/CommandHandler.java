package dev.elytrapath.commands;

import dev.elytrapath.Autopilot;
import dev.elytrapath.FlightSettings;
import dev.elytrapath.config.ConfigGui;
import dev.elytrapath.config.ConfigStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * 轻量命令处理器，不依赖 Fabric API 的 Brigadier 注册。
 * 由 mixin 拦截客户端聊天输入后调用；返回 true 表示命令已被消费（不再发送给服务器）。
 */
public final class CommandHandler {
    private static final String PREFIX = "/elytrapath";
    private static final String ALIAS = "/elytra";

    private CommandHandler() {
    }

    /** 尝试处理一条聊天输入；返回 true 表示该输入是本模组命令，应被拦截。 */
    public static boolean handle(MinecraftClient client, String message) {
        String trimmed = message.trim();
        String lower = trimmed.toLowerCase();
        if (!lower.startsWith(PREFIX) && !lower.startsWith(ALIAS)) {
            return false;
        }
        String rest = trimmed.substring(lower.startsWith(PREFIX) ? PREFIX.length() : ALIAS.length()).trim();
        String[] args = rest.isEmpty() ? new String[0] : rest.split("\\s+");
        execute(client, args);
        return true;
    }

    private static void execute(MinecraftClient client, String[] args) {
        if (args.length == 0) {
            help(client);
            return;
        }
        switch (args[0].toLowerCase()) {
            case "go" -> {
                if (args.length < 3) {
                    msg(client, "§c用法: /elytrapath go <x> <z> [y]");
                    return;
                }
                try {
                    int x = Integer.parseInt(args[1]);
                    int z = Integer.parseInt(args[2]);
                    int y = args.length >= 4 ? Integer.parseInt(args[3]) : 120;
                    if (client.player == null || client.world == null) {
                        msg(client, "§c未在世界中。");
                        return;
                    }
                    Autopilot.INSTANCE.start(client, new BlockPos(x, y, z));
                } catch (NumberFormatException e) {
                    msg(client, "§c坐标必须是整数。");
                }
            }
            case "stop" -> Autopilot.INSTANCE.stop(client);
            case "status" -> {
                Autopilot a = Autopilot.INSTANCE;
                msg(client, "§7状态: §f" + a.getStatus()
                        + " §7| 目标: §f" + (a.getTarget() == null ? "无" : a.getTarget().getX() + ", " + a.getTarget().getZ())
                        + " §7| 火箭: §f" + a.getRocketsUsed());
            }
            case "reset" -> Autopilot.INSTANCE.resetState(client);
            case "config" -> client.setScreen(new ConfigGui(null));
            case "seed" -> {
                if (args.length < 2) {
                    msg(client, "§7当前种子: §f" + FlightSettings.INSTANCE.seed
                            + " §7| 用法: /elytrapath seed <long>");
                    return;
                }
                try {
                    FlightSettings.INSTANCE.seed = Long.parseLong(args[1]);
                    ConfigStore.save();
                    msg(client, "§a已设置种子: " + FlightSettings.INSTANCE.seed);
                } catch (NumberFormatException e) {
                    msg(client, "§c种子必须是整数（long）。");
                }
            }
            case "predict" -> {
                if (args.length >= 2) {
                    FlightSettings.INSTANCE.predictTerrain = Boolean.parseBoolean(args[1]);
                    ConfigStore.save();
                }
                msg(client, "§7种子预测: §f" + (FlightSettings.INSTANCE.predictTerrain ? "开启" : "关闭"));
            }
            case "help" -> help(client);
            default -> msg(client, "§c未知子命令: " + args[0] + "，输入 /elytrapath help 查看帮助。");
        }
    }

    private static void help(MinecraftClient client) {
        msg(client, "§6=== 鞘翅寻路命令 ===");
        msg(client, "§f/elytrapath go <x> <z> [y] §7 开始寻路");
        msg(client, "§f/elytrapath stop §7 停止");
        msg(client, "§f/elytrapath status §7 状态");
        msg(client, "§f/elytrapath reset §7 重置状态机");
        msg(client, "§f/elytrapath seed <long> §7 设置种子");
        msg(client, "§f/elytrapath predict <true|false> §7 种子预测开关");
        msg(client, "§f/elytrapath config §7 打开设置界面");
    }

    private static void msg(MinecraftClient client, String text) {
        if (client.player != null) {
            client.player.sendMessage(Text.literal("[鞘翅寻路] " + text), false);
        }
    }
}
