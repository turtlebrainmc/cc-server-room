package io.github.turtlebrainmc.serverroom.block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public final class CableBlock extends PipeBlock implements NetworkBlock {
    private static final MapCodec<CableBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        DyeColor.CODEC.fieldOf("color").forGetter(CableBlock::color), propertiesCodec()
    ).apply(i, CableBlock::new));

    private final DyeColor color;

    public CableBlock(DyeColor color, Properties properties) {
        super(2 / 16f, properties);
        this.color = color;
        var state = stateDefinition.any();
        for (var property : PROPERTY_BY_DIRECTION.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    public DyeColor color() {
        return color;
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    private boolean plugsInto(BlockState other) {
        return NetworkBlock.connects(defaultBlockState(), other) || other.is(Registry.NETWORK_DEVICES);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        for (var side : Direction.values()) {
            var other = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            state = state.setValue(PROPERTY_BY_DIRECTION.get(side), plugsInto(other));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(side), plugsInto(other));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this)) NetworkManager.changed(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) NetworkManager.changed(level);
    }
}
