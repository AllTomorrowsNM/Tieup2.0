package tieup;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

public class TieUpClient implements ClientModInitializer {
    @Override
    @SuppressWarnings("unchecked")
    public void onInitializeClient() {
        // Black screen behind the HUD, so messages stay readable
        HudElementRegistry.addFirst(TieUp.BLINDFOLD, (graphics, delta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null && TieUp.has(client.player, TieUp.BLINDFOLD)) {
                graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && TieUp.has(client.player, TieUp.ID)
                    && !TieUp.has(client.player, TieUp.HANG)) {
                client.player.setXRot(90.0f); // look at the floor
            }
        });

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?>) {
                helper.register(new TieLayer((RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) renderer));
            }
        });
    }
}
