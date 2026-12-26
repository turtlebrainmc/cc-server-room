package io.github.turtlebrainmc.serverroom.power;

import com.mojang.serialization.MapCodec;
import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A switch that takes FE from any side and sends it down its ports, to smart plugs and turtles. */
public final class PoeSwitchBlock extends SwitchBlock implements EntityBlock {
    /** Whether it has power stored. */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final MapCodec<PoeSwitchBlock> CODEC = simpleCodec(PoeSwitchBlock::new);
    private static final int TICKS_BETWEEN_FUELING = 10;

    public PoeSwitchBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override
    protected MapCodec<PoeSwitchBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PoeSwitchBlockEntity(pos, state);
    }

    @Override
    protected BlockState extraLights(BlockState state, ServerLevel level, BlockPos pos) {
        return state.setValue(POWERED, level.getBlockEntity(pos) instanceof PoeSwitchBlockEntity poe && poe.stored() > 0);
    }

    @Override
    protected Component extraStatus(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PoeSwitchBlockEntity poe
            ? Component.translatable("message.ccserverroom.poe", poe.stored(), poe.energy().getMaxEnergyStored()) : null;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        var cost = Config.POE_POWER_PER_FUEL.get();
        if (cost <= 0 || !(level.getBlockEntity(pos) instanceof PoeSwitchBlockEntity poe) || poe.stored() < cost) return;
        var each = Math.max(1, (int) ((long) Config.POE_PORT_POWER.get() * TICKS_BETWEEN_FUELING / cost));
        poe.drain(cost * NetworkManager.of(level).networkAt(pos).fuelTurtles(pos, each, poe.stored() / cost));
    }
}
