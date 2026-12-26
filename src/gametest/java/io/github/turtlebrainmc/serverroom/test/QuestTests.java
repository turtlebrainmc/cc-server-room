package io.github.turtlebrainmc.serverroom.test;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.Task;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.quests.QuestReaderBlock;
import io.github.turtlebrainmc.serverroom.quests.QuestsModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static io.github.turtlebrainmc.serverroom.test.NetworkTests.computer;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.craft;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.expect;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.output;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.ownedRouter;

/** Reads the small quest book in src/gametest/questbook with the real FTB Quests. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class QuestTests {
    private static final BlockPos ROUTER = new BlockPos(1, 1, 1), READER = new BlockPos(2, 1, 1), PC = new BlockPos(0, 1, 1);

    private static void progress(UUID team, String task, long amount) {
        var file = ServerQuestFile.INSTANCE;
        var found = file.collect(Task.class).stream().filter(t -> t.getCodeString().equals(task)).findFirst().orElseThrow();
        file.getOrCreateTeamData(team).setProgress(found, amount);
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void readsTheBook(GameTestHelper h) {
        var me = UUID.randomUUID();
        ownedRouter(h, ROUTER, me, "Tester");
        h.setBlock(READER, QuestsModule.READER.get());
        var a = computer(h, PC, "pc", """
            sleep(1)
            local s = quests.status() out(s.online, s.done, s.total, s.progress)
            for _, c in ipairs(quests.chapters()) do out(c.title, c.done, c.total, c.open) end
            local list, all = quests.next()
            out(#list, all)
            for _, q in ipairs(list) do out(q.title, q.chapter, q.optional, #q.tasks) end
            local t = list[1].tasks[1] out(t.type, t.item, t.count, t.progress, t.done, t.consumes, t.options)
            out(list[1].tasks[2].type)
            out(#quests.next(1), #quests.next(5, "POWER"))
            local q = quests.get("dig a hole")
            out(q.id, q.subtitle, (q.description:gsub("\\n", "/")), #q.needs, #q.rewards)
            local f = quests.find("furnace")[1] out(f.title, f.open)
            out(quests.get(f.id).needs[1])
            out(quests.get("dig")) out(quests.get("nothing like this")) out(#quests.rewards())
            local _, title, id = os.pullEvent("quest_done") out(title, id)
            out(quests.status().done, quests.next()[1].title, quests.get("furnace").open, quests.rewards()[1].title)
            """);
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(output(h, a).size() >= 16, "waiting for the program " + output(h, a)))
            .thenExecute(() -> {
                progress(UUID.randomUUID(), "1000000000000041", 5); // another team, which must not show up here
                progress(me, "1000000000000011", 32);
                progress(me, "1000000000000012", 1);
            })
            .thenWaitUntil(() -> expect(h, a, "true|0|4|0", "First Steps|0|3|2", "Power|0|1|1", "3|3",
                "Dig a Hole|First Steps|false|2", "Dig for Redstone|Power|false|1", "Take a Break|First Steps|true|1",
                "item|minecraft:cobblestone|32|0|false|false|nil", "checkmark", "1|1",
                "1000000000000010|It has to start somewhere|Get 32 Cobblestone.//Turtles can help.//Salt & pepper|0|1",
                "Furnace|false", "Dig a Hole", "nil|2 quests match, use an id from quests.find", "nil|no quest called nothing like this", "0",
                "Dig a Hole|1000000000000010", "1|Furnace|true|Dig a Hole"))
            .thenExecute(() -> h.assertBlockProperty(READER, QuestReaderBlock.LIT, true))
            .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void readerProblemsAreClear(GameTestHelper h) {
        h.setBlock(ROUTER, Registry.ROUTER.get());
        var a = computer(h, PC, "pc", """
            sleep(1) out(quests.next())
            while quests.status().problem == "no quest reader on this network" do sleep(0.1) end
            out(quests.get("x"))
            """);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!output(h, a).isEmpty(), "waiting for the first answer"))
            .thenExecute(() -> h.setBlock(READER, QuestsModule.READER.get()))
            .thenWaitUntil(() -> expect(h, a, "nil|no quest reader on this network", "nil|nobody owns this network, place the router by hand"))
            .thenExecute(() -> h.assertBlockProperty(READER, QuestReaderBlock.LIT, false))
            .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void readerRecipe(GameTestHelper h) {
        var none = ItemStack.EMPTY;
        var wire = Registry.CABLES.get(net.minecraft.world.item.DyeColor.WHITE).toStack();
        var pc = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("computercraft:computer_normal")));
        craft(h, 1, QuestsModule.READER.asItem(), none, new ItemStack(Items.BOOK), none, wire, pc, wire, none, none, none);
        h.setBlock(READER, QuestsModule.READER.get());
        var drops = Block.getDrops(h.getBlockState(READER), h.getLevel(), h.absolutePos(READER), null);
        h.assertTrue(drops.size() == 1 && drops.getFirst().is(QuestsModule.READER.asItem()), "wrong drop " + drops);
        h.succeed();
    }
}
