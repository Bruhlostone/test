package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.omnitrix.Armor;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/** transform.js and slot_transform.js. Both act when the ability is released. */
public final class TransformAbilities {
    static final String BUBBLE = "alienevo:transform_bubble";
    static final String TIMEOUT_BUBBLE = "alienevo:transform_bubble_tout";

    private TransformAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("omnitrix_transform", onRelease(TransformAbilities::transform));
        out.accept("omnitrix_transform_slot", onRelease(TransformAbilities::transformSlot));
    }

    private static Behaviour onRelease(Behaviour.Enabled action) {
        return new Behaviour() {
            @Override
            public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                action.run(entity, params);
            }
        };
    }

    // ---- omnitrix_transform ----------------------------------------------

    private static void transform(LivingEntity entity, Params params) {
        boolean masterControl = Omnitrix.hasMasterControl(entity);
        int selected = Omnitrix.selectedAlien(entity);
        if (masterControl) {
            if (Game.randomInt(500) == 0 && unlockAndTransform(entity, params)) {
                return;
            }
        } else if (params.getBool("use_randomizer", true)) {
            int unlockRoll = Game.randomInt(500);
            int randomRoll = Game.randomInt(5);
            if (unlockRoll == 0 && params.getBool("use_rarity_unlock", true) && unlockAndTransform(entity, params)) {
                return;
            }
            if (randomRoll == 0) {
                Omnitrix.Slot pick = Omnitrix.randomFilled(entity);
                if (pick != null) {
                    Omnitrix.select(entity, pick.playlist(), pick.slot());
                    selectAndBecome(entity, params, Omnitrix.alienIn(entity, pick.playlist(), pick.slot()));
                    return;
                }
            }
        }
        if (selected >= 1) {
            selectAndBecome(entity, params, selected);
        }
    }

    private static boolean unlockAndTransform(LivingEntity entity, Params params) {
        Set<Integer> owned = new HashSet<>();
        for (int playlist = 1; playlist <= Omnitrix.PLAYLISTS; playlist++) {
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                owned.add(Omnitrix.alienIn(entity, playlist, slot));
            }
        }
        List<Integer> locked = new ArrayList<>(Codex.ids());
        locked.removeIf(id -> owned.contains(id) || !Codex.isRandomlyUnlockable(id));
        if (locked.isEmpty()) {
            return false;
        }
        Omnitrix.Slot empty = nearestEmptySlot(entity);
        if (empty == null) {
            return false;
        }
        int alien = locked.get(Game.randomInt(locked.size()));
        Omnitrix.store(entity, empty.playlist(), empty.slot(), alien);
        Omnitrix.select(entity, empty.playlist(), empty.slot());
        selectAndBecome(entity, params, alien);
        return true;
    }

    private static Omnitrix.Slot nearestEmptySlot(LivingEntity entity) {
        int current = Omnitrix.playlist(entity);
        for (int offset = 0; offset <= Omnitrix.PLAYLISTS; offset++) {
            // offset 0 is the current playlist, then 1..10 in order
            int playlist = offset == 0 ? current : offset;
            if (offset != 0 && playlist == current) {
                continue;
            }
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                if (Omnitrix.alienIn(entity, playlist, slot) == 0) {
                    return new Omnitrix.Slot(playlist, slot);
                }
            }
        }
        return null;
    }

    private static void selectAndBecome(LivingEntity entity, Params params, int alien) {
        Data.setProp(entity, params.getString("property", "omnitrix_cycle"), alien);
        String power = Codex.power(alien);
        if (power == null) {
            return;
        }
        String sound = transformSound(entity, params);
        selectSlotOf(entity, alien);
        Pal.removePower(entity, Omnitrix.watchPower(entity));
        Pal.addPower(entity, power);
        Pal.addPower(entity, BUBBLE);
        Game.sound(entity, "alienevo:" + sound + "_transform", 1.0F, 1.0F);
    }

    private static String transformSound(LivingEntity entity, Params params) {
        String primary = params.getString("transform_sound", "prototype");
        if (!params.getBool("use_multiple_sounds", false)) {
            return primary;
        }
        int choice = Game.randomInt(Omnitrix.hasMasterControl(entity) ? 3 : 2);
        return switch (choice) {
            case 1 -> params.getString("alt_sound_1", "omnitrix");
            case 2 -> params.getString("alt_sound_2", "alien_force");
            default -> primary;
        };
    }

    private static void selectSlotOf(LivingEntity entity, int alien) {
        Omnitrix.Slot found = Omnitrix.find(entity, alien);
        if (found != null) {
            Omnitrix.select(entity, found.playlist(), found.slot());
        }
    }

    // ---- omnitrix_transform_slot -----------------------------------------

    private static void transformSlot(LivingEntity entity, Params params) {
        String property = params.getString("property", "omnitrix_cycle");
        if (params.getBool("remove_alien", false)) {
            removeAlien(entity, property);
            return;
        }
        int target = params.getInt("target_slot", 0);
        if (target == 0) {
            // With master control the original called a function that its file did not define,
            // so nothing happened. Kept as it behaved.
            if (!Omnitrix.hasMasterControl(entity)) {
                slotRandom(entity, property);
            }
        } else {
            toSlot(entity, property, target);
        }
    }

    private static void removeAlien(LivingEntity entity, String property) {
        int current = Data.propInt(entity, property);
        boolean bubble = Pal.hasPower(entity, BUBBLE);
        if (!bubble && current <= 0) {
            return;
        }
        Set<String> namespaces = new HashSet<>();
        namespaces.add("alienevo_aliens");
        String power = current > 0 ? Codex.power(current) : null;
        if (power != null) {
            namespaces.add(power.substring(0, power.indexOf(':')));
        }
        Pal.removeNamespaces(entity, namespaces);
        if (bubble) {
            Pal.removePower(entity, BUBBLE);
            Pal.removePower(entity, TIMEOUT_BUBBLE);
        }
        Data.setProp(entity, property, 0);
        Pal.addPower(entity, Omnitrix.watchPower(entity));
        Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_detransform", 1.0F, 1.0F);
    }

    private static void toSlot(LivingEntity entity, String property, int target) {
        boolean masterControl = Omnitrix.hasMasterControl(entity);
        if (Game.score(entity, Omnitrix.TIMER) >= 5500 && !masterControl) {
            Game.chat(entity, "§c[Omnitrix] §fNot enough charge for transformation. Recharge required.");
            return;
        }
        int playlist = Omnitrix.playlist(entity);
        int slot = Math.max(1, Math.min(Omnitrix.SLOTS, target));
        int alien = Omnitrix.alienIn(entity, playlist, slot);
        boolean transformed = Omnitrix.isTransformed(entity);
        if (transformed && alien == Data.propInt(entity, property)) {
            Game.chat(entity, "§e[Omnitrix] §fAlready transformed into this alien.");
            Data.setProp(entity, "quick_change_wheel", "disabled");
            return;
        }
        if (alien < 1) {
            Game.chat(entity, "§c[Omnitrix] §fNo alien DNA detected in the selected slot.");
            Data.setProp(entity, "quick_change_wheel", "disabled");
            return;
        }
        Data.putInt(entity, Omnitrix.CURRENT_SLOT, slot);
        if (!transformed) {
            Armor.store(entity);
        }
        if (!masterControl) {
            Game.addScore(entity, Omnitrix.TIMER, 500);
            if (Game.randomInt(100) < 20) {
                slotRandom(entity, property);
                return;
            }
        }
        Data.setProp(entity, property, alien);
        slotBecome(entity, property, alien);
    }

    private static void slotRandom(LivingEntity entity, String property) {
        int selected = Omnitrix.selectedAlien(entity);
        if (Game.randomInt(100) < 20) {
            Omnitrix.Slot pick = Omnitrix.randomFilled(entity);
            if (pick != null) {
                Omnitrix.select(entity, pick.playlist(), pick.slot());
                selected = Omnitrix.alienIn(entity, pick.playlist(), pick.slot());
            }
        }
        if (selected > 0) {
            Data.setProp(entity, property, selected);
            slotBecome(entity, property, selected);
        }
    }

    private static void slotBecome(LivingEntity entity, String property, int alien) {
        String power = Codex.power(alien);
        if (power == null) {
            return;
        }
        boolean bubble = Pal.hasPower(entity, BUBBLE);
        boolean alreadyHad = Pal.hasPower(entity, power);

        Set<String> namespaces = new HashSet<>();
        namespaces.add("alienevo_aliens");
        namespaces.add(power.substring(0, power.indexOf(':')));
        for (int playlist = 1; playlist <= Omnitrix.PLAYLISTS; playlist++) {
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                String stored = Codex.power(Omnitrix.alienIn(entity, playlist, slot));
                // alien 0 is "alienevo:null"; it must not drag the addon's own powers in
                if (stored != null && !stored.equals("alienevo:null")) {
                    namespaces.add(stored.substring(0, stored.indexOf(':')));
                }
            }
        }
        Pal.removeNamespaces(entity, namespaces);
        if (bubble) {
            Pal.removePower(entity, BUBBLE);
            Pal.removePower(entity, TIMEOUT_BUBBLE);
        }
        selectSlotOf(entity, alien);
        Data.setProp(entity, property, alien);
        Pal.removePower(entity, Omnitrix.watchPower(entity));
        Pal.addPower(entity, power);
        if (!alreadyHad) {
            Data.setProp(entity, "quick_change_wheel", "disabled");
            Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_transform", 1.0F, 1.0F);
            Pal.addPower(entity, BUBBLE);
        }
    }
}
