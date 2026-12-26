package io.github.turtlebrainmc.serverroom.block;

import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Shared parts of the router and switch: a front face, status lights and right-click for status. */
public abstract class GearBlock extends HorizontalDirectionalBlock implements NetworkBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final int LIGHT_CHECK_TICKS = 10;

    protected GearBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(portLights(), 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, portLights());
    }

    /** How many port lights are on. Its maximum is the number of ports drawn on the front. */
    public abstract IntegerProperty portLights();

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var network = NetworkManager.of(level).networkAt(pos);
        var online = network.problem() == null;
        var drawn = portLights().getPossibleValues().size() - 1;
        var next = state.setValue(LIT, online).setValue(portLights(), online ? Math.min(network.portsUsedAt(pos), drawn) : 0);
        next = extraLights(next, level, pos);
        if (next != state) level.setBlock(pos, next, Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, LIGHT_CHECK_TICKS);
    }

    /** Lets a kind of gear set lights of its own. */
    protected BlockState extraLights(BlockState state, ServerLevel level, BlockPos pos) {
        return state;
    }

    /** An extra line for the right-click status, or null. */
    protected Component extraStatus(Level level, BlockPos pos) {
        return null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            NetworkManager.of(server).networkAt(pos).describe(pos).forEach(player::sendSystemMessage);
            var extra = extraStatus(level, pos);
            if (extra != null) player.sendSystemMessage(extra);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
