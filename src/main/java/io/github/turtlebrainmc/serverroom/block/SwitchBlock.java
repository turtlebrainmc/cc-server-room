package io.github.turtlebrainmc.serverroom.block;

import com.mojang.serialization.MapCodec;

public final class SwitchBlock extends GearBlock {
    private static final MapCodec<SwitchBlock> CODEC = simpleCodec(SwitchBlock::new);

    public SwitchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<SwitchBlock> codec() {
        return CODEC;
    }
}
