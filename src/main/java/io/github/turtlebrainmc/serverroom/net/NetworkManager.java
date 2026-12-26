package io.github.turtlebrainmc.serverroom.net;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.AccessPointBlock;
import io.github.turtlebrainmc.serverroom.block.AttachmentBlock;
import io.github.turtlebrainmc.serverroom.block.NetworkBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import io.github.turtlebrainmc.serverroom.power.PoeSwitchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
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
    /** Access points in loaded areas. */
    private final Set<BlockPos> accessPoints = new HashSet<>();
    private long lastSweep;

    /** How a computer reaches a network. The signal is 0 over a cable. */
    record Connection(Network network, int signal) {}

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

    public void addAccessPoint(BlockPos pos) {
        accessPoints.add(pos.immutable());
    }

    public static void removeAccessPoint(ServerLevel level, BlockPos pos) {
        var manager = MANAGERS.get(level);
        if (manager != null) manager.accessPoints.remove(pos);
    }

    public static void clearAll() {
        MANAGERS.clear();
        RUNNING.clear();
    }

    ServerLevel level() {
        return level;
    }

    long time() {
        return level.getGameTime();
    }

    /** The network at a cable, switch, router or access point. */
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
        var switches = new TreeSet<BlockPos>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            var state = level.getBlockState(pos);
            cache.put(pos, network);
            if (state.getBlock() instanceof SwitchBlock) switches.add(pos);
            if (state.getBlock() instanceof AttachmentBlock attachment) {
                network.attachments.add(pos);
                if (attachment.prefersPoe()) network.prefersPoe.add(pos);
            }
            if (state.getBlock() instanceof PoeSwitchBlock) network.poeSwitches.add(pos);
            if (state.getBlock() instanceof AccessPointBlock) network.accessPoints.add(pos);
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

        // Attachments pick ports before computers, so adding a computer never knocks out the WiFi or storage.
        network.freePorts = new LinkedHashMap<>(network.gear);
        for (var pos : network.prefersPoe) {
            var port = takePoePort(network, pos);
            if (port != null) network.attachmentPorts.put(pos, port);
        }
        for (var pos : network.attachments) {
            if (network.attachmentPorts.containsKey(pos)) continue;
            var port = takePort(network.nearest.get(pos), network.freePorts);
            if (port != null) network.attachmentPorts.put(pos, port);
        }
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

    /** Takes a port on the closest PoE switch with room. Ordinary switches and routers send no power. */
    private static BlockPos takePoePort(Network network, BlockPos pos) {
        var nearest = network.nearest.get(pos);
        BlockPos choice = null;
        for (var poe : network.poeSwitches) {
            if (network.freePorts.getOrDefault(poe, 0) <= 0) continue;
            if (nearest != null && nearest.gear().equals(poe)) {
                choice = poe;
                break;
            }
            if (choice == null || poe.distSqr(pos) < choice.distSqr(pos)) choice = poe;
        }
        if (choice != null) network.freePorts.merge(choice, -1, Integer::sum);
        return choice;
    }

    /** Takes a port on the closest switch or router, or on any other with room when that one is full. */
    private static BlockPos takePort(Network.Nearest best, Map<BlockPos, Integer> free) {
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

    private static Network.Nearest nearestTo(Network network, BlockPos computer) {
        Network.Nearest best = null;
        for (var side : Direction.values()) {
            var found = network.nearest.get(computer.relative(side));
            if (found != null && (best == null || found.distance() < best.distance())) best = found;
        }
        return best;
    }

    /** How a computer is connected: a working cable first, then WiFi, then a cable that goes nowhere. */
    Connection connectionFor(NetApi api) {
        var wired = wiredNetwork(api);
        if (wired != null && wired.problem() == null) return new Connection(wired, 0);
        var wifi = bestWifi(api);
        return wifi != null ? wifi : wired != null ? new Connection(wired, 0) : null;
    }

    /** The strongest signal from each network in range, whether or not the computer may join it. */
    Collection<Connection> scan(NetApi api) {
        var found = new LinkedHashMap<UUID, Connection>();
        var pos = api.position();
        // A copy, because looking at the world can load another access point.
        for (var point : List.copyOf(accessPoints)) {
            var signal = level.isLoaded(point) ? signal(point, pos) : 0;
            if (signal <= 0) continue;
            var network = networkAt(point);
            if (!network.serves(point)) continue;
            found.merge(network.router().networkId(), new Connection(network, signal), (a, b) -> a.signal >= b.signal ? a : b);
        }
        return found.values();
    }

    private Connection bestWifi(NetApi api) {
        if (!api.hasWifi()) return null;
        Connection best = null;
        for (var option : scan(api)) {
            var router = option.network.router();
            if (!router.allows(api.owner(), api.id())) continue;
            // A network picked with net.join beats a stronger one.
            if (router.networkId().equals(api.preferredNetwork())) return option;
            if (best == null || option.signal > best.signal) best = option;
        }
        return best;
    }

    /** Whether a spot is inside a network's WiFi. */
    boolean covers(Network network, BlockPos spot) {
        for (var point : network.accessPoints) {
            if (network.serves(point) && level.isLoaded(point) && signal(point, spot) > 0) return true;
        }
        return false;
    }

    /** From 100 beside the access point down to 1 at the edge of its range, or 0 when out of reach. */
    private int signal(BlockPos point, BlockPos computer) {
        var range = Config.WIFI_RANGE.get();
        var distance = Math.sqrt(point.distSqr(computer));
        if (distance > range) return 0;
        var penalty = Config.WIFI_WALL_PENALTY.get();
        if (penalty > 0) {
            distance += penalty * wallsBetween(point, computer);
            if (distance > range) return 0;
        }
        return Math.max(1, (int) Math.round(100 * (1 - distance / range)));
    }

    private int wallsBetween(BlockPos from, BlockPos to) {
        var start = from.getCenter();
        var step = to.getCenter().subtract(start);
        var steps = (int) Math.ceil(step.length() * 2);
        var walls = 0;
        var last = from;
        for (var i = 1; i < steps; i++) {
            var pos = BlockPos.containing(start.add(step.scale((double) i / steps)));
            if (pos.equals(last) || pos.equals(to)) continue;
            last = pos;
            if (level.isLoaded(pos) && level.getBlockState(pos).isSolidRender(level, pos)) walls++;
        }
        return walls;
    }

    /** The network a computer is plugged into. A working one wins when it touches several. */
    private Network wiredNetwork(NetApi api) {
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
        var signals = new IdentityHashMap<NetApi, Integer>();
        for (var api : RUNNING) {
            if (api.level() != level) continue;
            var connection = connectionFor(api);
            if (connection == null || connection.network != network) continue;
            found.add(api);
            signals.put(api, connection.signal);
        }
        // Oldest computer first, so names and ports stay the same after a reboot.
        found.sort(Comparator.comparingInt(NetApi::id));

        var free = new LinkedHashMap<>(network.freePorts);
        var names = new HashSet<String>();
        var devices = new ArrayList<Network.Device>(found.size());
        for (var api : found) {
            // Two computers with one label would be ambiguous, so later ones get their ID added.
            var name = api.preferredName();
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                name = name + "-" + api.id();
                names.add(name.toLowerCase(Locale.ROOT));
            }
            var signal = signals.get(api);
            var port = signal > 0 ? null : takePort(nearestTo(network, api.position()), free);
            if (signal == 0 && port == null) {
                // Every port is taken, but a turtle with a WiFi card can still use that.
                var wifi = bestWifi(api);
                if (wifi != null && wifi.network == network) signal = wifi.signal;
            }
            devices.add(new Network.Device(api, name, port, signal));
        }
        return devices;
    }
}
