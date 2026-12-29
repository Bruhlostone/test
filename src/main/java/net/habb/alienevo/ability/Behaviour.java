package net.habb.alienevo.ability;

import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.power.ability.AbilityInstance;

/**
 * The body of one ability. The methods run on the server, except the two {@code client} ones.
 * As in the originals, {@code tick} is called every tick whether or not the ability is enabled.
 */
public interface Behaviour {

    default void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
    }

    default void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
    }

    default void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
    }

    default void clientTick(LivingEntity entity, Params params, boolean enabled) {
    }

    default void clientLastTick(LivingEntity entity) {
    }

    /** A behaviour that only does something while the ability is enabled. */
    @FunctionalInterface
    interface Enabled {
        void run(LivingEntity entity, Params params);
    }

    /** A behaviour that runs every tick and is told whether the ability is enabled. */
    @FunctionalInterface
    interface Always {
        void run(LivingEntity entity, Params params, boolean enabled);
    }

    static Behaviour whileEnabledOrNot(Always action) {
        return new Behaviour() {
            @Override
            public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
                action.run(entity, params, enabled);
            }
        };
    }

    static Behaviour whileEnabled(Enabled action) {
        return new Behaviour() {
            @Override
            public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
                if (enabled) {
                    action.run(entity, params);
                }
            }
        };
    }
}
