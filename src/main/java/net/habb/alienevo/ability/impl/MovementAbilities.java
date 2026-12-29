package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.function.BiConsumer;

/** motion*.js, pyro_surf.js, the leap scripts, astrojump, bounce.js, glide.js and the wall scripts. */
public final class MovementAbilities {

    private MovementAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out, BiConsumer<String, Behaviour> outAfomni) {
        outAfomni.accept("vax_leap", leap(1.5));
        outAfomni.accept("chroma_leap", leap(4.0));

        out.accept("motion", Behaviour.whileEnabled((entity, params) ->
                launch(entity, entity.getLookAngle().scale(params.getFloat("motion", 1)))));
        out.accept("y_motion", Behaviour.whileEnabled((entity, params) ->
                launch(entity, withY(entity.getDeltaMovement(), params.getFloat("motion", 1)))));
        out.accept("motion_dash", Behaviour.whileEnabled((entity, params) ->
                launch(entity, withY(entity.getLookAngle().scale(params.getFloat("motion", 1)), -1))));
        out.accept("motion_water", Behaviour.whileEnabled((entity, params) ->
                launch(entity, withY(entity.getLookAngle().scale(params.getFloat("motion", 1)), 0))));
        out.accept("motion_roll", Behaviour.whileEnabled((entity, params) ->
                launch(entity, withY(entity.getLookAngle().scale(params.getFloat("motion", 1)), -2.8))));
        out.accept("pyro_surf", Behaviour.whileEnabled((entity, params) ->
                launch(entity, entity.getLookAngle().scale(1.2))));

        out.accept("astrojump", new AstroJump());
        out.accept("astro_chargepunch", new ChargePunch());
        out.accept("charge_leap", new ChargeLeap());
        out.accept("bounce", Behaviour.whileEnabledOrNot(MovementAbilities::bounce));
        out.accept("elytra_flight", Behaviour.whileEnabled(MovementAbilities::glide));
        out.accept("wall_climb", new WallClimb(1.0));
        // The small variant probes "0 blocks ahead" for the upper block, which can never hit. Kept as it was.
        out.accept("wall_climb_small", new WallClimb(0.0));
        out.accept("wall_run", new WallRun());
    }

    private static Vec3 withY(Vec3 motion, double y) {
        return new Vec3(motion.x, y, motion.z);
    }

    private static void launch(LivingEntity entity, Vec3 motion) {
        entity.setDeltaMovement(motion);
        if (entity instanceof Player) {
            Game.syncMotion(entity);
        }
    }

    private static Behaviour leap(double strength) {
        return new Behaviour() {
            @Override
            public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                launch(entity, entity.getLookAngle().scale(strength));
            }
        };
    }

    private static final class AstroJump implements Behaviour {
        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            entity.addTag("astroLaser");
            Data.putInt(entity, "astrojump_timer", 0);
            launch(entity, withY(entity.getDeltaMovement(), params.getFloat("boost_strength", 1)));
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            int timer = Data.getInt(entity, "astrojump_timer");
            Data.putInt(entity, "astrojump_timer", timer + 1);
            if (timer <= 15) {
                entity.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 3, 0, true, false));
                entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 3, 0, true, false));
            }
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            entity.removeTag("astroLaser");
            entity.addTag("astroLaserJumpDisabled");
        }
    }

    private static final class ChargePunch implements Behaviour {
        private static final String TIMER = "astroChargePunch_Timer";

        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            if (entity.entityTags().contains("astroPunchDisabled")) {
                return;
            }
            Data.putInt(entity, TIMER, 0);
            CombatAbilities.swapPunchHand(entity);
            entity.addTag("astroLaserJumpDisabled");
            entity.addTag("astroPunchStart");
            Scheduler.later(1, () -> {
                entity.removeTag("astroPunchStart");
                entity.addTag("astroPunchDisabled");
            });
            Scheduler.later(9, () -> entity.removeTag("astroPunchDisabled"));
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            int timer = Data.getInt(entity, TIMER);
            Data.putInt(entity, TIMER, timer + 1);
            if (timer >= 20) {
                entity.addEffect(new MobEffectInstance(MobEffects.SPEED, 3, 0, true, false));
            }
        }
    }

    private static final class ChargeLeap implements Behaviour {
        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (enabled && entity instanceof Player) {
                String objective = params.getString("score_value", "Motion.Score");
                if (Game.score(entity, objective) < 100) {
                    Game.addScore(entity, objective, 6);
                }
            }
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)) {
                return;
            }
            String objective = params.getString("score_value", "Motion.Score");
            int score = Math.max(35, Game.score(entity, objective));
            double strength = score / params.getFloat("division_amount", 1);
            launch(entity, entity.getLookAngle().scale(strength));
            entity.addTag("AlienEvo.Leap");
            if (score >= 60) {
                level.sendParticles(ParticleTypes.EXPLOSION, true, false,
                        entity.getX(), entity.getY() + 0.2, entity.getZ(), 5, 0.5, 0.6, 0.5, 0.6);
                Game.sound(entity, "minecraft:entity.generic.explode", 1.0F, 1.5F);
                entity.addTag("AlienEvo.ScreenShake");
            }
            Game.setScore(entity, objective, 0);
        }
    }

    // ---- bounce ----------------------------------------------------------

    private static final String BOUNCE = "bounce";

    private static void bounce(LivingEntity entity, Params params, boolean enabled) {
        if (!enabled) {
            return;
        }
        if (!(entity instanceof Player) || !entity.entityTags().contains("AlienEvo.Bounce")) {
            Data.remove(entity, BOUNCE);
            return;
        }
        float power = params.getFloat("bounce_power", 0.8F);
        float minFall = params.getFloat("min_fall_distance", 2);
        int maxBounces = params.getInt("max_bounces", 5);
        float energyLoss = params.getFloat("energy_loss", 0.9F);
        float forwardBoost = params.getFloat("forward_boost", 0.3F);
        boolean keepMomentum = params.getBool("maintain_momentum", true);

        CompoundTag root = Data.tag(entity);
        if (!root.contains(BOUNCE)) {
            CompoundTag fresh = new CompoundTag();
            fresh.putDouble("lastY", entity.getY());
            root.put(BOUNCE, fresh);
        }
        CompoundTag data = root.getCompoundOrEmpty(BOUNCE);

        int delay = data.getIntOr("delay", 0);
        if (delay > 0) {
            data.putInt("delay", --delay);
            if (delay == 0 && data.contains("px")) {
                launch(entity, new Vec3(data.getDoubleOr("px", 0), data.getDoubleOr("py", 0), data.getDoubleOr("pz", 0)));
                clearPending(data);
            }
        }

        Vec3 motion = entity.getDeltaMovement();
        double y = entity.getY();
        if (!entity.onGround() && motion.y < 0) {
            double fell = data.getDoubleOr("lastY", y) - y;
            if (fell > 0) {
                data.putDouble("fall", data.getDoubleOr("fall", 0) + fell);
            }
        }

        if (entity.onGround() && data.getBooleanOr("falling", false)) {
            if (entity.isCrouching()) {
                stopBouncing(entity, data);
                return;
            }
            double fall = data.getDoubleOr("fall", 0);
            int count = data.getIntOr("count", 0);
            if (fall >= minFall && count < maxBounces) {
                double multiplier = Math.pow(energyLoss, count);
                double up = Math.sqrt(fall * 0.1) * power * multiplier;
                if (up > 0.1) {
                    double x = motion.x;
                    double z = motion.z;
                    double yaw = (entity.getYRot() + 90) * (Math.PI / 180);
                    if (keepMomentum) {
                        x *= multiplier;
                        z *= multiplier;
                    }
                    double boost = forwardBoost * up * 0.5;
                    data.putDouble("px", x + Math.cos(yaw) * boost);
                    data.putDouble("py", up);
                    data.putDouble("pz", z + Math.sin(yaw) * boost);
                    data.putInt("delay", Math.max(1, 2 - count));
                    entity.resetFallDistance();
                    data.putDouble("fall", 0);
                    data.putInt("count", count + 1);
                } else {
                    stopBouncing(entity, data);
                }
            } else {
                stopBouncing(entity, data);
            }
        }

        if (entity.onGround() && motion.y <= 0 && motion.y > -0.1) {
            int grounded = data.getIntOr("ground", 0) + 1;
            data.putInt("ground", grounded);
            if (grounded > 10) {
                stopBouncing(entity, data);
                data.putInt("ground", 0);
            }
        } else {
            data.putInt("ground", 0);
        }

        boolean wasFalling = data.getBooleanOr("falling", false);
        boolean falling = !entity.onGround() && motion.y < 0;
        data.putBoolean("falling", falling);
        if (!wasFalling && falling) {
            data.putDouble("fall", 0);
        }
        data.putDouble("lastY", y);
    }

    private static void clearPending(CompoundTag data) {
        data.remove("px");
        data.remove("py");
        data.remove("pz");
    }

    private static void stopBouncing(LivingEntity entity, CompoundTag data) {
        entity.removeTag("AlienEvo.Bounce");
        data.putInt("count", 0);
        data.putDouble("fall", 0);
        data.remove("falling");
        data.remove("ground");
        data.remove("delay");
        clearPending(data);
    }

    // ---- glide -----------------------------------------------------------

    private static void glide(LivingEntity entity, Params params) {
        if (entity.onGround()) {
            return;
        }
        boolean elytra = params.getBool("elytra_glide", true);
        double speed = params.getFloat("glide_speed", 0.99F);
        double drop = params.getFloat("drop_speed", 0.98F);
        double gravity = params.getFloat("gravity", 0.08F);
        Vec3 look = entity.getLookAngle();
        Vec3 motion = entity.getDeltaMovement();
        double previousPitch = Data.getFloat(entity, "prevPitch");

        if (elytra) {
            double pitch = entity.getXRot() * Math.PI / 180;
            double lookFlat = look.horizontalDistance();
            double moveFlat = motion.horizontalDistance();
            double lift = Math.cos(pitch);
            lift = lift * lift * Math.min(1, look.length() / 0.4);
            motion = motion.add(0, gravity * (-1 + lift * 0.75), 0);
            if (motion.y < 0 && lookFlat > 0) {
                double add = motion.y * -lift;
                motion = motion.add(look.x * add / lookFlat, add, look.z * add / lookFlat);
            }
            if (pitch < 0 && lookFlat > 0) {
                double add = moveFlat * -Math.sin(pitch) * 0.04;
                motion = motion.add(-look.x * add / lookFlat, add * 3.2, look.z * add / lookFlat);
            }
            if (lookFlat > 0) {
                motion = motion.add((look.x / lookFlat * moveFlat - motion.x) * 0.1, 0,
                        (look.z / lookFlat * moveFlat - motion.z) * 0.1);
            }
            motion = motion.multiply(speed, drop, speed);
            double flat = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
            boolean pullingUp = false;
            if (pitch < -0.3 && flat > 0.8) {
                pullingUp = true;
                if (previousPitch >= -0.3) {
                    motion = motion.add(0, flat * (-pitch / (Math.PI / 2)) * 0.3, 0);
                }
            }
            motion = motion.add(0, pullingUp ? -gravity * 0.1 : -gravity, 0);
            double minDrop = -gravity * 2;
            if (motion.y > minDrop && motion.y < 0.1 && !pullingUp) {
                motion = withY(motion, minDrop);
            }
        } else {
            Vec3 push = look.scale(speed);
            double vertical = motion.y - gravity;
            if (look.y < 0) {
                vertical += look.y * drop;
            }
            motion = new Vec3(motion.x + push.x, vertical, motion.z + push.z);
        }
        entity.resetFallDistance();
        Data.putFloat(entity, "prevPitch", (float) (entity.getXRot() * Math.PI / 180));
        launch(entity, motion);
    }

    // ---- walls -----------------------------------------------------------

    /** Is there a full block {@code distance} blocks ahead of the feet raised by {@code yOffset}? */
    private static boolean fullBlockAhead(LivingEntity entity, double distance, double yOffset) {
        Vec3 from = entity.position().add(0, yOffset, 0);
        Vec3i facing = entity.getDirection().getUnitVec3i();
        Vec3 to = from.add(facing.getX() * distance, facing.getY() * distance, facing.getZ() * distance);
        BlockHitResult hit = entity.level().clip(new ClipContext(from, to,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, entity));
        if (hit.getType() == HitResult.Type.MISS) {
            return false;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = entity.level().getBlockState(pos);
        return state.isCollisionShapeFullBlock(entity.level(), pos);
    }

    /** A missing value counts as "already attached", as it did in the script. */
    private static boolean attached(LivingEntity entity, String key) {
        return !Data.has(entity, key) || Data.getInt(entity, key) != 0;
    }

    private static final class WallClimb implements Behaviour {
        private final double upperProbe;

        private WallClimb(double upperProbe) {
            this.upperProbe = upperProbe;
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            String key = params.getString("data_name", "climb");
            double speed = params.getFloat("climb_speed", 0.1F);
            boolean climbing = attached(entity, key);
            boolean supported = climbing
                    ? fullBlockAhead(entity, 1, 0)
                    : fullBlockAhead(entity, 1, 0) && fullBlockAhead(entity, this.upperProbe, 1);
            if (!supported) {
                Data.putInt(entity, key, 0);
                return;
            }
            float pitch = entity.getXRot();
            Vec3 motion = Vec3.ZERO;
            Data.putInt(entity, key, 1);
            if (pitch <= -70 && pitch >= -90) {
                Data.putInt(entity, key, 4);
                motion = new Vec3(0, speed, 0);
            }
            if (pitch <= 90 && pitch >= 70) {
                Data.putInt(entity, key, 4);
                motion = new Vec3(0, -speed, 0);
            }
            launch(entity, motion);
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Data.putInt(entity, params.getString("data_name", "climb"), 0);
        }
    }

    private static final class WallRun implements Behaviour {
        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            String key = params.getString("data_name", "wall_run");
            double speed = params.getFloat("run_speed", 0.1F);
            boolean supported = attached(entity, key)
                    ? fullBlockAhead(entity, 1, 0)
                    : fullBlockAhead(entity, 1, 0) && fullBlockAhead(entity, 1, 1);
            if (!supported) {
                Data.putInt(entity, key, 0);
                return;
            }
            float pitch = entity.getXRot();
            Data.putInt(entity, key, 1);
            if (pitch <= -70 && pitch >= -90) {
                Data.putInt(entity, key, 2);
                entity.setDeltaMovement(0, speed, 0);
            } else if (pitch >= 70 && pitch <= 90) {
                Data.putInt(entity, key, 3);
                entity.setDeltaMovement(0, -speed, 0);
            }
            if (entity instanceof Player) {
                Game.syncMotion(entity);
            }
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Data.putInt(entity, params.getString("data_name", "wall_run"), 0);
        }
    }
}
