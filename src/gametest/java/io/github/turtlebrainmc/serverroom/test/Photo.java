package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.GearBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** With -Dserverroom.photo=true the client builds a small server room, saves a screenshot and closes. */
@EventBusSubscriber(modid = "ccserverroomtest", value = Dist.CLIENT)
public final class Photo {
    private static int ticks = -1;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("serverroom.photo")) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
        if (ticks < 0 && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            ticks = 0;
            mc.createWorldOpenFlows().createFreshLevel("photo" + System.currentTimeMillis(),
                new LevelSettings("photo", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        }
        if (mc.player == null || mc.level == null) return;
        ticks++;
        if (ticks == 40) mc.getSingleplayerServer().execute(Photo::build);
        if (ticks == 60) mc.options.hideGui = true;
        if (ticks == 160) Screenshot.grab(mc.gameDirectory, "blocks.png", mc.getMainRenderTarget(), m -> {});
        if (ticks == 170) {
            mc.options.hideGui = false;
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.level.enabledFeatures(), true));
            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(Registry.id("main"));
            var screen = (net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) mc.screen;
            try {
                var m = screen.getClass().getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                m.setAccessible(true);
                m.invoke(screen, tab);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }
        if (ticks == 200) Screenshot.grab(mc.gameDirectory, "tab.png", mc.getMainRenderTarget(), m -> {});
        if (ticks == 220) mc.stop();
    }

    private static void build() {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        var level = server.overworld();
        level.setDayTime(6000);
        var y = -60;
        java.util.function.BiConsumer<BlockPos, Block> put = (p, b) -> level.setBlockAndUpdate(p, b.defaultBlockState());
        for (var x = -6; x <= 6; x++) for (var z = -6; z <= 6; z++)
            put.accept(new BlockPos(x, y - 1, z), net.minecraft.world.level.block.Blocks.SMOOTH_QUARTZ);
        Block pc = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("computercraft:computer_advanced"));
        Block turtle = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("computercraft:turtle_normal"));
        // Frozen, so the lights stay as set here without real computers running.
        server.tickRateManager().setFrozen(true);
        gear(level, new BlockPos(0, y, 0), Registry.ROUTER.get(), 2, true);
        gear(level, new BlockPos(0, y + 1, 0), Registry.SWITCH.get(), 3, true);
        gear(level, new BlockPos(-1, y, 0), Registry.SWITCH.get(), 0, false);
        gear(level, new BlockPos(-1, y + 1, 0), Registry.SWITCH.get(), 1, true);
        gear(level, new BlockPos(1, y, 0), Registry.ROUTER.get(), 4, true);
        gear(level, new BlockPos(1, y + 1, 0), Registry.SWITCH.get(), 8, true);
        level.setBlockAndUpdate(new BlockPos(4, y, 0), pc.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        level.setBlockAndUpdate(new BlockPos(-4, y, 0), turtle.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        for (var x : new int[]{2, 3}) put.accept(new BlockPos(x, y, 0), Registry.CABLES.get(DyeColor.BLUE).get());
        for (var x : new int[]{-2, -3}) put.accept(new BlockPos(x, y, 0), Registry.CABLES.get(DyeColor.ORANGE).get());
        for (var x = -2; x <= 2; x++) for (var h = 0; h < 4; h++) put.accept(new BlockPos(x * 1, y + h, -1), net.minecraft.world.level.block.Blocks.LIGHT_GRAY_CONCRETE);
        var ap = Registry.ACCESS_POINT.get().defaultBlockState().setValue(io.github.turtlebrainmc.serverroom.block.AccessPointBlock.FACING, Direction.SOUTH);
        var lit = io.github.turtlebrainmc.serverroom.block.AccessPointBlock.LIT;
        level.setBlockAndUpdate(new BlockPos(0, y + 2, 0), ap.setValue(lit, true).setValue(net.minecraft.world.level.block.PipeBlock.DOWN, true));
        level.setBlockAndUpdate(new BlockPos(2, y + 2, 0), ap.setValue(lit, false));
        level.setBlockAndUpdate(new BlockPos(-2, y + 2, 0), ap.setValue(lit, true).setValue(net.minecraft.world.level.block.PipeBlock.WEST, true));
        put.accept(new BlockPos(-3, y + 2, 0), Registry.CABLES.get(DyeColor.LIME).get());
        level.setBlockAndUpdate(new BlockPos(3, y, 2), Registry.ACCESS_POINT.get().defaultBlockState().setValue(io.github.turtlebrainmc.serverroom.block.AccessPointBlock.FACING, Direction.UP).setValue(lit, true));
        level.setBlockAndUpdate(new BlockPos(-2, y, 1), turtle.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        var tag = new net.minecraft.nbt.CompoundTag(); var card = new net.minecraft.nbt.CompoundTag();
        card.putString("id", "ccserverroom:wifi_card"); tag.put("LeftUpgrade", card);
        level.getBlockEntity(new BlockPos(-2, y, 1)).loadWithComponents(tag, level.registryAccess());
        level.sendBlockUpdated(new BlockPos(-2, y, 1), level.getBlockState(new BlockPos(-2, y, 1)), level.getBlockState(new BlockPos(-2, y, 1)), 3);
        java.util.function.Function<String, Block> ae = n -> BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:" + n));
        level.setBlockAndUpdate(new BlockPos(2, y, 1), io.github.turtlebrainmc.serverroom.ae2.Ae2Module.GATEWAY.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.LIT, true));
        level.setBlockAndUpdate(new BlockPos(2, y + 1, 1), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        put.accept(new BlockPos(3, y, 1), ae.apply("drive"));
        level.setBlockAndUpdate(new BlockPos(-1, y, 0), Registry.POE_SWITCH.get().defaultBlockState().setValue(GearBlock.FACING, Direction.SOUTH)
            .setValue(GearBlock.LIT, true).setValue(io.github.turtlebrainmc.serverroom.block.SwitchBlock.PORTS, 6).setValue(io.github.turtlebrainmc.serverroom.power.PoeSwitchBlock.POWERED, true));
        var plug = Registry.SMART_PLUG.get().defaultBlockState();
        var light = io.github.turtlebrainmc.serverroom.power.SmartPlugBlock.LIGHT;
        var lights = io.github.turtlebrainmc.serverroom.power.SmartPlugBlock.Light.values();
        for (var i = 0; i < 3; i++) {
            level.setBlockAndUpdate(new BlockPos(i - 1, y, 1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(i * 2 - 2, y + 3, 0), plug.setValue(light, lights[i])
                .setValue(io.github.turtlebrainmc.serverroom.power.SmartPlugBlock.FACING, Direction.SOUTH));
        }
        level.setBlockAndUpdate(new BlockPos(1, y, 0), io.github.turtlebrainmc.serverroom.quests.QuestsModule.READER.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.LIT, true));
        for (var p : server.getPlayerList().getPlayers()) p.teleportTo(level, 0.5, y + 0.4, 4.4, 180, 6);
    }

    private static void gear(net.minecraft.server.level.ServerLevel level, BlockPos pos, GearBlock block, int ports, boolean lit) {
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(GearBlock.FACING, Direction.SOUTH)
            .setValue(GearBlock.LIT, lit).setValue(block.portLights(), ports));
    }
}
