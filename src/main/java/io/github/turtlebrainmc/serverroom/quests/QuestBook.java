package io.github.turtlebrainmc.serverroom.quests;

import dev.ftb.mods.ftbquests.integration.item_filtering.ItemMatchingSystem;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One team's view of the quest book. */
record QuestBook(ServerQuestFile file, TeamData team, UUID player) {
    private static final int MOST_EXAMPLES = 20;
    // Reloading the book makes new tasks, so these empty themselves.
    private static final Map<ItemTask, List<String>> EXAMPLES = new WeakHashMap<>();
    private static final Map<ItemTask, Map<Item, Boolean>> ACCEPTS = new WeakHashMap<>();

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
        return withTasks(quest, false);
    }

    private Map<String, Object> withTasks(Quest quest, boolean examples) {
        var out = summary(quest);
        out.put("tasks", quest.getTasksAsList().stream().map(task -> task(task, examples)).toList());
        return out;
    }

    /** Everything about one quest. */
    Map<String, Object> full(Quest quest) {
        var out = withTasks(quest, true);
        var subtitle = QuestText.plain(quest.getRawSubtitle());
        if (!subtitle.isEmpty()) out.put("subtitle", subtitle);
        out.put("description", QuestText.description(quest.getRawDescription(), quest.holderLookup()));
        out.put("needs", quest.streamDependencies().filter(other -> !team.isCompleted(other)).map(QuestBook::title).toList());
        out.put("rewards", quest.getRewards().stream().map(QuestBook::title).toList());
        return out;
    }

    /** @param examples whether to work out what a task for a whole kind of item accepts */
    private Map<String, Object> task(Task task, boolean examples) {
        var out = new HashMap<String, Object>();
        var type = task.getType().getTypeId();
        out.put("type", type.getNamespace().equals("ftbquests") ? type.getPath() : type.toString());
        out.put("title", title(task));
        out.put("done", team.isCompleted(task));
        out.put("progress", team.getProgress(task));
        out.put("count", task.getMaxProgress());
        if (task instanceof ItemTask items) {
            if (!acceptsSeveral(items)) out.put("item", item(items).toString());
            else out.put("any", true);
            if (examples && acceptsSeveral(items) && !examples(items).isEmpty()) {
                out.put("item", examples(items).getFirst());
                out.put("options", examples(items));
            }
            out.put("consumes", task.consumesResources());
        }
        return out;
    }

    /** Whether a task accepts a whole kind of item, such as any log, rather than one item. */
    static boolean acceptsSeveral(ItemTask task) {
        return ItemMatchingSystem.INSTANCE.isItemFilter(task.getItemStack());
    }

    static ResourceLocation item(ItemTask task) {
        return BuiltInRegistries.ITEM.getKey(task.getItemStack().getItem());
    }

    /** Examples of what a task accepts. This can mean checking every item in the game, so only do it for one quest at a time. */
    private static List<String> examples(ItemTask task) {
        return EXAMPLES.computeIfAbsent(task, items -> {
            var found = new LinkedHashSet<String>();
            // FTB's own list, getValidDisplayItems, needs the creative menu, which a dedicated server doesn't have.
            for (var item : BuiltInRegistries.ITEM) {
                if (item != Items.AIR && accepts(items, item.getDefaultInstance())) found.add(BuiltInRegistries.ITEM.getKey(item).toString());
                if (found.size() >= MOST_EXAMPLES) break;
            }
            return List.copyOf(found);
        });
    }

    /** Whether a task accepts a stack. Remembers the answer for ordinary items, which get asked about over and over. */
    static boolean accepts(ItemTask task, ItemStack stack) {
        if (!stack.getComponentsPatch().isEmpty()) return task.test(stack);
        return ACCEPTS.computeIfAbsent(task, t -> new IdentityHashMap<>()).computeIfAbsent(stack.getItem(), item -> task.test(stack));
    }

    Map<String, Object> chapter(Chapter chapter) {
        var quests = chapter.getQuests();
        return Map.of("id", chapter.getCodeString(), "title", title(chapter), "progress", team.getRelativeProgress(chapter),
            "done", quests.stream().filter(team::isCompleted).count(), "total", quests.size(),
            "open", quests.stream().filter(this::isOpen).count());
    }
}
