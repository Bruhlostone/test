package net.habb.alienevo.ability.impl;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.entity.ShardProjectile;
import net.habb.alienevo.registry.ContentRegistry;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.habb.alienevo.util.Targets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/** projectile.js, rolling_mechanics.js and motion_to_entity.js. */
public final class BallAndProjectileAbilities {

    private BallAndProjectileAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("custom_projectile", Behaviour.whileEnabled(BallAndProjectileAbilities::shoot));
        out.accept("roll_damage", Behaviour.whileEnabled(BallAndProjectileAbilities::rollDamage));
        out.accept("entity_vacuum", new Vacuum());
        out.accept("motion_to_entity", new Homing());
    }

    // ---- projectiles -----------------------------------------------------

    private static void shoot(LivingEntity entity, Params params) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        JsonObject data = params.json().has("entity_data") && params.json().get("entity_data").isJsonObject()
                ? params.json().getAsJsonObject("entity_data") : new JsonObject();
        Params settings = new Params(data);
        double speed = params.getFloat("speed", 5);
        double yawNoise = params.getFloat("yaw_inaccuracy", 0);
        double pitchNoise = params.getFloat("pitch_inaccuracy", 0);
        for (int i = 0; i < params.getInt("count", 1); i++) {
            double yaw = -Math.toRadians(entity.getYRot() + params.getFloat("yaw_offset", 0)
                    + Game.random() * 2 * yawNoise - yawNoise);
            double pitch = -Math.toRadians(entity.getXRot() + params.getFloat("pitch_offset", 0)
                    + Game.random() * 2 * pitchNoise - pitchNoise);
            if (params.json().has("yaw_override") && !params.json().get("yaw_override").isJsonNull()) {
                yaw = Math.toRadians(params.getFloat("yaw_override", 0));
            }
            if (params.json().has("pitch_override") && !params.json().get("pitch_override").isJsonNull()) {
                pitch = Math.toRadians(params.getFloat("pitch_override", 0));
            }
            ShardProjectile shard = new ShardProjectile(ContentRegistry.SHARD.get(), level);
            shard.configure(settings.getFloat("Damage", 1), settings.getDouble("Gravity", 0),
                    settings.getInt("Lifetime", 100), settings.getBool("DieOnEntityHit", true),
                    settings.getBool("DieOnBlockHit", true), settings.getString("CommandOnEntityHit", ""),
                    settings.getString("CommandOnBlockHit", ""));
            shard.setLook(isQuill(data) ? "minecraft:pointed_dripstone" : "minecraft:amethyst_shard");
            shard.setOwner(entity);
            shard.setPos(entity.getX() + Math.cos(pitch) * Math.sin(yaw),
                    entity.getEyeY() + Math.sin(pitch),
                    entity.getZ() + Math.cos(pitch) * Math.cos(yaw));
            Vec3 direction = params.getBool("align_velocity_with_calculated_rotation", false)
                    ? Vec3.directionFromRotation((float) Math.toDegrees(-pitch), (float) Math.toDegrees(-yaw))
                    : entity.getLookAngle();
            shard.setDeltaMovement(direction.scale(speed).add(entity.getDeltaMovement()));
            level.addFreshEntity(shard);
        }
    }

    private static boolean isQuill(JsonObject data) {
        JsonElement appearances = data.get("Appearances");
        return appearances != null && appearances.toString().contains("quill");
    }

    // ---- rolling ---------------------------------------------------------

    private static void rollDamage(LivingEntity entity, Params params) {
        if (!(entity instanceof Player player) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        String objective = params.getString("score_value", "AlienEvo.Roll");
        if (level.getScoreboard().getObjective(objective) == null) {
            return;
        }
        int score = Math.max(Game.score(entity, objective), params.getInt("minimum_score", 30));
        float charge = score / params.getFloat("division_amount", 2);
        float damage = params.getFloat("base_damage", 2) * (charge / 10);
        double size = params.getFloat("radius", 10) * 2.0;
        float fire = params.getFloat("fire_seconds", 2);
        float knockback = params.getFloat("knockback", 1);
        String excluded = params.getString("tag_ex", "exclusion_tag");
        for (Entity target : Targets.around(entity, size, size, size)) {
            if (!Targets.isHittable(target, excluded)) {
                continue;
            }
            target.hurtServer(level, level.damageSources().playerAttack(player), damage);
            if (fire > 0) {
                target.igniteForSeconds(fire);
            }
            if (params.getBool("apply_effect", true) && target instanceof LivingEntity living) {
                int duration = params.getInt("effect_duration", 100);
                BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(params.getString("effect_id", "minecraft:slowness")))
                        .ifPresent(effect -> living.addEffect(new MobEffectInstance(effect,
                                duration == 0 ? 40 : duration, params.getInt("effect_amplifier", 0), false, false)));
            }
            if (knockback > 0) {
                double dx = target.getX() - entity.getX();
                double dz = target.getZ() - entity.getZ();
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 0) {
                    double scale = knockback / distance;
                    target.setDeltaMovement(target.getDeltaMovement().add(dx * scale, 0.4 * knockback, dz * scale));
                }
            }
        }
    }

    // ---- carrying ----------------------------------------------------------

    /**
     * Cannonbolt scoops nearby creatures into the ball. The original kept one list for the whole server, so a
     * second user released nobody; here each user has their own.
     */
    private static final class Vacuum implements Behaviour {
        private static final class Held {
            private final LivingEntity entity;
            private int ticks;

            private Held(LivingEntity entity) {
                this.entity = entity;
            }
        }

        private final Map<UUID, List<Held>> carried = new HashMap<>();

        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            if (!(entity instanceof Player)) {
                return;
            }
            double radius = params.getFloat("search_radius", 5);
            double maxHearts = params.getFloat("max_hearts", 20);
            double hearts = 0;
            List<Held> held = new ArrayList<>();
            for (LivingEntity nearby : entity.level().getEntitiesOfClass(LivingEntity.class,
                    entity.getBoundingBox().inflate(radius), other -> other != entity && other.isAlive())) {
                double own = nearby.getMaxHealth() / 2.0;
                if (entity.distanceTo(nearby) > radius || hearts + own > maxHearts) {
                    continue;
                }
                hearts += own;
                carry(nearby, true);
                held.add(new Held(nearby));
            }
            this.carried.put(entity.getUUID(), held);
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            List<Held> held = this.carried.get(entity.getUUID());
            if (!enabled || held == null) {
                return;
            }
            for (Held captive : held) {
                if (!captive.entity.isAlive()) {
                    continue;
                }
                captive.entity.teleportTo(entity.getX(), entity.getY(), entity.getZ());
                int nausea = Math.min(3, (int) (++captive.ticks / 400.0 * 4));
                if (nausea > 0) {
                    BuiltInRegistries.MOB_EFFECT.get(Identifier.parse("minecraft:nausea")).ifPresent(effect ->
                            captive.entity.addEffect(new MobEffectInstance(effect, captive.ticks, nausea - 1)));
                }
            }
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            List<Held> held = this.carried.remove(entity.getUUID());
            if (held != null) {
                held.forEach(captive -> carry(captive.entity, false));
            }
        }

        private static void carry(LivingEntity target, boolean carried) {
            AttributeInstance size = target.getAttribute(Attributes.SCALE);
            if (size != null) {
                // Pehkui allowed a size of zero; the vanilla attribute bottoms out at 1/16.
                size.setBaseValue(carried ? 0.0625 : 1.0);
            }
            target.setInvulnerable(carried);
            if (target instanceof Mob mob) {
                mob.setNoAi(carried);
            }
            target.setSilent(carried);
            target.noPhysics = carried;
            if (carried) {
                target.addTag("AlienEvo.CarriedEntity");
                Pal.addPower(target, "alienevo:blind");
            } else {
                target.removeTag("AlienEvo.CarriedEntity");
                Pal.removePower(target, "alienevo:blind");
            }
        }
    }

    // ---- homing ------------------------------------------------------------

    private static final class Homing implements Behaviour {
        private static final String TAG = "alienevo_targeting";

        private static final class State {
            private final Map<Integer, Long> recent = new HashMap<>();
            private LivingEntity current;
            private long since;
        }

        private final Map<LivingEntity, State> states = new WeakHashMap<>();

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!(entity instanceof ServerPlayer player)) {
                return;
            }
            if (!enabled) {
                this.states.remove(entity);
                entity.removeTag(TAG);
                return;
            }
            State state = this.states.computeIfAbsent(entity, key -> new State());
            double strength = params.getFloat("motion_strength", 0.5F);
            double radius = params.getFloat("search_radius", 20);
            double switchDistance = params.getFloat("switch_distance", 2);
            int cooldown = params.getInt("cooldown_time", 60);
            boolean sight = params.getBool("require_line_of_sight", true);
            long now = player.level().getGameTime();
            state.recent.values().removeIf(time -> now - time > cooldown);

            boolean stuck = false;
            if (state.current != null && now - state.since > params.getInt("stuck_timeout", 40)
                    && player.distanceTo(state.current) > switchDistance * 2) {
                stuck = true;
                state.recent.put(state.current.getId(), now);
            }

            LivingEntity nearest = nearest(player, state, radius, sight);
            if (nearest != null && player.distanceTo(nearest) <= switchDistance) {
                state.recent.put(nearest.getId(), now);
                Game.sound(player, "minecraft:entity.player.attack.strong", 1.0F, 1.2F);
                nearest = nearest(player, state, radius, sight);
            }
            if (nearest == null) {
                entity.removeTag(TAG);
                return;
            }
            if (nearest != state.current || stuck) {
                state.current = nearest;
                state.since = now;
            }
            entity.addTag(TAG);

            Vec3 path = nearest.getEyePosition().subtract(player.getEyePosition());
            double length = path.length();
            if (params.getBool("face_target", true) && length > 0.1) {
                float yaw = (float) Math.toDegrees(Math.atan2(-path.x, path.z));
                float pitch = (float) Math.max(-90, Math.min(90,
                        Math.toDegrees(Math.atan2(-path.y, path.horizontalDistance()))));
                player.forceSetRotation(yaw, false, pitch, false);
                player.setYBodyRot(yaw);
            }
            if (length > 0) {
                // The script always forced a downward velocity of -1.
                player.setDeltaMovement(path.x / length * strength, -1, path.z / length * strength);
                Game.syncMotion(player);
            }
        }

        private static LivingEntity nearest(ServerPlayer player, State state, double radius, boolean sight) {
            LivingEntity best = null;
            double bestDistance = radius + 1;
            for (LivingEntity other : player.level().getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(radius),
                    other -> other != player && other.isAlive() && other.getHealth() > 0)) {
                if (other instanceof ArmorStand || state.recent.containsKey(other.getId())) {
                    continue;
                }
                double distance = player.distanceTo(other);
                if (distance >= bestDistance || (sight && blocked(player, other))) {
                    continue;
                }
                bestDistance = distance;
                best = other;
            }
            return best;
        }

        private static boolean blocked(ServerPlayer from, Entity to) {
            return from.level().clip(new ClipContext(from.getEyePosition(), to.getEyePosition(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from)).getType() != HitResult.Type.MISS;
        }
    }
}
