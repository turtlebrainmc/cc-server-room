package io.github.turtlebrainmc.serverroom.ae2;

import com.mojang.serialization.MapCodec;
import io.github.turtlebrainmc.serverroom.block.AttachmentBlock;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Joins an Ethernet network to an ME network, so computers can use AE2 storage. */
public final class GatewayBlock extends HorizontalDirectionalBlock implements AttachmentBlock, EntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final MapCodec<GatewayBlock> CODEC = simpleCodec(GatewayBlock::new);
    private static final int LIGHT_CHECK_TICKS = 10;

    public GatewayBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected MapCodec<GatewayBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GatewayBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof GatewayBlockEntity gateway) {
            gateway.setOwner(player);
        }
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
        var online = NetworkManager.of(level).networkAt(pos).serves(pos)
            && level.getBlockEntity(pos) instanceof GatewayBlockEntity gateway && gateway.problem() == null;
        if (state.getValue(LIT) != online) level.setBlock(pos, state.setValue(LIT, online), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, LIGHT_CHECK_TICKS);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof GatewayBlockEntity gateway) {
            var problem = gateway.problem();
            player.sendSystemMessage(problem == null
                ? Component.translatable("message.ccserverroom.ae2_online", gateway.typesStored()).withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.translatable("message.ccserverroom.ae2_offline", problem).withStyle(ChatFormatting.RED));
            NetworkManager.of(server).networkAt(pos).describe(pos).forEach(player::sendSystemMessage);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
