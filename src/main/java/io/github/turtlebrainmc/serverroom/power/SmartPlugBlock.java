package io.github.turtlebrainmc.serverroom.power;

import com.mojang.serialization.MapCodec;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.PanelBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Sits against a machine and passes it power from a PoE switch. Right-click works like the button on a real one. */
public final class SmartPlugBlock extends PanelBlock {
    /** The light on the front. */
    public enum Light implements StringRepresentable {
        /** Switched off. */
        OFF,
        /** On and working. */
        ON,
        /** On, but something is wrong. */
        PROBLEM;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    private static final MapCodec<SmartPlugBlock> CODEC = simpleCodec(SmartPlugBlock::new);

    public SmartPlugBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIGHT, Light.PROBLEM));
    }

    @Override
    protected MapCodec<SmartPlugBlock> codec() {
        return CODEC;
    }

    @Override
    public boolean needsPoe() {
        return true;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIGHT);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SmartPlugBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Registry.SMART_PLUG_ENTITY.get()) return null;
        return (l, pos, s, entity) -> ((SmartPlugBlockEntity) entity).serverTick((ServerLevel) l);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SmartPlugBlockEntity plug) {
            plug.setOn(!plug.isOn());
            var name = SmartPlugs.nameOf(server, plug);
            player.displayClientMessage(Component.translatable(plug.isOn() ? "message.ccserverroom.plug_on" : "message.ccserverroom.plug_off", name)
                .withStyle(plug.isOn() ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
            var problem = plug.problem();
            if (problem != null) {
                player.displayClientMessage(Component.translatable("message.ccserverroom.plug_problem", problem).withStyle(ChatFormatting.YELLOW), false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /** Redstone only reaches the machine behind the plug, and only when a program asked for it. */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return side == state.getValue(FACING) && level.getBlockEntity(pos) instanceof SmartPlugBlockEntity plug && plug.sendsSignal() ? 15 : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) level.neighborChanged(pos.relative(state.getValue(FACING).getOpposite()), this, pos);
    }
}
