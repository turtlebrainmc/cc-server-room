package io.github.turtlebrainmc.serverroom.quests;

import com.mojang.serialization.MapCodec;
import io.github.turtlebrainmc.serverroom.block.AttachmentBlock;
import io.github.turtlebrainmc.serverroom.net.Network;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.phys.BlockHitResult;

/** Lets the computers on a network read the quest book of the network owner's team. */
public final class QuestReaderBlock extends HorizontalDirectionalBlock implements AttachmentBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final MapCodec<QuestReaderBlock> CODEC = simpleCodec(QuestReaderBlock::new);
    private static final int LIGHT_CHECK_TICKS = 10;

    public QuestReaderBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected MapCodec<QuestReaderBlock> codec() {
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

    /** Why a reader can't read right now, or null when it can. */
    static String problem(Network network, BlockPos reader) {
        if (network.problem() != null) return network.problem();
        if (!network.serves(reader)) return "the quest reader has no free port, add a switch";
        return QuestBook.problem(network.owner());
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
        var online = problem(NetworkManager.of(level).networkAt(pos), pos) == null;
        if (state.getValue(LIT) != online) level.setBlock(pos, state.setValue(LIT, online), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, LIGHT_CHECK_TICKS);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            var network = NetworkManager.of(server).networkAt(pos);
            var problem = problem(network, pos);
            if (problem != null) {
                player.sendSystemMessage(Component.translatable("message.ccserverroom.quests_offline", problem).withStyle(ChatFormatting.RED));
            } else {
                var book = QuestBook.of(network.owner());
                player.sendSystemMessage(Component.translatable("message.ccserverroom.quests_online", book.done(), book.total())
                    .withStyle(ChatFormatting.GOLD));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
