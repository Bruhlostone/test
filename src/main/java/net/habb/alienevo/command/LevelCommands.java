package net.habb.alienevo.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/** Port of level_command.js: /maxaliens and /mastercontrol. */
public final class LevelCommands {
    private LevelCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("maxaliens")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(LevelCommands::maxAliens)));
        dispatcher.register(Commands.literal("mastercontrol")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(LevelCommands::masterControl)));
    }

    private static int maxAliens(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        int maxed = 0;
        for (int alien : Codex.ids()) {
            String power = Codex.power(alien);
            String path = power.substring(power.indexOf(':') + 1);
            String name = path.substring(0, 1).toUpperCase(Locale.ROOT) + path.substring(1);
            Game.setScore(player, name + ".Level", 10);
            Game.setScore(player, name + ".XP", 0);
            Game.addScore(player, name + ".SkillPoint", 10);
            Game.addScore(player, "AlienEvo.PrototypeSkillP", 1);
            maxed++;
        }
        Game.chat(player, "§a" + Component.translatable("command.maxaliens.alienevo.success",
                String.valueOf(maxed)).getString());
        return 1;
    }

    private static int masterControl(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Data.setProp(player, "watch_state", "default");
        player.addTag(Omnitrix.MASTER_CONTROL);
        Game.setScore(player, Omnitrix.TIMER, 0);
        Game.chat(player, "§e" + Component.translatable("command.mastercontrol.alienevo.unlock").getString());
        return 1;
    }
}
