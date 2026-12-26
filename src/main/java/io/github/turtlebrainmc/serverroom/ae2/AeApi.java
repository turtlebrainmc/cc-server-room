package io.github.turtlebrainmc.serverroom.ae2;

import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import io.github.turtlebrainmc.serverroom.ServerRoom;
import io.github.turtlebrainmc.serverroom.net.Delivery;
import io.github.turtlebrainmc.serverroom.net.NetApi;
import io.github.turtlebrainmc.serverroom.net.Network;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** The {@code ae} commands: AE2 storage and crafting for any computer on a network with a gateway. */
public final class AeApi implements ILuaAPI {
    private static final int MAX_MOVE = 4096;
    private static final int MAX_CRAFT = 1_000_000;
    private static final int CRAFT_TIMEOUT_TICKS = 20 * 60;

    private final IComputerSystem computer;
    private final AtomicInteger nextRequest = new AtomicInteger();
    private final ConcurrentLinkedQueue<CraftRequest> crafts = new ConcurrentLinkedQueue<>();

    public AeApi(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "ae" };
    }

    private record Storage(GatewayBlockEntity gateway, NetApi net, String problem) {}

    /** The first working gateway on this computer's network, or why there is none. */
    private Storage storage() {
        var net = NetApi.sameComputer(computer);
        if (net == null) return new Storage(null, null, "still starting");
        var access = net.fullAccess("storage");
        if (access.problem() != null) return new Storage(null, net, access.problem());
        var found = findGateway(computer.getLevel(), access.network());
        return new Storage(found.gateway, net, found.problem);
    }

    record Found(GatewayBlockEntity gateway, String problem) {}

    /** The first working gateway on a network, or why there is none. */
    static Found findGateway(ServerLevel level, Network network) {
        var problem = "no AE2 gateway on this network";
        for (var pos : network.attachments()) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof GatewayBlockEntity gateway)) continue;
            problem = network.serves(pos) ? gateway.problem() : "the AE2 gateway has no free port, add a switch";
            if (problem == null) return new Found(gateway, null);
        }
        return new Found(null, problem);
    }

    private static Object[] fail(String reason) {
        return new Object[]{ null, reason };
    }

    private static ResourceLocation parse(String name) throws LuaException {
        var id = ResourceLocation.tryParse(name.trim().toLowerCase(Locale.ROOT));
        if (id == null) throw new LuaException("bad item name \"" + name + "\", use one like minecraft:coal");
        return id;
    }

    private static int amount(Optional<Integer> count, int normal, int max) throws LuaException {
        var value = count.orElse(normal);
        if (value < 1 || value > max) throw new LuaException("count must be from 1 to " + max);
        return value;
    }

    private static boolean isKnown(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.FLUID.containsKey(id);
    }

    /** ae.status(): always a table. Check .online first; .problem says why when it is false. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> status() {
        var storage = storage();
        var out = new HashMap<String, Object>();
        out.put("online", storage.problem == null);
        if (storage.problem != null) {
            out.put("problem", storage.problem);
            return out;
        }
        var grid = storage.gateway.grid();
        out.put("types", storage.gateway.typesStored());
        out.put("power", grid.getEnergyService().getStoredPower());
        out.put("maxPower", grid.getEnergyService().getMaxStoredPower());
        out.put("powerUse", grid.getEnergyService().getAvgPowerUsage());
        var cpus = grid.getCraftingService().getCpus();
        out.put("cpus", cpus.size());
        out.put("freeCpus", cpus.stream().filter(cpu -> !cpu.isBusy()).count());
        return out;
    }

    /** ae.count(item): how many are stored, or nil and why not. Fluids count in millibuckets. */
    @LuaFunction(mainThread = true)
    public final Object[] count(String item) throws LuaException {
        var id = parse(item);
        var storage = storage();
        if (storage.problem != null) return fail(storage.problem);
        long items = 0, others = 0;
        for (var entry : storage.gateway.grid().getStorageService().getCachedInventory()) {
            if (!entry.getKey().getId().equals(id)) continue;
            if (entry.getKey() instanceof AEItemKey) items += entry.getLongValue();
            else others += entry.getLongValue();
        }
        var total = items > 0 ? items : others;
        return total == 0 && !isKnown(id) ? fail("nothing is called " + id) : new Object[]{ total };
    }

    /** ae.list([search]): what is stored or craftable, most first, as { name, label, count, type, craftable }. */
    @LuaFunction(mainThread = true)
    public final Object[] list(Optional<String> search) {
        var storage = storage();
        if (storage.problem != null) return fail(storage.problem);
        var grid = storage.gateway.grid();
        var craftable = grid.getCraftingService().getCraftables(key -> true);
        var counts = new HashMap<AEKey, Long>();
        for (var key : craftable) counts.put(key, 0L);
        for (var entry : grid.getStorageService().getCachedInventory()) counts.put(entry.getKey(), entry.getLongValue());

        var wanted = search.map(s -> s.trim().toLowerCase(Locale.ROOT)).orElse("");
        List<Map<String, Object>> out = new ArrayList<>();
        counts.entrySet().stream()
            .sorted(Map.Entry.<AEKey, Long>comparingByValue(Comparator.reverseOrder()).thenComparing(e -> e.getKey().getId().toString()))
            .forEach(entry -> {
                var key = entry.getKey();
                var name = key.getId().toString();
                var label = key.getDisplayName().getString();
                if (!name.contains(wanted) && !label.toLowerCase(Locale.ROOT).contains(wanted)) return;
                out.add(Map.of("name", name, "label", label, "count", entry.getValue(),
                    "type", typeName(key), "craftable", craftable.contains(key)));
            });
        return new Object[]{ out };
    }

    private static String typeName(AEKey key) {
        return key instanceof AEItemKey ? "item" : key instanceof appeng.api.stacks.AEFluidKey ? "fluid" : key.getType().getId().toString();
    }

    /**
     * ae.export(item, [count], [side]): how many moved out of storage, and a reason when it was fewer than asked. They go
     * to a turtle touching the gateway when it is the one asking, else to a chest beside the gateway.
     */
    @LuaFunction(value = "export", mainThread = true)
    public final Object[] exportItems(String item, Optional<Integer> count, Optional<String> side) throws LuaException {
        var id = parse(item);
        var amount = amount(count, 1, MAX_MOVE);
        return move(side, (gateway, inventory) -> BuiltInRegistries.ITEM.containsKey(id)
            ? ItemMover.export(gateway, inventory, id, amount) : new ItemMover.Result(0, "no item is called " + id));
    }

    /** ae.import([item], [count], [side]): the other way. Without an item, takes everything it can. */
    @LuaFunction(value = "import", mainThread = true)
    public final Object[] importItems(Optional<String> item, Optional<Integer> count, Optional<String> side) throws LuaException {
        var id = item.isPresent() ? parse(item.get()) : null;
        var amount = amount(count, MAX_MOVE, MAX_MOVE);
        return move(side, (gateway, inventory) -> ItemMover.importItems(gateway, inventory, id, amount));
    }

    private interface Move {
        ItemMover.Result run(GatewayBlockEntity gateway, net.neoforged.neoforge.items.IItemHandler inventory);
    }

    private Object[] move(Optional<String> side, Move move) throws LuaException {
        Direction direction = null;
        if (side.isPresent()) {
            direction = Direction.byName(side.get().trim().toLowerCase(Locale.ROOT));
            if (direction == null) throw new LuaException("bad side, use up, down, north, south, east or west");
        }
        var storage = storage();
        if (storage.problem != null) return fail(storage.problem);
        if (storage.net.isTooFast()) return fail("too many requests, slow down");
        var inventory = ItemMover.findInventory(storage.gateway, computer.getPosition(), direction);
        if (inventory == null) return fail("put a chest beside the AE2 gateway");
        // AE2 only recounts once per tick, and a program can count again before the next one.
        var service = storage.gateway.grid().getStorageService();
        service.invalidateCache();
        var result = move.run(storage.gateway, inventory);
        service.invalidateCache();
        if (result.moved() == 0) return fail(result.problem());
        return result.problem() == null ? new Object[]{ result.moved() } : new Object[]{ result.moved(), result.problem() };
    }

    /**
     * ae.drop(item, [count]): how many were dropped on the network's owner, and a reason when it was fewer than asked. They
     * have to be in WiFi range or near the gateway, with room in their pack.
     */
    @LuaFunction(value = "drop", mainThread = true)
    public final Object[] dropItems(String item, Optional<Integer> count) throws LuaException {
        var id = parse(item);
        var amount = amount(count, 1, MAX_MOVE);
        var storage = storage();
        if (storage.problem != null) return fail(storage.problem);
        if (storage.net.isTooFast()) return fail("too many requests, slow down");
        var network = storage.net.fullAccess("storage").network();
        var player = Delivery.owner(computer.getLevel().getServer(), network);
        var problem = Delivery.problem(player, network, storage.gateway.getBlockPos());
        if (problem != null) return fail(problem);

        var service = storage.gateway.grid().getStorageService();
        service.invalidateCache();
        var stacks = new ArrayList<ItemStack>();
        var pack = new Delivery.Pack(player);
        var moved = 0;
        String shortfall = null;
        for (var entry : List.copyOf(service.getCachedInventory().keySet())) {
            if (!(entry instanceof AEItemKey key) || !key.getId().equals(id)) continue;
            while (moved < amount && shortfall == null) {
                var want = Math.min(amount - moved, key.getMaxStackSize());
                var fits = want - pack.add(key.toStack(want));
                if (fits < want) shortfall = "your pack is full";
                var taken = ItemMover.take(storage.gateway, key, fits);
                if (taken.isEmpty()) break;
                stacks.add(taken);
                moved += taken.getCount();
                if (taken.getCount() < fits) break;
            }
        }
        service.invalidateCache();
        Delivery.drop(player, stacks);
        if (moved == 0) return fail(shortfall != null ? shortfall : "none in storage");
        return moved == amount ? new Object[]{ moved } : new Object[]{ moved, shortfall != null ? shortfall : "ran out" };
    }

    /** ae.crafting(item): how many are on order. It goes back to 0 when they are all done. */
    @LuaFunction(mainThread = true)
    public final Object[] crafting(String item) throws LuaException {
        var id = parse(item);
        var storage = storage();
        if (storage.problem != null) return fail(storage.problem);
        var service = storage.gateway.grid().getCraftingService();
        long waiting = 0, ordered = 0;
        for (var key : service.getCraftables(key -> key.getId().equals(id))) waiting += service.getRequestedAmount(key);
        // AE2 counts nothing as waiting until a job's first step begins, so look at the running jobs too.
        for (var cpu : service.getCpus()) {
            var job = cpu.getJobStatus();
            if (job != null && job.crafting() != null && job.crafting().what().getId().equals(id)) ordered += job.crafting().amount();
        }
        return new Object[]{ Math.max(waiting, ordered) };
    }

    /** ae.craft(item, [count]): true once AE2 starts the job, or nil and why not, such as what is missing. */
    @LuaFunction
    public final MethodResult craft(String item, Optional<Integer> count) throws LuaException {
        var request = new CraftRequest(nextRequest.incrementAndGet(), parse(item), amount(count, 1, MAX_CRAFT));
        crafts.add(request);
        return waitForCraft(request.id);
    }

    private MethodResult waitForCraft(int request) {
        return MethodResult.pullEvent(null, event -> {
            if ("ae_craft_result".equals(event[0]) && event.length >= 3 && event[1] instanceof Number n && n.intValue() == request) {
                return event.length > 3 ? MethodResult.of(null, event[3]) : MethodResult.of(true);
            }
            return waitForCraft(request);
        });
    }

    /** Planning a craft can take a while, so AE2 does it in the background and this checks on it every tick. */
    @Override
    public void update() {
        crafts.removeIf(request -> {
            String problem;
            try {
                if (!request.step()) return false;
                problem = request.problem;
            } catch (RuntimeException e) {
                ServerRoom.LOG.error("Could not craft {}", request.item, e);
                problem = "AE2 could not plan that";
            }
            if (problem == null) computer.queueEvent("ae_craft_result", request.id, true);
            else computer.queueEvent("ae_craft_result", request.id, false, problem);
            return true;
        });
    }

    @Override
    public void shutdown() {
        for (var request : crafts) request.cancel();
        crafts.clear();
    }

    private final class CraftRequest {
        private final int id;
        private final ResourceLocation item;
        private final int count;
        private Future<ICraftingPlan> plan;
        private int ticks;
        private String problem;

        CraftRequest(int id, ResourceLocation item, int count) {
            this.id = id;
            this.item = item;
            this.count = count;
        }

        void cancel() {
            if (plan != null) plan.cancel(true);
        }

        private boolean stop(String reason) {
            problem = reason;
            cancel();
            return true;
        }

        /** Does the next bit of work. True when finished, with {@link #problem} set if it failed. */
        boolean step() {
            var storage = storage();
            if (storage.problem != null) return stop(storage.problem);
            var service = storage.gateway.grid().getCraftingService();
            if (plan == null) {
                if (storage.net.isTooFast()) return stop("too many requests, slow down");
                var options = service.getCraftables(key -> key.getId().equals(item));
                if (options.isEmpty()) return stop("no pattern for " + item);
                plan = service.beginCraftingCalculation(computer.getLevel(), storage.gateway, options.iterator().next(), count,
                    CalculationStrategy.REPORT_MISSING_ITEMS);
                return false;
            }
            if (!plan.isDone()) return ++ticks > CRAFT_TIMEOUT_TICKS && stop("planning took too long");

            ICraftingPlan ready;
            try {
                ready = plan.get();
            } catch (InterruptedException | ExecutionException e) {
                throw new IllegalStateException(e);
            }
            if (!ready.missingItems().isEmpty()) return stop("missing " + describe(ready));
            var result = service.submitJob(ready, null, null, false, storage.gateway.source());
            if (result.successful()) return true;
            return stop(switch (result.errorCode()) {
                case NO_CPU_FOUND -> "AE2 has no crafting CPU";
                case NO_SUITABLE_CPU_FOUND, CPU_BUSY -> "every crafting CPU is busy or too small";
                case CPU_OFFLINE -> "the crafting CPU is offline";
                case CPU_TOO_SMALL -> "the crafting CPU is too small";
                case MISSING_INGREDIENT, INCOMPLETE_PLAN -> "missing ingredients";
            });
        }

        private static String describe(ICraftingPlan plan) {
            var parts = new ArrayList<String>();
            for (var entry : plan.missingItems()) {
                if (parts.size() == 5) {
                    parts.add("more");
                    break;
                }
                parts.add(entry.getLongValue() + " " + entry.getKey().getId());
            }
            return String.join(", ", parts);
        }
    }
}
