package net.habb.alienevo.omnitrix;

import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/** State shared by every Omnitrix ability. Persistent data keys match the original scripts. */
public final class Omnitrix {
    public static final int PLAYLISTS = 10;
    public static final int SLOTS = 10;
    public static final String CURRENT_PLAYLIST = "current_playlist";
    public static final String CURRENT_SLOT = "current_alien_slot";
    public static final String MASTER_CONTROL = "AlienEvo.MasterControl";
    public static final String TRANSFORMATION = "AlienEvo.Transformation";
    public static final String TIMER = "AlienEvo.Timer";

    private Omnitrix() {
    }

    public record Slot(int playlist, int slot) {
    }

    public static String key(int playlist, int slot) {
        return "alienevo.alien_" + playlist + "_" + slot;
    }

    public static int alienIn(Entity entity, int playlist, int slot) {
        return Data.getInt(entity, key(playlist, slot));
    }

    public static void store(Entity entity, int playlist, int slot, int alien) {
        Data.putInt(entity, key(playlist, slot), alien);
    }

    public static int playlist(Entity entity) {
        int value = Data.getInt(entity, CURRENT_PLAYLIST);
        return value == 0 ? 1 : value;
    }

    public static int slot(Entity entity) {
        int value = Data.getInt(entity, CURRENT_SLOT);
        return value == 0 ? 1 : value;
    }

    public static void select(Entity entity, int playlist, int slot) {
        Data.putInt(entity, CURRENT_PLAYLIST, playlist);
        Data.putInt(entity, CURRENT_SLOT, slot);
    }

    public static int selectedAlien(Entity entity) {
        return alienIn(entity, playlist(entity), slot(entity));
    }

    public static boolean hasMasterControl(Entity entity) {
        return entity.entityTags().contains(MASTER_CONTROL);
    }

    public static String watch(Entity entity) {
        String watch = Data.propString(entity, "watch");
        return watch.isEmpty() ? "prototype" : watch;
    }

    public static String watchPower(Entity entity) {
        String namespace = Data.propString(entity, "watch_namespace");
        return (namespace.isEmpty() ? "alienevo" : namespace) + ":" + watch(entity) + "_omnitrix";
    }

    public static boolean isTransformed(LivingEntity entity) {
        int alien = Data.propInt(entity, "omnitrix_cycle");
        String power = alien > 0 ? Codex.power(alien) : null;
        return power != null && Pal.hasPower(entity, power);
    }

    /** Publishes the slots of a playlist to the attachments the GUI reads. */
    public static void publishSlots(Entity entity, int playlist) {
        for (int slot = 1; slot <= SLOTS; slot++) {
            Data.setProp(entity, "alien_evo_slot_" + slot, alienIn(entity, playlist, slot));
        }
    }

    /** The next filled slot in a direction, wrapping; the first filled slot if {@code start} is empty; -1 if none. */
    public static int nextFilledSlot(Entity entity, int playlist, int start, int direction) {
        List<Integer> filled = new ArrayList<>();
        for (int slot = 1; slot <= SLOTS; slot++) {
            if (alienIn(entity, playlist, slot) != 0) {
                filled.add(slot);
            }
        }
        if (filled.isEmpty()) {
            return -1;
        }
        int index = filled.indexOf(start);
        if (index < 0) {
            return filled.get(0);
        }
        return filled.get(Math.floorMod(index + direction, filled.size()));
    }

    /** First slot holding an alien, searching every playlist in order. */
    public static Slot find(Entity entity, int alien) {
        for (int playlist = 1; playlist <= PLAYLISTS; playlist++) {
            for (int slot = 1; slot <= SLOTS; slot++) {
                if (alienIn(entity, playlist, slot) == alien) {
                    return new Slot(playlist, slot);
                }
            }
        }
        return null;
    }

    /** A random filled slot found within 50 tries, or {@code null}. */
    public static Slot randomFilled(Entity entity) {
        for (int attempt = 0; attempt < 50; attempt++) {
            Slot pick = new Slot(1 + Game.randomInt(PLAYLISTS), 1 + Game.randomInt(SLOTS));
            if (alienIn(entity, pick.playlist(), pick.slot()) > 0) {
                return pick;
            }
        }
        return null;
    }
}
