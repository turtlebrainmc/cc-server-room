package io.github.turtlebrainmc.serverroom.test;

import io.github.turtlebrainmc.serverroom.ServerRoom;
import io.github.turtlebrainmc.serverroom.quests.QuestsModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Reads every quest in a real modpack's book, given with -PquestBook, and logs a sample and how long it took. */
@GameTestHolder("ccserverroom")
@PrefixGameTestTemplate(false)
public class PackBookTests {
    @GameTest(template = "empty", timeoutTicks = 6000)
    public static void readsWholePackBook(GameTestHelper h) {
        NetworkTests.ownedRouter(h, new BlockPos(1, 1, 1), UUID.randomUUID(), "Tester");
        h.setBlock(new BlockPos(2, 1, 1), QuestsModule.READER.get());
        var a = NetworkTests.computer(h, new BlockPos(0, 1, 1), "pc", """
            sleep(1)
            local function timed(name, f, ...) local t = os.epoch("utc") local r = table.pack(f(...)) out(name, (os.epoch("utc") - t) .. " ms") return table.unpack(r, 1, r.n) end
            local s = timed("status", quests.status) out(s.online, s.done, s.total)
            local ch = timed("chapters", quests.chapters) out(#ch, ch[1].title, ch[2].title)
            for i = 1, 3 do timed("next 10", quests.next) timed("chapters", quests.chapters) end
            for i = 1, 3 do timed("next 100", quests.next, 100) end
            local list, all = timed("next", quests.next, 100) out(#list, all)
            for i = 1, 8 do local q = list[i] local t = q.tasks[1] out(q.title, q.chapter, t and t.type, t and t.title, t and t.item) end
            local seen, bad, codes = 0, 0, 0
            for _, c in ipairs(ch) do
              for _, q in ipairs(quests.next(100, c.title)) do
                local f, why = quests.get(q.id)
                seen = seen + 1
                if not f then bad = bad + 1 out("BAD", q.title, why)
                else for _, text in ipairs({ f.title, f.description }) do
                  if text:find("&[0-9a-flmno]") or text:find("{image") or text:find("{@") or text:find("\\\\n") then codes = codes + 1 if codes < 6 then out("LEFTOVER", (text:gsub("\\n", "/")):sub(1, 150)) end end
                end end
              end
            end
            out("read", seen, "bad", bad, "leftover", codes)
            local q = quests.get("Welcome to All The Mods 10!") out(q and q.description:gsub("\\n", "/"):sub(1, 200))
            """);
        h.succeedWhen(() -> {
            var got = NetworkTests.output(h, a);
            h.assertTrue(got.contains("END"), "not finished");
            got.forEach(line -> ServerRoom.LOG.info("book: {}", line));
            h.assertTrue(got.stream().noneMatch(l -> l.startsWith("BAD") || l.startsWith("ERROR")), "could not read a quest");
        });
    }
}
