package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.quests.QuestsModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static io.github.turtlebrainmc.serverroom.test.Ae2Tests.build;
import static io.github.turtlebrainmc.serverroom.test.Ae2Tests.store;
import static io.github.turtlebrainmc.serverroom.test.Ae2Tests.stored;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.computer;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.expect;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.output;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.touch;

/** A player in the world catches what storage drops on them, and FTB Quests notices. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class DeliveryTests {
    private static final BlockPos PC = new BlockPos(0, 1, 1);

    private static int onGround(GameTestHelper h, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, h.getBounds().inflate(3)).stream()
            .filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = "empty", timeoutTicks = 1800)
    public static void questbuddyDelivers(GameTestHelper h) {
        var me = TestPlayers.player(h);
        build(h, me.getUUID());
        h.setBlock(new BlockPos(1, 2, 1), QuestsModule.READER.get());
        var ids = new int[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            store(h, new ItemStack(Items.REDSTONE, 8));
            store(h, new ItemStack(Items.COBBLESTONE, 10));
            me.getInventory().add(new ItemStack(Items.REDSTONE, 1));
            ids[0] = computer(h, PC, "Turtle Brain", """
                sleep(2)
                local ready = quests.ready() out(#ready, ready[1] and ready[1].title)
                out(quests.deliver("dig a hole")) out(quests.deliver("take a break")) out(quests.deliver("furnace"))
                out(net.chat("Testing, testing"))
                parallel.waitForAny(function() shell.run("questbuddy") end, function()
                  for i = 1, 2 do
                    local _, text, kind, title = os.pullEvent("questbuddy_say")
                    out(kind, title, #text > 5 and not text:find("%s", 1, true))
                  end
                end)
                out(quests.status().done, #quests.ready())
                """);
        }).thenWaitUntil(() -> expect(h, ids[0], "1|Dig for Redstone", "nil|missing 22 minecraft:cobblestone", "nil|that quest needs no items",
            "nil|that quest isn't open yet", "true", "drop|Dig for Redstone|true", "done|Dig for Redstone|true", "1|0"))
        .thenExecute(() -> {
            // One was already in the pack, so only four more were needed.
            h.assertTrue(me.getInventory().countItem(Items.REDSTONE) == 5, "player has " + me.getInventory().countItem(Items.REDSTONE));
            h.assertTrue(stored(h, Items.REDSTONE) == 4 && onGround(h, Items.REDSTONE) == 0, "redstone was copied or lost");
            h.assertTrue(stored(h, Items.COBBLESTONE) == 10, "cobblestone moved");
            h.getLevel().getServer().getPlayerList().remove(me);
        }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void dropLimits(GameTestHelper h) {
        var me = TestPlayers.player(h);
        build(h, me.getUUID());
        // Room for exactly 40 more coal.
        for (var i = 0; i < 35; i++) me.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        me.getInventory().setItem(35, new ItemStack(Items.COAL, 24));
        var ids = new int[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            store(h, new ItemStack(Items.COAL, 64));
            store(h, new ItemStack(Items.COAL, 36));
            ids[0] = computer(h, PC, "pc", """
                sleep(2)
                out(ae.drop("coal", 64)) sleep(2) out(ae.drop("coal")) out(ae.drop("gravel"))
                while not fs.exists("go1") do sleep(0.1) end
                out(ae.drop("coal")) out(net.chat("still here"))
                out(pcall(net.chat, "")) out(quests.ready())
                while not fs.exists("go2") do sleep(0.1) end
                out(ae.drop("coal")) out(net.chat("hello?"))
                """);
        }).thenWaitUntil(() -> h.assertTrue(output(h, ids[0]).size() >= 3, "waiting"))
        .thenExecute(() -> {
            h.assertTrue(me.getInventory().countItem(Items.COAL) == 64 && stored(h, Items.COAL) == 60 && onGround(h, Items.COAL) == 0,
                "coal was copied or lost: " + me.getInventory().countItem(Items.COAL) + " + " + stored(h, Items.COAL));
            TestPlayers.move(h, me, new BlockPos(3, 1, 45));
            touch(h, ids[0], "go1");
        }).thenWaitUntil(() -> h.assertTrue(output(h, ids[0]).size() >= 7, "waiting"))
        .thenExecute(() -> {
            h.getLevel().getServer().getPlayerList().remove(me);
            touch(h, ids[0], "go2");
        }).thenWaitUntil(() -> expect(h, ids[0], "40|your pack is full", "nil|your pack is full", "nil|none in storage",
            "nil|Tester is out of WiFi range", "true", "false|/startup.lua:11: a chat message needs 1 to 256 characters",
            "nil|no quest reader on this network", "nil|the network's owner is not online", "nil|the network's owner is not online"))
        .thenSucceed();
    }
}
