package io.github.turtlebrainmc.serverroom.net;

import dan200.computercraft.api.component.ComputerComponents;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import io.github.turtlebrainmc.serverroom.Config;
import io.github.turtlebrainmc.serverroom.upgrade.WifiCards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** The {@code net} commands every computer and turtle gets. One of these exists per running computer. */
public final class NetApi implements ILuaAPI {
    private static final int MAX_DEPTH = 16;
    private static final int MAX_CHAT = 256;

    private final IComputerSystem computer;
    private final AtomicInteger nextTimer = new AtomicInteger();
    private final Map<Integer, Integer> timers = new ConcurrentHashMap<>();
    private volatile UUID preferredNetwork;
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

    /** Pocket computers have no Ethernet port, so they need WiFi. */
    boolean canPlugIn() {
        return computer.getComponent(ComputerComponents.POCKET) == null;
    }

    boolean hasWifi() {
        var turtle = computer.getComponent(ComputerComponents.TURTLE);
        if (turtle != null) {
            return turtle.getUpgrade(TurtleSide.LEFT) instanceof WifiCards.Turtle
                || turtle.getUpgrade(TurtleSide.RIGHT) instanceof WifiCards.Turtle;
        }
        var pocket = computer.getComponent(ComputerComponents.POCKET);
        return pocket != null && pocket.getUpgrade() != null && pocket.getUpgrade().upgrade() instanceof WifiCards.Pocket;
    }

    /** Who placed this turtle or is holding this pocket computer, or null when nobody is. */
    UUID owner() {
        var turtle = computer.getComponent(ComputerComponents.TURTLE);
        if (turtle != null) return turtle.getOwningPlayer() != null ? turtle.getOwningPlayer().getId() : null;
        var pocket = computer.getComponent(ComputerComponents.POCKET);
        return pocket != null && pocket.getEntity() instanceof Player player ? player.getUUID() : null;
    }

    UUID preferredNetwork() {
        return preferredNetwork;
    }

    /** The turtle this runs on, or null on other computers. */
    ITurtleAccess turtle() {
        return computer.getComponent(ComputerComponents.TURTLE);
    }

    private boolean isTurtle() {
        return turtle() != null;
    }

    String preferredName() {
        var label = computer.getLabel();
        return label != null && !label.isBlank() ? label.trim() : (isTurtle() ? "turtle-" : "computer-") + id();
    }

    /** The running {@code net} commands of the computer another API belongs to, or null while it starts. */
    public static NetApi sameComputer(IComputerSystem other) {
        for (var api : NetworkManager.RUNNING) {
            if (api.id() == other.getID() && api.level() == other.getLevel() && api.position().equals(other.getPosition())) return api;
        }
        return null;
    }

    /** The working network this computer has full use of, or the reason it does not. */
    public record Access(Network network, String problem) {}

    /**
     * Computers on a cable and the owner's own devices may use storage and plugs. Guests on WiFi may only send messages.
     *
     * @param what what is being used, for the refusal
     */
    public Access fullAccess(String what) {
        var link = link();
        if (link.problem != null) return new Access(null, link.problem);
        if (link.self.signal() > 0 && !link.network.router().isOwner(owner())) return new Access(null, "guests can't use " + what);
        return new Access(link.network, null);
    }

    /** Counts one action against this computer's limit. True when it has done too much this second. */
    public boolean isTooFast() {
        return overRateLimit() != null;
    }

    /** This computer's place on a working network, or the reason it has none. */
    private record Link(Network network, Network.Device self, String problem) {}

    private Link link() {
        var manager = NetworkManager.of(level());
        var connection = manager.connectionFor(this);
        if (connection == null) return new Link(null, null, whyNotConnected(manager));
        var network = connection.network();
        if (network.problem() != null) return new Link(network, null, network.problem());
        var self = network.find(this);
        if (self == null) return new Link(network, null, "still connecting");
        if (!self.online()) return new Link(network, self, "no free port, add a switch");
        return new Link(network, self, null);
    }

    private String whyNotConnected(NetworkManager manager) {
        if (!hasWifi()) return canPlugIn() ? "not plugged into a network" : "needs a WiFi card";
        var inRange = manager.scan(this);
        return inRange.isEmpty() ? "out of WiFi range"
            : "WiFi network \"" + inRange.iterator().next().network().name() + "\" needs a password, use net.join";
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
        if (!to.online()) return fail(to.name() + " has no free port");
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
            if (device.api() == this || !device.online()) continue;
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

    /** net.devices(): a list of { name, id, turtle, wifi, me }, or nil and why it failed. */
    @LuaFunction(mainThread = true)
    public final Object[] devices() {
        var link = link();
        if (link.problem != null) return fail(link.problem);
        List<Map<String, Object>> out = new ArrayList<>();
        for (var device : link.network.devices()) {
            if (!device.online()) continue;
            out.add(Map.of("wifi", device.signal() > 0, "name", device.name(), "id", device.api().id(),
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
        if (link.self != null) {
            out.put("name", link.self.name());
            out.put("wifi", link.self.signal() > 0);
            if (link.self.signal() > 0) out.put("signal", link.self.signal());
        }
        if (link.network != null && link.network.problem() == null) {
            out.put("network", link.network.name());
            out.put("ports", link.network.ports());
            out.put("portsUsed", link.network.portsUsed());
            out.put("devices", link.network.devices().stream().filter(Network.Device::online).count());
        }
        return out;
    }

    /** net.chat(message): true once the network's owner sees it in chat, under this computer's name, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] chat(String message) throws LuaException {
        var text = message.replace("\u00a7", "").replace('\n', ' ').trim();
        if (text.isEmpty() || text.length() > MAX_CHAT) throw new LuaException("a chat message needs 1 to " + MAX_CHAT + " characters");
        var access = fullAccess("chat");
        if (access.problem != null) return fail(access.problem);
        var player = Delivery.owner(level().getServer(), access.network);
        if (player == null) return fail("the network's owner is not online");
        if (isTooFast()) return fail("sending too fast");
        player.sendSystemMessage(Component.empty()
            .append(Component.literal("<" + link().self.name() + "> ").withStyle(ChatFormatting.AQUA)).append(text));
        return new Object[]{ true };
    }

    /** net.signal(): WiFi strength from 1 to 100, or nil and why there is none. */
    @LuaFunction(mainThread = true)
    public final Object[] signal() {
        var link = link();
        if (link.problem != null) return fail(link.problem);
        return link.self.signal() > 0 ? new Object[]{ link.self.signal() } : fail("connected by cable");
    }

    /** net.scan(): WiFi networks in range, strongest first, as { name, signal, locked }, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] scan() {
        if (!hasWifi()) return fail("needs a WiFi card");
        var out = new ArrayList<Map<String, Object>>();
        NetworkManager.of(level()).scan(this).stream()
            .sorted((a, b) -> b.signal() - a.signal())
            .forEach(c -> out.add(Map.of("name", c.network().name(), "signal", c.signal(),
                "locked", !c.network().router().allows(owner(), id()))));
        return new Object[]{ out };
    }

    /** net.join(network, [password]): true, or nil and why not. The router remembers this computer afterwards. */
    @LuaFunction(mainThread = true)
    public final Object[] join(String name, Optional<String> password) {
        if (!hasWifi()) return fail("needs a WiFi card");
        NetworkManager.Connection best = null;
        for (var option : NetworkManager.of(level()).scan(this)) {
            if (!option.network().name().equalsIgnoreCase(name.trim())) continue;
            if (best == null || option.signal() > best.signal()) best = option;
        }
        if (best == null) return fail("no WiFi network called " + name + " in range");
        var router = best.network().router();
        if (!router.allows(owner(), id())) {
            if (!router.hasPassword()) return fail("only the owner's devices can join until a password is set");
            if (password.isEmpty()) return fail("needs a password");
            // Counts against the message limit, so nobody can guess passwords quickly.
            var limited = overRateLimit();
            if (limited != null) return fail(limited);
            if (!router.unlock(id(), password.get())) return fail("wrong password");
        }
        preferredNetwork = router.networkId();
        return new Object[]{ true };
    }

    /**
     * net.setPassword(password), or net.setPassword() to clear it: true, or nil and why not. Only works on a computer
     * wired into the network. Changing it disconnects everyone who joined with the old one.
     */
    @LuaFunction(mainThread = true)
    public final Object[] setPassword(Optional<String> password) {
        var link = link();
        if (link.problem != null) return fail(link.problem);
        if (link.self.signal() > 0) return fail("use a computer that is plugged in by cable");
        if (password.isPresent() && password.get().length() < 4) return fail("use at least 4 characters");
        link.network.router().setPassword(password.orElse(null));
        return new Object[]{ true };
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
