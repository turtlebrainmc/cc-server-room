package io.github.turtlebrainmc.serverroom.power;

import io.github.turtlebrainmc.serverroom.net.Network;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Finds the smart plugs on a network and gives each one a name of its own. */
final class SmartPlugs {
    private SmartPlugs() {}

    static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Every plug by its name in lower case. A new plug is named after its machine, with a number when that is taken, and
     * keeps the name from then on. One with no machine yet is only called "plug" until it gets one.
     */
    static Map<String, SmartPlugBlockEntity> byName(ServerLevel level, Network network) {
        var named = new ArrayList<SmartPlugBlockEntity>();
        var unnamed = new ArrayList<SmartPlugBlockEntity>();
        for (var pos : network.attachments()) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SmartPlugBlockEntity plug) {
                (plug.name() != null ? named : unnamed).add(plug);
            }
        }
        var plugs = new LinkedHashMap<String, SmartPlugBlockEntity>();
        for (var plug : named) {
            var unique = unique(plugs, plug.name());
            if (!unique.equals(plug.name())) plug.setName(unique);
            plugs.put(key(unique), plug);
        }
        for (var plug : unnamed) {
            var machine = plug.machineName();
            var unique = unique(plugs, machine != null ? key(machine) : "plug");
            if (machine != null) plug.setName(unique);
            plugs.put(key(unique), plug);
        }
        return plugs;
    }

    private static String unique(Map<String, SmartPlugBlockEntity> taken, String wanted) {
        if (!taken.containsKey(key(wanted))) return wanted;
        var number = 2;
        while (taken.containsKey(key(wanted + "-" + number))) number++;
        return wanted + "-" + number;
    }

    static String nameOf(ServerLevel level, SmartPlugBlockEntity plug) {
        for (var entry : byName(level, NetworkManager.of(level).networkAt(plug.getBlockPos())).entrySet()) {
            if (entry.getValue() == plug) return plug.name() != null ? plug.name() : entry.getKey();
        }
        return "plug";
    }
}
