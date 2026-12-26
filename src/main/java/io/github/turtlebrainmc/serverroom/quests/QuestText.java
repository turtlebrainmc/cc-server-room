package io.github.turtlebrainmc.serverroom.quests;

import com.google.gson.JsonParseException;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Pattern;

/** Turns quest book text, with its colors, pictures and clickable parts, into plain text. */
final class QuestText {
    private static final Pattern COLORS = Pattern.compile("(?<!\\\\)[&\u00a7]([0-9a-fk-or]|#[0-9a-fA-F]{6})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PICTURES = Pattern.compile("\\{(image:|@)[^}]*}");

    private QuestText() {}

    static String plain(Component text) {
        return plain(text.getString());
    }

    static String plain(String text) {
        return PICTURES.matcher(COLORS.matcher(text).replaceAll("")).replaceAll("").replace("\\&", "&").replace("\\n", "\n").trim();
    }

    /** A description as one text. Blank lines stay as gaps between paragraphs. */
    static String description(List<String> lines, HolderLookup.Provider registries) {
        var out = new StringBuilder();
        for (var line : lines) out.append(line(line, registries)).append('\n');
        return out.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    private static String line(String line, HolderLookup.Provider registries) {
        var trimmed = line.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]") || trimmed.startsWith("{\"") && trimmed.endsWith("}")) {
            try {
                var rich = Component.Serializer.fromJson(trimmed, registries);
                if (rich != null) return plain(rich);
            } catch (JsonParseException e) {
                // Only looked like rich text.
            }
        }
        return plain(line);
    }
}
