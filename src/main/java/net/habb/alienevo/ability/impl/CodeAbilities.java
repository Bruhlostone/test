package net.habb.alienevo.ability.impl;

import net.habb.alienevo.ability.Behaviour;
import net.habb.alienevo.ability.Params;
import net.habb.alienevo.omnitrix.Omnitrix;
import net.habb.alienevo.util.Data;
import net.habb.alienevo.util.Game;
import net.habb.alienevo.util.Pal;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.threetag.palladium.power.ability.AbilityInstance;

import java.util.function.BiConsumer;

/** The six-digit code entry system (codes.js). */
public final class CodeAbilities {
    private static final String CODE = "code";
    private static final String POSITION = "position";
    private static final String MASTER_TARGET = "masterTargetCode";
    private static final String SELF_DESTRUCT_TARGET = "selfDestructTargetCode";
    private static final String BLANK = "000000";

    private CodeAbilities() {
    }

    public static void register(BiConsumer<String, Behaviour> out) {
        out.accept("cycle_position", Behaviour.whileEnabled((entity, params) -> cyclePosition(entity)));
        out.accept("increase_digit", Behaviour.whileEnabled((entity, params) -> changeDigit(entity, 1)));
        out.accept("decrease_digit", Behaviour.whileEnabled((entity, params) -> changeDigit(entity, -1)));
        out.accept("display_code", new Display());
        out.accept("reveal_code", new Reveal());
    }

    private static String code(LivingEntity entity) {
        String code = Data.getString(entity, CODE, BLANK);
        return code.length() == 6 ? code : BLANK;
    }

    private static int position(LivingEntity entity) {
        try {
            return Math.floorMod(Integer.parseInt(Data.getString(entity, POSITION, "0")), 6);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void cyclePosition(LivingEntity entity) {
        int position = (position(entity) + 1) % 6;
        Data.putString(entity, POSITION, Integer.toString(position));
        Game.setScore(entity, "code_position", position);
    }

    private static void changeDigit(LivingEntity entity, int direction) {
        char[] digits = code(entity).toCharArray();
        int position = position(entity);
        int digit = Math.floorMod(Character.digit(digits[position], 10) + direction, 10);
        digits[position] = Character.forDigit(digit, 10);
        String code = new String(digits);
        Data.putString(entity, CODE, code);
        Data.setProp(entity, CODE, code);
    }

    private static void resetEntry(LivingEntity entity) {
        Data.putString(entity, CODE, BLANK);
        Data.putString(entity, POSITION, "0");
        Data.setProp(entity, CODE, BLANK);
        Game.setScore(entity, "code_position", 0);
    }

    /** Six digits from 1 to 9. */
    private static String randomCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(1 + Game.randomInt(9));
        }
        return code.toString();
    }

    private static void generateSelfDestructCode(LivingEntity entity) {
        String master = Data.getString(entity, MASTER_TARGET, "");
        String code = randomCode();
        while (code.equals(master)) {
            code = randomCode();
        }
        Data.putString(entity, SELF_DESTRUCT_TARGET, code);
    }

    private static void grantAdvancement(LivingEntity entity, String advancement) {
        Game.command(entity, "advancement grant " + entity.getScoreboardName() + " only " + advancement);
    }

    private static final class Display implements Behaviour {

        @Override
        public void firstTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            if (!(entity instanceof ServerPlayer)) {
                return;
            }
            boolean masterControl = Omnitrix.hasMasterControl(entity);
            boolean hasMaster = !Data.getString(entity, MASTER_TARGET, "").isEmpty();
            boolean hasSelfDestruct = !Data.getString(entity, SELF_DESTRUCT_TARGET, "").isEmpty();
            if (!hasMaster && !hasSelfDestruct && !masterControl) {
                Data.putString(entity, MASTER_TARGET, randomCode());
                generateSelfDestructCode(entity);
                resetEntry(entity);
            } else if (masterControl && !hasSelfDestruct) {
                generateSelfDestructCode(entity);
            }
        }

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled || !(entity instanceof ServerPlayer)) {
                return;
            }
            String code = code(entity);
            String master = Data.getString(entity, MASTER_TARGET, "");
            boolean masterControl = Omnitrix.hasMasterControl(entity);
            if (!master.isEmpty() && code.equals(master)) {
                if (masterControl) {
                    if (!Pal.isAbilityUnlocked(entity, "alienevo:prototype_omnitrix", "zero_out_unlock")) {
                        resetEntry(entity);
                        return;
                    }
                    entity.addTag("AlienEvo.ZeroOutAnim");
                    resetEntry(entity);
                    entity.removeTag(Omnitrix.MASTER_CONTROL);
                } else {
                    Game.setScore(entity, Omnitrix.TIMER, 0);
                    Game.sound(entity, "alienevo:prototype_master_control", 1.0F, 1.0F);
                    entity.addTag("AlienEvo.MasterControlAnim");
                    resetEntry(entity);
                    entity.addTag(Omnitrix.MASTER_CONTROL);
                    grantAdvancement(entity, "alienevo:code_mastercontrol");
                }
                return;
            }
            if (code.equals(Data.getString(entity, SELF_DESTRUCT_TARGET, ""))) {
                // the self destruct power belongs to an add-on; this does nothing without it
                Pal.addPower(entity, "selfdestruct:prototype_omnitrix_sdm");
                resetEntry(entity);
                grantAdvancement(entity, "alienevo:code_selfdestruct");
                return;
            }
            int position = position(entity);
            StringBuilder display = new StringBuilder();
            for (int i = 0; i < code.length(); i++) {
                if (i == position) {
                    display.append("§e").append(code.charAt(i)).append("§r");
                } else {
                    display.append(code.charAt(i));
                }
                display.append(' ');
            }
            Game.actionBar(entity, Component.literal(display.toString().trim()));
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Game.actionBar(entity, Component.literal(" "));
        }
    }

    private static final class Reveal implements Behaviour {

        @Override
        public void tick(LivingEntity entity, AbilityInstance<?> instance, Params params, boolean enabled) {
            if (!enabled) {
                return;
            }
            String master = Data.getString(entity, MASTER_TARGET, "");
            String selfDestruct = Data.getString(entity, SELF_DESTRUCT_TARGET, "");
            if (master.isEmpty() && selfDestruct.isEmpty()) {
                return;
            }
            String display = "";
            if (!master.isEmpty()) {
                display += "§aMC: " + String.join(" ", master.split("")) + "§r  ";
            }
            if (!selfDestruct.isEmpty()) {
                display += "§cSD: " + String.join(" ", selfDestruct.split("")) + "§r";
            }
            Game.actionBar(entity, Component.literal(display));
        }

        @Override
        public void lastTick(LivingEntity entity, AbilityInstance<?> instance, Params params) {
            Game.actionBar(entity, Component.literal(" "));
        }
    }
}
