package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Config;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("ccserverroomtest")
public final class TestMod {
    public TestMod() {
        // Short range, so tests side by side and a turtle climbing a few blocks can tell the difference.
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (!Boolean.getBoolean("serverroom.photo")) Config.WIFI_RANGE.set(5);
        });
        // The test server ticks as fast as it can, but ComputerCraft computers run in real time.
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            try {
                Thread.sleep(40);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }
}
