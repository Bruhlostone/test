package net.habb.alienevo.client;

import com.google.gson.JsonObject;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;

/** A particle described by the original KubeJS startup settings. */
public class AEParticle extends SingleQuadParticle {
    private final SpriteSet sprites;
    private final boolean aging;
    private final int brightness;

    public AEParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                      SpriteSet sprites, JsonObject settings) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        if (settings.has("lifetime")) {
            this.lifetime = settings.get("lifetime").getAsInt();
        }
        if (settings.has("has_physics")) {
            this.hasPhysics = settings.get("has_physics").getAsBoolean();
        }
        if (settings.has("gravity")) {
            this.gravity = settings.get("gravity").getAsFloat();
        }
        if (settings.has("quad_size")) {
            this.quadSize = settings.get("quad_size").getAsFloat();
        }
        this.brightness = settings.has("brightness") ? settings.get("brightness").getAsInt() : -1;
        this.aging = settings.has("texture_type") && "aging".equals(settings.get("texture_type").getAsString());
        if (this.aging) {
            this.setSpriteFromAge(sprites);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.aging) {
            this.setSpriteFromAge(this.sprites);
        }
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return this.brightness >= 0 ? this.brightness : super.getLightCoords(partialTick);
    }

    @Override
    protected Layer getLayer() {
        return Layer.bySprite(this.sprite);
    }
}
