package dev.elytrapath.mixin;

import dev.elytrapath.commands.CommandHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 拦截客户端聊天输入中的 /elytrapath 命令（替代 Fabric API 的命令注册）。 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ChatInputMixin {

    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void onSendChatMessage(String message, CallbackInfo ci) {
        if (CommandHandler.handle(MinecraftClient.getInstance(), message)) {
            ci.cancel();
        }
    }

    @Inject(method = "sendChatCommand", at = @At("HEAD"), cancellable = true)
    private void onSendChatCommand(String command, CallbackInfo ci) {
        // 玩家直接输入 /xxx 时走这里；补上前导斜杠交给命令处理器识别
        if (CommandHandler.handle(MinecraftClient.getInstance(), "/" + command)) {
            ci.cancel();
        }
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void onSendCommand(String command, CallbackInfoReturnable<Boolean> cir) {
        String full = command.startsWith("/") ? command : "/" + command;
        if (CommandHandler.handle(MinecraftClient.getInstance(), full)) {
            cir.setReturnValue(true);
        }
    }
}
