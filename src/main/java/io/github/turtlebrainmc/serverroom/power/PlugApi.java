package io.github.turtlebrainmc.serverroom.power;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import io.github.turtlebrainmc.serverroom.net.NetApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The {@code plug} commands: control the machines on a network's smart plugs by name. */
public final class PlugApi implements ILuaAPI {
    private static final int MAX_NAME = 50;

    private final IComputerSystem computer;

    public PlugApi(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "plug" };
    }

    private record Plugs(Map<String, SmartPlugBlockEntity> byName, NetApi net, String problem) {}

    private Plugs plugs() {
        var net = NetApi.sameComputer(computer);
        if (net == null) return new Plugs(null, null, "still starting");
        var access = net.fullAccess("smart plugs");
        if (access.problem() != null) return new Plugs(null, net, access.problem());
        return new Plugs(SmartPlugs.byName(computer.getLevel(), access.network()), net, null);
    }

    private static Object[] fail(String reason) {
        return new Object[]{ null, reason };
    }

    private interface Action {
        Object[] run(SmartPlugBlockEntity plug, Plugs all) throws LuaException;
    }

    private Object[] with(String name, boolean changes, Action action) throws LuaException {
        var all = plugs();
        if (all.problem != null) return fail(all.problem);
        var plug = all.byName.get(SmartPlugs.key(name));
        if (plug == null) return fail("no plug called " + name);
        if (changes && all.net.isTooFast()) return fail("too many requests, slow down");
        return action.run(plug, all);
    }

    private static Map<String, Object> describe(String key, SmartPlugBlockEntity plug) {
        var out = new HashMap<String, Object>();
        out.put("name", plug.name() != null ? plug.name() : key);
        out.put("on", plug.isOn());
        out.put("signal", plug.signalStrength());
        out.put("mode", plug.takesPower() ? "power" : "redstone");
        out.put("power", plug.power());
        var problem = plug.problem();
        out.put("ok", problem == null);
        if (problem != null) out.put("problem", problem);
        var machineName = plug.machineName();
        if (machineName != null) out.put("machine", machineName);
        var machine = plug.machine();
        if (machine != null) {
            out.put("stored", machine.getEnergyStored());
            out.put("capacity", machine.getMaxEnergyStored());
        }
        return out;
    }

    /** plug.list(): every plug, as { name, machine, mode, on, ok, problem, power, stored, capacity, signal }, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] list() {
        var all = plugs();
        if (all.problem != null) return fail(all.problem);
        List<Map<String, Object>> out = new ArrayList<>();
        all.byName.forEach((key, plug) -> out.add(describe(key, plug)));
        return new Object[]{ out };
    }

    /** plug.get(name): the same table for one plug. */
    @LuaFunction(mainThread = true)
    public final Object[] get(String name) throws LuaException {
        return with(name, false, (plug, all) -> new Object[]{ describe(SmartPlugs.key(name), plug) });
    }

    /** plug.power(name): FE per tick the machine took on average over the last second. */
    @LuaFunction(mainThread = true)
    public final Object[] power(String name) throws LuaException {
        return with(name, false, (plug, all) -> new Object[]{ plug.power() });
    }

    /** plug.on(name): true, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] on(String name) throws LuaException {
        return with(name, true, (plug, all) -> {
            plug.setOn(true);
            var problem = plug.problem();
            return problem == null ? new Object[]{ true } : new Object[]{ true, problem };
        });
    }

    /** plug.off(name): true, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] off(String name) throws LuaException {
        return with(name, true, (plug, all) -> {
            plug.setOn(false);
            return new Object[]{ true };
        });
    }

    /**
     * plug.signal(name, strength): the redstone signal to give while the plug is on, as true, false or 0 to 15. Leave it
     * out to let the plug decide again: full strength for blocks that take no power, and none for machines that do.
     */
    @LuaFunction(mainThread = true)
    public final Object[] signal(IArguments args) throws LuaException {
        var name = args.getString(0);
        var value = args.get(1);
        Integer strength;
        if (value == null) strength = null;
        else if (value instanceof Boolean use) strength = use ? 15 : 0;
        else if (value instanceof Number n && n.intValue() >= 0 && n.intValue() <= 15) strength = n.intValue();
        else throw new LuaException("strength must be true, false or 0 to 15");
        return with(name, true, (plug, all) -> {
            plug.setSignal(strength);
            return new Object[]{ true };
        });
    }

    /** plug.rename(name, newName): true, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] rename(String name, String newName) throws LuaException {
        var wanted = newName.trim();
        if (wanted.isEmpty() || wanted.length() > MAX_NAME) throw new LuaException("a name needs 1 to " + MAX_NAME + " characters");
        return with(name, true, (plug, all) -> {
            var holder = all.byName.get(SmartPlugs.key(wanted));
            if (holder != null && holder != plug) return fail("there is already a plug called " + wanted);
            plug.setName(wanted);
            return new Object[]{ true };
        });
    }
}
