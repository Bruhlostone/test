package net.habb.alienevo.ability;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.documentation.CodecDocumentationBuilder;
import net.threetag.palladium.power.ability.Ability;
import net.threetag.palladium.power.ability.AbilityInstance;
import net.threetag.palladium.power.ability.AbilityProperties;
import net.threetag.palladium.power.ability.AbilitySerializer;
import net.threetag.palladium.power.ability.AbilityStateManager;
import net.threetag.palladium.power.energybar.EnergyBarUsage;

import java.util.List;

public class ScriptAbility extends Ability {

    private final Serializer serializer;
    private final Params params;

    private ScriptAbility(Serializer serializer, Params params, AbilityProperties properties,
                          AbilityStateManager state, List<EnergyBarUsage> energy) {
        super(properties, state, energy);
        this.serializer = serializer;
        this.params = params;
    }

    public Params params() {
        return this.params;
    }

    @Override
    public AbilitySerializer<?> getSerializer() {
        return this.serializer;
    }

    @Override
    public void firstTick(LivingEntity entity, AbilityInstance<?> instance) {
        if (!entity.level().isClientSide()) {
            this.serializer.behaviour.firstTick(entity, instance, this.params);
        }
    }

    @Override
    public boolean tick(LivingEntity entity, AbilityInstance<?> instance, boolean enabled) {
        if (entity.level().isClientSide()) {
            this.serializer.behaviour.clientTick(entity, this.params, enabled);
        } else {
            this.serializer.behaviour.tick(entity, instance, this.params, enabled);
        }
        return super.tick(entity, instance, enabled);
    }

    @Override
    public void lastTick(LivingEntity entity, AbilityInstance<?> instance) {
        if (entity.level().isClientSide()) {
            this.serializer.behaviour.clientLastTick(entity);
        } else {
            this.serializer.behaviour.lastTick(entity, instance, this.params);
        }
    }

    public static class Serializer extends AbilitySerializer<ScriptAbility> {

        private final Behaviour behaviour;
        private final MapCodec<ScriptAbility> codec;

        public Serializer(Behaviour behaviour) {
            this.behaviour = behaviour;
            this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Params.CODEC.forGetter(ScriptAbility::params),
                    propertiesCodec(),
                    stateCodec(),
                    energyBarUsagesCodec()
            ).apply(instance, (params, properties, state, energy) ->
                    new ScriptAbility(this, params, properties, state, energy)));
        }

        @Override
        public MapCodec<ScriptAbility> codec() {
            return this.codec;
        }

        @Override
        public void addDocumentation(CodecDocumentationBuilder<Ability, ScriptAbility> builder, HolderLookup.Provider provider) {
            builder.setName("Alien Evolution ability");
        }
    }
}
