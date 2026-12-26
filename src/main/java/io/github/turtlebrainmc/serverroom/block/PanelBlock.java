package io.github.turtlebrainmc.serverroom.block;

import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A flat panel that hangs on a surface and uses a port. FACING points away from the surface. Cable can reach it from
 * behind, through the wall, or from any other side.
 */
public abstract class PanelBlock extends DirectionalBlock implements AttachmentBlock, EntityBlock {
    private static final VoxelShape UP = box(3, 0, 3, 13, 3, 13), DOWN = box(3, 13, 3, 13, 16, 13),
        NORTH = box(3, 3, 13, 13, 13, 16), SOUTH = box(3, 3, 0, 13, 13, 3),
        WEST = box(13, 3, 3, 16, 13, 13), EAST = box(0, 3, 3, 3, 13, 13);

    protected PanelBlock(Properties properties) {
        super(properties);
        var state = stateDefinition.any().setValue(FACING, Direction.DOWN);
        for (var side : PipeBlock.PROPERTY_BY_DIRECTION.values()) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case UP -> UP;
            case DOWN -> DOWN;
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
        };
    }

    /** Draws a cable stub toward a neighbor. Nothing is drawn behind, where the case hides it. */
    private BlockState withCable(BlockState state, Direction side, BlockState other) {
        var draw = side != state.getValue(FACING).getOpposite() && NetworkBlock.connects(state, other);
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), draw);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, context.getClickedFace());
        for (var side : Direction.values()) {
            state = withCable(state, side, context.getLevel().getBlockState(context.getClickedPos().relative(side)));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return withCable(state, side, other);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (old.is(this)) return;
        NetworkManager.changed(level);
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) NetworkManager.changed(level);
    }
}
