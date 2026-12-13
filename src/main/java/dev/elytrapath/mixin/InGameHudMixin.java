package dev.elytrapath.mixin;

import dev.elytrapath.Autopilot;
import dev.elytrapath.FlightSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 渲染自动驾驶状态 HUD（替代 Fabric API 的 HudRenderCallback）。 */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

    @Inject(method = "render", at = @At("TAIL"))
    private void renderAutopilotHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        FlightSettings s = FlightSettings.INSTANCE;
        if (!s.showHud) {
            return;
        }
        Autopilot a = Autopilot.INSTANCE;
        if (!a.isActive()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.textRenderer == null) {
            return;
        }

        int x = 6;
        int y = 6;
        int color = 0xFFFFFF;
        draw(context, client, "§6[鞘翅寻路] " + a.getStatus(), x, y, color);
        y += 10;
        var target = a.getTarget();
        draw(context, client, "§7目标: §f" + (target == null ? "无" : target.getX() + ", " + target.getY() + ", " + target.getZ()), x, y, color);
        y += 10;
        if (s.detailedHud) {
            draw(context, client, String.format("§7速度: §f%d 格/秒   §7火箭: §f%d   §7耐久: §f%d",
                    (int) a.getSpeed(), a.getRocketCount(), a.getElytraDurability()), x, y, color);
        }
    }

    private static void draw(DrawContext ctx, MinecraftClient client, String text, int x, int y, int color) {
        ctx.drawTextWithShadow(client.textRenderer, Text.literal(text), x, y, color);
    }
}
