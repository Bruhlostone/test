package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.BiConsumer;

/** Cycling the dial and playlists (omnitrix_cycle.js, playlist_cycle.js, cycle_sounds.js). */
public final class DialAbilities {
    private static final int PLAYLIST_WRAP = 100;
    private static final String ANIMATION_COOLDOWN = "omnitrix_cycle_cooldown";

    private DialAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("omnitrix_cycle_next", Behaviour.whileEnabled((entity, params) -> cycle(entity, params, 1)));
        out.accept("omnitrix_cycle_previous", Behaviour.whileEnabled((entity, params) -> cycle(entity, params, -1)));
        out.accept("omnitrix_cycle_playlists", Behaviour.whileEnabled(DialAbilities::cyclePlaylists));
        out.accept("omnitrix_cycle_next_animated", Behaviour.whileEnabled(DialAbilities::cycleAnimated));
        out.accept("omnitrix_cycle_sounds", Behaviour.whileEnabled(DialAbilities::cycleSound));
    }

    private static void cycle(LivingEntity entity, Params params, int direction) {
        publishDial(entity, params);
        if (advance(entity, params.getString("property", "omnitrix_cycle"), direction)) {
            publishDial(entity, params);
        }
        String sound = params.getString("cycle_sound", "prototype_cycle_1");
        if (params.getBool("use_multiple_sounds", false)) {
            int choice = Game.randomInt(4);
            if (choice > 0) {
                sound = params.getString("alt_sound_" + choice, "prototype_cycle_" + (choice + 1));
            }
        }
        float pitch = params.getBool("randomize_pitch", false) ? (float) (0.85 + Game.random() * 0.25) : 1.0F;
        Game.sound(entity, "alienevo:" + sound, 0.7F, pitch);
    }

    /** Moves the selection to the next filled slot. Returns false if the playlist is empty. */
    private static boolean advance(LivingEntity entity, String property, int direction) {
        int playlist = Omnitrix.playlist(entity);
        int next = Omnitrix.nextFilledSlot(entity, playlist, Omnitrix.slot(entity), direction);
        if (next < 0) {
            return false;
        }
        Omnitrix.select(entity, playlist, next);
        Data.setProp(entity, property, Omnitrix.alienIn(entity, playlist, next));
        return true;
    }

    /** Publishes the playlist, the selected alien and its two neighbours on each side. */
    private static void publishDial(LivingEntity entity, Params params) {
        int playlist = Omnitrix.playlist(entity);
        int slot = Omnitrix.slot(entity);
        Omnitrix.select(entity, playlist, slot);
        Omnitrix.publishSlots(entity, playlist);
        Data.setProp(entity, "omnitrix_cycle", Omnitrix.alienIn(entity, playlist, slot));

        int next = Omnitrix.nextFilledSlot(entity, playlist, slot, 1);
        int previous = Omnitrix.nextFilledSlot(entity, playlist, slot, -1);
        publishNeighbour(entity, params, "next_property", "omnitrix_next_alien", playlist, next);
        publishNeighbour(entity, params, "next_next_property", "omnitrix_next_next_alien", playlist,
                Omnitrix.nextFilledSlot(entity, playlist, next, 1));
        publishNeighbour(entity, params, "prev_property", "omnitrix_prev_alien", playlist, previous);
        publishNeighbour(entity, params, "prev_prev_property", "omnitrix_prev_prev_alien", playlist,
                Omnitrix.nextFilledSlot(entity, playlist, previous, -1));
    }

    private static void publishNeighbour(LivingEntity entity, Params params, String key, String fallback,
                                         int playlist, int slot) {
        Data.setProp(entity, params.getString(key, fallback),
                slot < 0 ? 0 : Omnitrix.alienIn(entity, playlist, slot));
    }

    private static void cyclePlaylists(LivingEntity entity, Params params) {
        int direction = params.getString("cycle_direction", "right").equals("right") ? 1 : -1;
        int start = Omnitrix.playlist(entity);
        int playlist = start;
        do {
            playlist += direction;
            if (playlist > PLAYLIST_WRAP) {
                playlist = 1;
            }
            if (playlist < 1) {
                playlist = PLAYLIST_WRAP;
            }
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                int alien = Omnitrix.alienIn(entity, playlist, slot);
                if (alien > 0) {
                    Omnitrix.select(entity, playlist, slot);
                    if (params.getBool("update_main_property", false)) {
                        Data.setProp(entity, params.getString("property", "omnitrix_cycle"), alien);
                    }
                    Omnitrix.publishSlots(entity, playlist);
                    return;
                }
            }
        } while (playlist != start);
    }

    private static void cycleAnimated(LivingEntity entity, Params params) {
        int cooldown = Data.getInt(entity, ANIMATION_COOLDOWN);
        if (cooldown <= 0) {
            advance(entity, params.getString("property", "omnitrix_cycle"), 1);
            Data.putInt(entity, ANIMATION_COOLDOWN, 5);
        } else {
            Data.putInt(entity, ANIMATION_COOLDOWN, cooldown - 1);
        }
    }

    private static void cycleSound(LivingEntity entity, Params params) {
        String sound = params.getString("cycle_sound", "prototype_cycle_1");
        if (params.getBool("use_multiple_sounds", true)) {
            int choice = Game.randomInt(4);
            if (choice > 0) {
                sound = params.getString("alt_sound_" + choice, "prototype_cycle_" + (choice + 1));
            }
        }
        Game.sound(entity, "alienevo:" + sound,
                params.getFloat("sound_volume", 1.0F), params.getFloat("sound_pitch", 1.0F));
    }
}
