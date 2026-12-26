package io.github.turtlebrainmc.serverroom.quests;

import dan200.computercraft.api.ComputerCraftAPI;
import dev.architectury.event.EventResult;
import dev.ftb.mods.ftbquests.events.ObjectCompletedEvent;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.ServerRoom;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything that needs FTB Quests. Only touched when it is installed, so the rest of the mod runs without it. */
public final class QuestsModule {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ServerRoom.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ServerRoom.ID);

    public static final DeferredBlock<QuestReaderBlock> READER = BLOCKS.registerBlock("quest_reader", QuestReaderBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f, 6f).sound(SoundType.METAL));

    private QuestsModule() {}

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(READER);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        Registry.EXTRA_ITEMS.add(READER);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            ComputerCraftAPI.registerAPIFactory(QuestsApi::new);
            ObjectCompletedEvent.QUEST.register(done -> {
                QuestsApi.questDone(done.getData(), done.getQuest());
                return EventResult.pass();
            });
        }));
    }
}
