package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Registry;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.inventory.IMekanismInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static io.github.turtlebrainmc.serverroom.test.NetworkTests.computer;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.output;
import static io.github.turtlebrainmc.serverroom.test.NetworkTests.row;

/** A real Mekanism smelter run by a smart plug. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class MekanismTests {
    @GameTest(template = "empty", timeoutTicks = 1800)
    public static void smelterRunsFromPlug(GameTestHelper h) {
        var smelter = new BlockPos(4, 1, 3);
        h.setBlock(PowerTests.ROUTER, Registry.ROUTER.get());
        h.setBlock(PowerTests.POE, Registry.POE_SWITCH.get());
        PowerTests.fill(h, 150_000);
        row(h, DyeColor.WHITE, 3, 4);
        // Placed from its item, like a player does, because Mekanism keeps a machine's side settings there.
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism:energized_smelter"));
        h.setBlock(smelter, block);
        h.getBlockEntity(smelter).applyComponentsFromItemStack(new ItemStack(block));
        PowerTests.plug(h, smelter.north(), Direction.NORTH);
        h.runAfterDelay(60, () -> {
            // Mekanism keeps its sides closed to items until a player opens them, so go straight to the slots.
            for (var slot : slots(h, smelter)) {
                if (!slot.isItemValid(new ItemStack(Items.RAW_IRON))) continue;
                slot.setStack(new ItemStack(Items.RAW_IRON, 4));
                return;
            }
            h.fail("the smelter took no items");
        });
        var a = computer(h, new BlockPos(0, 1, 1), "pc", """
            sleep(2)
            local s = plug.list()[1] out(s.name, s.ok, s.capacity)
            sleep(12) s = plug.get(s.name) out(s.stored, s.power)
            plug.off(s.name) sleep(1.5) out(plug.power(s.name))
            """);
        h.succeedWhen(() -> {
            var got = output(h, a);
            h.assertTrue(got.contains("END"), "not finished " + got);
            var ingots = 0;
            for (var slot : slots(h, smelter)) if (slot.getStack().is(Items.IRON_INGOT)) ingots += slot.getStack().getCount();
            io.github.turtlebrainmc.serverroom.ServerRoom.LOG.info("mekanism: {} ingots, {}", ingots, got);
            h.assertTrue(got.getFirst().startsWith("energized smelter|true") && ingots >= 1, ingots + " ingots, " + got);
        });
    }

    private static List<IInventorySlot> slots(GameTestHelper h, BlockPos smelter) {
        return ((IMekanismInventory) h.getBlockEntity(smelter)).getInventorySlots(null);
    }
}
