package net.habb.alienevo.client;

import com.google.gson.JsonObject;
import net.habb.alienevo.ability.impl.AlienAbilities;
import net.habb.alienevo.block.CrystalBlockEntity;
import net.habb.alienevo.client.anim.PlayerAnimations;
import net.habb.alienevo.registry.ContentRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.List;
import java.util.function.Supplier;

@Mod(value = "alienevo", dist = Dist.CLIENT)
public final class AlienEvoClient {
    private static RollSound rolling;

    public AlienEvoClient(IEventBus modBus) {
        modBus.addListener(AlienEvoClient::particles);
        modBus.addListener(AlienEvoClient::renderers);
        modBus.addListener(AlienEvoClient::tints);
        AlienAbilities.rollSound = AlienEvoClient::roll;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> PlayerAnimations.tick());
    }

    private static void particles(RegisterParticleProvidersEvent event) {
        for (Supplier<SimpleParticleType> supplier : ContentRegistry.ALL_PARTICLES) {
            SimpleParticleType type = supplier.get();
            Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
            if (id.toString().equals("alienevo:pyronite_fire")) {
                event.registerSpriteSet(type, sprites -> (options, level, x, y, z, xd, yd, zd, random) ->
                        new PyroniteParticle(level, x, y, z, xd, yd, zd, sprites));
            } else {
                JsonObject settings = ContentRegistry.PARTICLE_SETTINGS.getOrDefault(id, new JsonObject());
                event.registerSpriteSet(type, sprites -> (options, level, x, y, z, xd, yd, zd, random) ->
                        new AEParticle(level, x, y, z, xd, yd, zd, sprites, settings));
            }
        }
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ContentRegistry.SHARD.get(), ThrownItemRenderer::new);
    }

    /** The crystal model's tint indices map to colours 0..5, with the first and third swapped. */
    private static BlockTintSource crystalTint(int tint) {
        int color = tint == 0 ? 2 : tint == 2 ? 0 : tint;
        return new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return -1;
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                return level.getBlockEntity(pos) instanceof CrystalBlockEntity crystal
                        ? 0xFF000000 | crystal.color(color) : -1;
            }
        };
    }

    private static void tints(RegisterColorHandlersEvent.BlockTintSources event) {
        Block[] crystals = ContentRegistry.CRYSTAL_BLOCKS.stream().map(DeferredBlock::get).toArray(Block[]::new);
        event.register(List.of(crystalTint(0), crystalTint(1), crystalTint(2), crystalTint(3), crystalTint(4),
                crystalTint(5)), crystals);
    }

    private static void roll(LivingEntity entity, boolean active) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity != minecraft.player) {
            return;
        }
        if (!active) {
            if (rolling != null) {
                rolling.requestStop();
            }
            return;
        }
        if (rolling == null || rolling.isDone() || !minecraft.getSoundManager().isActive(rolling)) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse("alienevo:arburian_roll"));
            if (sound != null) {
                rolling = new RollSound(entity, sound);
                minecraft.getSoundManager().play(rolling);
            }
        }
    }
}
