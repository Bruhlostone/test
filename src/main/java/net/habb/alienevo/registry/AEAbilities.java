package net.habb.alienevo.registry;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.ScriptAbility;
import net.habb.alienevo.ability.impl.AlienAbilities;
import net.habb.alienevo.ability.impl.BallAndProjectileAbilities;
import net.habb.alienevo.ability.impl.CodeAbilities;
import net.habb.alienevo.ability.impl.ColorModuleAbilities;
import net.habb.alienevo.ability.impl.CombatAbilities;
import net.habb.alienevo.ability.impl.CrystalAbilities;
import net.habb.alienevo.ability.impl.DialAbilities;
import net.habb.alienevo.ability.impl.DnaAbilities;
import net.habb.alienevo.ability.impl.MovementAbilities;
import net.habb.alienevo.ability.impl.NicknameAbility;
import net.habb.alienevo.ability.impl.RevertAbilities;
import net.habb.alienevo.ability.impl.TransformAbilities;
import net.habb.alienevo.ability.impl.UtilityAbilities;
import net.habb.alienevo.ability.impl.WorldAbilities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.threetag.palladium.power.ability.AbilitySerializer;
import net.threetag.palladium.registry.PalladiumRegistryKeys;

import java.util.function.BiConsumer;

/** Registers every ported behaviour under the id the original scripts used. */
public final class AEAbilities {

    private AEAbilities() {
    }

    public static void register(IEventBus bus) {
        DeferredRegister<AbilitySerializer<?>> alienevo =
                DeferredRegister.create(PalladiumRegistryKeys.ABILITY_SERIALIZER, "alienevo");
        DeferredRegister<AbilitySerializer<?>> afomni =
                DeferredRegister.create(PalladiumRegistryKeys.ABILITY_SERIALIZER, "afomni");

        BiConsumer<String, Behaviour> out =
                (name, behaviour) -> alienevo.register(name, () -> new ScriptAbility.Serializer(behaviour));
        BiConsumer<String, Behaviour> outAfomni =
                (name, behaviour) -> afomni.register(name, () -> new ScriptAbility.Serializer(behaviour));

        AlienAbilities.register(out);
        BallAndProjectileAbilities.register(out);
        CodeAbilities.register(out);
        ColorModuleAbilities.register(out);
        CombatAbilities.register(out, outAfomni);
        CrystalAbilities.register(out);
        DialAbilities.register(out);
        DnaAbilities.register(out);
        MovementAbilities.register(out, outAfomni);
        NicknameAbility.register(out);
        RevertAbilities.register(out);
        TransformAbilities.register(out);
        UtilityAbilities.register(out);
        WorldAbilities.register(out);

        alienevo.register(bus);
        afomni.register(bus);
    }
}
