package io.github.turtlebrainmc.serverroom.net;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A snapshot of one connected group of cables, switches and routers. */
public final class Network {
    final List<RouterBlockEntity> routers = new ArrayList<>();
    /** Every switch and router, and how many devices each has room for. Switches come first. */
    final Map<BlockPos, Integer> gear = new LinkedHashMap<>();
    /** The closest switch or router to each block, counted along the cable. */
    final Map<BlockPos, Nearest> nearest = new HashMap<>();
    boolean tooBig;
    final long builtAt;

    private final NetworkManager manager;
    private List<Device> devices;
    private long devicesAt;

    record Nearest(BlockPos gear, int distance) {}

    /** @param port the switch or router this device is plugged into, or null when every port is taken */
    record Device(NetApi api, String name, BlockPos port) {
        boolean hasPort() {
            return port != null;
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

    public int ports() {
        return gear.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** How many devices are plugged into one switch or router. */
    public int portsUsedAt(BlockPos pos) {
        var used = 0;
        for (var device : devices()) if (pos.equals(device.port)) used++;
        return used;
    }

    /** Everything plugged in. The oldest computers (lowest ID) get the ports when there are not enough. */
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
        lines.add(Component.translatable("message.ccserverroom.ports", Math.min(all.size(), ports()), ports()));
        if (gear.size() > 1) {
            lines.add(Component.translatable("message.ccserverroom.ports_here", portsUsedAt(clicked), gear.getOrDefault(clicked, 0)));
        }
        for (var device : all) {
            lines.add(device.hasPort()
                ? Component.literal(" - " + device.name)
                : Component.translatable("message.ccserverroom.no_port", device.name).withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }
}
