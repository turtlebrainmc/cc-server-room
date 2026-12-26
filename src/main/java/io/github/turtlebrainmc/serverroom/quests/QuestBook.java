package io.github.turtlebrainmc.serverroom.quests;

import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One team's view of the quest book. */
record QuestBook(ServerQuestFile file, TeamData team, UUID player) {
    private static final int MOST_OPTIONS = 20;
    /** Kept because a filter can mean checking every item in the game. Reloading the book makes new tasks. */
    private static final Map<ItemTask, List<String>> OPTIONS = new WeakHashMap<>();

    /** Why there is no book to read, or null when there is one. */
    static String problem(UUID owner) {
        if (owner == null) return "nobody owns this network, place the router by hand";
        return ServerQuestFile.INSTANCE == null || !FTBTeamsAPI.api().isManagerLoaded() ? "the quest book is still loading" : null;
    }

    static QuestBook of(UUID owner) {
        var file = ServerQuestFile.INSTANCE;
        var team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(owner).map(t -> t.getTeamId()).orElse(owner);
        return new QuestBook(file, file.getOrCreateTeamData(team), owner);
    }

    /** Every quest, in book order. */
    List<Quest> quests() {
        var out = new ArrayList<Quest>();
        for (var chapter : file.getAllChapters()) out.addAll(chapter.getQuests());
        return out;
    }

    int total() {
        return quests().size();
    }

    int done() {
        return (int) quests().stream().filter(team::isCompleted).count();
    }

    /**
     * Whether a quest can be worked on now. Many packs let players finish quests in any order, so this goes by each
     * quest's requirements. Otherwise the whole book would count as open.
     */
    boolean isOpen(Quest quest) {
        return !team.isCompleted(quest) && team.areDependenciesComplete(quest) && quest.isVisible(team)
            && !team.isExcludedByOtherQuestline(quest);
    }

    /** Open quests: started ones first, then required ones, then the rest, each in book order. */
    List<Quest> next(String chapter) {
        return quests().stream()
            .filter(quest -> chapter == null || title(quest.getChapter()).toLowerCase(Locale.ROOT).contains(chapter))
            .filter(this::isOpen)
            .sorted(Comparator.comparingInt(quest -> team.getRelativeProgress(quest) > 0 ? 0 : quest.isOptional() ? 2 : 1))
            .toList();
    }

    /** Quests whose code or title matches: an exact match on its own if there is one, else everything that contains it. */
    List<Quest> find(String text) {
        var wanted = text.trim().toLowerCase(Locale.ROOT);
        var partial = new ArrayList<Quest>();
        var exact = new ArrayList<Quest>();
        for (var quest : quests()) {
            if (quest.getCodeString().equalsIgnoreCase(wanted)) return List.of(quest);
            var title = title(quest).toLowerCase(Locale.ROOT);
            if (title.equals(wanted)) exact.add(quest);
            else if (title.contains(wanted)) partial.add(quest);
        }
        return exact.isEmpty() ? partial : exact;
    }

    static String title(QuestObjectBase object) {
        return QuestText.plain(object.getTitle());
    }

    Map<String, Object> summary(Quest quest) {
        var out = new HashMap<String, Object>();
        out.put("id", quest.getCodeString());
        out.put("title", title(quest));
        out.put("chapter", title(quest.getChapter()));
        out.put("done", team.isCompleted(quest));
        out.put("open", isOpen(quest));
        out.put("optional", quest.isOptional());
        out.put("progress", team.getRelativeProgress(quest));
        out.put("reward", team.hasUnclaimedRewards(player, quest));
        return out;
    }

    /** The summary plus what to do. */
    Map<String, Object> withTasks(Quest quest) {
        var out = summary(quest);
        out.put("tasks", quest.getTasksAsList().stream().map(this::task).toList());
        return out;
    }

    /** Everything about one quest. */
    Map<String, Object> full(Quest quest) {
        var out = withTasks(quest);
        var subtitle = QuestText.plain(quest.getRawSubtitle());
        if (!subtitle.isEmpty()) out.put("subtitle", subtitle);
        out.put("description", QuestText.description(quest.getRawDescription(), quest.holderLookup()));
        out.put("needs", quest.streamDependencies().filter(other -> !team.isCompleted(other)).map(QuestBook::title).toList());
        out.put("rewards", quest.getRewards().stream().map(QuestBook::title).toList());
        return out;
    }

    private Map<String, Object> task(Task task) {
        var out = new HashMap<String, Object>();
        var type = task.getType().getTypeId();
        out.put("type", type.getNamespace().equals("ftbquests") ? type.getPath() : type.toString());
        out.put("title", title(task));
        out.put("done", team.isCompleted(task));
        out.put("progress", team.getProgress(task));
        out.put("count", task.getMaxProgress());
        if (task instanceof ItemTask items) {
            var options = OPTIONS.computeIfAbsent(items, QuestBook::options);
            if (!options.isEmpty()) out.put("item", options.getFirst());
            if (options.size() > 1) out.put("options", options);
            out.put("consumes", task.consumesResources());
        }
        return out;
    }

    /** The items a task accepts. Can be several, such as any kind of log. */
    private static List<String> options(ItemTask task) {
        var options = new LinkedHashSet<String>();
        for (var stack : task.getValidDisplayItems()) {
            if (!stack.isEmpty()) options.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            if (options.size() >= MOST_OPTIONS) break;
        }
        return List.copyOf(options);
    }

    Map<String, Object> chapter(Chapter chapter) {
        var quests = chapter.getQuests();
        return Map.of("id", chapter.getCodeString(), "title", title(chapter), "progress", team.getRelativeProgress(chapter),
            "done", quests.stream().filter(team::isCompleted).count(), "total", quests.size(),
            "open", quests.stream().filter(this::isOpen).count());
    }
}
