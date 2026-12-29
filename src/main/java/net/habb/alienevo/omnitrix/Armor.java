package net.habb.alienevo.omnitrix;

import net.habb.alienevo.util.Data;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Stores worn armour while transformed. Unlike the original, which rebuilt the items with a command,
 * the whole stack is serialised, so no item data can be lost.
 */
public final class Armor {
    private static final List<EquipmentSlot> SLOTS = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private Armor() {
    }

    private static String key(EquipmentSlot slot) {
        return slot.getName() + "ArmorStore";
    }

    public static void store(LivingEntity entity) {
        var ops = entity.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        boolean stored = false;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Tag tag = ItemStack.CODEC.encodeStart(ops, stack).result().orElse(null);
            if (tag != null) {
                Data.tag(entity).put(key(slot), tag);
                entity.setItemSlot(slot, ItemStack.EMPTY);
                stored = true;
            }
        }
        if (stored) {
            Data.putBool(entity, "hasStoredArmor", true);
        }
    }

    public static void retrieve(LivingEntity entity) {
        if (!Data.getBool(entity, "hasStoredArmor")) {
            return;
        }
        var ops = entity.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (EquipmentSlot slot : SLOTS) {
            Tag tag = Data.tag(entity).get(key(slot));
            if (tag != null) {
                ItemStack.CODEC.parse(ops, tag).result().ifPresent(stack -> entity.setItemSlot(slot, stack));
                Data.remove(entity, key(slot));
            }
        }
        Data.remove(entity, "hasStoredArmor");
    }
}
