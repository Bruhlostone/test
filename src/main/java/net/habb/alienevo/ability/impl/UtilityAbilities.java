package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.function.BiConsumer;

/**
 * fire_immunity.js, freeze_immunity.js, invulnerable.js, explosion.js, hunger_fix.js, the screenshake ability,
 * stat_ability.js, block_wave.js, spawn_particles_block.js and particle_ring.
 */
public final class UtilityAbilities {

    private UtilityAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        // Declared by the original with no script body.
        out.accept("check_code", new Behaviour() {
        });
        out.accept("generate_random", new Behaviour() {
        });

        out.accept("fire_immunity", Behaviour.whileEnabled((entity, params) -> {
            if (entity instanceof Player && entity.level().getGameTime() % 5 == 0) {
                entity.clearFire();
            }
        }));
        out.accept("freeze_immunity", Behaviour.whileEnabled((entity, params) -> {
            if (entity instanceof Player) {
                entity.setTicksFrozen(0);
            }
        }));
        out.accept("invulnerable", new Behaviour() {
            @Override
            public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
                if (enabled) {
                    entity.setInvulnerable(true);
                }
            }

            @Override
            public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                entity.setInvulnerable(false);
            }
        });
        out.accept("explosion", Behaviour.whileEnabled(UtilityAbilities::explode));
        out.accept("slower_hunger", Behaviour.whileEnabled(UtilityAbilities::slowerHunger));
        out.accept("screenshake", Behaviour.whileEnabled(UtilityAbilities::screenShake));
        out.accept("stat_ability", new StatAbility());
        out.accept("block_wave", Behaviour.whileEnabled(UtilityAbilities::blockWave));
        out.accept("block_particle_feet", Behaviour.whileEnabled(UtilityAbilities::particleFeet));
        out.accept("particle_ring", Behaviour.whileEnabled(UtilityAbilities::particleRing));
    }

    private static int offset(int range) {
        return range <= 0 ? 0 : Game.randomInt(range * 2 + 1) - range;
    }

    private static void explode(LivingEntity entity, Params params) {
        BlockPos pos = entity.blockPosition().offset(offset(params.getInt("random_x_range", 5)),
                offset(params.getInt("random_y_range", 5)), offset(params.getInt("random_z_range", 5)));
        entity.level().explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                params.getFloat("strength", 1), params.getBool("causes_fire", false), Level.ExplosionInteraction.TNT);
    }

    /** FoodData no longer exposes exhaustion, so it is read and written through its own save format. */
    private static void slowerHunger(LivingEntity entity, Params params) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        player.getFoodData().addAdditionalSaveData(output);
        CompoundTag food = output.buildResult();
        float current = food.getFloatOr("foodExhaustionLevel", 0);
        float last = Data.getFloat(player, "lastExhaustionValue");
        if (current > last) {
            current = last + (current - last) * params.getFloat("reduction_factor", 0.1F);
            food.putFloat("foodExhaustionLevel", current);
            player.getFoodData().readAdditionalSaveData(
                    TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), food));
        }
        Data.putFloat(player, "lastExhaustionValue", current);
    }

    private static void screenShake(LivingEntity entity, Params params) {
        String tag = params.getString("tag_name", "shake");
        if (!(entity instanceof ServerPlayer player) || !player.entityTags().contains(tag)) {
            return;
        }
        long now = player.level().getGameTime();
        CompoundTag data = Data.tag(player);
        if (!data.contains("shakeStartTime")) {
            data.putLong("shakeStartTime", now);
        }
        int duration = params.getInt("duration", 20);
        int ease = params.getInt("ease_duration", 5);
        long elapsed = now - data.getLongOr("shakeStartTime", now);
        if (elapsed >= duration) {
            player.removeTag(tag);
            data.remove("shakeStartTime");
            return;
        }
        float multiplier = 1;
        long remaining = duration - elapsed;
        if (remaining <= ease) {
            float part = remaining / (float) ease;
            multiplier = part * part;
        }
        float vertical = params.getFloat("vertical_intensity", 0.3F) * multiplier;
        float horizontal = params.getFloat("horizontal_intensity", 1) * multiplier;
        int phase = (int) Math.floor((now * params.getFloat("frequency", 1)) % 4);
        float yaw = phase == 0 || phase == 3 ? horizontal : -horizontal;
        float pitch = phase == 0 || phase == 2 ? vertical : -vertical;
        // The script used a relative /tp, which needs operator rights; this rotates the player directly.
        player.forceSetRotation(yaw, true, pitch, true);
    }

    /**
     * The original built its modifier key from the global {@code UUID} object instead of the {@code UUID}
     * property, so every stat_ability shares one modifier per attribute. Kept.
     */
    private static final class StatAbility implements Behaviour {
        private static final Identifier KEY = Identifier.fromNamespaceAndPath("alienevo", "stat_ability");

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled || !(entity instanceof Player)) {
                return;
            }
            String objective = params.getString("score_value", "Score.Board");
            AttributeInstance attribute = attribute(entity, params);
            if (attribute == null || entity.level().getScoreboard().getObjective(objective) == null) {
                return;
            }
            double division = params.getDouble("Division_Amount", 1);
            double amount = division == 0 ? 0 : Game.score(entity, objective) / division;
            AttributeModifier.Operation operation = switch (params.getString("Attribute_Mod", "addition")) {
                case "multiply_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
                case "multiply_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
                default -> AttributeModifier.Operation.ADD_VALUE;
            };
            attribute.removeModifier(KEY);
            attribute.addTransientModifier(new AttributeModifier(KEY, amount, operation));
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            AttributeInstance attribute = attribute(entity, params);
            if (attribute != null) {
                attribute.removeModifier(KEY);
            }
        }

        private static AttributeInstance attribute(LivingEntity entity, Params params) {
            String id = params.getString("Attribute_Type", "palladium:levitation_speed").replace("generic.", "");
            return BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(id)).map(entity::getAttribute).orElse(null);
        }
    }

    private static final String[] CONTAINER_NAMES =
            {"chest", "barrel", "furnace", "shulker", "hopper", "dispenser", "dropper"};

    private static void blockWave(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)
                || !params.getBool("enableVisuals", true)) {
            return;
        }
        float radius = params.getFloat("radius", 5);
        boolean destroy = params.getBool("isDestructionEnabled", true);
        int footX = (int) Math.floor(entity.getX());
        int footY = (int) Math.floor(entity.getY()) - 1;
        int footZ = (int) Math.floor(entity.getZ());
        for (float x = -radius; x <= radius; x++) {
            for (float z = -radius; z <= radius; z++) {
                double distance = Math.sqrt(x * x + z * z);
                if ((x == 0 && z == 0) || distance > radius) {
                    continue;
                }
                BlockPos pos = BlockPos.containing(footX + x, footY, footZ + z);
                double strength = distance / radius;
                float spreadX = x;
                float spreadZ = z;
                // The script scheduled these a few milliseconds ahead, which all land on the next tick.
                Scheduler.later(1, () -> waveBlock(level, entity, pos, strength, spreadX, spreadZ, destroy));
            }
        }
    }

    private static void waveBlock(ServerLevel level, LivingEntity entity, BlockPos pos, double strength,
                                  float x, float z, boolean destroy) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getCollisionShape(level, pos).isEmpty() || state.hasBlockEntity()) {
            return;
        }
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        for (String container : CONTAINER_NAMES) {
            if (name.contains(container)) {
                return;
            }
        }
        if (name.equals("minecraft:bookshelf")) {
            return;
        }
        int count = (int) Math.ceil(25 * strength);
        if (destroy && state.getBlock().defaultDestroyTime() >= 0) {
            FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
            falling.setDeltaMovement(0, 0.25 + Math.abs(x) * 0.02 + Math.abs(z) * 0.02, 0);
            falling.hurtMarked = true;
        }
        double playerY = Math.floor(entity.getY());
        if (count > 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), true, false,
                    pos.getX() + 0.5, playerY + 0.5, pos.getZ() + 0.5, count, 0.2, 0.4, 0.2, 0.1);
            level.sendParticles(ParticleTypes.EXPLOSION, true, false,
                    pos.getX() + 0.5, playerY + 0.5, pos.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0.0);
        }
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                entity.getSoundSource(), (float) (0.3 * strength), (float) (0.8 + Game.random() * 0.4));
    }

    private static void particleFeet(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)
                || level.getGameTime() % Math.max(1, params.getInt("spawn_interval", 2)) != 0) {
            return;
        }
        if (params.getBool("only_when_moving", false)) {
            CompoundTag data = Data.tag(entity);
            boolean first = !data.contains("lastPosX");
            double dx = entity.getX() - data.getDoubleOr("lastPosX", 0);
            double dy = entity.getY() - data.getDoubleOr("lastPosY", 0);
            double dz = entity.getZ() - data.getDoubleOr("lastPosZ", 0);
            data.putDouble("lastPosX", entity.getX());
            data.putDouble("lastPosY", entity.getY());
            data.putDouble("lastPosZ", entity.getZ());
            if (first || Math.sqrt(dx * dx + dy * dy + dz * dz) <= 0.01) {
                return;
            }
        }
        BlockState state = level.getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.1, entity.getZ()));
        if (params.getBool("check_air_blocks", true) && state.isAir()) {
            return;
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, state.getBlock().defaultBlockState());
        int count = params.getInt("particle_count", 8);
        double spread = params.getFloat("particle_spread", 0.6F);
        double speed = params.getFloat("particle_speed", 0.05F);
        for (int i = 0; i < count; i++) {
            level.sendParticles(dust, true, false,
                    entity.getX() + (Game.random() - 0.5) * spread,
                    entity.getY() + params.getFloat("spawn_height", 0.1F),
                    entity.getZ() + (Game.random() - 0.5) * spread,
                    1,
                    (Game.random() - 0.5) * speed,
                    params.getFloat("upward_motion", 0.02F) + Game.random() * speed,
                    (Game.random() - 0.5) * speed,
                    0);
        }
    }

    private static void particleRing(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)
                || !(BuiltInRegistries.PARTICLE_TYPE.getValue(
                Identifier.parse(params.getString("particle_id", "end_rod"))) instanceof SimpleParticleType particle)) {
            return;
        }
        String mode = params.getString("mode", "static");
        double direction = mode.equals("spread") ? 1 : mode.equals("gather") ? -1 : 0;
        // The command multiplied a 1e13 direction by speed * 1e-14, giving speed / 10.
        double velocity = direction * params.getFloat("particle_speed", 1) * 0.1;
        int count = params.getInt("particle_count", 36);
        int layers = params.getInt("layer_count", 3);
        int delay = params.getInt("spawn_delay", 1);
        double baseDistance = params.getFloat("ring_distance", 3);
        double decrease = params.getFloat("distance_decrease", 0.5F);
        double baseHeight = params.getFloat("ring_height", 0);
        double layerHeight = params.getFloat("layer_height", 0.5F);
        double spread = params.getFloat("particle_spread", 0.1F);
        double verticalSpread = params.getFloat("vertical_spread", 0);
        double rotation = (level.getGameTime() * params.getFloat("rotation_speed", 2)) % 360;
        int index = 0;
        for (int layer = 0; layer < layers; layer++) {
            double height = baseHeight + layer * layerHeight;
            double distance = Math.max(0.1, baseDistance - layer * decrease);
            double layerRotation = rotation + layer * 10;
            for (int i = 0; i < count; i++) {
                double angle = Math.toRadians((++index * (360.0 / count) + layerRotation) % 360);
                Scheduler.later(Math.max(1, delay * i), () -> {
                    double forwardX = -Math.sin(angle);
                    double forwardZ = Math.cos(angle);
                    level.sendParticles(particle, true, false,
                            entity.getX() + (Game.random() - 0.5) * spread + forwardX * distance,
                            entity.getY() + height + (Game.random() - 0.5) * verticalSpread,
                            entity.getZ() + (Game.random() - 0.5) * spread + forwardZ * distance,
                            0, forwardX * velocity, 0, forwardZ * velocity, 1.0);
                });
            }
        }
    }
}
