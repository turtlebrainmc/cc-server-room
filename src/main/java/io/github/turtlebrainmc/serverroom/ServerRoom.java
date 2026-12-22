package io.github.turtlebrainmc.serverroom;

import com.mojang.logging.LogUtils;
import dan200.computercraft.api.ComputerCraftAPI;
import io.github.turtlebrainmc.serverroom.net.NetApi;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

@Mod(ServerRoom.ID)
public final class ServerRoom {
    public static final String ID = "ccserverroom";
    public static final Logger LOG = LogUtils.getLogger();

    public ServerRoom(IEventBus modBus, ModContainer container) {
        Registry.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        modBus.addListener((FMLCommonSetupEvent event) ->
            event.enqueueWork(() -> ComputerCraftAPI.registerAPIFactory(NetApi::new)));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> NetworkManager.clearAll());
    }
}
