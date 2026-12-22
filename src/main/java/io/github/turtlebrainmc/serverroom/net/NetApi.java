package io.github.turtlebrainmc.serverroom.net;

import dan200.computercraft.api.component.ComputerComponents;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import io.github.turtlebrainmc.serverroom.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** The {@code net} commands every computer and turtle gets. One of these exists per running computer. */
public final class NetApi implements ILuaAPI {
    private static final int MAX_DEPTH = 16;

    private final IComputerSystem computer;
    private final AtomicInteger nextTimer = new AtomicInteger();
    private final Map<Integer, Integer> timers = new ConcurrentHashMap<>();
    private long sendWindow;
    private int sentInWindow;

    public NetApi(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "net" };
    }

    @Override
    public void startup() {
        NetworkManager.RUNNING.add(this);
    }

    @Override
    public void shutdown() {
        NetworkManager.RUNNING.remove(this);
        timers.clear();
    }

    @Override
    public void update() {
        for (var id : timers.keySet()) {
            var left = timers.computeIfPresent(id, (k, ticks) -> ticks - 1);
            if (left != null && left <= 0 && timers.remove(id) != null) computer.queueEvent("net_timeout", id);
        }
    }

    int id() {
        return computer.getID();
    }

    ServerLevel level() {
        return computer.getLevel();
    }

    BlockPos position() {
        return computer.getPosition();
    }

    /** Pocket computers have no Ethernet port. They will join over WiFi. */
    boolean canPlugIn() {
        return computer.getComponent(ComputerComponents.POCKET) == null;
    }

    private boolean isTurtle() {
        return computer.getComponent(ComputerComponents.TURTLE) != null;
    }

    String preferredName() {
        var label = computer.getLabel();
        return label != null && !label.isBlank() ? label.trim() : (isTurtle() ? "turtle-" : "computer-") + id();
    }

    /** This computer's place on a working network, or the reason it has none. */
    private record Link(Network network, Network.Device self, String problem) {}

    private Link link() {
        if (!canPlugIn()) return new Link(null, null, "pocket computers need WiFi, which is not in this version yet");
        var network = NetworkManager.of(level()).networkFor(this);
        if (network == null) return new Link(null, null, "not plugged into a network");
        if (network.problem() != null) return new Link(network, null, network.problem());
        var self = network.find(this);
        if (self == null) return new Link(network, null, "still connecting");
        if (!self.hasPort()) return new Link(network, self, "no free port, add a switch");
        return new Link(network, self, null);
    }

    private static Object[] fail(String reason) {
        return new Object[]{ null, reason };
    }

    private String overRateLimit() {
        var second = level().getGameTime() / 20;
        if (second != sendWindow) {
            sendWindow = second;
            sentInWindow = 0;
        }
        return ++sentInWindow > Config.MESSAGES_PER_SECOND.get() ? "sending too fast" : null;
    }

    /** net.send(name or id, message): true, or nil and why it failed. */
    @LuaFunction(mainThread = true)
    public final Object[] send(IArguments args) throws LuaException {
        var target = args.get(0);
        if (!(target instanceof String) && !(target instanceof Number)) {
            throw new LuaException("bad argument #1 (computer name or ID expected)");
        }
        var message = checkMessage(args, 1);
        var link = link();
        if (link.problem != null) return fail(link.problem);

        var to = findTarget(link.network, target);
        if (to == null) return fail("no device called " + (target instanceof Number n ? n.longValue() : target));
        if (to.api() == this) return fail("that is this computer");
        if (!to.hasPort()) return fail(to.name() + " has no free port");
        var limited = overRateLimit();
        if (limited != null) return fail(limited);

        to.api().computer.queueEvent("net_message", link.self.name(), message);
        return new Object[]{ true };
    }

    private static Network.Device findTarget(Network network, Object target) {
        for (var device : network.devices()) {
            if (target instanceof Number n ? device.api().id() == n.doubleValue()
                : device.name().toLowerCase(Locale.ROOT).equals(((String) target).trim().toLowerCase(Locale.ROOT))) {
                return device;
            }
        }
        return null;
    }

    /** net.broadcast(message): how many computers it went to, or nil and why it failed. */
    @LuaFunction(mainThread = true)
    public final Object[] broadcast(IArguments args) throws LuaException {
        var message = checkMessage(args, 0);
        var link = link();
        if (link.problem != null) return fail(link.problem);
        var limited = overRateLimit();
        if (limited != null) return fail(limited);

        var count = 0;
        for (var device : link.network.devices()) {
            if (device.api() == this || !device.hasPort()) continue;
            device.api().computer.queueEvent("net_message", link.self.name(), message);
            count++;
        }
        return new Object[]{ count };
    }

    /** net.receive([seconds]): the sender's name and the message, or nil and "timed out". */
    @LuaFunction
    public final MethodResult receive(Optional<Double> seconds) {
        if (seconds.isEmpty()) return waitForMessage(-1);
        var timer = nextTimer.incrementAndGet();
        timers.put(timer, (int) Math.ceil(Math.max(0, Math.min(seconds.get(), 1e6)) * 20));
        return waitForMessage(timer);
    }

    private MethodResult waitForMessage(int timer) {
        return MethodResult.pullEvent(null, event -> {
            if ("net_message".equals(event[0]) && event.length >= 3) {
                timers.remove(timer);
                return MethodResult.of(event[1], event[2]);
            }
            if ("net_timeout".equals(event[0]) && event.length >= 2 && event[1] instanceof Number n && n.intValue() == timer) {
                return MethodResult.of(null, "timed out");
            }
            return waitForMessage(timer);
        });
    }

    /** net.devices(): a list of { name, id, turtle, me }, or nil and why it failed. */
    @LuaFunction(mainThread = true)
    public final Object[] devices() {
        var link = link();
        if (link.problem != null) return fail(link.problem);
        List<Map<String, Object>> out = new ArrayList<>();
        for (var device : link.network.devices()) {
            if (!device.hasPort()) continue;
            out.add(Map.of("name", device.name(), "id", device.api().id(),
                "turtle", device.api().isTurtle(), "me", device.api() == this));
        }
        return new Object[]{ out };
    }

    /** net.name(): what other computers call this one, or nil and why it is offline. */
    @LuaFunction(mainThread = true)
    public final Object[] name() {
        var link = link();
        return link.problem != null ? fail(link.problem) : new Object[]{ link.self.name() };
    }

    /** net.status(): always a table. Check .online first; .problem says why when it is false. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> status() {
        var link = link();
        var out = new HashMap<String, Object>();
        out.put("online", link.problem == null);
        if (link.problem != null) out.put("problem", link.problem);
        if (link.self != null) out.put("name", link.self.name());
        if (link.network != null && link.network.problem() == null) {
            out.put("network", link.network.name());
            out.put("ports", link.network.ports());
            out.put("devices", Math.min(link.network.devices().size(), link.network.ports()));
        }
        return out;
    }

    private static Object checkMessage(IArguments args, int index) throws LuaException {
        var message = args.get(index);
        if (message == null) throw new LuaException("bad argument #" + (index + 1) + " (message expected)");
        if (size(message, 0) > Config.MAX_MESSAGE_SIZE.get()) throw new LuaException("message is too big");
        return message;
    }

    private static long size(Object value, int depth) throws LuaException {
        if (depth > MAX_DEPTH) throw new LuaException("message is nested too deeply");
        if (value instanceof String s) return s.length();
        if (value instanceof Map<?, ?> map) {
            long total = 8;
            for (var entry : map.entrySet()) total += size(entry.getKey(), depth + 1) + size(entry.getValue(), depth + 1);
            return total;
        }
        return 8;
    }
}
