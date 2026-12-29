package net.habb.alienevo.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A temporary Necrofriggian ice layer that melts on almost any random tick. */
public class IceBlock extends Block {
    private final VoxelShape shape;

    public IceBlock(int height, Properties properties) {
        super(properties);
        this.shape = Block.box(0, 0, 0, 16, height, 16);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shape;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextFloat() < 0.99F) {
            level.removeBlock(pos, false);
        }
    }
}
