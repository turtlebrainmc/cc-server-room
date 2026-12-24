package io.github.turtlebrainmc.serverroom;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-world settings, saved in world/serverconfig/ccserverroom-server.toml. */
public final class Config {
    public static final ModConfigSpec.IntValue ROUTER_PORTS;
    public static final ModConfigSpec.IntValue SWITCH_PORTS;
    public static final ModConfigSpec.IntValue MAX_BLOCKS;
    public static final ModConfigSpec.IntValue MESSAGES_PER_SECOND;
    public static final ModConfigSpec.IntValue MAX_MESSAGE_SIZE;
    public static final ModConfigSpec.IntValue WIFI_RANGE;
    public static final ModConfigSpec.IntValue WIFI_WALL_PENALTY;
    static final ModConfigSpec SPEC;

    static {
        var b = new ModConfigSpec.Builder();
        ROUTER_PORTS = b.comment("How many computers a router can serve by itself.")
            .defineInRange("routerPorts", 4, 1, 1024);
        SWITCH_PORTS = b.comment("How many more computers each switch adds to its network.")
            .defineInRange("switchPorts", 8, 1, 1024);
        MAX_BLOCKS = b.comment("The most cables, switches and routers one network can have.")
            .defineInRange("maxNetworkBlocks", 4096, 16, 65536);
        MESSAGES_PER_SECOND = b.comment("The most messages one computer can send each second.")
            .defineInRange("messagesPerSecond", 20, 1, 1000);
        MAX_MESSAGE_SIZE = b.comment("The largest message, in characters. A number or true/false counts as 8.")
            .defineInRange("maxMessageSize", 16384, 64, 1048576);
        WIFI_RANGE = b.comment("How many blocks an access point reaches.")
            .defineInRange("wifiRange", 64, 1, 512);
        WIFI_WALL_PENALTY = b.comment("Realistic walls: blocks of range lost for each solid block in the way. 0 turns this off.")
            .defineInRange("wifiWallPenalty", 0, 0, 512);
        SPEC = b.build();
    }

    private Config() {}
}
