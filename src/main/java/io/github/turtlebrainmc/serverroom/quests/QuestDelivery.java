package io.github.turtlebrainmc.serverroom.quests;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import io.github.turtlebrainmc.serverroom.ae2.StorageDelivery;
import io.github.turtlebrainmc.serverroom.net.Delivery;
import io.github.turtlebrainmc.serverroom.net.Network;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** Drops the items a quest needs on the player. Needs AE2 as well as FTB Quests, so check for it first. */
final class QuestDelivery {
    record Result(int dropped, String problem) {}

    private QuestDelivery() {}

    /** The items a quest still needs, not counting what the player already carries. */
    private static List<StorageDelivery.Wanted> wanted(QuestBook book, Quest quest, ServerPlayer player) {
        var out = new ArrayList<StorageDelivery.Wanted>();
        for (var task : quest.getTasksAsList()) {
            if (!(task instanceof ItemTask items) || book.team().isCompleted(task) || !countsWhenPickedUp(items)) continue;
            // Tasks that use the items up keep their progress. The others count what the player holds.
            var left = task.getMaxProgress() - (task.consumesResources() ? book.team().getProgress(task) : 0);
            for (var stack : player.getInventory().items) if (!stack.isEmpty() && QuestBook.accepts(items, stack)) left -= stack.getCount();
            if (left <= 0) continue;
            // For a whole kind of item, anything stored might do.
            var item = QuestBook.acceptsSeveral(items) ? null : QuestBook.item(items);
            var name = item != null ? item.toString() : QuestBook.title(task);
            out.add(new StorageDelivery.Wanted(name, item, stack -> QuestBook.accepts(items, stack), left));
        }
        return out;
    }

    private static boolean countsWhenPickedUp(ItemTask task) {
        return !task.isTaskScreenOnly() && !task.isOnlyFromCrafting();
    }

    private static String problem(Network network, ServerLevel level) {
        var problem = StorageDelivery.problem(network, level);
        return problem != null ? problem
            : Delivery.problem(Delivery.owner(level.getServer(), network), network, StorageDelivery.open(network, level).position());
    }

    /** Fills {@code ready} with the open quests whose items are all in storage. Returns why it can't, or null. */
    static String ready(QuestBook book, Network network, ServerLevel level, int limit, List<Quest> ready) {
        var problem = problem(network, level);
        if (problem != null) return problem;
        var player = Delivery.owner(level.getServer(), network);
        var storage = StorageDelivery.open(network, level);
        for (var quest : book.next(null)) {
            if (ready.size() >= limit) break;
            var wanted = wanted(book, quest, player);
            if (!wanted.isEmpty() && storage.has(wanted)) ready.add(quest);
        }
        return null;
    }

    static Result deliver(QuestBook book, Network network, ServerLevel level, Quest quest) {
        if (book.team().isCompleted(quest)) return new Result(0, "that quest is already done");
        if (!book.isOpen(quest)) return new Result(0, "that quest isn't open yet");
        var problem = problem(network, level);
        if (problem != null) return new Result(0, problem);
        var items = quest.getTasksAsList().stream().filter(task -> task instanceof ItemTask && !book.team().isCompleted(task)).toList();
        if (items.isEmpty()) return new Result(0, "that quest needs no items");
        if (items.stream().noneMatch(task -> countsWhenPickedUp((ItemTask) task))) return new Result(0, "a player has to craft or hand in those items");
        var player = Delivery.owner(level.getServer(), network);
        var wanted = wanted(book, quest, player);
        if (wanted.isEmpty()) return new Result(0, player.getGameProfile().getName() + " already has the items");
        var result = StorageDelivery.open(network, level).dropAll(wanted, player);
        return new Result(result.dropped(), result.problem());
    }
}
