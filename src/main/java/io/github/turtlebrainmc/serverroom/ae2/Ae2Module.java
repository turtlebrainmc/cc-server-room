package io.github.turtlebrainmc.serverroom.ae2;

import appeng.api.AECapabilities;
import dan200.computercraft.api.ComputerCraftAPI;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.ServerRoom;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything that needs AE2. Only touched when AE2 is installed, so the rest of the mod runs without it. */
public final class Ae2Module {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ServerRoom.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ServerRoom.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, ServerRoom.ID);

    public static final DeferredBlock<GatewayBlock> GATEWAY = BLOCKS.registerBlock("ae2_gateway", GatewayBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f, 6f).sound(SoundType.METAL));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GatewayBlockEntity>> GATEWAY_ENTITY =
        BLOCK_ENTITIES.register("ae2_gateway", () ->
            BlockEntityType.Builder.of(GatewayBlockEntity::new, GATEWAY.get()).build(null));

    private Ae2Module() {}

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(GATEWAY);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        Registry.EXTRA_ITEMS.add(GATEWAY);
        bus.addListener((FMLCommonSetupEvent event) ->
            event.enqueueWork(() -> ComputerCraftAPI.registerAPIFactory(AeApi::new)));
        bus.addListener((RegisterCapabilitiesEvent event) ->
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, GATEWAY_ENTITY.get(), (gateway, context) -> gateway));
    }
}
