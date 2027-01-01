package net.habb.alienevo.event;

import com.google.gson.JsonElement;
import net.habb.alienevo.ability.impl.NicknameAbility;
import net.habb.alienevo.command.LevelCommands;
import net.habb.alienevo.command.PlaylistCommands;
import net.habb.alienevo.command.ScaleCompat;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.habb.alienevo.util.Res;
import net.habb.alienevo.util.Scheduler;
import net.habb.alienevo.util.ScoreMirror;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Set;

/** Ports of the KubeJS server event scripts. */
public final class ServerEvents {
    private static final Set<String> CRYSTAL_BLOCKS =
            Set.of("alienevo:smooth_crystal_block", "alienevo:crystal_block");
    private static final Set<String> NO_KNOCKBACK = Set.of("minecraft:item", "minecraft:item_frame",
            "minecraft:glow_item_frame", "minecraft:armor_stand");

    private static final String SEAT = "alienevo.vulp.ride";
    private static final String RIDDEN = "alienevo.vulpimancer.ridden";

    private ServerEvents() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ServerEvents::aboutToStart);
        NeoForge.EVENT_BUS.addListener(ServerEvents::started);
        NeoForge.EVENT_BUS.addListener(ServerEvents::stopped);
        NeoForge.EVENT_BUS.addListener(ServerEvents::serverTick);
        NeoForge.EVENT_BUS.addListener(ServerEvents::playerTick);
        NeoForge.EVENT_BUS.addListener(ServerEvents::loggedIn);
        NeoForge.EVENT_BUS.addListener(ServerEvents::cloned);
        NeoForge.EVENT_BUS.addListener(ServerEvents::nameFormat);
        NeoForge.EVENT_BUS.addListener(ServerEvents::incomingDamage);
        NeoForge.EVENT_BUS.addListener(ServerEvents::death);
        NeoForge.EVENT_BUS.addListener(ServerEvents::leftClickBlock);
        NeoForge.EVENT_BUS.addListener(ServerEvents::commands);
        NeoForge.EVENT_BUS.addListener(ServerEvents::interact);
        NeoForge.EVENT_BUS.addListener(ServerEvents::rideTick);
    }

    private static void aboutToStart(ServerAboutToStartEvent event) {
        Pal.allowStackedSuperpowers();
    }

    private static void started(ServerStartedEvent event) {
        Scoreboard scoreboard = event.getServer().getScoreboard();
        for (JsonElement element : Res.json("/data/alienevo/tracked_scores.json").getAsJsonObject()
                .getAsJsonArray("objectives")) {
            String name = element.getAsString();
            if (scoreboard.getObjective(name) == null) {
                scoreboard.addObjective(name, ObjectiveCriteria.DUMMY, Component.literal(name),
                        ObjectiveCriteria.RenderType.INTEGER, false, null);
            }
        }
    }

    private static void stopped(ServerStoppedEvent event) {
        Scheduler.clear();
    }

    private static void serverTick(ServerTickEvent.Post event) {
        Scheduler.onServerTick(event);
        if (event.getServer().getTickCount() % 20 == 0) {
            event.getServer().getPlayerList().getPlayers().forEach(Progression::publishStats);
        }
    }

    private static void commands(RegisterCommandsEvent event) {
        PlaylistCommands.register(event.getDispatcher());
        ScaleCompat.registerCommand(event.getDispatcher());
        LevelCommands.register(event.getDispatcher());
    }

    /** The original client sent packets for this; the server already knows the jump input. */
    private static void playerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            int jumping = player.getLastClientInput().jump() ? 1 : 0;
            if (Game.score(player, "AlienEvo.Jump") != jumping) {
                Game.setScore(player, "AlienEvo.Jump", jumping);
            }
            ScoreMirror.update(player);
        }
    }

    private static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Data.initDefaults(event.getEntity());
        for (int alien : Codex.ids()) {
            String key = "alienevo_" + alien;
            if (!Data.has(event.getEntity(), key)) {
                Data.putString(event.getEntity(), key, "species.alienevo_aliens." + alien);
            }
        }
    }

    private static void cloned(PlayerEvent.Clone event) {
        Data.copy(event.getOriginal(), event.getEntity());
    }

    private static void nameFormat(PlayerEvent.NameFormat event) {
        String nickname = Data.getString(event.getEntity(), NicknameAbility.ACTIVE, "");
        if (!nickname.isEmpty()) {
            event.setDisplayname(Component.literal(nickname));
        }
    }

    private static boolean fallImmune(LivingEntity entity, String alien, double limit) {
        return entity.fallDistance < limit
                && Pal.isAbilityEnabled(entity, "alienevo_aliens:" + alien, alien + "_loop");
    }

    private static void incomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        var source = event.getSource();
        if (source.is(DamageTypes.FALL) && entity instanceof ServerPlayer) {
            if (fallImmune(entity, "pyronite", 30) || fallImmune(entity, "vulpimancer", 20)
                    || fallImmune(entity, "kineceleran", 15) || fallImmune(entity, "piscciss_volann", 20)) {
                event.setCanceled(true);
            }
        } else if ((source.is(DamageTypes.LIGHTNING_BOLT) || source.is(DamageTypes.FIREBALL)
                || source.is(DamageTypes.MAGIC)) && Pal.hasPower(entity, "alienevo_aliens:crystalsapien")) {
            event.setCanceled(true);
        }
    }

    private static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && (failsafe(player, event) || revertInsteadOfDying(player))) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer killer) {
            Progression.awardKill(killer, event.getEntity());
        }
    }

    /** The prototype Omnitrix saves its wearer once every 15 minutes. */
    private static boolean failsafe(ServerPlayer player, LivingDeathEvent event) {
        ServerLevel level = player.level();
        if (level.getGameTime() < Data.getInt(player, "totemCooldown")
                || !Pal.hasPower(player, "alienevo:prototype_omnitrix")
                || !Pal.isAbilityUnlocked(player, "alienevo:prototype_omnitrix", "failsafe_unlock")
                || event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return false;
        }
        Data.putInt(player, "totemCooldown", (int) level.getGameTime() + 18000);
        Game.setScore(player, "AlienEvo.Timer", 2);

        AABB box = AABB.ofSize(player.position(), 20, 20, 20);
        for (Entity target : level.getEntities(player, box)) {
            if (NO_KNOCKBACK.contains(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString())) {
                continue;
            }
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 0) {
                double multiplier = 3 / distance;
                target.push(dx * multiplier, 0.4, dz * multiplier);
                Game.syncMotion(target);
            }
        }

        Pal.addPower(player, "alienevo:transform_bubble");
        Game.sound(player, "minecraft:item.totem.use", SoundSource.PLAYERS, 0.3F,
                (float) (1.7 + Game.random() * 0.2));
        Game.sound(player, "alienevo:prototype_failsafe", SoundSource.PLAYERS, 1.0F, 1.0F);
        player.clearFire();
        player.setHealth(1.0F);
        return true;
    }

    /** Dying while transformed times the watch out instead. */
    private static boolean revertInsteadOfDying(ServerPlayer player) {
        int alien = Data.propInt(player, "omnitrix_cycle");
        String power = alien > 0 ? Codex.power(alien) : null;
        if (power == null || !Pal.hasPower(player, power)) {
            return false;
        }
        Data.remove(player, "alienevo.previous_health");
        Data.remove(player, "alienevo.health_percentage");
        player.setHealth(1.0F);

        String namespace = power.substring(0, power.indexOf(':'));
        Pal.removePower(player, power);
        Pal.removeNamespaces(player, Set.of("alienevo_aliens", namespace));

        boolean masterControl = Omnitrix.hasMasterControl(player);
        boolean timeoutBubble = Data.propBool(player, "use_timeout_bubble");
        Pal.addPower(player, !masterControl && timeoutBubble
                ? "alienevo:transform_bubble_tout" : "alienevo:transform_bubble");
        Pal.addPower(player, Omnitrix.watchPower(player));
        Game.sound(player, "alienevo:" + Omnitrix.watch(player) + "_detransform", 1.0F, 1.0F);

        Game.setScore(player, "AlienEvo.Timer", masterControl ? 1000 : 3000);
        Data.setProp(player, "watch_state", "timeout");
        player.removeTag(Omnitrix.TRANSFORMATION);
        return true;
    }

    /** Petrosapiens break crystal blocks with a single hit. */
    private static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !Pal.hasPower(event.getEntity(), "alienevo_aliens:petrosapien")) {
            return;
        }
        Identifier block = BuiltInRegistries.BLOCK.getKey(level.getBlockState(event.getPos()).getBlock());
        if (CRYSTAL_BLOCKS.contains(block.toString())) {
            level.setBlockAndUpdate(event.getPos(), Blocks.AIR.defaultBlockState());
            level.playSound(null, event.getPos(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.AMBIENT, 1.0F, 1.0F);
        }
    }

    /** ride.js: other players can ride a Vulpimancer, seated on an invisible item display. */
    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof LivingEntity target)
                || target.entityTags().contains(RIDDEN)
                || !Pal.hasPower(target, "alienevo_aliens:vulpimancer")) {
            return;
        }
        Entity seat = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (seat == null) {
            return;
        }
        seat.addTag(SEAT);
        seat.setCustomName(target.getName());
        seat.setPos(target.getX(), target.getY(), target.getZ());
        level.addFreshEntity(seat);
        event.getEntity().startRiding(seat, true, true);
        seat.startRiding(target, true, true);
        target.addTag(RIDDEN);
    }

    private static void rideTick(EntityTickEvent.Post event) {
        Entity seat = event.getEntity();
        if (seat.level().isClientSide() || !seat.entityTags().contains(SEAT)) {
            return;
        }
        Entity mount = seat.getVehicle();
        if (seat.getPassengers().isEmpty() || !(mount instanceof LivingEntity living)
                || !Pal.hasPower(living, "alienevo_aliens:vulpimancer")) {
            if (mount != null) {
                mount.removeTag(RIDDEN);
            }
            seat.discard();
        }
    }
}
