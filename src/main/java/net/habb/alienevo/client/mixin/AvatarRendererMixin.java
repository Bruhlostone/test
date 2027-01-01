package net.habb.alienevo.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.habb.alienevo.client.anim.PlayerAnimations;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The whole-body transform, and animated arms in first person. The priority puts this ahead of Palladium. */
@Mixin(value = AvatarRenderer.class, priority = 500)
public abstract class AvatarRendererMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("RETURN"))
    private void alienevo$body(AvatarRenderState state, PoseStack poseStack, float bodyRot, float scale, CallbackInfo ci) {
        PlayerModel model = (PlayerModel) ((AvatarRenderer<?>) (Object) this).getModel();
        PlayerAnimations.body(poseStack, model, state);
    }

    @Inject(method = "renderHand", at = @At("HEAD"))
    private void alienevo$arm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin,
                              ModelPart arm, boolean sleeve, CallbackInfo ci) {
        PlayerModel model = (PlayerModel) ((AvatarRenderer<?>) (Object) this).getModel();
        PlayerAnimations.firstPersonArm(poseStack, model, arm == model.rightArm);
    }
}
