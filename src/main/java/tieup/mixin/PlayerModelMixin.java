package tieup.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tieup.TieUp;

@Mixin(PlayerModel.class)
public class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void tieup$pose(AvatarRenderState state, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(state.id) instanceof LivingEntity entity)) return;
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || !speed.hasModifier(TieUp.ID)) return;

        PlayerModel model = (PlayerModel) (Object) this;
        // Face down, looking at the floor
        model.head.xRot = 0.0f;
        model.head.yRot = 0.0f;
        // Arms back, hands meeting behind the body
        model.rightArm.xRot = 0.6f;
        model.rightArm.yRot = 0.0f;
        model.rightArm.zRot = -0.35f;
        model.leftArm.xRot = 0.6f;
        model.leftArm.yRot = 0.0f;
        model.leftArm.zRot = 0.35f;
        if (TieUp.has(entity, TieUp.HANG)) {
            // Arms straight up
            model.rightArm.xRot = model.leftArm.xRot = (float) Math.PI;
            model.rightArm.zRot = model.leftArm.zRot = 0.0f;
        }
        // Legs straight and together
        model.rightLeg.xRot = model.rightLeg.yRot = model.rightLeg.zRot = 0.0f;
        model.leftLeg.xRot = model.leftLeg.yRot = model.leftLeg.zRot = 0.0f;
    }
}
