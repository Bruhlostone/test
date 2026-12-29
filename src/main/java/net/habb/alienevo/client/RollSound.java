package net.habb.alienevo.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** Looping rolling noise whose pitch and volume follow the roller's speed. */
public class RollSound extends AbstractTickableSoundInstance {
    private static final int FADE_TICKS = 7;

    private final LivingEntity entity;
    private boolean stopRequested;
    private boolean finished;
    private int fadeIn;
    private int fadeOut;
    private float currentVolume;
    private float currentPitch = 0.35F;

    public RollSound(LivingEntity entity, SoundEvent sound) {
        super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.entity = entity;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.0F;
        this.pitch = 0.35F;
    }

    public boolean isDone() {
        return this.finished || this.stopRequested;
    }

    public void requestStop() {
        if (!this.stopRequested) {
            this.stopRequested = true;
            this.fadeOut = FADE_TICKS;
        }
    }

    @Override
    public void tick() {
        if (!this.entity.isAlive()) {
            requestStop();
        }
        this.x = this.entity.getX();
        this.y = this.entity.getY();
        this.z = this.entity.getZ();
        double speed = this.entity.getDeltaMovement().horizontalDistance();
        float shaped = (float) Math.sqrt(Math.min(speed / 1.2, 1.0));
        this.currentPitch = lerp(this.currentPitch, 0.35F + 0.85F * shaped, 0.25F);
        this.pitch = this.currentPitch;
        float target = speed > 0.02 ? lerp(0.0F, 0.45F, shaped) : 0.0F;
        this.currentVolume = lerp(this.currentVolume, target, 0.2F);
        float fade;
        if (this.stopRequested) {
            if (this.fadeOut <= 0) {
                this.finished = true;
                this.stop();
                return;
            }
            fade = this.fadeOut-- / (float) FADE_TICKS;
        } else {
            if (this.fadeIn < FADE_TICKS) {
                ++this.fadeIn;
            }
            fade = this.fadeIn / (float) FADE_TICKS;
        }
        this.volume = this.currentVolume * fade;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * Mth.clamp(t, 0.0F, 1.0F);
    }
}
