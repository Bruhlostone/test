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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/** galvan_blueprints.js, ground_slam.js, goo_fire.js and fire_absorb.js. */
public final class WorldAbilities {

    private WorldAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("craft_blueprint", new Behaviour() {
            @Override
            public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                craft(entity, params.getString("craft_type", "default"));
            }
        });
        out.accept("line_block_wave", Behaviour.whileEnabled(WorldAbilities::slam));
        out.accept("goo_fire", Behaviour.whileEnabled((entity, params) -> gooFire(entity)));
        out.accept("fire_particle_bridge", new FireAbsorb());
    }

    // ---- Galvan crafting -------------------------------------------------

    private static final Map<String, Map<String, Integer>> RECIPES = Map.of(
            "galvan_armor", Map.of("alienevo:galvan_metal", 1, "alienevo:upgrade_chip", 1, "minecraft:iron_ingot", 12),
            "galvan_limbs", Map.of("alienevo:galvan_metal", 4, "minecraft:iron_ingot", 24),
            "galvan_suit", Map.of("alienevo:machined_metal", 6, "alienevo:machined_panel", 2,
                    "alienevo:galvan_metal", 4, "alienevo:upgrade_chip", 2));
    private static final Map<String, String> RECIPE_KEYS = Map.of(
            "galvan_armor", "galvan_armor", "galvan_limbs", "limbs", "galvan_suit", "suit");

    private static void craft(LivingEntity entity, String type) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Map<String, Integer> needed = RECIPES.getOrDefault(type, Map.of());
        Inventory inventory = player.getInventory();
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            if (inventory.countItem(item(entry.getKey())) < entry.getValue()) {
                entity.addTag("craftFail");
                Scheduler.later(4, () -> entity.removeTag("craftFail"));
                Data.putInt(entity, "crafted_" + type, 0);
                Game.command(entity, "execute as " + entity.getStringUUID() + " at @s run playsound "
                        + "minecraft:block.note_block.bass player @s ~ ~ ~ 4.0 1");
                String key = RECIPE_KEYS.get(type);
                player.sendSystemMessage(Component.literal("§c")
                        .append(Component.translatable("craft.alienevo_aliens.5.fail"))
                        .append(" ")
                        .append(Component.translatable("ability.alienevo_aliens.5." + key))
                        .append(".\n")
                        .append(Component.translatable("ingredients.alienevo_aliens.5." + key)));
                return;
            }
        }
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            Item item = item(entry.getKey());
            int remaining = entry.getValue();
            for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(item)) {
                    int take = Math.min(stack.getCount(), remaining);
                    stack.shrink(take);
                    remaining -= take;
                }
            }
        }
        Game.setScore(entity, type, 1);
        Data.putInt(entity, "crafted_" + type, 1);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    // ---- ground slam -----------------------------------------------------

    private static final String[] CONTAINER_NAMES =
            {"chest", "barrel", "furnace", "shulker", "hopper", "dispenser", "dropper", "bookshelf"};

    private static void slam(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        double range = params.getFloat("maxRange", 12);
        double delay = params.getFloat("waveDelay", 3);
        boolean visuals = params.getBool("enableVisuals", true);
        boolean destroy = params.getBool("isDestructionEnabled", true);
        double width = Math.max(0.5, Math.min(3.0, params.getFloat("lineWidth", 1)));
        float damage = params.getFloat("damageAmount", 15);
        double knockback = params.getFloat("knockbackStrength", 0.5F);

        Vec3 origin = entity.position();
        int footY = (int) Math.floor(origin.y) - 1;
        double yaw = entity.getYRot() * (Math.PI / 180);
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        int step = 0;
        for (double distance = 1.0; distance <= range; distance += 0.8) {
            double centerX = origin.x + dirX * distance;
            double centerZ = origin.z + dirZ * distance;
            Scheduler.laterMillis(step++ * delay, () -> {
                int widthSteps = (int) Math.ceil(width * 2);
                for (int w = -widthSteps; w <= widthSteps; w++) {
                    double offset = w * 0.5;
                    if (Math.abs(offset) > width) {
                        continue;
                    }
                    int x = (int) Math.floor(centerX - dirZ * offset);
                    int z = (int) Math.floor(centerZ + dirX * offset);
                    int y = level.getBlockState(new BlockPos(x, footY + 1, z)).isAir() ? footY : footY + 1;
                    double flat = Math.sqrt(Math.pow(centerX + 0.5 - origin.x, 2) + Math.pow(centerZ + 0.5 - origin.z, 2));
                    slamBlock(level, entity, new BlockPos(x, y, z), Math.max(0.3, 1.0 - flat / range),
                            0.25 + flat * 0.02, damage, knockback, destroy, visuals);
                }
            });
        }
        Game.sound(entity, "minecraft:entity.wither.break_block", 1.24F, 0.6F);
    }

    private static void slamBlock(ServerLevel level, LivingEntity entity, BlockPos pos, double strength, double lift,
                                  float damage, double knockback, boolean destroy, boolean visuals) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getCollisionShape(level, pos).isEmpty() || state.hasBlockEntity()) {
            return;
        }
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (name.equals("alienevo:omnitrix_workbench")) {
            return;
        }
        for (String container : CONTAINER_NAMES) {
            if (name.contains(container)) {
                return;
            }
        }
        AABB box = new AABB(pos.getX() - 2, pos.getY() - 1, pos.getZ() - 2,
                pos.getX() + 2, pos.getY() + 3, pos.getZ() + 2);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != entity)) {
            double dx = target.getX() - (pos.getX() + 0.5);
            double dz = target.getZ() - (pos.getZ() + 0.5);
            if (Math.sqrt(dx * dx + dz * dz) > 2.0) {
                continue;
            }
            target.hurtServer(level, level.damageSources().generic(), damage);
            double awayX = target.getX() - entity.getX();
            double awayZ = target.getZ() - entity.getZ();
            double flat = Math.sqrt(awayX * awayX + awayZ * awayZ);
            if (knockback > 0 && flat > 0) {
                double scale = knockback / flat;
                target.setDeltaMovement(target.getDeltaMovement().add(awayX * scale, 3.4 * knockback, awayZ * scale));
            }
        }
        if (destroy && state.getBlock().defaultDestroyTime() >= 0) {
            FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
            falling.setDeltaMovement(0, lift, 0);
            falling.hurtMarked = true;
        }
        if (visuals) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), true, false,
                    pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, (int) Math.ceil(25 * strength),
                    0.2, 0.4, 0.2, 0.5);
            level.sendParticles(ParticleTypes.EXPLOSION, true, false,
                    pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0);
        }
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                entity.getSoundSource(), (float) (0.5 * strength), (float) (0.8 + Game.random() * 0.4));
    }

    // ---- goo fire --------------------------------------------------------

    private static void gooFire(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || entity.entityTags().contains("extinguished")) {
            return;
        }
        BlockPos pos = entity.blockPosition();
        if (!fireNearby(level, pos)) {
            return;
        }
        int count = 3 + Game.randomInt(5);
        for (int i = 0; i < count; i++) {
            ignite(entity, level, pos.offset(Game.randomInt(5) - 2, Game.randomInt(3) - 1, Game.randomInt(5) - 2));
        }
        if (Game.random() > 0.5) {
            ignite(entity, level, pos.offset(Game.randomInt(5) - 2, -1, Game.randomInt(5) - 2));
        }
    }

    private static boolean fireNearby(ServerLevel level, BlockPos pos) {
        double radius = 4.5;
        for (double dx = -radius; dx <= radius; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (double dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) {
                        continue;
                    }
                    BlockState state = level.getBlockState(BlockPos.containing(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz));
                    if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void ignite(LivingEntity entity, ServerLevel level, BlockPos at) {
        if (level.getBlockState(at).is(Blocks.AIR)) {
            Game.command(entity, "execute in " + level.dimension().identifier() + " run setblock "
                    + at.getX() + " " + at.getY() + " " + at.getZ() + " minecraft:fire");
        }
    }

    // ---- Pyronite fire absorption ----------------------------------------

    private static final class FireAbsorb implements Behaviour {
        private static final class State {
            private final Map<BlockPos, Long> found = new HashMap<>();
            private List<BlockPos> sources = List.of();
            private long lastSearch;
        }

        private final Map<LivingEntity, State> states = new WeakHashMap<>();

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled || !(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)) {
                return;
            }
            State state = this.states.computeIfAbsent(entity, key -> new State());
            long now = level.getGameTime();
            extinguish(entity, level, params, state, now);
            if (now - state.lastSearch >= params.getInt("search_interval", 20)) {
                search(entity, level, params, state, now);
            }
            bridge(entity, level, params, state);
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            this.states.remove(entity);
        }

        private static void extinguish(LivingEntity entity, ServerLevel level, Params params, State state, long now) {
            int delay = params.getInt("extinguish_delay_ticks", 40);
            state.found.entrySet().removeIf(entry -> {
                if (now - entry.getValue() < delay) {
                    return false;
                }
                BlockPos pos = entry.getKey();
                if (level.getBlockState(pos).is(Blocks.FIRE)) {
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                    Game.addScore(entity, params.getString("scoreboard_objective", "Pyronite.Release"), 1);
                }
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                        net.minecraft.sounds.SoundSource.BLOCKS, params.getFloat("extinguish_sound_volume", 1), 1.0F);
                for (int i = 0; i < params.getInt("extinguish_particle_count", 15); i++) {
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, true, false,
                            pos.getX() + 0.5 + (Game.random() - 0.5) * 0.8, pos.getY() + 0.2 + Game.random() * 0.5,
                            pos.getZ() + 0.5 + (Game.random() - 0.5) * 0.8, 1, (Game.random() - 0.5) * 0.02,
                            Game.random() * 0.05 + 0.01, (Game.random() - 0.5) * 0.02, 0);
                }
                return true;
            });
        }

        private static void search(LivingEntity entity, ServerLevel level, Params params, State state, long now) {
            double horizontal = params.getFloat("search_radius", 8);
            double vertical = params.getFloat("vertical_search_radius", 4);
            double limit = Math.max(horizontal * horizontal, vertical * vertical);
            Vec3 at = entity.position();
            BlockPos center = entity.blockPosition();
            int h = (int) horizontal;
            int v = (int) vertical;
            List<BlockPos> fires = new java.util.ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-h, -v, -h), center.offset(h, v, h))) {
                if (!level.getBlockState(pos).is(Blocks.FIRE)) {
                    continue;
                }
                Vec3 middle = Vec3.atCenterOf(pos);
                if (at.distanceToSqr(middle) <= limit && Math.abs(at.y - middle.y) <= vertical
                        && Math.hypot(at.x - middle.x, at.z - middle.z) <= horizontal) {
                    BlockPos fixed = pos.immutable();
                    fires.add(fixed);
                    state.found.putIfAbsent(fixed, now);
                }
            }
            fires.sort(java.util.Comparator.comparingDouble(pos -> at.distanceToSqr(Vec3.atCenterOf(pos))));
            state.sources = List.copyOf(fires.subList(0, Math.min(fires.size(), params.getInt("max_fire_blocks", 5))));
            state.lastSearch = now;
        }

        private static void bridge(LivingEntity entity, ServerLevel level, Params params, State state) {
            if (!(BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.parse(params.getString("particle_id", "flame")))
                    instanceof SimpleParticleType particle)) {
                return;
            }
            double density = params.getFloat("density", 0.5F);
            double speed = params.getFloat("particle_speed", 0.4F);
            double lifetime = params.getFloat("particle_lifetime_ticks", 10);
            double multiplier = params.getFloat("speed_multiplier", 1);
            double spread = params.getFloat("spawn_spread", 0.2F);
            double lift = params.getFloat("y_offset", 0.5F);
            for (BlockPos pos : state.sources) {
                Vec3 start = Vec3.atCenterOf(pos).add(0, lift, 0);
                Vec3 path = entity.getEyePosition().subtract(start);
                double length = path.length();
                if (length == 0) {
                    continue;
                }
                int count = Math.max(2, (int) Math.ceil(Math.ceil(length * density) * 0.4));
                Vec3 motion = path.scale(multiplier / lifetime);
                for (int i = 0; i < count; i++) {
                    Vec3 point = start.add(path.scale(i / (double) count * 0.1));
                    level.sendParticles(particle, true, false,
                            point.x + (Game.random() - 0.5) * spread,
                            point.y + (Game.random() - 0.5) * spread,
                            point.z + (Game.random() - 0.5) * spread,
                            0, motion.x, motion.y, motion.z, speed);
                }
            }
        }
    }
}
