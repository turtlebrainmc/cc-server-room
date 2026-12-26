package io.github.turtlebrainmc.serverroom.ae2;

import appeng.api.stacks.AEItemKey;
import io.github.turtlebrainmc.serverroom.net.Delivery;
import io.github.turtlebrainmc.serverroom.net.Network;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Picks whole sets of items out of storage for one player: either everything that was asked for, or nothing. */
public final class StorageDelivery {
    /**
     * @param what    what it is called when it is missing
     * @param item    the only item that can count, or null when it could be anything
     * @param accepts whether an exact stack counts
     */
    public record Wanted(String what, ResourceLocation item, Predicate<ItemStack> accepts, long count) {}

    /** @param dropped how many items were dropped, when there was no problem */
    public record Result(int dropped, String problem) {}

    private final GatewayBlockEntity gateway;
    private final Map<ResourceLocation, List<AEItemKey>> stored = new HashMap<>();
    private final Map<AEItemKey, Long> counts = new HashMap<>();

    private StorageDelivery(GatewayBlockEntity gateway) {
        this.gateway = gateway;
        var service = gateway.grid().getStorageService();
        service.invalidateCache();
        for (var entry : service.getCachedInventory()) {
            if (!(entry.getKey() instanceof AEItemKey key) || entry.getLongValue() <= 0) continue;
            stored.computeIfAbsent(key.getId(), id -> new ArrayList<>()).add(key);
            counts.put(key, entry.getLongValue());
        }
    }

    /** Why storage can't be used, or null when it can. */
    public static String problem(Network network, net.minecraft.server.level.ServerLevel level) {
        return AeApi.findGateway(level, network).problem();
    }

    /** A look at what is stored right now. Only call this when there is no {@link #problem}. */
    public static StorageDelivery open(Network network, net.minecraft.server.level.ServerLevel level) {
        return new StorageDelivery(AeApi.findGateway(level, network).gateway());
    }

    public net.minecraft.core.BlockPos position() {
        return gateway.getBlockPos();
    }

    /** What to take for everything on the list, or null with the shortfalls added to {@code missing}. */
    private Map<AEItemKey, Long> plan(List<Wanted> list, List<String> missing) {
        var plan = new LinkedHashMap<AEItemKey, Long>();
        for (var wanted : list) {
            var left = wanted.count;
            for (var key : wanted.item != null ? stored.getOrDefault(wanted.item, List.of()) : counts.keySet()) {
                if (left <= 0) break;
                var free = counts.get(key) - plan.getOrDefault(key, 0L);
                if (free <= 0 || !wanted.accepts.test(key.getReadOnlyStack())) continue;
                var used = Math.min(free, left);
                plan.merge(key, used, Long::sum);
                left -= used;
            }
            if (left > 0) missing.add(left + " " + wanted.what);
        }
        return missing.isEmpty() ? plan : null;
    }

    public boolean has(List<Wanted> list) {
        return plan(list, new ArrayList<>()) != null;
    }

    /** Drops everything on the list on the player, or nothing at all. */
    public Result dropAll(List<Wanted> list, ServerPlayer player) {
        var missing = new ArrayList<String>();
        var plan = plan(list, missing);
        if (plan == null) return new Result(0, "missing " + String.join(", ", missing));

        var pack = new Delivery.Pack(player);
        for (var entry : plan.entrySet()) {
            for (var left = entry.getValue(); left > 0; left -= entry.getKey().getMaxStackSize()) {
                if (pack.add(entry.getKey().toStack((int) Math.min(left, entry.getKey().getMaxStackSize()))) > 0) return new Result(0, "your pack is full");
            }
        }
        var stacks = new ArrayList<ItemStack>();
        var dropped = 0;
        for (var entry : plan.entrySet()) {
            for (var left = entry.getValue(); left > 0; ) {
                var stack = ItemMover.take(gateway, entry.getKey(), (int) Math.min(left, entry.getKey().getMaxStackSize()));
                if (stack.isEmpty()) break;
                stacks.add(stack);
                dropped += stack.getCount();
                left -= stack.getCount();
            }
        }
        gateway.grid().getStorageService().invalidateCache();
        Delivery.drop(player, stacks);
        return dropped > 0 ? new Result(dropped, null) : new Result(0, "the ME network is low on power");
    }
}
