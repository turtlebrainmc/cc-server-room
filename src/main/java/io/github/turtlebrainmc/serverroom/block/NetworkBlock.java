package io.github.turtlebrainmc.serverroom.block;

import net.minecraft.world.level.block.state.BlockState;

/** A block that carries the network: cable, switch or router. */
public interface NetworkBlock {
    /** Whether two touching blocks share a network. Cables of different colors do not. */
    static boolean connects(BlockState a, BlockState b) {
        if (!(a.getBlock() instanceof NetworkBlock) || !(b.getBlock() instanceof NetworkBlock)) return false;
        return !(a.getBlock() instanceof CableBlock x && b.getBlock() instanceof CableBlock y) || x.color() == y.color();
    }
}
