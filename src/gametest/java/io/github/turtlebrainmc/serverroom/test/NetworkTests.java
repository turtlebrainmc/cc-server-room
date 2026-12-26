package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.AccessPointBlock;
import io.github.turtlebrainmc.serverroom.block.GearBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlock;
import io.github.turtlebrainmc.serverroom.block.RouterBlockEntity;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs real ComputerCraft computers. Each writes its results to out.txt, which the test reads. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class NetworkTests {
    private static final AtomicInteger NEXT_ID = new AtomicInteger(5000);
    private static final String LUA = """
        local function out(...)
          local t = table.pack(...)
          for i = 1, t.n do t[i] = tostring(t[i]) end
          local f = fs.open("out.txt", "a") f.writeLine(table.concat(t, "|")) f.close()
        end
        local ok, err = pcall(function()
        %s
        end)
        if not ok then out("ERROR", err) end
        out("END")
        """;

    private static Path file(GameTestHelper h, int id, String name) {
        return h.getLevel().getServer().getWorldPath(new LevelResource("computercraft/computer/" + id)).resolve(name);
    }

    static int computer(GameTestHelper h, BlockPos pos, String label, String lua) {
        return computer(h, pos, "computer_normal", label, lua, 0);
    }

    static int computer(GameTestHelper h, BlockPos pos, String type, String label, String lua, int fuel) {
        return computer(h, pos, type, label, lua, fuel, null);
    }

    /** @param wifiOwner gives a turtle a WiFi card and this owner */
    static int computer(GameTestHelper h, BlockPos pos, String type, String label, String lua, int fuel, UUID wifiOwner) {
        var id = NEXT_ID.incrementAndGet();
        try {
            Files.createDirectories(file(h, id, "").toAbsolutePath());
            for (var old : new String[]{ "out.txt", "go1", "go2" }) Files.deleteIfExists(file(h, id, old));
            Files.writeString(file(h, id, "startup.lua"), LUA.formatted(lua));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("computercraft", type));
        h.setBlock(pos, block);
        var tag = new CompoundTag();
        tag.putInt("ComputerId", id);
        if (label != null) tag.putString("Label", label);
        tag.putBoolean("On", true);
        if (fuel > 0) tag.putInt("Fuel", fuel);
        if (wifiOwner != null) {
            var card = new CompoundTag();
            card.putString("id", "ccserverroom:wifi_card");
            tag.put("LeftUpgrade", card);
            var owner = new CompoundTag();
            owner.putLong("UpperId", wifiOwner.getMostSignificantBits());
            owner.putLong("LowerId", wifiOwner.getLeastSignificantBits());
            owner.putString("Name", "Tester");
            tag.put("Owner", owner);
        }
        h.getLevel().getBlockEntity(h.absolutePos(pos)).loadWithComponents(tag, h.getLevel().registryAccess());
        return id;
    }

    static void touch(GameTestHelper h, int id, String name) {
        try {
            Files.writeString(file(h, id, name), "");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static List<String> output(GameTestHelper h, int id) {
        try {
            var path = file(h, id, "out.txt");
            return Files.exists(path) ? Files.readAllLines(path) : List.of();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static void expect(GameTestHelper h, int id, String... lines) {
        var got = output(h, id);
        h.assertTrue(got.contains("END"), "computer " + id + " has not finished: " + got);
        var want = new java.util.ArrayList<>(List.of(lines));
        want.add("END");
        h.assertTrue(got.equals(want), "wanted " + want + " but got " + got);
    }

    static Block cable(DyeColor color) {
        return Registry.CABLES.get(color).get();
    }

    static void row(GameTestHelper h, DyeColor color, int from, int to) {
        for (var x = from; x <= to; x++) h.setBlock(new BlockPos(x, 1, 1), cable(color));
    }

    /** Computer, cable, router, cable, switch, computer. A table goes one way and a reply comes back. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void messagesTravelBothWays(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.BLUE, 1, 2);
        row(h, DyeColor.RED, 4, 5);
        h.setBlock(new BlockPos(6, 1, 1), Registry.SWITCH.get());
        var b = computer(h, new BlockPos(7, 1, 1), "base", """
            local from, msg = net.receive(10)
            out(from, msg.item, msg.count, msg.nested[2])
            out(net.send(from, "got it"))
            """);
        var a = computer(h, new BlockPos(0, 1, 1), "chopper", """
            while not net.status().online or #net.devices() < 2 do sleep(0.1) end
            out(net.send("BASE", { item = "coal", count = 16, nested = { "x", true } }))
            out(net.receive(10))
            local s = net.status()
            out(s.online, s.name, s.network, s.ports, s.devices)
            for _, d in ipairs(net.devices()) do out(d.name, d.turtle, d.me) end
            out(net.send("nobody", 1))
            out(net.send("chopper", 1))
            """);
        h.succeedWhen(() -> {
            expect(h, b, "chopper|coal|16|true", "true");
            expect(h, a, "true", "base|got it", "true|chopper|network|12|2", "base|false|false", "chopper|false|true",
                "nil|no device called nobody", "nil|that is this computer");
            h.assertBlockProperty(new BlockPos(3, 1, 1), GearBlock.LIT, true);
            h.assertBlockProperty(new BlockPos(6, 1, 1), GearBlock.LIT, true);
            h.assertBlockProperty(new BlockPos(1, 1, 1), PipeBlock.WEST, true);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void differentColorsDoNotConnect(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.BLUE, 2, 3);
        row(h, DyeColor.RED, 4, 5);
        var a = computer(h, new BlockPos(6, 1, 1), "far", "sleep(1) out(net.send('x', 1)) out(net.status().online)");
        h.succeedWhen(() -> {
            expect(h, a, "nil|no router on this network", "false");
            h.assertBlockProperty(new BlockPos(3, 1, 1), PipeBlock.EAST, false);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void clearReasonsWhenOffline(GameTestHelper h) {
        var alone = computer(h, new BlockPos(0, 1, 6), "alone", "sleep(1) out(net.broadcast('hi')) out(net.receive(0.5))");
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.WHITE, 2, 4);
        h.setBlock(new BlockPos(5, 1, 1), Registry.ROUTER.get());
        var two = computer(h, new BlockPos(3, 2, 1), "two", "sleep(1) out(net.devices())");
        h.succeedWhen(() -> {
            expect(h, alone, "nil|not plugged into a network", "nil|timed out");
            expect(h, two, "nil|more than one router on this network");
            h.assertBlockProperty(new BlockPos(1, 1, 1), GearBlock.LIT, false);
        });
    }

    /** A router alone has 4 ports, so the fifth computer waits until a switch is added. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void switchAddsPorts(GameTestHelper h) {
        h.setBlock(new BlockPos(0, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.WHITE, 1, 5);
        for (var x = 1; x <= 4; x++) computer(h, new BlockPos(x, 2, 1), "pc" + x, "net.receive()");
        var fifth = new int[1];
        h.runAfterDelay(40, () -> fifth[0] = computer(h, new BlockPos(5, 2, 1), "fifth", """
            sleep(1)
            out(net.send("pc1", "hi"))
            while not net.status().online do sleep(0.25) end
            out(net.send("pc1", "hi"))
            """));
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(fifth[0] != 0 && !output(h, fifth[0]).isEmpty(), "waiting for the first answer"))
            .thenExecute(() -> h.setBlock(new BlockPos(6, 1, 1), Registry.SWITCH.get()));
        h.succeedWhen(() -> {
            h.assertTrue(fifth[0] != 0, "not placed yet");
            expect(h, fifth[0], "nil|no free port, add a switch", "true");
        });
    }

    /** Each computer lights one port, on the switch or router closest to it along the cable. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void portLightsCountDevices(GameTestHelper h) {
        var router = new BlockPos(0, 1, 1);
        var sw = new BlockPos(7, 1, 1);
        h.setBlock(router, Registry.ROUTER.get());
        row(h, DyeColor.WHITE, 1, 6);
        h.setBlock(sw, Registry.SWITCH.get());
        computer(h, new BlockPos(0, 2, 1), "nearRouter", "net.receive()");
        computer(h, new BlockPos(7, 2, 1), "onSwitch", "net.receive()");
        computer(h, new BlockPos(6, 2, 1), "nearSwitch", "net.receive()");
        h.startSequence()
            .thenWaitUntil(() -> {
                h.assertBlockProperty(router, RouterBlock.PORTS, 1);
                h.assertBlockProperty(sw, SwitchBlock.PORTS, 2);
            })
            .thenExecute(() -> h.setBlock(new BlockPos(6, 2, 1), net.minecraft.world.level.block.Blocks.AIR))
            .thenWaitUntil(() -> h.assertBlockProperty(sw, SwitchBlock.PORTS, 1))
            // Fill the router's 4 ports; the fifth computer beside it spills over to the switch.
            .thenExecute(() -> {
                computer(h, new BlockPos(0, 1, 0), "r2", "net.receive()");
                computer(h, new BlockPos(0, 1, 2), "r3", "net.receive()");
                computer(h, new BlockPos(1, 2, 1), "r4", "net.receive()");
                computer(h, new BlockPos(1, 1, 2), "r5", "net.receive()");
            })
            .thenWaitUntil(() -> {
                h.assertBlockProperty(router, RouterBlock.PORTS, 4);
                h.assertBlockProperty(sw, SwitchBlock.PORTS, 2);
            })
            // No router: every light goes out.
            .thenExecute(() -> h.setBlock(new BlockPos(3, 1, 1), net.minecraft.world.level.block.Blocks.AIR))
            .thenWaitUntil(() -> {
                h.assertBlockProperty(sw, SwitchBlock.PORTS, 0);
                h.assertBlockProperty(sw, GearBlock.LIT, false);
                h.assertBlockProperty(router, RouterBlock.PORTS, 4);
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void cutCableDropsOffline(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.LIME, 2, 5);
        var a = computer(h, new BlockPos(6, 1, 1), "a", """
            sleep(1) out(net.name())
            while net.status().online do sleep(0.1) end
            out(net.name())
            while not net.status().online do sleep(0.1) end
            out(net.name())
            """);
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(output(h, a).size() >= 1, "waiting for the first answer"))
            .thenExecute(() -> h.destroyBlock(new BlockPos(3, 1, 1)))
            .thenWaitUntil(() -> h.assertTrue(output(h, a).size() >= 2, "waiting for the second answer"))
            .thenExecute(() -> h.setBlock(new BlockPos(3, 1, 1), cable(DyeColor.LIME)));
        h.succeedWhen(() -> expect(h, a, "a", "nil|no router on this network", "a"));
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void sharedLabelsGetIds(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        var first = computer(h, new BlockPos(0, 1, 1), "twin", "local f, m = net.receive(10) out(f, m)");
        var second = new int[1];
        h.runAfterDelay(20, () -> second[0] = computer(h, new BlockPos(2, 1, 1), "twin",
            "while not net.status().online or #net.devices() < 2 do sleep(0.1) end out(net.name()) out(net.broadcast('hey'))"));
        h.succeedWhen(() -> {
            h.assertTrue(second[0] != 0, "not placed yet");
            expect(h, second[0], "twin-" + second[0], "1");
            expect(h, first, "twin-" + second[0] + "|hey");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void turtleLeavesAndReturns(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 1, 4), Registry.ROUTER.get());
        var t = computer(h, new BlockPos(4, 1, 5), "turtle_normal", "digger", """
            sleep(1) out(net.name())
            out(turtle.up()) out(net.name())
            out(turtle.down()) out(net.name())
            """, 100);
        h.succeedWhen(() -> expect(h, t, "digger", "true", "nil|not plugged into a network", "true", "digger"));
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void limitsAndBadInput(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        var b = computer(h, new BlockPos(0, 1, 1), "b", "net.receive()");
        var a = computer(h, new BlockPos(2, 1, 1), "a", """
            while not net.status().online or #net.devices() < 2 do sleep(0.1) end
            out(net.send(%d, "by id"))
            out(pcall(net.send, "b"))
            out(pcall(net.send, "b", ("x"):rep(20000)))
            out(pcall(net.send, {}, 1))
            out(pcall(net.send, "b", print))
            local fns = {} local good, fast = 0, 0
            for i = 1, 100 do fns[i] = function()
              local ok, why = net.send("b", i)
              if ok then good = good + 1 elseif why == "sending too fast" then fast = fast + 1 end
            end end
            parallel.waitForAll(table.unpack(fns))
            out(good <= 40 and good >= 19, good + fast)
            """.formatted(b));
        h.succeedWhen(() -> {
            var got = output(h, a);
            h.assertTrue(got.contains("END"), "not finished " + got);
            io.github.turtlebrainmc.serverroom.ServerRoom.LOG.info("limits: {}", got);
            h.assertTrue(got.getFirst().equals("true") && got.get(1).contains("message expected")
                && got.get(2).contains("too big") && got.get(3).contains("name or ID") && got.contains("true|100"), "got " + got);
        });
    }

    static void ownedRouter(GameTestHelper h, BlockPos pos, UUID owner, String name) {
        h.setBlock(pos, Registry.ROUTER.get());
        var router = h.getLevel().getBlockEntity(h.absolutePos(pos));
        var tag = router.saveWithoutMetadata(h.getLevel().registryAccess());
        tag.putUUID("Owner", owner);
        tag.putString("OwnerName", name);
        router.loadWithComponents(tag, h.getLevel().registryAccess());
    }

    static void accessPoint(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, Registry.ACCESS_POINT.get().defaultBlockState().setValue(AccessPointBlock.FACING, facing));
    }

    /** The owner's turtle joins by itself, talks to a wired computer, climbs out of range and comes back. */
    @GameTest(template = "empty", timeoutTicks = 900, skyAccess = true)
    public static void turtleUsesWifi(GameTestHelper h) {
        var me = UUID.randomUUID();
        ownedRouter(h, new BlockPos(1, 1, 1), me, "Tester");
        accessPoint(h, new BlockPos(2, 1, 1), Direction.UP);
        var base = computer(h, new BlockPos(0, 1, 1), "base", """
            local from, msg = net.receive(20) out(from, msg)
            for _, d in ipairs(net.devices()) do out(d.name, d.wifi) end
            """);
        var t = computer(h, new BlockPos(4, 1, 3), "turtle_normal", "scout", """
            while not net.status().online or #net.devices() < 2 do sleep(0.1) end
            local nets = net.scan() out(#nets, nets[1].name, nets[1].locked)
            local s = net.status() out(s.online, s.wifi, s.signal, net.signal() == s.signal)
            out(net.send("base", "over the air"))
            for i = 1, 5 do assert(turtle.up()) end
            out(net.send("base", "hi")) out(#net.scan())
            for i = 1, 5 do turtle.down() end
            out(net.status().online)
            """, 100, me);
        h.succeedWhen(() -> {
            expect(h, t, "1|Tester's network|false", "true|true|43|true", "true", "nil|out of WiFi range", "0", "true");
            expect(h, base, "scout|over the air", "base|false", "scout|true");
            h.assertBlockProperty(new BlockPos(2, 1, 1), AccessPointBlock.LIT, true);
            h.assertBlockProperty(new BlockPos(1, 1, 1), RouterBlock.PORTS, 2);
        });
    }

    /** Someone else's turtle needs the password, and is dropped when it changes. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void strangersNeedThePassword(GameTestHelper h) {
        ownedRouter(h, new BlockPos(1, 1, 1), UUID.randomUUID(), "Wolf");
        accessPoint(h, new BlockPos(2, 1, 1), Direction.UP);
        var base = computer(h, new BlockPos(0, 1, 1), "base", """
            sleep(3)
            out(net.setPassword("abc")) out(net.setPassword("den1234"))
            while #net.devices() < 2 do sleep(0.1) end
            sleep(1) out(net.setPassword("new password"))
            """);
        var t = computer(h, new BlockPos(3, 1, 2), "turtle_normal", "visitor", """
            sleep(1)
            out(net.send("base", 1)) out(net.join("Wolf's network", "den1234"))
            out(net.scan()[1].locked)
            while select(2, net.join("Wolf's network")) ~= "needs a password" do sleep(0.1) end
            out(net.join("wolf's network")) out(net.join("Wolf's network", "guess"))
            out(net.join("Nope", "den1234"))
            out(net.join("Wolf's network", "den1234")) out(net.status().online, net.setPassword("mine now"))
            while net.status().online do sleep(0.1) end
            out("dropped")
            """, 0, UUID.randomUUID());
        h.succeedWhen(() -> {
            expect(h, t, "nil|WiFi network \"Wolf's network\" needs a password, use net.join",
                "nil|only the owner's devices can join until a password is set", "true",
                "nil|needs a password", "nil|wrong password", "nil|no WiFi network called Nope in range",
                "true", "true|nil|use a computer that is plugged in by cable", "dropped");
            expect(h, base, "nil|use at least 4 characters", "true", "true");
        });
    }

    /** Cable reaches an access point through the wall behind it, and one with no free port stays dark. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void accessPointWiring(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        row(h, DyeColor.GRAY, 2, 7);
        for (var x = 2; x <= 7; x++) accessPoint(h, new BlockPos(x, 1, 2), Direction.SOUTH);
        h.succeedWhen(() -> {
            h.assertBlockProperty(new BlockPos(1, 1, 1), RouterBlock.PORTS, 4);
            var lit = 0;
            for (var x = 2; x <= 7; x++) if (h.getBlockState(new BlockPos(x, 1, 2)).getValue(AccessPointBlock.LIT)) lit++;
            h.assertTrue(lit == 4, lit + " access points lit instead of 4");
            h.assertBlockProperty(new BlockPos(3, 1, 1), PipeBlock.SOUTH, true);
            h.assertBlockProperty(new BlockPos(3, 1, 2), PipeBlock.NORTH, false);
        });
    }

    @GameTest(template = "empty")
    public static void recipesAndNames(GameTestHelper h) {
        var level = h.getLevel();
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var wool = new ItemStack(Items.PURPLE_WOOL);
        var copper = new ItemStack(Items.COPPER_INGOT);
        var wire = Registry.CABLES.get(DyeColor.PURPLE).toStack();
        var pc = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("computercraft:computer_normal")));
        var redstone = new ItemStack(Items.REDSTONE);
        craft(h, 12, wire.getItem(), wool, wool, wool, copper, copper, copper, wool, wool, wool);
        craft(h, 1, Registry.SWITCH.asItem(), iron, wire, iron, wire, redstone, wire, iron, wire, iron);
        var nothing = ItemStack.EMPTY;
        craft(h, 1, Registry.POE_SWITCH.asItem(), redstone, gold, redstone, gold, Registry.SWITCH.toStack(), gold, redstone, gold, redstone);
        craft(h, 2, Registry.SMART_PLUG.asItem(), nothing, new ItemStack(Items.REDSTONE_TORCH), nothing, iron, wire, iron, nothing, copper, nothing);
        var modem = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("computercraft:wireless_modem_normal")));
        var none = ItemStack.EMPTY;
        craft(h, 1, Registry.ACCESS_POINT.asItem(), iron, modem, iron, iron, wire, iron, none, none, none);
        craft(h, 1, Registry.WIFI_CARD.get(), modem, gold, wire, none, none, none, none, none, none);
        // CC: Tweaked's own recipe fits the card to a turtle and a pocket computer.
        for (var type : new String[]{ "turtle_normal", "pocket_computer_normal" }) {
            var host = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("computercraft:" + type)));
            var card = Registry.WIFI_CARD.toStack();
            craft(h, 1, host.getItem(), type.startsWith("turtle") ? new ItemStack[]{ host, card, none, none, none, none, none, none, none }
                : new ItemStack[]{ card, none, none, host, none, none, none, none, none });
        }
        craft(h, 1, Registry.ROUTER.asItem(), iron, gold, iron, wire, pc, wire, iron, gold, iron);

        // An anvil-renamed router keeps its name when placed, saved, loaded and broken.
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.setBlock(new BlockPos(1, 1, 1), Registry.ROUTER.get());
        var router = (RouterBlockEntity) level.getBlockEntity(pos);
        var named = Registry.ROUTER.toStack();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Wolf Clan"));
        router.applyComponentsFromItemStack(named);
        var copy = new RouterBlockEntity(pos, level.getBlockState(pos));
        copy.loadWithComponents(router.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy.networkName().equals("Wolf Clan") && copy.networkId().equals(router.networkId()), "name or ID lost");
        var drop = Block.getDrops(level.getBlockState(pos), level, pos, router).getFirst();
        h.assertTrue(drop.getHoverName().getString().equals("Wolf Clan"), "drop lost its name");
        h.succeed();
    }

    static void craft(GameTestHelper h, int count, net.minecraft.world.item.Item want, ItemStack... grid) {
        var input = CraftingInput.of(3, 3, List.of(grid));
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel());
        h.assertTrue(recipe.isPresent(), "no recipe for " + want);
        var made = recipe.get().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(made.is(want) && made.getCount() == count, "made " + made + " instead of " + want);
    }
}
