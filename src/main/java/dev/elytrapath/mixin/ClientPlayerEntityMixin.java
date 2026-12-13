package dev.elytrapath.mixin;

import dev.elytrapath.Autopilot;
import dev.elytrapath.FlightControl;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在玩家 tick 中接管朝向与前进输入，确保先于移动计算生效。 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void applyAutopilotRotation(CallbackInfo ci) {
        FlightControl control = Autopilot.INSTANCE.getControl();
        if (!control.active) {
            return;
        }
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        self.setYaw(control.yaw);
        self.setPitch(control.pitch);
    }

    /**
     * 1.21.1 中 Input.tick(Z,F) 在 tickMovement() 内调用，Input 直接持有按键布尔字段。
     * 在其之后覆盖，确保自动驾驶输入不会被键盘状态清掉。
     */
    @Inject(method = "tickMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/input/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void applyAutopilotInput(CallbackInfo ci) {
        FlightControl control = Autopilot.INSTANCE.getControl();
        if (!control.active || !control.forward) {
            return;
        }
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        self.input.pressingForward = true;
        self.input.jumping = control.jump;
    }
}
