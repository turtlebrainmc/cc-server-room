package io.github.turtlebrainmc.serverroom.power;

import io.github.turtlebrainmc.serverroom.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;

/** The power waiting in a PoE switch. Other mods can fill it but not take from it. */
public final class PoeSwitchBlockEntity extends BlockEntity {
    private static final int CAPACITY = 200_000;
    private static final int MAX_INPUT = 20_000;

    private final class Buffer extends EnergyStorage {
        Buffer() {
            super(CAPACITY, MAX_INPUT, 0);
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            var taken = super.receiveEnergy(amount, simulate);
            if (taken > 0 && !simulate) setChanged();
            return taken;
        }

        void set(int amount) {
            energy = Math.max(0, Math.min(CAPACITY, amount));
        }
    }

    private final Buffer buffer = new Buffer();

    public PoeSwitchBlockEntity(BlockPos pos, BlockState state) {
        super(Registry.POE_SWITCH_ENTITY.get(), pos, state);
    }

    public EnergyStorage energy() {
        return buffer;
    }

    int stored() {
        return buffer.getEnergyStored();
    }

    void drain(int amount) {
        if (amount <= 0) return;
        buffer.set(stored() - amount);
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", stored());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer.set(tag.getInt("Energy"));
    }
}
