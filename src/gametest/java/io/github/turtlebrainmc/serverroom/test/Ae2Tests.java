package io.github.turtlebrainmc.serverroom.test;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.ae2.Ae2Module;
import io.github.turtlebrainmc.serverroom.ae2.GatewayBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.UUID;

import static io.github.turtlebrainmc.serverroom.test.NetworkTests.accessPoint;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.computer;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.craft;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.expect;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.output;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.ownedRouter;

/** Real computers using a real ME network. The total number of items is checked, so none are copied or lost. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class Ae2Tests {
    private static final BlockPos ROUTER = new BlockPos(1, 1, 1), GATEWAY = new BlockPos(2, 1, 1), CHEST = new BlockPos(2, 2, 1),
        POWER = new BlockPos(3, 1, 1), DRIVE = new BlockPos(4, 1, 1);

    private static Block ae(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("ae2", name));
    }

    private static ItemStack aeItem(String name) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ae2", name));
        return new ItemStack(item);
    }

    /** Router, gateway, endless power and a drive with one 1k cell, all touching in a row. */
    private static void build(GameTestHelper h, UUID owner) {
        ownedRouter(h, ROUTER, owner, "Tester");
        h.setBlock(GATEWAY, Ae2Module.GATEWAY.get());
        h.setBlock(POWER, ae("creative_energy_cell"));
        h.setBlock(DRIVE, ae("drive"));
        ((DriveBlockEntity) h.getBlockEntity(DRIVE)).getInternalInventory().addItems(aeItem("item_storage_cell_1k"));
    }

    private static appeng.api.networking.IGrid grid(GameTestHelper h) {
        var node = GridHelper.getExposedNode(h.getLevel(), h.absolutePos(DRIVE), Direction.UP);
        return node == null ? null : node.getGrid();
    }

    private static void store(GameTestHelper h, ItemStack stack) {
        var stored = grid(h).getStorageService().getInventory()
            .insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, IActionSource.empty());
        h.assertTrue(stored == stack.getCount(), "test setup could not store " + stack);
    }

    private static long stored(GameTestHelper h, Item item) {
        long total = 0;
        for (var entry : grid(h).getStorageService().getInventory().getAvailableStacks()) {
            if (entry.getKey() instanceof AEItemKey key && key.getItem() == item) total += entry.getLongValue();
        }
        return total;
    }

    private static int inChest(GameTestHelper h, Item item) {
        return ((ChestBlockEntity) h.getBlockEntity(CHEST)).countItem(item);
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void storageFromLua(GameTestHelper h) {
        var me = UUID.randomUUID();
        build(h, me);
        h.setBlock(CHEST, Blocks.CHEST);
        var ids = new int[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            store(h, new ItemStack(Items.COAL, 64));
            store(h, new ItemStack(Items.COAL, 36));
            var named = new ItemStack(Items.DIAMOND_SWORD);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur"));
            store(h, named);
            store(h, new ItemStack(Items.DIAMOND_SWORD));
            ids[0] = computer(h, new BlockPos(0, 1, 1), "pc", """
                sleep(1)
                local s = ae.status() out(s.online, s.types, s.cpus, s.power > 0)
                out(ae.count("minecraft:coal"), ae.count("coal"), ae.count("minecraft:dirt"))
                out(ae.count("minecraft:typo"))
                local l = ae.list() out(#l, l[1].name, l[1].label, l[1].count, l[1].type, l[1].craftable)
                out(#ae.list("EXCAL"), #ae.list("sword"), #ae.list("zzz"))
                out(ae.export("coal", 70)) out(ae.export("minecraft:coal", 100)) out(ae.export("coal"))
                out(ae.export("diamond_sword", 5))
                out(ae.export("nope:nope"))
                out(ae.import("coal", 10)) out(ae.count("coal"))
                out(ae.import()) out(ae.import())
                out(ae.craft("stick"))
                out(ae.export("coal", 1, "down"))
                out(pcall(ae.export, "coal", 0)) out(pcall(ae.export, "coal", 1, "sideways"))
                """);
        }).thenWaitUntil(() -> expect(h, ids[0], "true|3|0|true", "100|100|0", "nil|nothing is called minecraft:typo",
            "3|minecraft:coal|Coal|100|item|false", "1|2|0", "70", "30|ran out", "nil|none in storage", "2|ran out",
            "nil|no item is called nope:nope", "10", "10", "92", "nil|nothing to import", "nil|no pattern for minecraft:stick",
            "nil|put a chest beside the AE2 gateway", "false|/startup.lua:20: count must be from 1 to 4096",
            "false|/startup.lua:20: bad side, use up, down, north, south, east or west"))
        .thenExecute(() -> {
            h.assertTrue(stored(h, Items.COAL) == 100 && inChest(h, Items.COAL) == 0, "coal was copied or lost");
            h.assertTrue(stored(h, Items.DIAMOND_SWORD) == 2, "a sword was copied or lost");
            h.assertBlockProperty(GATEWAY, GatewayBlock.LIT, true);
            h.assertBlockProperty(ROUTER, RouterBlock.PORTS, 2);
        }).thenSucceed();
    }

    /** A nearly full chest and a nearly full cell: only what fits moves. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void nothingLostWhenFull(GameTestHelper h) {
        build(h, UUID.randomUUID());
        h.setBlock(CHEST, Blocks.CHEST);
        var chest = (ChestBlockEntity) h.getBlockEntity(CHEST);
        for (var i = 0; i < 26; i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
        chest.setItem(26, new ItemStack(Items.COAL, 60));
        var ids = new int[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            store(h, new ItemStack(Items.COAL, 50));
            // One type in a 1k cell leaves room for (1024 - 8) * 8 = 8128 items; dirt and coal share it.
            var coal = AEItemKey.of(Items.COAL);
            grid(h).getStorageService().getInventory().insert(coal, 7000, Actionable.MODULATE, IActionSource.empty());
            ids[0] = computer(h, new BlockPos(0, 1, 1), "pc", """
                sleep(1)
                out(ae.export("coal", 64)) out(ae.export("coal", 64))
                local n, why = ae.import("dirt") out(n and n > 0 and n < 1664, why)
                """);
        }).thenWaitUntil(() -> expect(h, ids[0], "4|no room for more", "nil|no room for more", "true|storage is full"))
        .thenExecute(() -> {
            h.assertTrue(stored(h, Items.COAL) + inChest(h, Items.COAL) == 7110, "coal was copied or lost");
            h.assertTrue(stored(h, Items.DIRT) + inChest(h, Items.DIRT) == 26 * 64, "dirt was copied or lost");
        }).thenSucceed();
    }

    /** A turtle on WiFi parks beside the gateway and refuels from storage. A guest's turtle can't. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void turtleRefuelsFromStorage(GameTestHelper h) {
        var me = UUID.randomUUID();
        build(h, me);
        accessPoint(h, new BlockPos(1, 2, 1), Direction.UP);
        computer(h, new BlockPos(0, 1, 1), "base", "net.setPassword('guest pass')");
        var ids = new int[2];
        h.startSequence().thenIdle(60).thenExecute(() -> {
            store(h, new ItemStack(Items.COAL, 20));
            ids[0] = computer(h, new BlockPos(2, 1, 3), "turtle_normal", "miner", """
                sleep(1)
                out(net.status().wifi, ae.count("coal"))
                out(turtle.forward(), ae.export("coal", 8))
                out(turtle.getItemCount(1), turtle.refuel(8), turtle.getFuelLevel())
                out(ae.export("coal", 4), ae.import())
                """, 10, me);
            ids[1] = computer(h, new BlockPos(3, 1, 3), "turtle_normal", "visitor", """
                sleep(1) out(net.join("Tester's network", "guest pass")) sleep(0.5)
                out(net.status().online, ae.count("coal"))
                """, 0, UUID.randomUUID());
        }).thenWaitUntil(() -> {
            expect(h, ids[0], "true|20", "true|8", "8|true|649", "4|4");
            expect(h, ids[1], "true", "true|nil|guests can't use storage");
        }).thenExecute(() -> h.assertTrue(stored(h, Items.COAL) == 12, "coal was copied or lost")).thenSucceed();
    }

    /** Lua asks for sticks, and AE2 crafts them from planks with a pattern, an assembler and a crafting CPU. */
    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void craftingFromLua(GameTestHelper h) {
        build(h, UUID.randomUUID());
        var provider = new BlockPos(5, 1, 1);
        h.setBlock(provider, ae("pattern_provider"));
        h.setBlock(new BlockPos(6, 1, 1), ae("molecular_assembler"));
        h.setBlock(CHEST, Blocks.CHEST);
        var level = h.getLevel();
        @SuppressWarnings("unchecked")
        var recipe = (RecipeHolder<CraftingRecipe>) level.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("stick")).orElseThrow();
        var grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        grid[0] = new ItemStack(Items.OAK_PLANKS);
        grid[3] = new ItemStack(Items.OAK_PLANKS);
        var pattern = PatternDetailsHelper.encodeCraftingPattern(recipe, grid, new ItemStack(Items.STICK, 4), false, false);
        ((PatternProviderBlockEntity) h.getBlockEntity(provider)).getLogic().getPatternInv().addItems(pattern);
        var ids = new int[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            store(h, new ItemStack(Items.OAK_PLANKS, 10));
            ids[0] = computer(h, new BlockPos(0, 1, 1), "pc", """
                sleep(1)
                out(ae.craft("stick", 8))
                while ae.status().cpus == 0 do sleep(0.1) end
                sleep(0.5)
                out(ae.craft("stick", 800))
                out(ae.craft("stick", 8))
                out(ae.crafting("stick") > 0)
                while ae.crafting("stick") > 0 do sleep(0.1) end
                out(ae.status().freeCpus)
                out(ae.count("stick"), ae.count("oak_planks"), ae.export("stick", 8))
                """);
        }).thenWaitUntil(() -> h.assertTrue(!output(h, ids[0]).isEmpty(), "waiting for the first answer"))
        .thenExecute(() -> h.setBlock(new BlockPos(4, 2, 1), ae("1k_crafting_storage")))
        .thenWaitUntil(() -> expect(h, ids[0], "nil|AE2 has no crafting CPU", "nil|missing 390 minecraft:oak_planks", "true", "true", "1", "8|6|8"))
        .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void gatewayProblemsAreClear(GameTestHelper h) {
        h.setBlock(ROUTER, Registry.ROUTER.get());
        var a = computer(h, new BlockPos(0, 1, 1), "a", """
            sleep(0.5) out(ae.count("coal"))
            while select(2, ae.count("coal")) == "no AE2 gateway on this network" do sleep(0.1) end
            sleep(1) out(ae.status().problem)
            while ae.status().problem == "not connected to an ME network" do sleep(0.1) end
            sleep(1) out(ae.count("coal"))
            """);
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(output(h, a).size() >= 1, "waiting for the first answer"))
            .thenExecute(() -> h.setBlock(GATEWAY, Ae2Module.GATEWAY.get()))
            .thenWaitUntil(() -> h.assertTrue(output(h, a).size() >= 2, "waiting for the second answer"))
            .thenExecute(() -> h.setBlock(POWER, ae("drive")))
            .thenWaitUntil(() -> expect(h, a, "nil|no AE2 gateway on this network", "not connected to an ME network", "nil|the ME network has no power"))
            .thenExecute(() -> h.assertBlockProperty(GATEWAY, GatewayBlock.LIT, false))
            .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void gatewayRecipe(GameTestHelper h) {
        var none = ItemStack.EMPTY;
        craft(h, 1, Ae2Module.GATEWAY.asItem(), aeItem("engineering_processor"), aeItem("interface"), aeItem("engineering_processor"),
            none, Registry.SWITCH.toStack(), none, none, none, none);
        h.setBlock(GATEWAY, Ae2Module.GATEWAY.get());
        var pos = h.absolutePos(GATEWAY);
        var drops = Block.getDrops(h.getBlockState(GATEWAY), h.getLevel(), pos, h.getBlockEntity(GATEWAY));
        h.assertTrue(drops.size() == 1 && drops.getFirst().is(Ae2Module.GATEWAY.asItem()), "wrong drop " + drops);
        h.succeed();
    }
}
