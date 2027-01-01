package net.habb.alienevo.client.mixin;

import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.threetag.palladium.compat.geckolib.client.layer.GeoRenderLayer;
import net.threetag.palladium.compat.geckolib.client.layer.GeoRenderLayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fixes a first-person misalignment in Palladium 5.1: both arms write their pose to the same render state, and
 * the models are only drawn afterwards, so one arm's accessories were drawn without that arm's tilt.
 * This keeps both arms' poses in the state.
 */
@Mixin(value = GeoRenderLayerRenderer.class, remap = false)
public abstract class GeoArmPoseMixin {
    @Unique
    private static final Map<Object, Map<GeoRenderLayer.Bone, PartPose>> alienevo$poses = new WeakHashMap<>();

    @Inject(method = "performArmRenderPass", at = @At("HEAD"))
    private void alienevo$keepBothArms(HumanoidArm arm, HumanoidRenderState state, PoseStack poseStack,
                                       SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        Map<GeoRenderLayer.Bone, PartPose> current =
                ((GeoRenderState) (Object) state).getGeckolibData(GeoRenderLayerRenderer.LAYER_BASE_POSE);
        if (current == null) {
            return;
        }
        Map<GeoRenderLayer.Bone, PartPose> kept = alienevo$poses.computeIfAbsent(state, key -> new HashMap<>());
        kept.forEach(current::putIfAbsent);
        kept.putAll(current);
    }
}
