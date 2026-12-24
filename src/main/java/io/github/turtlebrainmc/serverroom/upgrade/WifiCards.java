package io.github.turtlebrainmc.serverroom.upgrade;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.pocket.AbstractPocketUpgrade;
import dan200.computercraft.api.pocket.IPocketAccess;
import dan200.computercraft.api.pocket.IPocketUpgrade;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleUpgradeType;
import dan200.computercraft.api.upgrades.UpgradeType;
import io.github.turtlebrainmc.serverroom.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The WiFi card as a turtle and pocket computer upgrade. The {@code net} commands check for it. */
public final class WifiCards {
    private static final String ADJECTIVE = "upgrade.ccserverroom.wifi_card.adjective";

    private WifiCards() {}

    public record Turtle(ItemStack getCraftingItem) implements ITurtleUpgrade {
        @Override
        public UpgradeType<Turtle> getType() {
            return Registry.TURTLE_WIFI.get();
        }

        @Override
        public TurtleUpgradeType getUpgradeType() {
            return TurtleUpgradeType.PERIPHERAL;
        }

        @Override
        public Component getAdjective() {
            return Component.translatable(ADJECTIVE);
        }
    }

    public static final class Pocket extends AbstractPocketUpgrade {
        public Pocket(ItemStack item) {
            super(Component.translatable(ADJECTIVE), item);
        }

        @Override
        public UpgradeType<? extends IPocketUpgrade> getType() {
            return Registry.POCKET_WIFI.get();
        }

        @Override
        public IPeripheral createPeripheral(IPocketAccess access) {
            return null;
        }
    }
}
