package net.habb.alienevo.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Target selection shared by the area and ray abilities. */
public final class Targets {
    /** Entity types the original area scripts never hit. */
    private static final Set<String> PROPS = Set.of(
            "minecraft:item", "minecraft:item_frame", "minecraft:glow_item_frame",
            "minecraft:armor_stand", "palladium:suit_stand");

    private Targets() {
    }

    public static List<Entity> around(Entity source, double xSize, double ySize, double zSize) {
        return source.level().getEntities(source, AABB.ofSize(source.position(), xSize, ySize, zSize));
    }

    public static String typeId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    /** Not a decoration or item, and not carrying the exclusion tag. */
    public static boolean isHittable(Entity target, String excludedTag) {
        return !target.entityTags().contains(excludedTag) && !PROPS.contains(typeId(target));
    }

    /** {@code damage} through the command, exactly as the scripts issued it. */
    public static void damage(Entity attacker, Entity target, float amount, String damageType) {
        Game.command(attacker, "execute as " + target.getStringUUID() + " at @s run damage @s " + amount + " "
                + damageType + " by " + attacker.getStringUUID());
    }

    /** The first entity on the line of sight, not looking through blocks (KubeJS {@code rayTrace(range).entity}). */
    public static Entity lookedAt(LivingEntity source, double range) {
        Vec3 start = source.getEyePosition();
        Vec3 end = start.add(source.getLookAngle().scale(range));
        HitResult block = source.level().clip(new ClipContext(start, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, source));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getLocation();
        }
        Entity nearest = null;
        double best = Double.MAX_VALUE;
        for (Entity candidate : source.level().getEntities(source, new AABB(start, end).inflate(1.0))) {
            if (!candidate.isPickable()) {
                continue;
            }
            Optional<Vec3> hit = candidate.getBoundingBox().inflate(candidate.getPickRadius()).clip(start, end);
            if (hit.isPresent()) {
                double distance = start.distanceToSqr(hit.get());
                if (distance < best) {
                    best = distance;
                    nearest = candidate;
                }
            }
        }
        return nearest;
    }
}
