package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

/** The abilities the original wrote in Java: Chromastone's charge, the Pyronite beam and Cannonbolt's roll. */
public final class AlienAbilities {
    /** Set by the client entry point; keeps client-only classes out of the dedicated server. */
    public static BiConsumer<LivingEntity, Boolean> rollSound = (entity, rolling) -> {
    };

    private AlienAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("chromastone_tick", Behaviour.whileEnabled((entity, params) -> chargeChromastone(entity)));
        out.accept("fire_beam", Behaviour.whileEnabled(AlienAbilities::fireBeam));
        out.accept("roll_leap", Behaviour.whileEnabled(AlienAbilities::rollLeap));
        out.accept("roll_sound", new Behaviour() {
            @Override
            public void clientTick(LivingEntity entity, Params params, boolean enabled) {
                rollSound.accept(entity, enabled);
            }

            @Override
            public void clientLastTick(LivingEntity entity) {
                rollSound.accept(entity, false);
            }
        });
    }

    private static void chargeChromastone(LivingEntity entity) {
        if (!(entity instanceof Player)) {
            return;
        }
        int energy = Data.propInt(entity, "chromastone_energy");
        int max = Data.propInt(entity, "chromastone_energy_max");
        if (entity.level().isBrightOutside() && energy < max) {
            Data.setProp(entity, "chromastone_energy", energy + 10);
        } else if (energy < 0) {
            Data.setProp(entity, "chromastone_energy", 0);
        } else if (energy > max) {
            Data.setProp(entity, "chromastone_energy", max);
        }
    }

    private static void fireBeam(LivingEntity entity, Params params) {
        if (!(entity.level() instanceof ServerLevel level)
                || !(BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.parse("alienevo:pyronite_fire"))
                instanceof SimpleParticleType flame)) {
            return;
        }
        Vec3 look = entity.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        boolean mainHand = entity.getUsedItemHand() == InteractionHand.MAIN_HAND;
        boolean leftHanded = entity instanceof Player player && player.getMainArm() == HumanoidArm.LEFT;
        double side = mainHand == leftHanded ? -0.4 : 0.4;
        Vec3 hand = entity.getEyePosition().add(right.scale(side)).add(look.scale(0.9)).add(0, -0.23, 0);

        int count = params.getInt("particle_density", 3) * 45;
        for (int i = 0; i < count; i++) {
            double x = hand.x + spread(0.25);
            double y = hand.y + spread(0.25);
            double z = hand.z + spread(0.25);
            Vec3 velocity = look.scale(1.3).add(spread(0.15), spread(0.15), spread(0.15));
            // A count of zero sends the offsets as the particle's velocity.
            level.sendParticles(flame, x, y, z, 0, velocity.x, velocity.y, velocity.z, 1.0);
        }
    }

    private static double spread(double amount) {
        return (Game.random() - 0.5) * 2 * amount;
    }

    private static void rollLeap(LivingEntity entity, Params params) {
        if (!(entity instanceof ServerPlayer player) || !player.getLastClientInput().jump()) {
            return;
        }
        if (entity.level().getScoreboard().getObjective("AlienEvo.Roll") == null) {
            return;
        }
        float motion = Game.score(entity, "AlienEvo.Roll") / params.getFloat("division_amount", 220);
        motion = Math.max(motion, params.getFloat("minimum_motion", 1.5F));
        entity.setDeltaMovement(entity.getLookAngle().scale(motion)
                .add(0, params.getFloat("y_motion_boost", 1.2F), 0));
        entity.addTag("AlienEvo.Bounce");
        Game.syncMotion(entity);
    }
}
