package dev.elytrapath;

import dev.elytrapath.config.ConfigStore;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 鞘翅寻路模组入口（1.21.1 / 无 Fabric API 依赖版）。
 *
 * 所有事件通过 mixin 挂钩，配置界面用原版 Screen，配置持久化用 Gson，
 * 因此本模组仅依赖 Fabric Loader，可在信雅互联（Sinytra Connector）下加载。
 */
public final class ElytraPathMod implements ClientModInitializer {
    public static final String MOD_ID = "elytra-pathfinder";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        ConfigStore.load();
        LOGGER.info("鞘翅寻路已初始化（1.21.1 / 无外部依赖版）。命令: /elytrapath help");
    }
}
