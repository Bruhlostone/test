package net.habb.alienevo.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;

/** Port of PyroniteFireParticle. */
public class PyroniteParticle extends SingleQuadParticle {
    private final SpriteSet sprites;

    public PyroniteParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                            SpriteSet sprites) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.quadSize *= this.random.nextFloat() * 1.75F + 1.0F;
        this.lifetime = 5 + this.random.nextInt(20);
        this.gravity = -0.015F;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        this.xd += this.random.nextFloat() / 500.0F * (this.random.nextBoolean() ? 1 : -1);
        this.yd += this.random.nextFloat() / 100.0F;
        this.zd += this.random.nextFloat() / 500.0F * (this.random.nextBoolean() ? 1 : -1);
        this.setSpriteFromAge(this.sprites);
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return 240;
    }

    @Override
    protected Layer getLayer() {
        return Layer.bySprite(this.sprite);
    }
}
