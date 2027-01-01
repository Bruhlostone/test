package net.habb.alienevo.client.anim;

import net.habb.alienevo.util.Pal;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Arburian Pelarota's rolling squash, stretch and spin (the addon's one animation that was written in Java). */
final class ChestSpin implements AnimationScripts.Native {
    private static final String POWER = "alienevo_aliens:arburian_pelarota";
    private static final float DEG_PER_WALK_UNIT = 7.5F;
    private static final float MPS_TO_WALK_SPEED = 0.12F;
    private static final float WALK_SPEED_CAP = 10F;

    private final Map<AbstractClientPlayer, State> states = new WeakHashMap<>();
    private final Supplier<AbstractClientPlayer> current;

    ChestSpin(Supplier<AbstractClientPlayer> current) {
        this.current = current;
    }

    private static final class State {
        int rollTick = -1;
        int spinTick = -1;
        float phasePrev;
        float phaseCurr;
        float walkPrev;
        float walkCurr;
        boolean justStartedSpinning = true;
        double lastY;
        boolean wasOnGround;
        float height;
        float heightOld;
        float squash;
        float squashOld;
        float landingVelocity;
        int onGround;

        void resetSquash() {
            height = heightOld = squash = squashOld = landingVelocity = 0;
            onGround = 0;
            lastY = 0;
            wasOnGround = false;
        }
    }

    private static AnimationScripts.Op set(int part, int field, float value) {
        return new AnimationScripts.Op(part, field, AnimationScripts.SET, value, 1F);
    }

    private static AnimationScripts.Op scale(int field, float value) {
        return new AnimationScripts.Op(AnimationScripts.BODY, field, AnimationScripts.ADD, value, 1F);
    }

    @Override
    public void animate(boolean firstPerson, float partialTick, List<AnimationScripts.Op> out) {
        AbstractClientPlayer player = current.get();
        State s = states.computeIfAbsent(player, key -> new State());
        boolean rolling = Pal.isAbilityEnabled(player, POWER, "ball_roll");
        boolean arburian = Pal.hasPower(player, POWER);
        if (!rolling && !player.isCrouching() && arburian) {
            s.phasePrev = s.phaseCurr = 0;
            s.resetSquash();
            return;
        }
        if (rolling) {
            if (s.rollTick != player.tickCount) {
                s.rollTick = player.tickCount;
                squash(player, s);
            }
            float height = s.heightOld + (s.height - s.heightOld) * partialTick;
            float squash = s.squashOld + (s.squash - s.squashOld) * partialTick;
            float scaleY = Mth.clamp(1 + height / 80 * (1 - squash * 0.8F), 0.2F, 1.2F);
            float scaleXZ = Mth.clamp((1 - height / 105) * (1 + squash * 0.6F), 0.9F, 2.75F);
            out.add(scale(AnimationScripts.Y_SCALE, scaleY));
            out.add(scale(AnimationScripts.X_SCALE, scaleXZ));
            out.add(scale(AnimationScripts.Z_SCALE, scaleXZ));
        }
        if (firstPerson) {
            return;
        }
        if (pivot(player, partialTick) <= 0) {
            s.phasePrev = s.phaseCurr = 0;
            s.justStartedSpinning = true;
            if (!player.isCrouching() && arburian) {
                out.add(set(AnimationScripts.CHEST, AnimationScripts.X_ROT, 0));
            }
            return;
        }
        if (s.spinTick != player.tickCount) {
            spin(player, s);
        }
        float degrees = Mth.lerp(partialTick, s.phasePrev, s.phaseCurr) % 360;
        out.add(set(AnimationScripts.CHEST, AnimationScripts.X_ROT, (float) Math.toRadians(degrees)));
    }

    /** Progress of ticks 12 to 15 of the pivot into a ball. */
    private static float pivot(AbstractClientPlayer player, float partialTick) {
        float[] timer = PlayerAnimations.timer(player, POWER, "ball_pivot", partialTick);
        return timer == null ? 0 : Mth.clamp(timer[0] - 12, 0, 3) / 3;
    }

    private static void squash(AbstractClientPlayer player, State s) {
        s.heightOld = s.height;
        s.squashOld = s.squash;
        double y = player.getY();
        double fall = player.getDeltaMovement().y;
        if (s.lastY != y) {
            if (!player.onGround()) {
                s.squash = 0;
                if (fall < 0) {
                    s.landingVelocity = (float) Math.abs(fall);
                }
                float speed = (float) Math.abs(fall);
                s.height = s.height * 0.7F + speed * speed * 9 * 0.3F;
                s.onGround = 0;
            }
            s.lastY = y;
        }
        boolean landed = !s.wasOnGround && player.onGround();
        s.wasOnGround = player.onGround();
        if (landed && s.landingVelocity > 0.1F) {
            s.squash = Mth.clamp(s.landingVelocity * 0.25F + s.height / 25, 0.02F, 1.2F);
        }
        if (player.onGround() && (s.height > 0 || s.squash > 0)) {
            s.onGround++;
            s.height *= 0.75F;
            if (s.onGround > 1) {
                s.squash *= 0.8F;
            }
            if (s.height < 0.01F && s.squash < 0.01F) {
                s.height = s.heightOld = s.squash = s.squashOld = s.landingVelocity = 0;
            }
        }
    }

    private static void spin(AbstractClientPlayer player, State s) {
        s.phasePrev = s.phaseCurr;
        s.walkPrev = s.walkCurr;
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        float metresPerSecond = (float) Math.sqrt(dx * dx + dz * dz) * 20;
        player.walkAnimation.update(Mth.clamp(metresPerSecond * MPS_TO_WALK_SPEED, 0, WALK_SPEED_CAP), 1F, 1F);
        s.walkCurr = player.walkAnimation.position();
        if (s.justStartedSpinning) {
            s.walkPrev = s.walkCurr;
            s.justStartedSpinning = false;
        }
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        float forward = (float) (dx * -Mth.sin(yaw) + dz * Mth.cos(yaw));
        s.phaseCurr += (s.walkCurr - s.walkPrev) * DEG_PER_WALK_UNIT * Math.signum(forward);
        if (Math.abs(s.phaseCurr) > 1000000F) {
            s.phaseCurr %= 360F;
        }
        s.spinTick = player.tickCount;
    }
}
