package io.github.turtlebrainmc.serverroom.quests;

import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import io.github.turtlebrainmc.serverroom.net.NetApi;
import io.github.turtlebrainmc.serverroom.net.Network;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The {@code quests} commands: read the FTB Quests book from any computer on a network with a quest reader. */
public final class QuestsApi implements ILuaAPI {
    private static final Set<QuestsApi> RUNNING = ConcurrentHashMap.newKeySet();
    private static final boolean HAS_AE2 = ModList.get().isLoaded("ae2");
    private static final int NORMAL_LIMIT = 10;
    private static final int MOST_AT_ONCE = 100;

    private final IComputerSystem computer;

    public QuestsApi(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "quests" };
    }

    @Override
    public void startup() {
        RUNNING.add(this);
    }

    @Override
    public void shutdown() {
        RUNNING.remove(this);
    }

    /** Tells every computer that can read this team's book. */
    static void questDone(TeamData team, Quest quest) {
        for (var api : RUNNING) {
            if (!api.computer.getLevel().getServer().isSameThread()) return;
            var read = api.read();
            if (read.problem == null && read.book.team().getTeamId().equals(team.getTeamId())) {
                api.computer.queueEvent("quest_done", QuestBook.title(quest), quest.getCodeString());
            }
        }
    }

    private record Read(QuestBook book, Network network, String problem) {}

    private Read read() {
        var net = NetApi.sameComputer(computer);
        if (net == null) return new Read(null, null, "still starting");
        var access = net.fullAccess("quests");
        if (access.problem() != null) return new Read(null, null, access.problem());
        var problem = "no quest reader on this network";
        for (var pos : access.network().attachments()) {
            if (!computer.getLevel().isLoaded(pos) || !(computer.getLevel().getBlockState(pos).getBlock() instanceof QuestReaderBlock)) continue;
            problem = QuestReaderBlock.problem(access.network(), pos);
            if (problem == null) return new Read(QuestBook.of(access.network().owner()), access.network(), null);
        }
        return new Read(null, null, problem);
    }

    private static Object[] fail(String reason) {
        return new Object[]{ null, reason };
    }

    private interface Action {
        Object[] run(QuestBook book) throws LuaException;
    }

    private Object[] with(Action action) throws LuaException {
        var read = read();
        return read.problem != null ? fail(read.problem) : action.run(read.book);
    }

    /** quests.status(): always a table. Check .online first; .problem says why when it is false. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> status() {
        var read = read();
        var out = new HashMap<String, Object>();
        out.put("online", read.problem == null);
        if (read.problem != null) {
            out.put("problem", read.problem);
            return out;
        }
        out.put("done", read.book.done());
        out.put("total", read.book.total());
        out.put("progress", read.book.team().getRelativeProgress(read.book.file()));
        return out;
    }

    /** quests.chapters(): every chapter, as { title, id, done, total, open, progress }. */
    @LuaFunction(mainThread = true)
    public final Object[] chapters() throws LuaException {
        return with(book -> new Object[]{ book.file().getAllChapters().stream().map(book::chapter).toList() });
    }

    /** quests.next([limit], [chapter]): quests that can be worked on now with their tasks, and how many there are in all. */
    @LuaFunction(mainThread = true)
    public final Object[] next(Optional<Integer> limit, Optional<String> chapter) throws LuaException {
        var most = limit.orElse(NORMAL_LIMIT);
        if (most < 1 || most > MOST_AT_ONCE) throw new LuaException("limit must be from 1 to " + MOST_AT_ONCE);
        return with(book -> {
            var open = book.next(chapter.map(c -> c.trim().toLowerCase(Locale.ROOT)).orElse(null));
            return new Object[]{ open.stream().limit(most).map(book::withTasks).toList(), open.size() };
        });
    }

    /** quests.find(text): quests with this in their title, without their tasks, and how many there are in all. */
    @LuaFunction(mainThread = true)
    public final Object[] find(String text) throws LuaException {
        return with(book -> {
            var found = book.find(text);
            return new Object[]{ found.stream().limit(MOST_AT_ONCE).map(book::summary).toList(), found.size() };
        });
    }

    /** quests.get(title or id): everything about one quest, or nil and why not. */
    @LuaFunction(mainThread = true)
    public final Object[] get(String quest) throws LuaException {
        return with(book -> {
            var found = book.find(quest);
            if (found.isEmpty()) return fail("no quest called " + quest);
            if (found.size() > 1) return fail(found.size() + " quests match, use an id from quests.find");
            return new Object[]{ book.full(found.getFirst()) };
        });
    }

    /** quests.ready([limit]): open quests whose items are all in AE2 storage, or nil and why nothing can be delivered now. */
    @LuaFunction(mainThread = true)
    public final Object[] ready(Optional<Integer> limit) throws LuaException {
        var most = limit.orElse(NORMAL_LIMIT);
        if (most < 1 || most > MOST_AT_ONCE) throw new LuaException("limit must be from 1 to " + MOST_AT_ONCE);
        var read = read();
        if (read.problem != null) return fail(read.problem);
        if (!HAS_AE2) return fail("AE2 is not installed");
        var ready = new ArrayList<Quest>();
        var problem = QuestDelivery.ready(read.book, read.network, computer.getLevel(), most, ready);
        return problem != null ? fail(problem) : new Object[]{ ready.stream().map(read.book::withTasks).toList() };
    }

    /**
     * quests.deliver(title or id): drops what a quest still needs on the network's owner, all of it or nothing. Returns how
     * many items, or nil and why not.
     */
    @LuaFunction(mainThread = true)
    public final Object[] deliver(String quest) throws LuaException {
        var read = read();
        if (read.problem != null) return fail(read.problem);
        if (!HAS_AE2) return fail("AE2 is not installed");
        var found = read.book.find(quest);
        if (found.isEmpty()) return fail("no quest called " + quest);
        if (found.size() > 1) return fail(found.size() + " quests match, use an id from quests.find");
        var result = QuestDelivery.deliver(read.book, read.network, computer.getLevel(), found.getFirst());
        return result.problem() != null ? fail(result.problem()) : new Object[]{ result.dropped() };
    }

    /** quests.rewards(): finished quests whose rewards the network's owner has not claimed yet. */
    @LuaFunction(mainThread = true)
    public final Object[] rewards() throws LuaException {
        return with(book -> new Object[]{ book.quests().stream()
            .filter(quest -> book.team().isCompleted(quest) && book.team().hasUnclaimedRewards(book.player(), quest))
            .map(book::summary).toList() });
    }
}
