package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;

/**
 * Inserting and ejecting colour modules (color_modules.js). The original jar registers no
 * alienevo:color_module_* items (their lines are commented out), so this only acts if another pack adds them.
 */
public final class ColorModuleAbilities {
    private static final String PREFIX = "color_module_";

    private ColorModuleAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("glow_color_module", module("AlienEvo.Color"));
        out.accept("primary_color_module", module("AlienEvo.PrimaryColor"));
        out.accept("secondary_color_module", module("AlienEvo.SecondaryColor"));
    }

    private static Behaviour module(String property) {
        return Behaviour.whileEnabled((entity, params) -> swap(entity, property));
    }

    private static void swap(LivingEntity entity, String property) {
        ItemStack held = entity.getMainHandItem();
        String current = Data.propString(entity, property);
        if (held.isEmpty()) {
            if (!current.isEmpty() && !current.equals("default")) {
                give(entity, current);
                Data.setProp(entity, property, "default");
                Game.sound(entity, "minecraft:block.beacon.deactivate", 0.5F, 1.5F);
            }
            return;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (!id.getNamespace().equals("alienevo") || !id.getPath().startsWith(PREFIX)) {
            return;
        }
        String colour = id.getPath().substring(PREFIX.length());
        if (colour.equals(current)) {
            return;
        }
        Data.setProp(entity, property, colour);
        Game.sound(entity, "alienevo:color_module_insert", 1.0F, 1.0F);
        held.shrink(1);
        if (!current.isEmpty()) {
            give(entity, current);
        }
    }

    private static void give(LivingEntity entity, String colour) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("alienevo", PREFIX + colour));
        ItemStack stack = new ItemStack(item);
        if (!stack.isEmpty()) {
            entity.setItemInHand(InteractionHand.MAIN_HAND, stack);
        }
    }
}
