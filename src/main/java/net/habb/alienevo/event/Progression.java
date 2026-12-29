package net.habb.alienevo.event;

import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.Holder;

import java.util.Locale;

/** Ports of xp.js and attributes.js. */
final class Progression {
    private static final int MAX_LEVEL = 10;
    private static final String PROTOTYPE_POINTS = "AlienEvo.PrototypeSkillP";

    private Progression() {
    }

    /** Scoreboard prefix of an alien: its power path with a capital first letter. */
    static String scoreName(String power) {
        String path = power.substring(power.indexOf(':') + 1);
        return path.substring(0, 1).toUpperCase(Locale.ROOT) + path.substring(1);
    }

    /** A kill made while transformed gives that alien experience. */
    static void awardKill(ServerPlayer player, LivingEntity target) {
        int alien = Data.propInt(player, "omnitrix_cycle");
        String power = alien > 0 ? Codex.power(alien) : null;
        if (power == null || !Pal.hasPower(player, power)) {
            return;
        }
        String name = scoreName(power);
        var scoreboard = player.level().getScoreboard();
        if (scoreboard.getObjective(name + ".Level") == null || scoreboard.getObjective(name + ".XP") == null) {
            return;
        }
        int level = Game.score(player, name + ".Level");
        if (level >= MAX_LEVEL) {
            Game.setScore(player, name + ".XP", 0);
            return;
        }
        int xp = Game.score(player, name + ".XP") + Math.round(target.getMaxHealth() * 0.425F);
        Game.setScore(player, name + ".XP", xp);
        int needed = level == 0 ? 100 : 100 * level;
        if (xp < needed) {
            return;
        }
        int next = level + 1;
        Game.setScore(player, name + ".Level", Math.min(next, MAX_LEVEL));
        Game.setScore(player, name + ".XP", next >= MAX_LEVEL ? 0 : xp - needed);
        addIfPresent(player, name + ".SkillPoint");
        if (next >= MAX_LEVEL) {
            addIfPresent(player, PROTOTYPE_POINTS);
        }
        Game.sound(player, "minecraft:entity.player.levelup", SoundSource.AMBIENT, 2.0F, 1.0F);
    }

    private static void addIfPresent(ServerPlayer player, String objective) {
        if (player.level().getScoreboard().getObjective(objective) != null) {
            Game.addScore(player, objective, 1);
        }
    }

    /** Publishes the stats and nickname shown on the power screen. Runs once a second. */
    static void publishStats(ServerPlayer player) {
        stat(player, "current_attack", Attributes.ATTACK_DAMAGE, 1);
        stat(player, "current_hp", Attributes.MAX_HEALTH, 1);
        stat(player, "current_defense", Attributes.ARMOR, 1);
        stat(player, "current_toughness", Attributes.ARMOR_TOUGHNESS, 1);
        stat(player, "current_speed", Attributes.MOVEMENT_SPEED, 100);
        stat(player, "current_kb_res", Attributes.KNOCKBACK_RESISTANCE, 100);
        int alien = Data.propInt(player, "omnitrix_cycle");
        Data.setProp(player, "current_alien_nickname",
                alien > 0 ? Data.getString(player, "alienevo_" + alien, "") : "");
    }

    private static void stat(ServerPlayer player, String property, Holder<Attribute> attribute, int scale) {
        var instance = player.getAttribute(attribute);
        if (instance != null) {
            Data.setProp(player, property, (int) Math.round(instance.getValue() * scale));
        }
    }
}
