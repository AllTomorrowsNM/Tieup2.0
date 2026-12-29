package tieup;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

/** Draws the blindfold, tape and ropes as textured boxes on the player. */
public class TieLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier BLACK = wool("black_wool");
    private static final Identifier GREY = wool("light_gray_wool");
    private static final Identifier BROWN = wool("brown_wool");

    public TieLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    private static Identifier wool(String name) {
        return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        Minecraft client = Minecraft.getInstance();
        if (state.isInvisible || client.level == null
                || !(client.level.getEntity(state.id) instanceof LivingEntity entity)) return;
        PlayerModel m = getParentModel();

        if (TieUp.has(entity, TieUp.BLINDFOLD)) {
            box(pose, nodes, m.head, BLACK, light, -4.6f, -5.2f, -4.6f, 4.6f, -2.8f, 4.6f);
        }
        if (TieUp.has(entity, TieUp.TAPE)) {
            box(pose, nodes, m.head, GREY, light, -2.8f, -2.3f, -4.7f, 2.8f, -0.5f, -4.4f);
        }
        if (TieUp.has(entity, TieUp.HANG)) {
            hangingRope(pose, nodes, m, light);
        }
        if (TieUp.has(entity, TieUp.ID)) {
            box(pose, nodes, m.rightArm, BROWN, light, -3.4f, 7.0f, -2.4f, 1.4f, 8.6f, 2.4f);
            box(pose, nodes, m.leftArm, BROWN, light, -1.4f, 7.0f, -2.4f, 3.4f, 8.6f, 2.4f);
            box(pose, nodes, m.rightLeg, BROWN, light, -2.4f, 9.0f, -2.4f, 2.4f, 10.6f, 2.4f);
            box(pose, nodes, m.leftLeg, BROWN, light, -2.4f, 9.0f, -2.4f, 2.4f, 10.6f, 2.4f);
        }
    }

    private void hangingRope(PoseStack pose, SubmitNodeCollector nodes, PlayerModel m, int light) {
        ModelPart root = m.root();
        box(pose, nodes, root, BROWN, light, -6.4f, -12f, -0.4f, -5.6f, -7f, 0.4f); // from right wrist
        box(pose, nodes, root, BROWN, light, 5.6f, -12f, -0.4f, 6.4f, -7f, 0.4f);   // from left wrist
        box(pose, nodes, root, BROWN, light, -6.4f, -12.8f, -0.4f, 6.4f, -12f, 0.4f);
        box(pose, nodes, root, BROWN, light, -0.5f, -20.5f, -0.5f, 0.5f, -12.8f, 0.5f); // up to chain
    }

    private void box(PoseStack pose, SubmitNodeCollector nodes, ModelPart part, Identifier texture, int light,
                     float x1, float y1, float z1, float x2, float y2, float z2) {
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        nodes.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(texture), (p, buffer) -> {
            face(p, buffer, light, 0, 0, -1, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1);
            face(p, buffer, light, 0, 0, 1, x2, y1, z2, x1, y1, z2, x1, y2, z2, x2, y2, z2);
            face(p, buffer, light, -1, 0, 0, x1, y1, z2, x1, y1, z1, x1, y2, z1, x1, y2, z2);
            face(p, buffer, light, 1, 0, 0, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1);
            face(p, buffer, light, 0, -1, 0, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1);
            face(p, buffer, light, 0, 1, 0, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2);
        });
        pose.popPose();
    }

    private static void face(PoseStack.Pose pose, VertexConsumer buffer, int light,
                             float nx, float ny, float nz, float... v) {
        float[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
        for (int i = 0; i < 4; i++) {
            buffer.addVertex(pose, v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
                    .setColor(255, 255, 255, 255)
                    .setUv(uv[i * 2], uv[i * 2 + 1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
