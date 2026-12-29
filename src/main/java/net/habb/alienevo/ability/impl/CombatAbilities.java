package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Targets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/** aoe_damage.js, directional_damage.js, infinity.js, entity_damage.js, behind.js and the astro punches. */
public final class CombatAbilities {

    private CombatAbilities() {
    }

    /** {@code outAfomni} receives the types the original registered under {@code afomni:}. */
    public static void register(BiConsumer<String, Behaviour> out, BiConsumer<String, Behaviour> outAfomni) {
        outAfomni.accept("aoe_damage", Behaviour.whileEnabled(CombatAbilities::areaDamage));
        out.accept("sonic_clap", Behaviour.whileEnabled(CombatAbilities::sonicClap));
        out.accept("infinity", Behaviour.whileEnabled(CombatAbilities::infinity));
        out.accept("entity_damage", Behaviour.whileEnabled(CombatAbilities::entityDamage));
        out.accept("astro_laser_damage", Behaviour.whileEnabled(CombatAbilities::astroLaser));
        out.accept("astro_punch_damage", Behaviour.whileEnabled(CombatAbilities::astroPunch));
        out.accept("astro_punch_air_damage", Behaviour.whileEnabled(CombatAbilities::astroAirPunch));
        out.accept("back_attack_reduction", new BackAttackReduction());
    }

    private static void areaDamage(LivingEntity entity, Params params) {
        double size = params.getFloat("radius", 10) * 2.0;
        float damage = params.getFloat("damage", 3);
        float fire = params.getFloat("fire_seconds", 0);
        String type = params.getString("damage_type", "minecraft:player_attack");
        String excluded = params.getString("tag_ex", "exclusion_tag");
        for (Entity target : Targets.around(entity, size, size, size)) {
            if (Targets.isHittable(target, excluded)) {
                Targets.damage(entity, target, damage, type);
                ignite(target, fire);
            }
        }
    }

    private static void sonicClap(LivingEntity entity, Params params) {
        // The original also ran "/fill ... air destroy <plant>", which is a syntax error in 1.20.1 and did
        // nothing, so no plants are broken here either.
        double size = params.getFloat("radius", 10) * 2.0;
        float damage = params.getFloat("damage", 3);
        float fire = params.getFloat("fire_seconds", 0);
        float knockback = params.getFloat("knockback", 0);
        String type = params.getString("damage_type", "minecraft:player_attack");
        String excluded = params.getString("tag_ex", "exclusion_tag");
        for (Entity target : Targets.around(entity, size, size, size)) {
            if (!Targets.isHittable(target, excluded)
                    || Targets.typeId(target).equals("palladium:custom_projectile")) {
                continue;
            }
            Targets.damage(entity, target, damage, type);
            ignite(target, fire);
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

    private static void infinity(LivingEntity entity, Params params) {
        double size = params.getInt("radius", 10) * 2.0;
        double speed = params.getFloat("speed_multiplier", 0.05F);
        int fire = params.getInt("fire_seconds", 0);
        String excluded = params.getString("tag_ex", "exclusion_tag");
        List<Entity> targets = Targets.around(entity, size, size, size);
        // The original nested the same search inside itself, so each push is applied once per entity in range.
        int repeats = targets.size();
        for (Entity target : targets) {
            if (!Targets.isHittable(target, excluded)) {
                continue;
            }
            Vec3 away = target.position().subtract(entity.position());
            double distance = away.length();
            if (distance > 0) {
                target.setDeltaMovement(target.getDeltaMovement().add(away.scale(speed * repeats / distance)));
                if (fire > 0) {
                    ignite(target, fire);
                }
                if (target instanceof Player) {
                    Game.syncMotion(target);
                }
            }
        }
    }

    private static void entityDamage(LivingEntity entity, Params params) {
        Entity target = Targets.lookedAt(entity, params.getFloat("range", 0));
        if (target == null || target.entityTags().contains(params.getString("excluded_tag", "damage_excluded_tag"))) {
            return;
        }
        String id = target.getStringUUID();
        String command = params.getString("command_as_entity", "null");
        if (!command.equals("null")) {
            Game.commandAs(entity, "execute as " + id + " at " + id + " run " + command);
        }
        float damage = params.getFloat("damage", 0);
        String type = params.getString("damage_type", "minecraft:player_attack");
        String at = params.getString("at", "null");
        Game.commandAs(entity, "damage " + id + " " + damage + " " + type
                + (at.equals("null")
                ? " by " + params.getString("by", "@s") + " from " + params.getString("from", "@s")
                : " at " + at));
        ignite(target, params.getFloat("fire_seconds", 0));

        String effect = params.getString("effect", "null");
        if (!effect.equals("null") && target instanceof LivingEntity living) {
            boolean hidden = params.getBool("hide_particles", false);
            BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(effect)).ifPresent(holder -> living.addEffect(
                    new MobEffectInstance(holder, params.getInt("potion_seconds", 0),
                            params.getInt("potion_amplifier", 0), hidden, !hidden)));
        }
    }

    private static void astroLaser(LivingEntity entity, Params params) {
        double width = params.getFloat("radius", 10) * 2.0;
        double height = params.getFloat("height", 10) * 2.0;
        float damage = params.getFloat("damage", 3);
        String type = params.getString("damage_type", "minecraft:player_attack");
        String excluded = params.getString("tag_ex", "exclusion_tag");
        for (Entity target : Targets.around(entity, width, height, width)) {
            if (target.getY() < entity.getY() && Targets.isHittable(target, excluded)) {
                Targets.damage(entity, target, damage, type);
            }
        }
    }

    private static void astroPunch(LivingEntity entity, Params params) {
        swapPunchHand(entity);
        entity.addTag("astroLaserJumpDisabled");
        punch(entity, params);
    }

    private static void astroAirPunch(LivingEntity entity, Params params) {
        entity.addTag("astroLaserJumpDisabled");
        entity.addTag("astroAirPunchDisabled");
        entity.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 7, 0, true, false));
        entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 7, 0, true, false));
        punch(entity, params);
    }

    static void swapPunchHand(LivingEntity entity) {
        if (entity.entityTags().contains("astroPunchLeft")) {
            entity.removeTag("astroPunchLeft");
            entity.addTag("astroPunchRight");
        } else {
            entity.removeTag("astroPunchRight");
            entity.addTag("astroPunchLeft");
        }
    }

    private static void punch(LivingEntity entity, Params params) {
        double size = params.getFloat("radius", 10) * 2.0;
        float damage = params.getFloat("damage", 3);
        String type = params.getString("damage_type", "minecraft:player_attack");
        String excluded = params.getString("tag_ex", "exclusion_tag");
        for (Entity target : Targets.around(entity, size, size, size)) {
            if (Targets.isHittable(target, excluded)) {
                Targets.damage(entity, target, damage, type);
            }
        }
    }

    private static void ignite(Entity target, float seconds) {
        if (seconds > 0) {
            target.igniteForSeconds(seconds);
        }
    }

    /**
     * Heals back part of the damage taken from behind. The original kept one health reading shared by every
     * entity using the ability; this keeps one per entity.
     */
    private static final class BackAttackReduction implements Behaviour {
        private final Map<LivingEntity, State> states = new WeakHashMap<>();

        private static final class State {
            private float lastHealth = -1;
            private boolean dead;
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            State state = this.states.computeIfAbsent(entity, key -> new State());
            float health = entity.getHealth();
            if (health <= 0) {
                if (!state.dead) {
                    state.lastHealth = -1;
                    state.dead = true;
                }
                return;
            }
            if (state.dead) {
                state.lastHealth = health;
                state.dead = false;
                return;
            }
            if (state.lastHealth == -1) {
                state.lastHealth = health;
                return;
            }
            if (health < state.lastHealth) {
                float taken = state.lastHealth - health;
                LivingEntity attacker = entity.getLastHurtByMob();
                if (attacker != null && isBehind(entity, attacker)) {
                    float reduced = taken * (1 - params.getFloat("damage_reduction", 1));
                    entity.setHealth(health + (taken - reduced));
                }
            }
            state.lastHealth = entity.getHealth();
        }

        /** Same compass-quadrant test as the script, including its use of the unwrapped yaw. */
        private static boolean isBehind(Entity target, Entity attacker) {
            float yaw = target.getYRot();
            if (yaw >= -45 && yaw < 45) {
                return attacker.getZ() < target.getZ();
            }
            if (yaw >= 45 && yaw < 135) {
                return attacker.getX() > target.getX();
            }
            if (yaw >= 135 || yaw < -135) {
                return attacker.getZ() > target.getZ();
            }
            return attacker.getX() < target.getX();
        }
    }
}
