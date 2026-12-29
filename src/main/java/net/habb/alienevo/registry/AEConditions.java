package net.habb.alienevo.registry;

import net.habb.alienevo.ability.Params;
import net.habb.alienevo.ability.ScriptCondition;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Pal;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.threetag.palladium.logic.condition.ConditionSerializer;
import net.threetag.palladium.registry.PalladiumRegistryKeys;

import java.util.function.BiPredicate;

/** The script conditions. */
public final class AEConditions {
    private static final DeferredRegister<ConditionSerializer<?>> ALIENEVO =
            DeferredRegister.create(PalladiumRegistryKeys.CONDITION_SERIALIZER, "alienevo");
    private static final DeferredRegister<ConditionSerializer<?>> AFOMNI =
            DeferredRegister.create(PalladiumRegistryKeys.CONDITION_SERIALIZER, "afomni");

    private AEConditions() {
    }

    private static void add(String name, BiPredicate<LivingEntity, Params> test) {
        ALIENEVO.register(name, () -> new ScriptCondition.Serializer(test));
    }

    private static String prop(LivingEntity entity, String name, String fallback) {
        String value = Data.propString(entity, name);
        return value.isEmpty() ? fallback : value;
    }

    private static int wall(LivingEntity entity, Params params, String fallback) {
        return Data.getInt(entity, params.getString("data_name", fallback));
    }

    public static void register(IEventBus bus) {
        add("color", (e, p) -> prop(e, "alienevo.color", "default").equals(p.getString("value", "default")));
        add("current_alien_nickname", (e, p) ->
                prop(e, "current_alien_nickname", "default").equals(p.getString("value", "default")));
        add("interval", (e, p) -> {
            int active = p.getInt("active_ticks", 1);
            int period = active + p.getInt("disabled_ticks", 1);
            return period > 0 && e.tickCount % period < active;
        });
        add("is_alien", (e, p) -> {
            int alien = Data.propInt(e, "omnitrix_cycle");
            String power = alien > 0 ? Codex.power(alien) : null;
            return power != null && Pal.hasPower(e, power);
        });
        add("is_crafted", (e, p) -> Data.getInt(e, p.getString("craft_type", "default")) == 1);
        add("on_wall", (e, p) -> wall(e, p, "climb") >= 1);
        add("wall_move", (e, p) -> wall(e, p, "climb") >= 4);
        add("wall_run_up", (e, p) -> wall(e, p, "wall_run") == 2);
        add("wall_run_down", (e, p) -> wall(e, p, "wall_run") == 3);
        add("quick_change_wheel", (e, p) -> prop(e, "quick_change_wheel", "disabled").equals("enabled"));
        add("watch_type", (e, p) -> prop(e, "watch", "default").equals(p.getString("value", "default")));
        add("uniform_type", (e, p) -> prop(e, "uniform", "default").equals(p.getString("value", "default")));
        add("has_timeout_bubble", (e, p) -> Data.propBool(e, "use_timeout_bubble") == p.getBool("value", true));
        AFOMNI.register("is_mainhand", () -> new ScriptCondition.Serializer((e, p) ->
                p.getString("hand_type", "right").equalsIgnoreCase(
                        e.getMainArm() == HumanoidArm.RIGHT ? "right" : "left")));

        ALIENEVO.register(bus);
        AFOMNI.register(bus);
    }
}
