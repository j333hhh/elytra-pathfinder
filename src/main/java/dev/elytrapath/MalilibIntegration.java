package dev.elytrapath;

import dev.elytrapath.config.ConfigGui;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;

/**
 * malilib 是可选依赖：只有安装后才注册配置处理器、热键与 GUI。
 * 没有 malilib 时核心寻路仍可通过命令使用。
 */
public final class MalilibIntegration {
    private MalilibIntegration() {
    }

    public static boolean isLoaded() {
        return FabricLoader.getInstance().isModLoaded("malilib");
    }

    public static void init() {
        if (!isLoaded()) {
            ElytraPathMod.LOGGER.info("未检测到 malilib，配置界面与热键不可用（命令仍可用）。");
            return;
        }
        ConfigManager.getInstance().registerConfigHandler(ElytraPathMod.MOD_ID, Configs.INSTANCE);
        Configs.INSTANCE.load();

        IHotkeyCallback toggle = (action, keybind) -> {
            if (action == KeyAction.PRESS) {
                net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
                if (Autopilot.INSTANCE.isActive()) {
                    Autopilot.INSTANCE.stop(client);
                } else if (client.player != null) {
                    Autopilot.INSTANCE.start(client, client.player.getBlockPos());
                }
            }
            return true;
        };
        IHotkeyCallback openGui = (action, keybind) -> {
            if (action == KeyAction.PRESS) {
                openConfigGui(net.minecraft.client.MinecraftClient.getInstance().currentScreen);
            }
            return true;
        };
        Configs.INSTANCE.bindHotkeys(toggle, openGui);
        ElytraPathMod.LOGGER.info("已接入 malilib 配置界面。");
    }

    public static void openConfigGui(Screen parent) {
        if (!isLoaded()) {
            return;
        }
        GuiBase.openGui(new ConfigGui(parent));
    }
}
