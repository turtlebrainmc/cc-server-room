package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("ccserverroomtest")
public final class TestMod {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("ccserverroomtest");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, "ccserverroomtest");

    /** Stands in for a machine from another mod: it takes up to 1000 FE per tick and holds 5000. */
    public static final class Battery extends BlockEntity {
        final EnergyStorage energy = new EnergyStorage(5000, 1000, 0);

        public Battery(BlockPos pos, BlockState state) {
            super(BATTERY_ENTITY.get(), pos, state);
        }
    }

    public static final class BatteryBlock extends Block implements EntityBlock {
        public BatteryBlock(Properties properties) {
            super(properties);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Battery(pos, state);
        }
    }

    public static final DeferredBlock<BatteryBlock> BATTERY = BLOCKS.registerBlock("battery", BatteryBlock::new);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Battery>> BATTERY_ENTITY =
        BLOCK_ENTITIES.register("battery", () -> BlockEntityType.Builder.of(Battery::new, BATTERY.get()).build(null));

    public TestMod(IEventBus bus) {
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) ->
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BATTERY_ENTITY.get(), (battery, side) -> battery.energy));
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
