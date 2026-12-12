package dev.elytrapath;

import dev.elytrapath.commands.ElytraCommands;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class ElytraPathMod implements ClientModInitializer {
    public static final String MOD_ID = "elytra-pathfinder";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("Elytra Pathfinder 初始化中…");

        // malilib 为可选依赖；在无该 mod 的环境下不会加载任何 malilib 类
        MalilibIntegration.init();

        ClientCommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess) -> ElytraCommands.register(dispatcher));

        ClientTickEvents.START_CLIENT_TICK.register(Autopilot.INSTANCE::tick);

        HudRenderCallback.EVENT.register((context, tickCounter) -> renderHud(context));
        LOGGER.info("Elytra Pathfinder 初始化完成。");
    }

    private static void renderHud(DrawContext context) {
        FlightSettings settings = FlightSettings.INSTANCE;
        Autopilot ap = Autopilot.INSTANCE;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings.showHud || !ap.isActive() || client.player == null) {
            return;
        }

        List<String> lines = new ArrayList<>();
        lines.add("§b[鞘翅寻路] §f" + ap.getStatus());
        if (settings.detailedHud) {
            lines.add("§7坐标 §f" + client.player.getBlockX() + ", " + client.player.getBlockY()
                    + ", " + client.player.getBlockZ());
            if (ap.getTarget() != null) {
                lines.add("§7目标 §f" + ap.getTarget().getX() + ", " + ap.getTarget().getZ());
            }
            lines.add("§7速度 §f" + (int) ap.getSpeed() + " 格/秒"
                    + "  §7耐久 §f" + ap.getElytraDurability()
                    + "  §7火箭 §f" + ap.getRocketsUsed()
                    + (settings.predictTerrain ? "  §a[种子预测]" : ""));
        }

        int y = 10;
        for (String line : lines) {
            context.drawTextWithShadow(client.textRenderer, line, 10, y, 0xFFFFFF);
            y += 11;
        }
    }
}
