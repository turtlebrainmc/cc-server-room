package io.github.turtlebrainmc.serverroom;

import com.mojang.logging.LogUtils;
import dan200.computercraft.api.ComputerCraftAPI;
import io.github.turtlebrainmc.serverroom.net.NetApi;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import io.github.turtlebrainmc.serverroom.ae2.Ae2Module;
import io.github.turtlebrainmc.serverroom.power.PlugApi;
import io.github.turtlebrainmc.serverroom.quests.QuestsModule;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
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
        if (ModList.get().isLoaded("ae2")) Ae2Module.register(modBus);
        if (ModList.get().isLoaded("ftbquests")) QuestsModule.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        modBus.addListener((FMLCommonSetupEvent event) ->
            event.enqueueWork(() -> {
                ComputerCraftAPI.registerAPIFactory(NetApi::new);
                ComputerCraftAPI.registerAPIFactory(PlugApi::new);
            }));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> NetworkManager.clearAll());
    }
}
