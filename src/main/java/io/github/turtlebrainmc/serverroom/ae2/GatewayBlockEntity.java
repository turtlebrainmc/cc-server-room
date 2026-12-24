package io.github.turtlebrainmc.serverroom.ae2;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.util.AECableType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;

/** The gateway's side of the ME network. It uses one channel and a little power, like any AE2 device. */
public final class GatewayBlockEntity extends BlockEntity implements IInWorldGridNodeHost, IActionHost, ICraftingSimulationRequester {
    private static final IGridNodeListener<GatewayBlockEntity> LISTENER = (gateway, node) -> gateway.setChanged();

    private final IManagedGridNode node = GridHelper.createManagedNode(this, LISTENER)
        .setFlags(GridFlags.REQUIRE_CHANNEL)
        .setInWorldNode(true)
        .setExposedOnSides(EnumSet.allOf(Direction.class))
        .setIdlePowerUsage(2)
        .setTagName("node")
        .setVisualRepresentation(Ae2Module.GATEWAY);
    private final IActionSource source = IActionSource.ofMachine(this);

    public GatewayBlockEntity(BlockPos pos, BlockState state) {
        super(Ae2Module.GATEWAY_ENTITY.get(), pos, state);
    }

    void setOwner(Player player) {
        node.setOwningPlayer(player);
    }

    /** Why storage can't be used right now, or null when it can. */
    String problem() {
        var grid = grid();
        if (grid == null) return "still starting";
        if (grid.size() <= 1) return "not connected to an ME network";
        if (!node.isPowered()) return "the ME network has no power";
        return node.isActive() ? null : "the ME network has no free channel";
    }

    int typesStored() {
        var grid = grid();
        return grid == null ? 0 : grid.getStorageService().getCachedInventory().size();
    }

    IGrid grid() {
        return node.getGrid();
    }

    IActionSource source() {
        return source;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) GridHelper.onFirstTick(this, gateway -> gateway.node.create(gateway.level, gateway.worldPosition));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        node.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        node.destroy();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        node.saveToNBT(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        node.loadFromNBT(tag);
    }

    @Override
    public IGridNode getGridNode(Direction side) {
        return node.getNode();
    }

    @Override
    public AECableType getCableConnectionType(Direction side) {
        return AECableType.SMART;
    }

    @Override
    public IGridNode getActionableNode() {
        return node.getNode();
    }

    @Override
    public IGridNode getGridNode() {
        return node.getNode();
    }

    @Override
    public IActionSource getActionSource() {
        return source;
    }
}
