package net.habb.alienevo.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Port of playlist_command.js and the silcolor command. */
public final class PlaylistCommands {
    private static final String SELECTED = "omnitrix_cycle";

    private static final SuggestionProvider<CommandSourceStack> ALIENS = (context, builder) -> {
        String[] parts = context.getInput().split(" ");
        String typed = parts.length == 0 ? "" : parts[parts.length - 1].toLowerCase(Locale.ROOT);
        Codex.ids().stream()
                .map(Codex::power)
                .sorted(Comparator.<String, Boolean>comparing(name -> !name.toLowerCase(Locale.ROOT).startsWith(typed))
                        .thenComparing(Comparator.naturalOrder()))
                .forEach(builder::suggest);
        return builder.buildFuture();
    };

    private PlaylistCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("alienevoplaylist")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("entity", EntityArgument.player())
                        .then(Commands.argument("playlist", IntegerArgumentType.integer())
                                .then(Commands.argument("slot", IntegerArgumentType.integer())
                                        .then(Commands.argument("alien", IdentifierArgument.id())
                                                .suggests(ALIENS)
                                                .executes(PlaylistCommands::set))))));

        dispatcher.register(Commands.literal("alienevorandomize")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("entity", EntityArgument.player())
                        .then(Commands.argument("playlist", IntegerArgumentType.integer())
                                .executes(PlaylistCommands::randomize))));

        dispatcher.register(Commands.literal("alienautoadd")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("entity", EntityArgument.player())
                        .then(Commands.argument("alien", IdentifierArgument.id())
                                .suggests(ALIENS)
                                .executes(PlaylistCommands::autoAdd))));

        dispatcher.register(Commands.literal("alienremoveall")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("entity", EntityArgument.player())
                        .executes(PlaylistCommands::removeAll)));

        dispatcher.register(Commands.literal("setuniform")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("entity", EntityArgument.player())
                        .then(Commands.argument("uniform", StringArgumentType.string())
                                .executes(PlaylistCommands::setUniform))));

        dispatcher.register(Commands.literal("silcolor")
                .then(Commands.argument("hexColor", StringArgumentType.string())
                        .executes(PlaylistCommands::silColor)));
    }

    private static String text(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static void success(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(message), true);
    }

    private static int failure(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int findAlien(Identifier alien) {
        for (int id : Codex.ids()) {
            String name = Codex.power(id);
            if (name.equalsIgnoreCase(alien.toString()) || name.equalsIgnoreCase(alien.getPath())) {
                return id;
            }
        }
        return -1;
    }

    /** Puts an alien in a slot and brings the GUI attachments up to date. */
    private static void assign(ServerPlayer target, int playlist, int slot, int alien) {
        Omnitrix.store(target, playlist, slot, alien);
        if (playlist != Omnitrix.playlist(target)) {
            Omnitrix.select(target, playlist, slot);
            Omnitrix.publishSlots(target, playlist);
            Data.setProp(target, SELECTED, Omnitrix.alienIn(target, playlist, slot));
        } else {
            Data.setProp(target, "alien_evo_slot_" + slot, alien);
            if (Data.getInt(target, Omnitrix.CURRENT_SLOT) == slot) {
                Data.setProp(target, SELECTED, alien);
            }
        }
    }

    private static void clearExisting(ServerPlayer target, int alien) {
        Omnitrix.Slot existing = Omnitrix.find(target, alien);
        if (existing != null) {
            Omnitrix.store(target, existing.playlist(), existing.slot(), 0);
        }
    }

    private static int set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "entity");
        int playlist = IntegerArgumentType.getInteger(context, "playlist");
        int slot = IntegerArgumentType.getInteger(context, "slot");
        Identifier name = IdentifierArgument.getId(context, "alien");
        if (playlist < 1 || playlist > 10 || slot < 1 || slot > 10) {
            return failure(context, text("command.playlist.alienevo.fail"));
        }
        int alien = findAlien(name);
        if (alien == -1) {
            return failure(context, text("command.playlist.alienevo.unknown_alien") + " " + name);
        }
        clearExisting(target, alien);
        assign(target, playlist, slot, alien);
        success(context, "§a§l" + text("command.playlist.alienevo.alienset") + " §r§b" + name + " §7("
                + text("command.playlist.alienevo.id") + " §f" + alien + "§7)\n§7"
                + text("command.playlist.alienevo.playlist") + " §f" + playlist + "§7, "
                + text("command.playlist.alienevo.slot") + " §f" + slot + "\n§7"
                + text("command.playlist.alienevo.player") + " §f" + target.getGameProfile().name());
        return 1;
    }

    private static int autoAdd(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "entity");
        Identifier name = IdentifierArgument.getId(context, "alien");
        int alien = findAlien(name);
        if (alien == -1) {
            return failure(context, text("command.playlist.alienevo.unknown_alien") + " " + name);
        }
        clearExisting(target, alien);
        Omnitrix.Slot free = Omnitrix.find(target, 0);
        if (free == null) {
            free = new Omnitrix.Slot(1, 1);
            success(context, text("command.autoadd.alienevo.fail"));
        }
        assign(target, free.playlist(), free.slot(), alien);
        success(context, "§a§l" + text("command.autoadd.alienevo.alien_added") + " §r§b" + name + " §7("
                + text("command.playlist.alienevo.id") + " §f" + alien + "§7)\n§7"
                + text("command.autoadd.alienevo.assigned") + " §f" + free.playlist() + "§7, "
                + text("command.playlist.alienevo.slot") + " §f" + free.slot() + "\n§7"
                + text("command.playlist.alienevo.player") + " §f" + target.getGameProfile().name());
        return 1;
    }

    private static int randomize(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "entity");
        int playlist = IntegerArgumentType.getInteger(context, "playlist");
        if (playlist < 1 || playlist > 10) {
            return failure(context, text("command.playlist.alienevo.fail"));
        }
        if (Codex.ids().isEmpty()) {
            return failure(context, text("command.playlist.alienevo.no_aliens"));
        }
        List<Integer> pool = new ArrayList<>();
        List<String> used = new ArrayList<>();
        for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
            if (pool.isEmpty()) {
                pool.addAll(Codex.ids());
                Collections.shuffle(pool);
            }
            int alien = pool.remove(0);
            Omnitrix.store(target, playlist, slot, alien);
            used.add(Codex.power(alien) + " (" + text("command.playlist.alienevo.id") + " " + alien + ")");
        }
        Omnitrix.select(target, playlist, 1);
        // As in the original, only the selected alien is published, not the ten slot attachments.
        int first = Omnitrix.alienIn(target, playlist, 1);
        if (first > 0) {
            Data.setProp(target, SELECTED, first);
        }
        success(context, text("command.playlist.alienevo.playlist_randomized", String.valueOf(playlist),
                target.getGameProfile().name()) + "\n§7" + text("command.playlist.alienevo.aliens_in_playlist")
                + " §f" + String.join("§7, §f", used));
        return 1;
    }

    private static int removeAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "entity");
        int count = 0;
        for (int playlist = 1; playlist <= Omnitrix.PLAYLISTS; playlist++) {
            for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
                if (Omnitrix.alienIn(target, playlist, slot) != 0) {
                    count++;
                    Omnitrix.store(target, playlist, slot, 0);
                }
            }
        }
        for (int slot = 1; slot <= Omnitrix.SLOTS; slot++) {
            Data.setProp(target, "alien_evo_slot_" + slot, 0);
        }
        Data.setProp(target, SELECTED, 0);
        Data.putInt(target, Omnitrix.CURRENT_SLOT, 1);
        success(context, text("command.removeall.alienevo.success", String.valueOf(count)) + "\n§7"
                + text("command.playlist.alienevo.player") + " §f" + target.getGameProfile().name());
        return count;
    }

    private static int setUniform(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "entity");
        String uniform = StringArgumentType.getString(context, "uniform");
        Data.setProp(target, "uniform", uniform);
        success(context, text("command.setuniform.alienevo.success", uniform) + "\n§7"
                + text("command.playlist.alienevo.player") + " §f" + target.getGameProfile().name());
        return 1;
    }

    private static int silColor(CommandContext<CommandSourceStack> context) {
        ServerPlayer target = context.getSource().getPlayer();
        if (target == null) {
            return failure(context, text("command.silcolor.alienevo.fail_player"));
        }
        String colour = StringArgumentType.getString(context, "hexColor");
        if (!colour.matches("#?[0-9A-Fa-f]{6}")) {
            return failure(context, text("command.silcolor.alienevo.fail_color"));
        }
        colour = colour.toLowerCase(Locale.ROOT).replace("#", "");
        Data.setProp(target, "sil_color", colour);
        Game.chat(target, "§a§l" + text("command.silcolor.alienevo.success") + " §r" + colour);
        return 1;
    }
}
