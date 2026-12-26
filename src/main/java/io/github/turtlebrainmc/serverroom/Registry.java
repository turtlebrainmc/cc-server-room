package io.github.turtlebrainmc.serverroom;

import dan200.computercraft.api.pocket.IPocketUpgrade;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.upgrades.UpgradeType;
import io.github.turtlebrainmc.serverroom.block.AccessPointBlock;
import io.github.turtlebrainmc.serverroom.block.AccessPointBlockEntity;
import io.github.turtlebrainmc.serverroom.block.CableBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import io.github.turtlebrainmc.serverroom.power.PoeSwitchBlock;
import io.github.turtlebrainmc.serverroom.power.PoeSwitchBlockEntity;
import io.github.turtlebrainmc.serverroom.power.SmartPlugBlock;
import io.github.turtlebrainmc.serverroom.power.SmartPlugBlockEntity;
import io.github.turtlebrainmc.serverroom.upgrade.WifiCards;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class Registry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ServerRoom.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ServerRoom.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, ServerRoom.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(BuiltInRegistries.CREATIVE_MODE_TAB, ServerRoom.ID);

    private static final DeferredRegister<UpgradeType<? extends ITurtleUpgrade>> TURTLE_UPGRADES =
        DeferredRegister.create(ITurtleUpgrade.typeRegistry(), ServerRoom.ID);
    private static final DeferredRegister<UpgradeType<? extends IPocketUpgrade>> POCKET_UPGRADES =
        DeferredRegister.create(IPocketUpgrade.typeRegistry(), ServerRoom.ID);

    /** Items that optional parts of the mod add to the creative tab. */
    public static final List<ItemLike> EXTRA_ITEMS = new ArrayList<>();

    /** Blocks that cables plug into: computers and turtles. */
    public static final TagKey<Block> NETWORK_DEVICES = BlockTags.create(id("network_devices"));

    public static final DeferredBlock<RouterBlock> ROUTER = BLOCKS.registerBlock("router", RouterBlock::new, gear());
    public static final DeferredBlock<SwitchBlock> SWITCH = BLOCKS.registerBlock("switch", SwitchBlock::new, gear());
    public static final DeferredBlock<AccessPointBlock> ACCESS_POINT = BLOCKS.registerBlock("access_point", AccessPointBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1f, 6f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<PoeSwitchBlock> POE_SWITCH = BLOCKS.registerBlock("poe_switch", PoeSwitchBlock::new, gear());
    public static final DeferredBlock<SmartPlugBlock> SMART_PLUG = BLOCKS.registerBlock("smart_plug", SmartPlugBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1f, 6f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<Item> WIFI_CARD = ITEMS.registerSimpleItem("wifi_card");
    public static final Map<DyeColor, DeferredBlock<CableBlock>> CABLES = new EnumMap<>(DyeColor.class);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterBlockEntity>> ROUTER_ENTITY =
        BLOCK_ENTITIES.register("router", () ->
            BlockEntityType.Builder.of(RouterBlockEntity::new, ROUTER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AccessPointBlockEntity>> ACCESS_POINT_ENTITY =
        BLOCK_ENTITIES.register("access_point", () ->
            BlockEntityType.Builder.of(AccessPointBlockEntity::new, ACCESS_POINT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PoeSwitchBlockEntity>> POE_SWITCH_ENTITY =
        BLOCK_ENTITIES.register("poe_switch", () ->
            BlockEntityType.Builder.of(PoeSwitchBlockEntity::new, POE_SWITCH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SmartPlugBlockEntity>> SMART_PLUG_ENTITY =
        BLOCK_ENTITIES.register("smart_plug", () ->
            BlockEntityType.Builder.of(SmartPlugBlockEntity::new, SMART_PLUG.get()).build(null));

    public static final DeferredHolder<UpgradeType<? extends ITurtleUpgrade>, UpgradeType<WifiCards.Turtle>> TURTLE_WIFI =
        TURTLE_UPGRADES.register("wifi_card", () -> UpgradeType.simpleWithCustomItem(WifiCards.Turtle::new));
    public static final DeferredHolder<UpgradeType<? extends IPocketUpgrade>, UpgradeType<WifiCards.Pocket>> POCKET_WIFI =
        POCKET_UPGRADES.register("wifi_card", () -> UpgradeType.simpleWithCustomItem(WifiCards.Pocket::new));

    static {
        ITEMS.registerSimpleBlockItem(ROUTER);
        ITEMS.registerSimpleBlockItem(SWITCH);
        ITEMS.registerSimpleBlockItem(ACCESS_POINT);
        ITEMS.registerSimpleBlockItem(POE_SWITCH);
        ITEMS.registerSimpleBlockItem(SMART_PLUG);
        for (var color : DyeColor.values()) {
            var cable = BLOCKS.registerBlock(color.getName() + "_ethernet_cable", p -> new CableBlock(color, p),
                BlockBehaviour.Properties.of().mapColor(color).strength(0.2f).sound(SoundType.WOOL).noOcclusion());
            CABLES.put(color, cable);
            ITEMS.registerSimpleBlockItem(cable);
        }
        TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.ccserverroom"))
            .icon(() -> ROUTER.toStack())
            .displayItems((params, out) -> {
                out.accept(ROUTER);
                out.accept(SWITCH);
                out.accept(ACCESS_POINT);
                out.accept(WIFI_CARD);
                out.accept(POE_SWITCH);
                out.accept(SMART_PLUG);
                EXTRA_ITEMS.forEach(out::accept);
                CABLES.values().forEach(out::accept);
            }).build());
    }

    private Registry() {}

    private static BlockBehaviour.Properties gear() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f, 6f).sound(SoundType.METAL);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ServerRoom.ID, path);
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        TABS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) ->
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, POE_SWITCH_ENTITY.get(), (poe, side) -> poe.energy()));
        TURTLE_UPGRADES.register(bus);
        POCKET_UPGRADES.register(bus);
    }
}
