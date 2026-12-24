package io.github.turtlebrainmc.serverroom.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class SwitchBlock extends GearBlock {
    private static final MapCodec<SwitchBlock> CODEC = simpleCodec(SwitchBlock::new);

    public static final IntegerProperty PORTS = IntegerProperty.create("ports", 0, 8);

    public SwitchBlock(Properties properties) {
        super(properties);
    }

    @Override
    public IntegerProperty portLights() {
        return PORTS;
    }

    @Override
    protected MapCodec<SwitchBlock> codec() {
        return CODEC;
    }
}
