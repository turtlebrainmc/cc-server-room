package io.github.turtlebrainmc.serverroom.test;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("ccserverroomtest")
public final class TestMod {
    public TestMod() {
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
