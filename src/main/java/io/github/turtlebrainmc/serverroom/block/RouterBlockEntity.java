package io.github.turtlebrainmc.serverroom.block;

import io.github.turtlebrainmc.serverroom.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Remembers who owns the network and what it is called. The owner and permanent ID are not used for
 * permissions yet; they are saved now so worlds keep them when clan sharing arrives.
 */
public final class RouterBlockEntity extends BlockEntity {
    private UUID networkId = UUID.randomUUID();
    private UUID owner;
    private String ownerName;
    private Component customName;

    public RouterBlockEntity(BlockPos pos, BlockState state) {
        super(Registry.ROUTER_ENTITY.get(), pos, state);
    }

    void setOwner(Player player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        setChanged();
    }

    public UUID owner() {
        return owner;
    }

    public UUID networkId() {
        return networkId;
    }

    public String networkName() {
        if (customName != null) return customName.getString();
        return ownerName != null ? ownerName + "'s network" : "network";
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("NetworkId", networkId);
        if (owner != null) tag.putUUID("Owner", owner);
        if (ownerName != null) tag.putString("OwnerName", ownerName);
        if (customName != null) tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("NetworkId")) networkId = tag.getUUID("NetworkId");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.contains("OwnerName") ? tag.getString("OwnerName") : null;
        customName = tag.contains("CustomName") ? parseCustomNameSafe(tag.getString("CustomName"), registries) : null;
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        customName = input.get(DataComponents.CUSTOM_NAME);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(DataComponents.CUSTOM_NAME, customName);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("CustomName");
    }
}
