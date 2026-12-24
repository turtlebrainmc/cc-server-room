package io.github.turtlebrainmc.serverroom.net;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.NetworkBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds networks in one dimension. Results are kept until a network block changes, and re-checked at least
 * once a second to notice areas loading and unloading. Never loads chunks. Server thread only.
 */
public final class NetworkManager {
    private static final int MAX_AGE_TICKS = 20;
    private static final Map<ServerLevel, NetworkManager> MANAGERS = new IdentityHashMap<>();
    /** Every running computer. Computers start and stop on other threads. */
    static final Set<NetApi> RUNNING = ConcurrentHashMap.newKeySet();

    private final ServerLevel level;
    private final Map<BlockPos, Network> cache = new HashMap<>();
    private long lastSweep;

    private NetworkManager(ServerLevel level) {
        this.level = level;
    }

    public static NetworkManager of(ServerLevel level) {
        return MANAGERS.computeIfAbsent(level, NetworkManager::new);
    }

    public static void changed(Level level) {
        if (level instanceof ServerLevel server) {
            var manager = MANAGERS.get(server);
            if (manager != null) manager.cache.clear();
        }
    }

    public static void clearAll() {
        MANAGERS.clear();
        RUNNING.clear();
    }

    long time() {
        return level.getGameTime();
    }

    /** The network at a cable, switch or router. */
    public Network networkAt(BlockPos start) {
        var now = time();
        if (now - lastSweep >= MAX_AGE_TICKS) {
            cache.values().removeIf(n -> now - n.builtAt >= MAX_AGE_TICKS);
            lastSweep = now;
        }
        var known = cache.get(start);
        return known != null && now - known.builtAt < MAX_AGE_TICKS ? known : build(start, now);
    }

    private Network build(BlockPos start, long now) {
        var network = new Network(this, now);
        var limit = Config.MAX_BLOCKS.get();
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        var switches = new ArrayList<BlockPos>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            var state = level.getBlockState(pos);
            cache.put(pos, network);
            if (state.getBlock() instanceof SwitchBlock) switches.add(pos);
            if (level.getBlockEntity(pos) instanceof RouterBlockEntity router) network.routers.add(router);
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (seen.contains(next) || !level.isLoaded(next)) continue;
                if (!NetworkBlock.connects(state, level.getBlockState(next))) continue;
                if (seen.size() >= limit) {
                    network.tooBig = true;
                    return network;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        for (var pos : switches) network.gear.put(pos, Config.SWITCH_PORTS.get());
        for (var router : network.routers) network.gear.put(router.getBlockPos(), Config.ROUTER_PORTS.get());
        findNearestGear(network);
        return network;
    }

    /** Spreads out from every switch and router at once, so each cable learns which one it is closest to. */
    private void findNearestGear(Network network) {
        var queue = new ArrayDeque<BlockPos>();
        for (var pos : network.gear.keySet()) {
            network.nearest.put(pos, new Network.Nearest(pos, 0));
            queue.add(pos);
        }
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            var here = network.nearest.get(pos);
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (network.nearest.containsKey(next) || cache.get(next) != network) continue;
                if (!NetworkBlock.connects(level.getBlockState(pos), level.getBlockState(next))) continue;
                network.nearest.put(next, new Network.Nearest(here.gear(), here.distance() + 1));
                queue.add(next);
            }
        }
    }

    /** Takes a port on the closest switch or router, or on any other with room when that one is full. */
    private static BlockPos takePort(Network network, NetApi api, Map<BlockPos, Integer> free) {
        Network.Nearest best = null;
        for (var side : Direction.values()) {
            var found = network.nearest.get(api.position().relative(side));
            if (found != null && (best == null || found.distance() < best.distance())) best = found;
        }
        if (best == null) return null;
        var choice = free.getOrDefault(best.gear(), 0) > 0 ? best.gear() : null;
        if (choice == null) {
            for (var entry : free.entrySet()) {
                if (entry.getValue() > 0) {
                    choice = entry.getKey();
                    break;
                }
            }
        }
        if (choice != null) free.merge(choice, -1, Integer::sum);
        return choice;
    }

    /** The network a computer is plugged into. A working one wins when it touches several. */
    Network networkFor(NetApi api) {
        if (!api.canPlugIn()) return null;
        var pos = api.position();
        Network fallback = null;
        for (var side : Direction.values()) {
            var next = pos.relative(side);
            if (!level.isLoaded(next) || !(level.getBlockState(next).getBlock() instanceof NetworkBlock)) continue;
            var network = networkAt(next);
            if (network.problem() == null) return network;
            if (fallback == null) fallback = network;
        }
        return fallback;
    }

    List<Network.Device> findDevices(Network network) {
        var found = new ArrayList<NetApi>();
        for (var api : RUNNING) {
            if (api.level() == level && networkFor(api) == network) found.add(api);
        }
        // Oldest computer first, so names and ports stay the same after a reboot.
        found.sort(Comparator.comparingInt(NetApi::id));

        var free = new LinkedHashMap<>(network.gear);
        var names = new HashSet<String>();
        var devices = new ArrayList<Network.Device>(found.size());
        for (var api : found) {
            // Two computers with one label would be ambiguous, so later ones get their ID added.
            var name = api.preferredName();
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                name = name + "-" + api.id();
                names.add(name.toLowerCase(Locale.ROOT));
            }
            devices.add(new Network.Device(api, name, takePort(network, api, free)));
        }
        return devices;
    }
}
