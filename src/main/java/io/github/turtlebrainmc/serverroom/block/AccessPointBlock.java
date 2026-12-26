package io.github.turtlebrainmc.serverroom.block;

import com.mojang.serialization.MapCodec;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Hangs on a wall, ceiling or floor and gives out WiFi. */
public final class AccessPointBlock extends PanelBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final MapCodec<AccessPointBlock> CODEC = simpleCodec(AccessPointBlock::new);
    private static final int LIGHT_CHECK_TICKS = 10;
    public AccessPointBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected MapCodec<AccessPointBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AccessPointBlockEntity(pos, state);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var online = NetworkManager.of(level).networkAt(pos).serves(pos);
        if (state.getValue(LIT) != online) level.setBlock(pos, state.setValue(LIT, online), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, LIGHT_CHECK_TICKS);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            NetworkManager.of(server).networkAt(pos).describe(pos).forEach(player::sendSystemMessage);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
