package tieup.mixin;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tieup.TieUp;

@Mixin(Player.class)
public class PlayerMixin {
    // Keep tied players lying flat
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void tieup$lieDown(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (TieUp.has(player, TieUp.ID) && !TieUp.has(player, TieUp.HANG)) {
            player.setPose(Pose.SWIMMING);
            ci.cancel();
        }
    }
}
