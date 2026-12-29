package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.omnitrix.Armor;
import net.habb.alienevo.omnitrix.Codex;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.habb.alienevo.util.Scheduler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;

/** detransform.js, omnitrix_timer.js, recharge.js, omni_properties.js and store_armor.js. */
public final class RevertAbilities {
    private static final int MAX_TIMER = 6000;
    private static final int TIMEOUT_WARNING = 5940;
    private static final int TIMEOUT_TIMER = 3000;
    private static final String PREVIOUS_HEALTH = "alienevo.previous_health";
    private static final String PREVIOUS_HUNGER = "alienevo.previous_hunger";
    private static final String HEALTH_PERCENTAGE = "alienevo.health_percentage";

    private RevertAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("omnitrix_detransform", new Behaviour() {
            @Override
            public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                detransform(entity, params);
            }
        });
        out.accept("omnitrix_timer", new Timer());
        out.accept("recharge", Behaviour.whileEnabled((entity, params) -> recharge(entity)));
        out.accept("omni_properties", new OmniProperties());
        out.accept("store_armor", new Behaviour() {
            @Override
            public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                if (!entity.isDeadOrDying()) {
                    Armor.store(entity);
                }
            }
        });
        out.accept("retrieve_armor", new Behaviour() {
            @Override
            public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
                if (!entity.isDeadOrDying()) {
                    Armor.retrieve(entity);
                }
            }
        });
    }

    // ---- shared ----------------------------------------------------------

    /** The alien recorded by the current_namespace/current_path data, else {@code fallback}, else the dial selection. */
    private static int currentAlien(LivingEntity entity, int fallback) {
        String namespace = Data.getString(entity, "alienevo.current_namespace", "");
        String path = Data.getString(entity, "alienevo.current_path", "");
        int alien = namespace.isEmpty() || path.isEmpty() ? -1 : Codex.idOf(namespace + ":" + path);
        if (alien == -1) {
            alien = fallback;
        }
        return alien < 1 ? Omnitrix.selectedAlien(entity) : alien;
    }

    private static void removeAlienPowers(LivingEntity entity, String power) {
        Pal.removePower(entity, power);
        Set<String> namespaces = new HashSet<>();
        namespaces.add("alienevo_aliens");
        String recorded = Data.getString(entity, "alienevo.current_namespace", "");
        if (!recorded.isEmpty() && !power.startsWith(recorded + ":")) {
            namespaces.add(recorded);
        }
        Pal.removeNamespaces(entity, namespaces);
    }

    private static void addBubbleAndWatch(LivingEntity entity, boolean masterControl) {
        boolean timeoutBubble = !masterControl && Data.propBool(entity, "use_timeout_bubble");
        Pal.addPower(entity, timeoutBubble ? TransformAbilities.TIMEOUT_BUBBLE : TransformAbilities.BUBBLE);
        Pal.addPower(entity, Omnitrix.watchPower(entity));
    }

    // ---- omnitrix_detransform --------------------------------------------

    private static void detransform(LivingEntity entity, Params params) {
        String property = params.getString("property", "omnitrix_cycle");
        boolean masterControl = Omnitrix.hasMasterControl(entity);
        int alien = currentAlien(entity, Data.propInt(entity, property));
        if (alien < 1) {
            return;
        }
        Data.setProp(entity, property, alien);
        String power = Codex.power(alien);
        if (power == null) {
            return;
        }
        if (!masterControl) {
            Data.setProp(entity, "watch_state", "timeout");
        }
        removeAlienPowers(entity, power);
        addBubbleAndWatch(entity, masterControl);
        entity.removeTag(Omnitrix.TRANSFORMATION);
        if (!masterControl) {
            Game.setScore(entity, Omnitrix.TIMER, Math.floorDiv(Game.score(entity, Omnitrix.TIMER), 2));
        }
        Data.setProp(entity, "quick_change_wheel", "disabled");
        Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_detransform", 1.0F, 1.0F);
    }

    // ---- health and hunger carried between forms -------------------------

    private static boolean isDead(LivingEntity entity) {
        return entity.getHealth() <= 0 || !entity.isAlive();
    }

    private static void saveHumanForm(LivingEntity entity) {
        Data.putFloat(entity, PREVIOUS_HEALTH, entity.getHealth());
        if (entity instanceof Player player) {
            Data.putInt(entity, PREVIOUS_HUNGER, player.getFoodData().getFoodLevel());
        }
    }

    private static void rememberHealthPercentage(LivingEntity entity) {
        if (entity.entityTags().contains(Omnitrix.TRANSFORMATION) && entity.getMaxHealth() > 0) {
            Data.putFloat(entity, HEALTH_PERCENTAGE,
                    Math.max(0.1F, entity.getHealth() / entity.getMaxHealth()));
        }
    }

    private static void restoreHumanForm(LivingEntity entity) {
        if (Data.has(entity, PREVIOUS_HEALTH)) {
            entity.setHealth(Data.getFloat(entity, PREVIOUS_HEALTH));
        }
        if (Data.has(entity, PREVIOUS_HUNGER) && entity instanceof Player player) {
            player.getFoodData().setFoodLevel(Data.getInt(entity, PREVIOUS_HUNGER));
        }
    }

    private static void saveHumanFormLater(LivingEntity entity, int ticks) {
        Scheduler.later(ticks, () -> {
            if (!entity.isRemoved() && !entity.entityTags().contains(Omnitrix.TRANSFORMATION)) {
                saveHumanForm(entity);
            }
        });
    }

    private static void clearHealthTracking(LivingEntity entity) {
        Data.remove(entity, PREVIOUS_HEALTH);
        Data.remove(entity, PREVIOUS_HUNGER);
        Data.remove(entity, HEALTH_PERCENTAGE);
    }

    // ---- omnitrix_timer ---------------------------------------------------

    private static final class Timer implements Behaviour {

        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            if (!entity.entityTags().contains(Omnitrix.TRANSFORMATION)) {
                saveHumanForm(entity);
            }
            // one tick later, so the alien's maximum health has been applied
            Scheduler.later(1, () -> {
                if (entity.isRemoved()) {
                    return;
                }
                boolean wasTransformed = entity.entityTags().contains(Omnitrix.TRANSFORMATION);
                float stored = Data.has(entity, HEALTH_PERCENTAGE) ? Data.getFloat(entity, HEALTH_PERCENTAGE) : -1;
                float ratio = 1.0F;
                if (stored > 0) {
                    ratio = stored;
                } else if (wasTransformed && entity.getMaxHealth() > 0) {
                    ratio = Math.max(entity.getHealth() / entity.getMaxHealth(), 0.1F);
                }
                entity.addTag(Omnitrix.TRANSFORMATION);
                float max = entity.getMaxHealth();
                entity.setHealth(wasTransformed || stored > 0 ? Math.max(1, max * ratio) : max);
                if (entity instanceof Player player) {
                    player.getFoodData().setFoodLevel(20);
                    player.getFoodData().setSaturation(20.0F);
                }
            });
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            boolean transformed = Data.propInt(entity, params.getString("property", "omnitrix_cycle")) > 0;
            boolean masterControl = Omnitrix.hasMasterControl(entity);
            if (transformed && isDead(entity)) {
                if (!masterControl) {
                    Game.setScore(entity, Omnitrix.TIMER, TIMEOUT_TIMER);
                }
                revert(entity, params);
                return;
            }
            if (masterControl) {
                return;
            }
            Game.addScore(entity, Omnitrix.TIMER, 1);
            int time = Game.score(entity, Omnitrix.TIMER);
            if (!transformed) {
                if (time > 0) {
                    Game.setScore(entity, Omnitrix.TIMER, 0);
                }
                return;
            }
            if (time == TIMEOUT_WARNING) {
                Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_timeout", 1.0F, 1.0F);
            }
            if ((time >= 5940 && time <= 5950) || (time >= 5960 && time <= 5970) || (time >= 5980 && time <= MAX_TIMER)) {
                Data.setProp(entity, "watch_state", "timeout");
            } else if ((time > 5950 && time < 5960) || (time > 5970 && time < 5980)) {
                Data.setProp(entity, "watch_state", "default");
            }
            if (time >= MAX_TIMER) {
                Data.setProp(entity, "watch_state", "timeout");
                Game.setScore(entity, Omnitrix.TIMER, TIMEOUT_TIMER);
                revert(entity, params);
            }
        }

        /** Forced reversion on death or timeout. */
        private void revert(LivingEntity entity, Params params) {
            boolean masterControl = Omnitrix.hasMasterControl(entity);
            rememberHealthPercentage(entity);
            if (!isDead(entity)) {
                restoreHumanForm(entity);
                if (!masterControl) {
                    saveHumanFormLater(entity, 2);
                }
            } else {
                clearHealthTracking(entity);
            }
            entity.removeTag(Omnitrix.TRANSFORMATION);

            int alien = currentAlien(entity, Data.propInt(entity, params.getString("property", "omnitrix_cycle")));
            String power = alien >= 1 ? Codex.power(alien) : null;
            if (power != null) {
                removeAlienPowers(entity, power);
            }
            addBubbleAndWatch(entity, masterControl);
            Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_detransform", 1.0F, 1.0F);
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Data.setProp(entity, "quick_change_wheel", "disabled");
            rememberHealthPercentage(entity);
            if (!isDead(entity)) {
                restoreHumanForm(entity);
                saveHumanFormLater(entity, 1);
            } else {
                clearHealthTracking(entity);
            }
        }
    }

    // ---- recharge ---------------------------------------------------------

    private static void recharge(LivingEntity entity) {
        int time = Game.score(entity, Omnitrix.TIMER);
        if (time <= 1) {
            return;
        }
        Game.addScore(entity, Omnitrix.TIMER, -1);
        if (time - 1 <= 1) {
            Game.setScore(entity, Omnitrix.TIMER, 0);
            Data.setProp(entity, "watch_state", "default");
            Game.sound(entity, "alienevo:" + Omnitrix.watch(entity) + "_recharge", 1.0F, 1.0F);
        }
    }

    // ---- omni_properties --------------------------------------------------

    private static final class OmniProperties implements Behaviour {

        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Data.setProp(entity, "watch", params.getString("watch", "prototype"));
            Data.setProp(entity, "watch_namespace", params.getString("watch_namespace", "alienevo"));
            Data.setProp(entity, "use_timeout_bubble", params.getBool("use_timeout_bubble", true));
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            boolean evolved = Game.score(entity, "AlienEvo.10kPhase") == 1;
            Data.setProp(entity, "uniform", evolved ? "10k" : params.getString("uniform", "default"));
            Data.setProp(entity, "badge", evolved ? "10k" : params.getString("badge", "prototype"));
        }
    }
}
