package io.github.turtlebrainmc.serverroom.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import java.util.UUID;

/** Pretend players that can walk into things and pick them up. */
final class TestPlayers {
    private TestPlayers() {}

    /** The stock helper's players can't be sent other mods' packets, so this one says it understands them all. */
    static ServerPlayer player(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "Tester"), false);
        var player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        move(h, player, new BlockPos(3, 1, 5));
        // Nobody is connected, so do what the connection normally does every tick. That includes picking items up.
        h.onEachTick(() -> {
            if (!player.isRemoved()) player.doTick();
        });
        return player;
    }

    static void move(GameTestHelper h, ServerPlayer player, BlockPos to) {
        var pos = h.absolutePos(to);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }
}
