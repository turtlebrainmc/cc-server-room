package io.github.turtlebrainmc.serverroom.net;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/** A snapshot of one connected group of cables, switches and routers. */
public final class Network {
    final List<RouterBlockEntity> routers = new ArrayList<>();
    /** Every switch and router, and how many devices each has room for. Switches come first. */
    final Map<BlockPos, Integer> gear = new LinkedHashMap<>();
    /** The closest switch or router to each block, counted along the cable. */
    final Map<BlockPos, Nearest> nearest = new HashMap<>();
    /** Access points, AE2 gateways and other blocks that each use a port, in a fixed order. */
    final TreeSet<BlockPos> attachments = new TreeSet<>();
    /** The access points among them. */
    final TreeSet<BlockPos> accessPoints = new TreeSet<>();
    /** The attachments that pick a PoE switch first. */
    final TreeSet<BlockPos> prefersPoe = new TreeSet<>();
    /** Switches that send power down their ports. */
    final TreeSet<BlockPos> poeSwitches = new TreeSet<>();
    /** The switch or router each attachment is plugged into. One that is missing here found no free port. */
    final Map<BlockPos, BlockPos> attachmentPorts = new HashMap<>();
    /** Ports left for computers after the attachments took theirs. */
    Map<BlockPos, Integer> freePorts = Map.of();
    boolean tooBig;
    final long builtAt;

    private final NetworkManager manager;
    private List<Device> devices;
    private long devicesAt;

    record Nearest(BlockPos gear, int distance) {}

    /**
     * @param port   the switch or router a wired device is plugged into, or null when every port is taken
     * @param signal WiFi strength from 1 to 100, or 0 for a wired device
     */
    record Device(NetApi api, String name, BlockPos port, int signal) {
        boolean online() {
            return port != null || signal > 0;
        }
    }

    Network(NetworkManager manager, long builtAt) {
        this.manager = manager;
        this.builtAt = builtAt;
    }

    /** Why this network is down, or null when it works. */
    public String problem() {
        if (tooBig) return "network is too big";
        if (routers.isEmpty()) return "no router on this network";
        return routers.size() > 1 ? "more than one router on this network" : null;
    }

    public String name() {
        return routers.size() == 1 ? routers.getFirst().networkName() : null;
    }

    RouterBlockEntity router() {
        return routers.size() == 1 ? routers.getFirst() : null;
    }

    /** Whether an access point or gateway is up: the network works and it has a port. */
    public boolean serves(BlockPos attachment) {
        return problem() == null && attachmentPorts.containsKey(attachment);
    }

    /** The switch or router an attachment is plugged into, or null. Known even without a router, since power needs none. */
    public BlockPos portOf(BlockPos attachment) {
        return attachmentPorts.get(attachment);
    }

    /** Fuels the turtles plugged into one PoE switch. Returns how much fuel was given out. */
    public int fuelTurtles(BlockPos poeSwitch, int mostEach, int mostTotal) {
        var given = 0;
        for (var device : devices()) {
            if (!poeSwitch.equals(device.port)) continue;
            var turtle = device.api.turtle();
            if (turtle == null || !turtle.isFuelNeeded()) continue;
            var fuel = Math.min(Math.min(mostEach, mostTotal - given), turtle.getFuelLimit() - turtle.getFuelLevel());
            if (fuel <= 0) continue;
            turtle.addFuel(fuel);
            given += fuel;
        }
        return given;
    }

    ServerLevel level() {
        return manager.level();
    }

    /** The player who owns the network, or null when nobody does. */
    public UUID owner() {
        return router() == null ? null : router().owner();
    }

    public Iterable<BlockPos> attachments() {
        return attachments;
    }

    public int ports() {
        return gear.values().stream().mapToInt(Integer::intValue).sum();
    }

    int portsUsed() {
        var used = attachmentPorts.size();
        for (var device : devices()) if (device.port != null) used++;
        return used;
    }

    /** How many computers and attachments are plugged into one switch or router. */
    public int portsUsedAt(BlockPos pos) {
        var used = 0;
        for (var port : attachmentPorts.values()) if (port.equals(pos)) used++;
        for (var device : devices()) if (pos.equals(device.port)) used++;
        return used;
    }

    /** Every computer on the network. The oldest computers (lowest ID) get the ports when there are not enough. */
    List<Device> devices() {
        var now = manager.time();
        if (devices == null || devicesAt != now) {
            devices = manager.findDevices(this);
            devicesAt = now;
        }
        return devices;
    }

    Device find(NetApi api) {
        for (var device : devices()) if (device.api == api) return device;
        // It may have arrived after this tick's list was made, like a turtle that just moved, so look again.
        devices = null;
        for (var device : devices()) if (device.api == api) return device;
        return null;
    }

    public List<Component> describe(BlockPos clicked) {
        var lines = new ArrayList<Component>();
        var problem = problem();
        if (problem != null) {
            lines.add(Component.translatable("message.ccserverroom.offline", problem).withStyle(ChatFormatting.RED));
            return lines;
        }
        var all = devices();
        lines.add(Component.translatable("message.ccserverroom.online", name()).withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("message.ccserverroom.ports", portsUsed(), ports()));
        if (attachments.contains(clicked) && !serves(clicked)) {
            lines.add(Component.translatable("message.ccserverroom.block_no_port").withStyle(ChatFormatting.YELLOW));
        } else if (accessPoints.contains(clicked)) {
            lines.add(Component.translatable("message.ccserverroom.range", Config.WIFI_RANGE.get()));
        } else if (gear.size() > 1 && gear.containsKey(clicked)) {
            lines.add(Component.translatable("message.ccserverroom.ports_here", portsUsedAt(clicked), gear.get(clicked)));
        }
        if (!accessPoints.isEmpty()) lines.add(Component.translatable("message.ccserverroom.access_points", accessPoints.stream().filter(this::serves).count()));
        for (var device : all) {
            lines.add(device.signal > 0 ? Component.translatable("message.ccserverroom.wifi_device", device.name, device.signal)
                : device.port != null ? Component.literal(" - " + device.name)
                : Component.translatable("message.ccserverroom.no_port", device.name).withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }
}
