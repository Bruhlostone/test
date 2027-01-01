package net.habb.alienevo.client.mixin;

import net.habb.alienevo.client.anim.PlayerAnimations;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the animations after the game has posed a player or armour model. */
@Mixin(value = HumanoidModel.class, priority = 1500)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void alienevo$animate(HumanoidRenderState state, CallbackInfo ci) {
        PlayerAnimations.pose((HumanoidModel<?>) (Object) this, state);
    }
}
