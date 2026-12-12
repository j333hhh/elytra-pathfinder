package dev.elytrapath.mixin;

import dev.elytrapath.Autopilot;
import dev.elytrapath.FlightControl;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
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

    /** Input.tick() 会把键盘状态写回 playerInput，因此要在它之后覆盖。 */
    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/input/Input;tick()V", shift = At.Shift.AFTER))
    private void applyAutopilotInput(CallbackInfo ci) {
        FlightControl control = Autopilot.INSTANCE.getControl();
        if (!control.active || !control.forward) {
            return;
        }
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        self.input.playerInput = new PlayerInput(control.forward, false, false, false,
                control.jump, false, control.sprint);
    }
}
