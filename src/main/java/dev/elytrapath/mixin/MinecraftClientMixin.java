package dev.elytrapath.mixin;

import dev.elytrapath.Autopilot;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在每个客户端 tick 末尾推进自动驾驶状态机（替代 Fabric API 的 ClientTickEvents）。 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void autopilotTick(CallbackInfo ci) {
        MinecraftClient self = (MinecraftClient) (Object) this;
        Autopilot.INSTANCE.tick(self);
    }
}
