package net.habb.alienevo.util;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.config.PalladiumServerConfig;
import net.threetag.palladium.power.Power;
import net.threetag.palladium.power.PowerUtil;
import net.threetag.palladium.power.SuperpowerUtil;
import net.threetag.palladium.power.ability.AbilityUtil;
import net.threetag.palladium.registry.PalladiumRegistryKeys;

import java.util.Optional;
import java.util.Set;

/**
 * Every call into Palladium's runtime API goes through here. It was written against Palladium 5.0 sources
 * (branch 1.21.10); if 5.1 for 26.1.2 changed a signature, this is the file to fix.
 */
public final class Pal {
    private Pal() {
    }

    public static boolean addPower(LivingEntity entity, String id) {
        Optional<Holder.Reference<Power>> power = entity.registryAccess()
                .lookupOrThrow(PalladiumRegistryKeys.POWER)
                .get(Identifier.parse(id));
        return power.map(holder -> SuperpowerUtil.addSuperpower(entity, holder)).orElse(false);
    }

    public static void removePower(LivingEntity entity, String id) {
        SuperpowerUtil.removeSuperpower(entity, holder -> holder.unwrapKey()
                .map(key -> key.identifier().toString().equals(id))
                .orElse(false));
    }

    public static void removeNamespaces(LivingEntity entity, Set<String> namespaces) {
        SuperpowerUtil.removeSuperpower(entity, holder -> holder.unwrapKey()
                .map(key -> namespaces.contains(key.identifier().getNamespace()))
                .orElse(false));
    }

    public static boolean hasPower(LivingEntity entity, String id) {
        return PowerUtil.hasPower(entity, Identifier.parse(id));
    }

    public static boolean isAbilityUnlocked(LivingEntity entity, String power, String abilityKey) {
        return AbilityUtil.isUnlocked(entity, Identifier.parse(power), abilityKey);
    }

    public static boolean isAbilityEnabled(LivingEntity entity, String power, String abilityKey) {
        return AbilityUtil.isEnabled(entity, Identifier.parse(power), abilityKey);
    }

    /**
     * Palladium 5 allows one superpower per entity by default. This addon holds several at once
     * (watch or alien, transform bubble, quick change), so the limit has to be raised.
     * Returns true if it was changed.
     */
    public static boolean allowStackedSuperpowers() {
        if (PalladiumServerConfig.MAX_SUPERPOWER_SETS.get() < 10) {
            PalladiumServerConfig.MAX_SUPERPOWER_SETS.set(10);
            return true;
        }
        return false;
    }
}
