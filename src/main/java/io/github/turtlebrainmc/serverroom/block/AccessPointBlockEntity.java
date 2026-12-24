package io.github.turtlebrainmc.serverroom.block;

import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Only here to tell the network manager when an access point loads and unloads. */
public final class AccessPointBlockEntity extends BlockEntity {
    public AccessPointBlockEntity(BlockPos pos, BlockState state) {
        super(Registry.ACCESS_POINT_ENTITY.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) NetworkManager.of(server).addAccessPoint(worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        forget();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        forget();
    }

    private void forget() {
        if (level instanceof ServerLevel server) NetworkManager.removeAccessPoint(server, worldPosition);
    }
}
