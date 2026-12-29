package net.habb.alienevo.ability;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.documentation.CodecDocumentationBuilder;
import net.threetag.palladium.logic.condition.Condition;
import net.threetag.palladium.logic.condition.ConditionSerializer;
import net.threetag.palladium.logic.context.DataContext;
import net.threetag.palladium.logic.context.DataContextKeys;

import java.util.function.BiPredicate;

public record ScriptCondition(Serializer serializer, Params params) implements Condition {

    @Override
    public boolean test(DataContext context) {
        return context.get(DataContextKeys.ENTITY) instanceof LivingEntity living
                && this.serializer.test.test(living, this.params);
    }

    @Override
    public ConditionSerializer<?> getSerializer() {
        return this.serializer;
    }

    public static class Serializer extends ConditionSerializer<ScriptCondition> {

        private final BiPredicate<LivingEntity, Params> test;
        private final MapCodec<ScriptCondition> codec;

        public Serializer(BiPredicate<LivingEntity, Params> test) {
            this.test = test;
            this.codec = Params.CODEC.xmap(params -> new ScriptCondition(this, params), ScriptCondition::params);
        }

        @Override
        public MapCodec<ScriptCondition> codec() {
            return this.codec;
        }

        @Override
        public void addDocumentation(CodecDocumentationBuilder<Condition, ScriptCondition> builder, HolderLookup.Provider provider) {
            builder.setName("Alien Evolution condition");
        }
    }
}
