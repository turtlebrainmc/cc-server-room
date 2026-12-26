package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.RouterBlock;
import io.github.turtlebrainmc.serverroom.block.SwitchBlock;
import io.github.turtlebrainmc.serverroom.power.PoeSwitchBlock;
import io.github.turtlebrainmc.serverroom.power.PoeSwitchBlockEntity;
import io.github.turtlebrainmc.serverroom.power.SmartPlugBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static io.github.turtlebrainmc.serverroom.test.NetworkTests.computer;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.expect;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.row;

/** Power is counted on both ends, so none is made or lost on the way. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class PowerTests {
    static final BlockPos ROUTER = new BlockPos(1, 1, 1), POE = new BlockPos(2, 1, 1);

    static void fill(GameTestHelper h, int amount) {
        var energy = poe(h);
        while (amount > 0) {
            var taken = energy.energy().receiveEnergy(amount, false);
            h.assertTrue(taken > 0, "the PoE switch would not take power");
            amount -= taken;
        }
    }

    static PoeSwitchBlockEntity poe(GameTestHelper h) {
        return (PoeSwitchBlockEntity) h.getBlockEntity(POE);
    }

    static void plug(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, Registry.SMART_PLUG.get().defaultBlockState().setValue(SmartPlugBlock.FACING, facing));
    }

    private static int inBattery(GameTestHelper h, BlockPos pos) {
        return ((TestMod.Battery) h.getBlockEntity(pos)).energy.getEnergyStored();
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void plugsControlMachines(GameTestHelper h) {
        var one = new BlockPos(4, 1, 3);
        var two = new BlockPos(6, 1, 3);
        h.setBlock(ROUTER, Registry.ROUTER.get());
        h.setBlock(POE, Registry.POE_SWITCH.get());
        row(h, DyeColor.WHITE, 3, 6);
        h.setBlock(one, TestMod.BATTERY.get());
        h.setBlock(two, TestMod.BATTERY.get());
        plug(h, one.north(), Direction.NORTH);
        plug(h, two.north(), Direction.NORTH);
        h.assertTrue(h.getBlockState(one.north()).getValue(SmartPlugBlock.LIGHT) == SmartPlugBlock.Light.PROBLEM, "should start amber");
        var a = computer(h, new BlockPos(0, 1, 1), "pc", """
            sleep(1)
            local l = plug.list()
            out(#l, l[1].name, l[2].name, l[1].on, l[1].ok, l[1].capacity)
            local first, second = l[1].name, l[2].name
            out(plug.off(second))
            while plug.get(first).stored < 5000 do sleep(0.1) end
            out(plug.power(second))
            sleep(1.5)
            local before = plug.get(second).stored sleep(1) out(plug.get(second).stored == before, plug.get(second).on)
            out(plug.rename(first, "Big Smelter")) out(plug.rename(second, "big smelter")) out(plug.get("BIG SMELTER").name)
            out(plug.on("nope")) out(plug.on(second))
            sleep(3) out(plug.get(second).stored) out(plug.get(second).problem)
            """);
        // The power arrives once the program has switched the second plug off.
        h.startSequence().thenWaitUntil(() -> h.assertTrue(NetworkTests.output(h, a).size() >= 2, "waiting for the program")).thenExecute(() -> fill(h, 7000));
        h.succeedWhen(() -> {
            var got = NetworkTests.output(h, a);
            h.assertTrue(got.contains("END"), "not finished " + got);
            h.assertTrue(got.getFirst().endsWith("|true|false|5000") && got.getFirst().startsWith("2|") && got.getFirst().contains("-2|"), "list was " + got);
            var stored = Integer.parseInt(got.get(got.size() - 3).replace(".0", ""));
            h.assertTrue(got.subList(1, got.size() - 3).equals(java.util.List.of("true", "0", "true|false", "true",
                "nil|there is already a plug called big smelter", "Big Smelter", "nil|no plug called nope", "true")), "got " + got);
            h.assertTrue(got.get(got.size() - 2).equals("the PoE switch has no power"), "got " + got);
            h.assertTrue(stored == 2000, "second battery had " + stored);
            h.assertTrue(inBattery(h, one) + inBattery(h, two) + poe(h).energy().getEnergyStored() == 7000, "power was made or lost");
            h.assertBlockProperty(POE, PoeSwitchBlock.POWERED, false);
            h.assertBlockProperty(POE, SwitchBlock.PORTS, 2);
        });
    }

    /** Each port has a limit, so a hungry machine fills slowly. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void portPowerIsLimited(GameTestHelper h) {
        var battery = new BlockPos(4, 1, 3);
        h.setBlock(POE, Registry.POE_SWITCH.get());
        fill(h, 100_000);
        row(h, DyeColor.WHITE, 3, 4);
        h.setBlock(battery, TestMod.BATTERY.get());
        plug(h, battery.north(), Direction.NORTH);
        // No router here on purpose: power does not need one, only Lua does.
        h.runAfterDelay(10, () -> {
            var stored = inBattery(h, battery);
            h.assertTrue(stored > 0 && stored <= 256 * 12, "got " + stored + " FE in 10 ticks");
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(inBattery(h, battery) == 5000 && poe(h).energy().getEnergyStored() == 95_000, "power was made or lost");
            h.assertTrue(poe(h).energy().extractEnergy(100, false) == 0, "power could be pulled back out");
            h.succeed();
        });
    }

    /** An ordinary switch sends no power, and the plug says so. Adding a PoE switch anywhere on the network fixes it. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void plugNeedsPoe(GameTestHelper h) {
        var battery = new BlockPos(5, 1, 3);
        h.setBlock(ROUTER, Registry.ROUTER.get());
        h.setBlock(POE, Registry.POE_SWITCH.get());
        fill(h, 1000);
        h.setBlock(new BlockPos(3, 1, 1), Blocks.AIR);
        row(h, DyeColor.WHITE, 4, 5);
        h.setBlock(new BlockPos(6, 1, 1), Registry.SWITCH.get());
        h.setBlock(battery, TestMod.BATTERY.get());
        plug(h, battery.north(), Direction.NORTH);
        h.startSequence().thenIdle(30).thenExecute(() -> {
            h.assertBlockProperty(battery.north(), SmartPlugBlock.LIGHT, SmartPlugBlock.Light.PROBLEM);
            h.assertTrue(inBattery(h, battery) == 0, "powered without PoE");
            row(h, DyeColor.WHITE, 3, 3);
        }).thenWaitUntil(() -> {
            h.assertTrue(inBattery(h, battery) == 1000, "not powered yet");
            h.assertBlockProperty(new BlockPos(6, 1, 1), SwitchBlock.PORTS, 0);
            h.assertBlockProperty(POE, SwitchBlock.PORTS, 1);
        }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void redstoneOnlyWhenAsked(GameTestHelper h) {
        var lamp = new BlockPos(4, 1, 3);
        h.setBlock(ROUTER, Registry.ROUTER.get());
        h.setBlock(POE, Registry.POE_SWITCH.get());
        row(h, DyeColor.WHITE, 3, 4);
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        plug(h, lamp.north(), Direction.NORTH);
        var a = computer(h, new BlockPos(0, 1, 1), "pc", """
            sleep(1)
            out(plug.get("redstone lamp").problem)
            sleep(2) out(plug.signal("redstone lamp", true)) out(plug.get("redstone lamp").ok)
            net.receive(3)
            out(plug.off("redstone lamp"))
            """);
        h.startSequence().thenIdle(30).thenExecute(() -> h.assertBlockProperty(lamp, RedstoneLampBlock.LIT, false))
            .thenWaitUntil(() -> h.assertBlockProperty(lamp, RedstoneLampBlock.LIT, true))
            .thenWaitUntil(() -> h.assertBlockProperty(lamp, RedstoneLampBlock.LIT, false))
            .thenWaitUntil(() -> expect(h, a, "nothing here takes power", "true", "true", "true"))
            .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void turtleRecharges(GameTestHelper h) {
        h.setBlock(ROUTER, Registry.ROUTER.get());
        h.setBlock(POE, Registry.POE_SWITCH.get());
        fill(h, 10_000);
        var t = computer(h, new BlockPos(2, 1, 2), "turtle_normal", "digger", """
            while turtle.getFuelLevel() < 50 do sleep(0.1) end
            sleep(1) out(turtle.getFuelLevel())
            """, 0);
        h.succeedWhen(() -> {
            expect(h, t, "50");
            h.assertTrue(poe(h).energy().getEnergyStored() == 0, "fuel did not cost 200 FE each");
        });
    }

    /** Right-clicking switches it, and it keeps its name and state when broken or reloaded. */
    @GameTest(template = "empty")
    public static void buttonAndDrops(GameTestHelper h) {
        var pos = new BlockPos(4, 1, 2);
        h.setBlock(pos.south(), TestMod.BATTERY.get());
        plug(h, pos, Direction.NORTH);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        h.useBlock(pos, player);
        h.assertBlockProperty(pos, SmartPlugBlock.LIGHT, SmartPlugBlock.Light.OFF);
        var entity = h.getBlockEntity(pos);
        var saved = entity.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(!saved.getBoolean("On") && saved.contains("PlugName"), "saved " + saved);
        var drop = Block.getDrops(h.getBlockState(pos), h.getLevel(), h.absolutePos(pos), entity).getFirst();
        h.assertTrue(drop.has(DataComponents.CUSTOM_NAME), "drop lost its name");
        h.useBlock(pos, player);
        h.assertBlockProperty(pos, SmartPlugBlock.LIGHT, SmartPlugBlock.Light.PROBLEM);
        h.succeed();
    }
}
