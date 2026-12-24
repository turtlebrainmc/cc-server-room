package io.github.turtlebrainmc.serverroom.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class RouterBlock extends GearBlock implements EntityBlock {
    private static final MapCodec<RouterBlock> CODEC = simpleCodec(RouterBlock::new);

    public static final IntegerProperty PORTS = IntegerProperty.create("ports", 0, 4);

    public RouterBlock(Properties properties) {
        super(properties);
    }

    @Override
    public IntegerProperty portLights() {
        return PORTS;
    }

    @Override
    protected MapCodec<RouterBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouterBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof RouterBlockEntity router) {
            router.setOwner(player);
        }
    }
}
