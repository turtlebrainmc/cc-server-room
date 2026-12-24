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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Remembers who owns the network, what it is called and who may use its WiFi. The owner's turtles and pocket
 * computers always may. Anyone else needs the password, which is only stored scrambled.
 */
public final class RouterBlockEntity extends BlockEntity {
    private UUID networkId = UUID.randomUUID();
    private UUID owner;
    private String ownerName;
    private Component customName;
    private byte[] password;
    /** Computers that gave the right password. */
    private final Set<Integer> guests = new HashSet<>();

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

    public boolean isOwner(UUID player) {
        return owner != null && owner.equals(player);
    }

    /** Whether a turtle or pocket computer may join over WiFi. */
    public boolean allows(UUID player, int computerId) {
        return isOwner(player) || guests.contains(computerId);
    }

    public boolean hasPassword() {
        return password != null;
    }

    public void setPassword(String text) {
        password = text == null ? null : scramble(text);
        guests.clear();
        setChanged();
    }

    public boolean unlock(int computerId, String text) {
        if (password == null || !MessageDigest.isEqual(password, scramble(text))) return false;
        guests.add(computerId);
        setChanged();
        return true;
    }

    private byte[] scramble(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest((networkId + text).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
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
        if (password != null) tag.putByteArray("Password", password);
        if (!guests.isEmpty()) tag.putIntArray("Guests", guests.stream().mapToInt(Integer::intValue).toArray());
        if (customName != null) tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("NetworkId")) networkId = tag.getUUID("NetworkId");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        password = tag.contains("Password") ? tag.getByteArray("Password") : null;
        guests.clear();
        for (var guest : tag.getIntArray("Guests")) guests.add(guest);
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
