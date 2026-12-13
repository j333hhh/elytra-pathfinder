package dev.elytrapath.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.elytrapath.MalilibIntegration;
import net.minecraft.client.gui.screen.Screen;

/**
 * ModMenu 集成（可选依赖）：在模组列表项上提供「配置」按钮，打开 MaLiLib 配置界面。
 * 通过 fabric.mod.json 的 modmenu 入口点加载；未安装 ModMenu 时不会加载此类。
 */
public class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return (Screen parent) -> {
            MalilibIntegration.openConfigGui(parent);
            return null;
        };
    }
}
