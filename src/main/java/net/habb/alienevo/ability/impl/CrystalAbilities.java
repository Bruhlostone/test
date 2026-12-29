package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.block.Crystals;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.habb.alienevo.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

/** crystal_pillar.js and diamond_creation.js (block_placer, line_bridge, spike_dome). */
public final class CrystalAbilities {

    private CrystalAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("crystal_pillar", Behaviour.whileEnabled(CrystalAbilities::pillar));
        out.accept("block_placer", Behaviour.whileEnabled(CrystalAbilities::placer));
        out.accept("line_bridge", Behaviour.whileEnabled(CrystalAbilities::lineBridge));
        out.accept("spike_dome", Behaviour.whileEnabled(CrystalAbilities::spikeDome));
    }

    // ---- pillar ----------------------------------------------------------

    private static void pillar(LivingEntity entity, Params params) {
        if (!(entity instanceof Player)) {
            return;
        }
        int height = (int) Math.floor(params.getFloat("height", 12));
        height = Math.max(3, height + Game.randomInt(3) - 1);
        level(entity, (int) Math.floor(entity.getY()), 0, height, Crystals.colors(entity));
    }

    private static void level(LivingEntity entity, int startY, int current, int max, int[] colors) {
        if (current >= max) {
            Game.sound(entity, "minecraft:block.amethyst_block.chime", 0.8F, 1.0F);
            return;
        }
        if (entity.isRemoved()) {
            return;
        }
        int targetY = startY + current;
        int centerX = (int) Math.floor(entity.getX());
        int centerZ = (int) Math.floor(entity.getZ());
        int variance = Game.random() < 0.2 ? Game.randomInt(3) - 1 : 0;
        centerX += variance;
        centerZ += variance;

        int placed = 0;
        for (int[] block : shape(current, max)) {
            BlockPos pos = new BlockPos(centerX + block[0], targetY + block[1], centerZ + block[2]);
            if (Crystals.placeInAir(entity, pos, colors)) {
                placed++;
            }
        }
        if (placed == 0) {
            Game.sound(entity, "minecraft:entity.villager.no", 1.0F, 1.0F);
            return;
        }
        entity.teleportTo(entity.getX(), targetY + 1 + Game.randomInt(2), entity.getZ());
        double chime = Game.random();
        if (chime >= 0.3 && chime < 0.6) {
            Game.sound(entity, "minecraft:block.amethyst_block.chime", 0.7F, 1.0F);
        }
        int delay = 20 + (placed / 2) * 3 + (current / 3) * 5 + Game.randomInt(10) - 5;
        Scheduler.laterMillis(Math.max(15, Math.min(delay, 50)),
                () -> level(entity, startY, current + 1, max, colors));
    }

    private static final int[][] CROSS = {{0, 0}, {0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    private static final int[][] CORNERS = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][][] ELBOWS = {
            {{0, -1}, {1, 0}, {1, -1}}, {{0, 1}, {1, 0}, {1, 1}},
            {{0, 1}, {-1, 0}, {-1, 1}}, {{0, -1}, {-1, 0}, {-1, -1}}};

    private static void add(List<int[]> out, int[][] offsets) {
        for (int[] offset : offsets) {
            out.add(new int[]{offset[0], 0, offset[1]});
        }
    }

    /** One layer of the pillar, as {x, y, z} offsets from the layer's centre: a platform plus spikes. */
    private static List<int[]> shape(int current, int max) {
        List<int[]> out = new ArrayList<>();
        if (current == 0) {
            if (Game.random() < 0.7) {
                add(out, CROSS);
                if (Game.random() < 0.5) {
                    int corners = Game.randomInt(2) + 1;
                    List<int[]> shuffled = new ArrayList<>(List.of(CORNERS));
                    Collections.shuffle(shuffled);
                    for (int i = 0; i < corners; i++) {
                        add(out, new int[][]{shuffled.get(i)});
                    }
                }
            } else {
                add(out, CROSS);
                add(out, CORNERS);
            }
        } else {
            double variant = Game.random();
            if (variant < 0.7) {
                add(out, CROSS);
                if (Game.random() < 0.6) {
                    add(out, CORNERS);
                }
            } else if (variant < 0.9) {
                add(out, new int[][]{{0, 0}});
                add(out, ELBOWS[Game.randomInt(4)]);
            } else {
                add(out, CROSS);
            }
        }

        int verticalSpikes = Game.randomInt(2) + 1;
        if (current == max - 1) {
            verticalSpikes = 0;
        } else if (current / (double) max > 0.8) {
            verticalSpikes = 1;
        }
        List<int[]> positions = new ArrayList<>(List.of(CROSS).subList(1, 5));
        Collections.addAll(positions, CORNERS);
        Collections.shuffle(positions);
        for (int i = 0; i < verticalSpikes; i++) {
            int[] at = positions.get(i);
            int height = Game.random() < 0.8 ? 1 : 2;
            for (int h = 1; h <= height; h++) {
                out.add(new int[]{at[0], h, at[1]});
                if (h == 1 && Game.random() < 0.4) {
                    int thick = Game.randomInt(2) + 1;
                    for (int t = 0; t < thick; t++) {
                        out.add(new int[]{at[0] + SIDES[t][0], h, at[1] + SIDES[t][1]});
                    }
                }
                if (h == 2 && Game.random() < 0.25) {
                    int[] side = SIDES[Game.randomInt(4)];
                    out.add(new int[]{at[0] + side[0], h, at[1] + side[1]});
                }
            }
        }

        if (Game.random() < 0.4) {
            double[][] directions = {
                    {0, 1, 0}, {1.5708, 0, -1}, {3.14159, -1, 0}, {4.71239, 0, 1},
                    {0.7854, 1, -1}, {2.3562, -1, -1}, {3.9270, -1, 1}, {5.4978, 1, 1}};
            double[] direction = directions[Game.randomInt(directions.length)];
            double angle = direction[0];
            double across = angle + 1.5708;
            int length = Game.random() < 0.7 ? 1 : 2;
            for (int j = 1; j <= length; j++) {
                // The script floored absolute coordinates; flooring the offsets is equivalent.
                int x = (int) Math.floor(direction[1] + Math.cos(angle) * j);
                int z = (int) Math.floor(direction[2] + Math.sin(angle) * j);
                out.add(new int[]{x, 0, z});
                if (j == 1 && Game.random() < 0.35) {
                    out.add(new int[]{(int) Math.floor(x + Math.cos(across)), 0, (int) Math.floor(z + Math.sin(across))});
                    if (Game.random() < 0.25) {
                        out.add(new int[]{(int) Math.floor(x - Math.cos(across)), 0, (int) Math.floor(z - Math.sin(across))});
                    }
                }
                double vertical = Game.random();
                if (vertical < 0.12) {
                    out.add(new int[]{x, 1, z});
                } else if (vertical < 0.24) {
                    out.add(new int[]{x, -1, z});
                }
                if (j == length && length >= 2 && Game.random() < 0.3) {
                    int[] side = SIDES[Game.randomInt(4)];
                    out.add(new int[]{x + side[0], 0, z + side[1]});
                }
            }
        }
        return out;
    }

    // ---- placer ----------------------------------------------------------

    private static final double[][] PROBES = {
            {0, 0}, {0.7, 0}, {-0.7, 0}, {0, 0.7}, {0, -0.7}, {1.6, 0}, {-1.6, 0}, {0, 1.6}, {0, -1.6}};
    private static final double[][] FILL = {
            {0, 0}, {0.85, 0}, {-0.85, 0}, {0, 0.85}, {0, -0.85}, {0.7, 0.7}, {0.7, -0.7}, {-0.7, 0.7},
            {-0.7, -0.7}, {1.4, 0}, {-1.4, 0}, {0, 1.4}, {0, -1.4}};

    /** The {@code ^left ^up ^forward} command coordinates, measured from the eyes. */
    private static BlockPos local(LivingEntity entity, double left, double up, double forward) {
        Vec3 ahead = entity.getLookAngle();
        Vec3 above = entity.getUpVector(1.0F);
        Vec3 side = above.cross(ahead);
        return BlockPos.containing(entity.getEyePosition()
                .add(ahead.scale(forward)).add(above.scale(up)).add(side.scale(left)));
    }

    private static void placer(LivingEntity entity, Params params) {
        if (!(entity instanceof Player)) {
            return;
        }
        String tagName = params.getString("block_tag", "#afomni:no_hitbox_2").replace("#", "");
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, Identifier.parse(tagName));
        int steps = (int) Math.floor(params.getFloat("max_range", 1.5F) * 5 / 0.2);
        for (int step = 0; step < steps; step++) {
            double distance = Math.round((3.2 + step * 0.2) * 10) / 10.0;
            for (double[] probe : PROBES) {
                if (!entity.level().getBlockState(local(entity, probe[0], probe[1], distance)).is(tag)) {
                    fill(entity, tag, distance);
                    return;
                }
            }
        }
    }

    private static void fill(LivingEntity entity, TagKey<Block> tag, double distance) {
        int[] colors = Crystals.colors(entity);
        boolean placed = false;
        for (double[] offset : FILL) {
            BlockPos pos = local(entity, offset[0], offset[1], distance - 0.2);
            if (entity.level().getBlockState(pos).is(tag)) {
                Crystals.place(entity.level(), pos, Game.random() >= 0.5, colors);
                placed = true;
            }
        }
        if (placed) {
            Game.sound(entity, "minecraft:block.amethyst_cluster.place", 1.0F, 1.0F);
        }
    }

    // ---- armor stand constructs ------------------------------------------

    private static ArmorStand stand(ServerLevel level, LivingEntity owner, double x, double y, double z,
                                    double scale, String power) {
        ArmorStand stand = new ArmorStand(level, x, y, z);
        stand.setNoGravity(true);
        stand.setInvisible(true);
        AttributeInstance size = stand.getAttribute(Attributes.SCALE);
        if (size != null) {
            size.setBaseValue(scale);
        }
        level.addFreshEntity(stand);
        Pal.addPower(stand, power);
        String uniform = Crystals.uniform(owner);
        Data.setProp(stand, "uniform", uniform);
        for (int i = 1; i <= 6; i++) {
            String key = "petrosapien_" + uniform + "_skincolor_palette_1_color_" + i;
            String color = Data.propString(owner, key);
            Data.setProp(stand, key, color);
        }
        return stand;
    }

    private static void spikeDome(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        stand(level, entity, entity.getX(), entity.getY(), entity.getZ(), params.getFloat("scale", 1.35F),
                "alienevo:crystal_burst");
        Game.sound(entity, "minecraft:block.amethyst_cluster.break", 2.0F, 1.2F);
        Game.sound(entity, "minecraft:block.glass.break", 1.5F, 1.4F);
        Game.sound(entity, "minecraft:block.gravel.break", 1.8F, 0.8F);
        Game.sound(entity, "minecraft:block.amethyst_cluster.place", 1.2F, 1.7F);
        Game.sound(entity, "minecraft:block.stone.break", 1.6F, 0.9F);
        Game.sound(entity, "minecraft:entity.experience_orb.pickup", 1.0F, 1.3F);
    }

    private static void lineBridge(LivingEntity entity, Params params) {
        if (!(entity instanceof Player) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        double range = params.getFloat("maxRange", 10);
        double spawnDelay = params.getFloat("spawnDelay", 3);
        int startX = (int) Math.floor(entity.getX());
        int startY = (int) Math.floor(entity.getY());
        int startZ = (int) Math.floor(entity.getZ());
        double yaw = entity.getYRot() * (Math.PI / 180);
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        int index = 0;
        for (double distance = 3.2; distance <= range; distance += 0.7) {
            double x = startX + dirX * distance;
            double z = startZ + dirZ * distance;
            double ground = startY;
            for (int y = startY + 2; y >= startY - 40; y--) {
                BlockPos pos = BlockPos.containing(x, y, z);
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                if (!state.getCollisionShape(level, pos).isEmpty()) {
                    ground = y + 1;
                } else {
                    double scale = Math.min(0.6 + index * 0.05, 1.7);
                    ground = y + 0.1 - ((scale - 0.6) / 1.1) * 0.3;
                }
                break;
            }
            double scale = Math.min(0.6 + index * 0.05, 1.7);
            double groundY = ground;
            Scheduler.laterMillis(index * spawnDelay, () -> spike(level, entity, x, groundY, z, scale));
            index++;
        }
    }

    private static void spike(ServerLevel level, LivingEntity owner, double x, double ground, double z, double scale) {
        ArmorStand stand = stand(level, owner, x + 0.5, ground - 0.5 - (scale - 0.6), z + 0.5, scale, "alienevo:spike");
        stand.setYRot((float) (Game.random() * 360));
        stand.setXRot((float) (Game.random() * 60 - 30));
        Game.sound(stand, "minecraft:block.stone.break", owner.getSoundSource(), 2.0F, 0.8F);
        Game.sound(stand, "minecraft:block.amethyst_block.step", owner.getSoundSource(), 2.0F, 1.0F);

        double fraction = (scale - 0.6) / 1.1;
        float damage = (float) Math.max(1, Math.min(3, 1 + fraction * 2));
        double radius = Math.max(1.5, Math.min(3.5, 1.5 + fraction * 2));
        for (int second = 5; second <= 400; second += 5) {
            Scheduler.laterMillis(second * 20, () -> spikeDamage(level, stand, radius, damage));
        }
    }

    private static void spikeDamage(ServerLevel level, ArmorStand stand, double radius, float damage) {
        if (!stand.isAlive()) {
            return;
        }
        AABB box = new AABB(stand.getX() - radius, stand.getY() - 3, stand.getZ() - radius,
                stand.getX() + radius, stand.getY() + 3, stand.getZ() + radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target instanceof ArmorStand
                    || (target instanceof Player && Pal.hasPower(target, "alienevo_aliens:petrosapien"))) {
                continue;
            }
            double dx = target.getX() - stand.getX();
            double dz = target.getZ() - stand.getZ();
            if (Math.sqrt(dx * dx + dz * dz) <= radius) {
                target.hurtServer(level, level.damageSources().generic(), damage);
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 2, 5, true, true));
            }
        }
    }
}
