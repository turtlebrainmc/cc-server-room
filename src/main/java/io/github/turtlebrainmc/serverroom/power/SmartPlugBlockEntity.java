package io.github.turtlebrainmc.serverroom.power;

import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.Registry;
import io.github.turtlebrainmc.serverroom.block.NetworkBlock;
import io.github.turtlebrainmc.serverroom.net.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Moves power from the PoE switch this plug is wired to into the machine behind it. */
public final class SmartPlugBlockEntity extends BlockEntity {
    private static final int LIGHT_CHECK_TICKS = 10;
    private static final int MEASURE_TICKS = 20;

    private String name;
    private boolean on = true;
    private boolean signal;
    private int ticks;
    private long measured;
    private double power;
    private BlockCapabilityCache<IEnergyStorage, Direction> machine;

    public SmartPlugBlockEntity(BlockPos pos, BlockState state) {
        super(Registry.SMART_PLUG_ENTITY.get(), pos, state);
    }

    private Direction facing() {
        return getBlockState().getValue(SmartPlugBlock.FACING);
    }

    BlockPos machinePos() {
        return worldPosition.relative(facing().getOpposite());
    }

    /** What the machine is called, or null when there is nothing behind the plug. */
    String machineName() {
        if (!level.isLoaded(machinePos())) return null;
        var state = level.getBlockState(machinePos());
        return state.isAir() || state.getBlock() instanceof NetworkBlock ? null : state.getBlock().getName().getString();
    }

    /** The machine's power input on the side the plug touches, or null when it has none. */
    IEnergyStorage machine() {
        if (machine == null && level instanceof ServerLevel server) {
            machine = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, server, machinePos(), facing());
        }
        // Filling a PoE switch from itself would only go in a circle.
        if (machine == null || level.isLoaded(machinePos()) && level.getBlockState(machinePos()).getBlock() instanceof NetworkBlock) return null;
        return machine.getCapability();
    }

    private PoeSwitchBlockEntity source() {
        var port = NetworkManager.of((ServerLevel) level).networkAt(worldPosition).portOf(worldPosition);
        return port != null && level.isLoaded(port) && level.getBlockEntity(port) instanceof PoeSwitchBlockEntity poe ? poe : null;
    }

    /** Why the plug is not doing its job, or null when all is well. */
    String problem() {
        var source = source();
        if (source == null) return "needs a free port on a PoE switch";
        var input = machine();
        if (input == null || !input.canReceive()) return signal ? null : "nothing here takes power";
        return source.stored() == 0 ? "the PoE switch has no power" : null;
    }

    boolean isOn() {
        return on;
    }

    /** Average power over the last second, in FE per tick. */
    double power() {
        return power;
    }

    String name() {
        return name;
    }

    void setName(String name) {
        this.name = name;
        setChanged();
    }

    void setOn(boolean on) {
        if (this.on == on) return;
        this.on = on;
        if (!on) power = 0;
        measured = 0;
        ticks = 0;
        changed();
    }

    boolean usesSignal() {
        return signal;
    }

    void setSignal(boolean signal) {
        if (this.signal == signal) return;
        this.signal = signal;
        changed();
    }

    boolean sendsSignal() {
        return on && signal;
    }

    private void changed() {
        setChanged();
        updateLight();
        level.neighborChanged(machinePos(), getBlockState().getBlock(), worldPosition);
    }

    private void updateLight() {
        var light = !on ? SmartPlugBlock.Light.OFF : problem() == null ? SmartPlugBlock.Light.ON : SmartPlugBlock.Light.PROBLEM;
        if (getBlockState().getValue(SmartPlugBlock.LIGHT) != light) {
            level.setBlock(worldPosition, getBlockState().setValue(SmartPlugBlock.LIGHT, light), Block.UPDATE_CLIENTS);
        }
    }

    void serverTick(ServerLevel level) {
        if (on) movePower();
        ticks++;
        if (ticks % LIGHT_CHECK_TICKS == 0) updateLight();
        if (ticks >= MEASURE_TICKS) {
            power = (double) measured / MEASURE_TICKS;
            measured = 0;
            ticks = 0;
        }
    }

    private void movePower() {
        var input = machine();
        if (input == null || !input.canReceive()) return;
        var source = source();
        if (source == null || source.stored() == 0) return;
        var used = input.receiveEnergy(Math.min(Config.POE_PORT_POWER.get(), source.stored()), false);
        source.drain(used);
        measured += used;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (name != null) tag.putString("PlugName", name);
        tag.putBoolean("On", on);
        tag.putBoolean("Signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        name = tag.contains("PlugName") ? tag.getString("PlugName") : null;
        on = !tag.contains("On") || tag.getBoolean("On");
        signal = tag.getBoolean("Signal");
    }

    /** An anvil name becomes the plug's name. */
    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var custom = input.get(DataComponents.CUSTOM_NAME);
        if (custom != null) name = custom.getString().trim();
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (name != null) builder.set(DataComponents.CUSTOM_NAME, Component.literal(name));
    }
}
