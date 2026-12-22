package io.github.turtlebrainmc.serverroom.client;

import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.ServerRoom;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** One grey cable texture, tinted to all 16 colors. */
@EventBusSubscriber(modid = ServerRoom.ID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        Registry.CABLES.forEach((color, cable) ->
            event.register((state, level, pos, tint) -> color.getTextureDiffuseColor(), cable.get()));
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        Registry.CABLES.forEach((color, cable) ->
            event.register((stack, tint) -> tint == 0 ? color.getTextureDiffuseColor() : -1, cable.get()));
    }
}
