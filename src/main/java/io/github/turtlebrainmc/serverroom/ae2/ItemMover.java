package io.github.turtlebrainmc.serverroom.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.GridHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.NetworkBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;

/**
 * Moves items between ME storage and an inventory touching the gateway. Every step is tried first and then done,
 * and anything that does not fit goes back where it came from, so items are never copied or lost.
 */
final class ItemMover {
    record Result(int moved, String problem) {}

    private ItemMover() {}

    /**
     * The inventory to use: the side that was asked for, else the calling turtle when it touches the gateway, else the
     * first chest or machine beside it.
     */
    static IItemHandler findInventory(GatewayBlockEntity gateway, BlockPos caller, Direction side) {
        if (side != null) return inventory(gateway, side);
        for (var toward : Direction.values()) {
            if (!gateway.getBlockPos().relative(toward).equals(caller)) continue;
            var own = inventory(gateway, toward);
            if (own != null) return own;
        }
        for (var toward : Direction.values()) {
            var pos = gateway.getBlockPos().relative(toward);
            if (!gateway.getLevel().isLoaded(pos)) continue;
            var state = gateway.getLevel().getBlockState(pos);
            // Not other turtles, and not AE2's own blocks, which would only move items in a circle.
            if (state.is(Registry.NETWORK_DEVICES) || state.getBlock() instanceof NetworkBlock) continue;
            if (GridHelper.getNodeHost(gateway.getLevel(), pos) != null) continue;
            var found = inventory(gateway, toward);
            if (found != null) return found;
        }
        return null;
    }

    private static IItemHandler inventory(GatewayBlockEntity gateway, Direction side) {
        var pos = gateway.getBlockPos().relative(side);
        if (!gateway.getLevel().isLoaded(pos)) return null;
        return gateway.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side.getOpposite());
    }

    static Result export(GatewayBlockEntity gateway, IItemHandler target, ResourceLocation item, int count) {
        var grid = gateway.grid();
        var storage = grid.getStorageService().getInventory();
        var energy = grid.getEnergyService();
        // One item can be stored in several versions, such as damaged or named ones.
        var versions = new ArrayList<AEItemKey>();
        for (var entry : grid.getStorageService().getCachedInventory()) {
            if (entry.getLongValue() > 0 && entry.getKey() instanceof AEItemKey key && key.getId().equals(item)) versions.add(key);
        }
        if (versions.isEmpty()) return new Result(0, "none in storage");

        var moved = 0;
        for (var key : versions) {
            while (moved < count) {
                var want = Math.min(count - moved, key.getMaxStackSize());
                var fits = want - ItemHandlerHelper.insertItemStacked(target, key.toStack(want), true).getCount();
                if (fits <= 0) return new Result(moved, "no room for more");
                var taken = (int) StorageHelper.poweredExtraction(energy, storage, key, fits, gateway.source());
                if (taken <= 0) {
                    // Nothing came out: either it is gone, or it is there and AE2 lacks the power to move it.
                    if (storage.extract(key, 1, Actionable.SIMULATE, gateway.source()) > 0) return new Result(moved, "the ME network is low on power");
                    break;
                }
                var left = ItemHandlerHelper.insertItemStacked(target, key.toStack(taken), false);
                moved += taken - left.getCount();
                if (!left.isEmpty()) {
                    putBack(gateway, left);
                    return new Result(moved, "no room for more");
                }
            }
        }
        return new Result(moved, moved == 0 ? "none in storage" : moved < count ? "ran out" : null);
    }

    /** Takes up to this many of one item out of storage. Can come back smaller, or empty. */
    static ItemStack take(GatewayBlockEntity gateway, AEItemKey key, int count) {
        if (count <= 0) return ItemStack.EMPTY;
        var grid = gateway.grid();
        var taken = StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(), key, count, gateway.source());
        return taken <= 0 ? ItemStack.EMPTY : key.toStack((int) taken);
    }

    private static void putBack(GatewayBlockEntity gateway, ItemStack stack) {
        var grid = gateway.grid();
        var stored = grid.getStorageService().getInventory()
            .insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, gateway.source());
        if (stored < stack.getCount()) drop(gateway, stack.copyWithCount((int) (stack.getCount() - stored)));
    }

    private static void drop(GatewayBlockEntity gateway, ItemStack stack) {
        Block.popResource(gateway.getLevel(), gateway.getBlockPos().above(), stack);
    }

    /** @param item only this item, or null for anything */
    static Result importItems(GatewayBlockEntity gateway, IItemHandler from, ResourceLocation item, int count) {
        var grid = gateway.grid();
        var storage = grid.getStorageService().getInventory();
        var energy = grid.getEnergyService();
        var moved = 0;
        var refused = false;
        for (var slot = 0; slot < from.getSlots() && moved < count; slot++) {
            var offered = from.extractItem(slot, count - moved, true);
            if (offered.isEmpty()) continue;
            var key = AEItemKey.of(offered);
            if (key == null || item != null && !key.getId().equals(item)) continue;
            var room = (int) StorageHelper.poweredInsert(energy, storage, key, offered.getCount(), gateway.source(), Actionable.SIMULATE);
            if (room <= 0) {
                refused = true;
                continue;
            }
            var taken = from.extractItem(slot, room, false);
            if (taken.isEmpty()) continue;
            var stored = (int) StorageHelper.poweredInsert(energy, storage, AEItemKey.of(taken), taken.getCount(), gateway.source());
            moved += stored;
            if (stored < taken.getCount()) {
                var left = ItemHandlerHelper.insertItemStacked(from, taken.copyWithCount(taken.getCount() - stored), false);
                if (!left.isEmpty()) drop(gateway, left);
                refused = true;
            }
        }
        return new Result(moved, refused ? "storage is full" : moved == 0 ? "nothing to import" : null);
    }
}
