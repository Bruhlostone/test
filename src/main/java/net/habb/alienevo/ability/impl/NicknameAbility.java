package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.util.Data;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.function.BiConsumer;

/**
 * Shows the per-alien nickname while transformed. The original used Palladium's name_change over script data.
 * The name is applied on both sides so that name tags follow it.
 */
public final class NicknameAbility {
    public static final String ACTIVE = "activeNickname";

    private NicknameAbility() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("nickname", new Behaviour() {
            @Override
            public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
                apply(entity, enabled ? attachment(params) : null);
            }

            @Override
            public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                apply(entity, null);
            }

            @Override
            public void clientTick(LivingEntity entity, Params params, boolean enabled) {
                apply(entity, enabled ? attachment(params) : null);
            }

            @Override
            public void clientLastTick(LivingEntity entity) {
                apply(entity, null);
            }
        });
    }

    private static String attachment(Params params) {
        String id = params.getString("attachment", "");
        return id.substring(id.indexOf(':') + 1);
    }

    /** Sets or clears the shown name; refreshes only when it changes. */
    public static void apply(LivingEntity entity, String property) {
        if (!(entity instanceof Player player)) {
            return;
        }
        String wanted = property == null || property.isEmpty() ? "" : Data.propString(player, property);
        if (!wanted.equals(Data.getString(player, ACTIVE, ""))) {
            Data.putString(player, ACTIVE, wanted);
            player.refreshDisplayName();
        }
    }
}
