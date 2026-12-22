package io.github.turtlebrainmc.serverroom.net;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** A snapshot of one connected group of cables, switches and routers. */
public final class Network {
    final List<RouterBlockEntity> routers = new ArrayList<>();
    int switches;
    boolean tooBig;
    final long builtAt;

    private final NetworkManager manager;
    private List<Device> devices;
    private long devicesAt;

    record Device(NetApi api, String name, boolean hasPort) {}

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
        return Config.ROUTER_PORTS.get() + switches * Config.SWITCH_PORTS.get();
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

    public List<Component> describe() {
        var lines = new ArrayList<Component>();
        var problem = problem();
        if (problem != null) {
            lines.add(Component.translatable("message.ccserverroom.offline", problem).withStyle(ChatFormatting.RED));
            return lines;
        }
        var all = devices();
        lines.add(Component.translatable("message.ccserverroom.online", name()).withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("message.ccserverroom.ports", Math.min(all.size(), ports()), ports()));
        for (var device : all) {
            lines.add(device.hasPort
                ? Component.literal(" - " + device.name)
                : Component.translatable("message.ccserverroom.no_port", device.name).withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }
}
