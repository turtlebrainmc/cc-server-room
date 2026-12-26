package io.github.turtlebrainmc.serverroom.net;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/** Drops items onto the network's owner, who picks them up like any other drop. */
public final class Delivery {
    /** Without WiFi the owner has to stand this close to the gateway. */
    private static final int REACH_WITHOUT_WIFI = 16;
    private static final int PICKUP_DELAY_TICKS = 10;

    private Delivery() {}

    /** The network's owner, or null when they are not online. */
    public static ServerPlayer owner(MinecraftServer server, Network network) {
        return network.owner() == null ? null : server.getPlayerList().getPlayer(network.owner());
    }

    /**
     * Why nothing can be dropped on this player now, or null when it can.
     *
     * @param from the gateway the items come from
     */
    public static String problem(ServerPlayer player, Network network, BlockPos from) {
        if (player == null) return "the network's owner is not online";
        if (!player.isAlive() || player.isSpectator()) return player.getGameProfile().getName() + " can't pick things up right now";
        var manager = NetworkManager.of(network.level());
        if (player.serverLevel() != network.level()) return player.getGameProfile().getName() + " is in another dimension";
        var near = player.blockPosition().closerThan(from, REACH_WITHOUT_WIFI) || manager.covers(network, player.blockPosition());
        return near ? null : player.getGameProfile().getName() + " is out of WiFi range";
    }

    /** How many of a stack would still fit in the player's pack after the ones before it. */
    public static final class Pack {
        private final ItemStackHandler slots;

        public Pack(ServerPlayer player) {
            var items = player.getInventory().items;
            slots = new ItemStackHandler(items.size());
            for (var i = 0; i < items.size(); i++) slots.setStackInSlot(i, items.get(i).copy());
        }

        /** Pretends to add a stack, and returns how many had no room. */
        public int add(ItemStack stack) {
            return ItemHandlerHelper.insertItemStacked(slots, stack.copy(), false).getCount();
        }
    }

    /** Tosses the items from just above the player's head. Only that player can pick them up. */
    public static void drop(ServerPlayer player, List<ItemStack> stacks) {
        var level = player.serverLevel();
        for (var stack : stacks) {
            var item = new ItemEntity(level, player.getX(), player.getEyeY() + 0.5, player.getZ(), stack, 0, 0.1, 0);
            item.setTarget(player.getUUID());
            item.setPickUpDelay(PICKUP_DELAY_TICKS);
            level.addFreshEntity(item);
        }
        if (!stacks.isEmpty()) level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 0.6f, 1.2f);
    }
}
