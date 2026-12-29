package net.habb.alienevo.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.concurrent.ThreadLocalRandom;

/** Small helpers mirroring the KubeJS calls the original scripts made. */
public final class Game {
    private Game() {
    }

    // ---- sounds and messages ---------------------------------------------

    public static void sound(Entity at, String id, float volume, float pitch) {
        sound(at, id, at.getSoundSource(), volume, pitch);
    }

    public static void sound(Entity at, String id, SoundSource source, float volume, float pitch) {
        Identifier key = Identifier.parse(id);
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(key)
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(key));
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, source, volume, pitch);
    }

    public static void chat(Entity entity, String text) {
        if (entity instanceof ServerPlayer player) {
            player.sendSystemMessage(Component.literal(text));
        }
    }

    public static void actionBar(Entity entity, Component text) {
        if (entity instanceof ServerPlayer player) {
            player.sendOverlayMessage(text);
        }
    }

    // ---- movement --------------------------------------------------------

    /** Sends the entity's current motion to its own client. */
    public static void syncMotion(Entity entity) {
        if (entity instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetEntityMotionPacket(entity));
        }
    }

    // ---- commands --------------------------------------------------------

    /** Runs a command as the server, as KubeJS {@code server.runCommandSilent} did. */
    public static void command(Entity context, String command) {
        if (context.level() instanceof ServerLevel level) {
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        }
    }

    /** Runs a command as the entity itself, with its own permissions (KubeJS {@code entity.runCommandSilent}). */
    public static void commandAs(Entity entity, String command) {
        if (entity.level() instanceof ServerLevel level) {
            var source = entity instanceof ServerPlayer player
                    ? player.createCommandSourceStack()
                    : entity.createCommandSourceStackForNameResolution(level);
            level.getServer().getCommands().performPrefixedCommand(source.withSuppressedOutput(), command);
        }
    }

    // ---- scoreboard ------------------------------------------------------

    public static int score(Entity entity, String objective) {
        return score(entity, objective, 0);
    }

    public static int score(Entity entity, String objective, int fallback) {
        Scoreboard scoreboard = entity.level().getScoreboard();
        Objective found = scoreboard.getObjective(objective);
        if (found == null) {
            return fallback;
        }
        ReadOnlyScoreInfo info = scoreboard.getPlayerScoreInfo(entity, found);
        return info == null ? fallback : info.value();
    }

    /** Sets a score, creating the objective if a data pack has not already done so. */
    public static void setScore(Entity entity, String objective, int value) {
        Scoreboard scoreboard = entity.level().getScoreboard();
        Objective found = scoreboard.getObjective(objective);
        if (found == null) {
            found = scoreboard.addObjective(objective, ObjectiveCriteria.DUMMY, Component.literal(objective),
                    ObjectiveCriteria.RenderType.INTEGER, false, null);
        }
        scoreboard.getOrCreatePlayerScore(entity, found).set(value);
    }

    public static void addScore(Entity entity, String objective, int amount) {
        setScore(entity, objective, score(entity, objective) + amount);
    }

    // ---- misc ------------------------------------------------------------

    public static double random() {
        return ThreadLocalRandom.current().nextDouble();
    }

    /** Uniform integer in [0, bound). */
    public static int randomInt(int bound) {
        return ThreadLocalRandom.current().nextInt(bound);
    }
}
