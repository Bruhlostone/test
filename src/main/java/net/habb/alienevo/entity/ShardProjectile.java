package net.habb.alienevo.entity;

import net.habb.alienevo.util.Game;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Stands in for Palladium 4's custom projectile (diamond shards and quills), which Palladium 5 removed.
 * It is drawn as a thrown item rather than with the original render layer.
 */
public class ShardProjectile extends ThrowableItemProjectile {
    private float damage = 1;
    private double pull;
    private int lifetime = 100;
    private boolean dieOnEntity = true;
    private boolean dieOnBlock = true;
    private String entityCommand = "";
    private String blockCommand = "";

    public ShardProjectile(EntityType<? extends ShardProjectile> type, Level level) {
        super(type, level);
    }

    public void configure(float damage, double gravity, int lifetime, boolean dieOnEntity, boolean dieOnBlock,
                          String entityCommand, String blockCommand) {
        this.damage = damage;
        this.pull = gravity;
        this.lifetime = lifetime;
        this.dieOnEntity = dieOnEntity;
        this.dieOnBlock = dieOnBlock;
        this.entityCommand = entityCommand;
        this.blockCommand = blockCommand;
    }

    public void setLook(String item) {
        BuiltInRegistries.ITEM.getOptional(Identifier.parse(item))
                .ifPresent(found -> setItem(found.getDefaultInstance()));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.AMETHYST_SHARD;
    }

    @Override
    protected double getDefaultGravity() {
        return this.pull;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && this.tickCount >= this.lifetime) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level() instanceof ServerLevel server) {
            Entity target = result.getEntity();
            target.hurtServer(server, damageSources().thrown(this, getOwner()), this.damage);
            if (!this.entityCommand.isEmpty()) {
                Game.command(this, "execute as " + getStringUUID() + " at @s run " + this.entityCommand);
            }
            if (this.dieOnEntity) {
                discard();
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide()) {
            if (!this.blockCommand.isEmpty()) {
                Game.command(this, "execute as " + getStringUUID() + " at @s run " + this.blockCommand);
            }
            if (this.dieOnBlock) {
                discard();
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat("Damage", this.damage);
        output.putDouble("Gravity", this.pull);
        output.putInt("Lifetime", this.lifetime);
        output.putBoolean("DieOnEntityHit", this.dieOnEntity);
        output.putBoolean("DieOnBlockHit", this.dieOnBlock);
        output.putString("CommandOnEntityHit", this.entityCommand);
        output.putString("CommandOnBlockHit", this.blockCommand);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.damage = input.getFloatOr("Damage", 1);
        this.pull = input.getDoubleOr("Gravity", 0);
        this.lifetime = input.getIntOr("Lifetime", 100);
        this.dieOnEntity = input.getBooleanOr("DieOnEntityHit", true);
        this.dieOnBlock = input.getBooleanOr("DieOnBlockHit", true);
        this.entityCommand = input.getStringOr("CommandOnEntityHit", "");
        this.blockCommand = input.getStringOr("CommandOnBlockHit", "");
    }
}
