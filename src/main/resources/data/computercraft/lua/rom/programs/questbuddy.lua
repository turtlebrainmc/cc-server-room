-- questbuddy: finds quests your AE2 storage can cover, drops the items on you,
-- and has something to say about it. Part of CC: Server Room.
--
-- Add your own lines: put one per line in quips.txt (for finished quests) or
-- drops.txt (for deliveries). %s becomes the quest's name.
-- Other programs on this computer can listen for the "questbuddy_say" event:
-- text, then "drop" or "done", then the quest's name.

local WAIT_FOR_QUEST = 60    -- seconds to let you pick things up and the quest finish
local RETRY_AFTER = 300      -- seconds before offering the same quest again
local CHECK_EVERY = 5

local DROPS = {
  "Heads up! Special delivery for %s.",
  "Catch! That's everything for %s.",
  "Incoming! I'd say duck, but then you'd miss it.",
  "Here you go. My turtles did the hard part. As usual.",
  "Free delivery on %s. Please rate your turtle five stars.",
  "Stand still. Precision drop in progress.",
  "One order of %s, extra cobblestone dust.",
  "I have no hands, so you get to do the picking up part.",
  "Package for the human! Sign here. Just kidding, just stand there.",
  "I crunched the numbers. You need this stuff. Hold out your arms.",
}

local QUIPS = {
  "Way to go! You stood there beautifully.",
  "%s: done! Couldn't have done it without your ability to walk over items.",
  "Teamwork! I did the work, you were on the team.",
  "Look at us go. Mostly me, but look at us!",
  "%s complete. I'll put your name on it too. In small letters.",
  "Quest finished! Your pockets were incredible out there.",
  "Boom. %s. Next!",
  "Nice catch! Ever thought about going pro?",
  "%s is finished. My turtles are doing a tiny victory spin.",
  "Achievement unlocked: gravity did its job.",
  "You make picking things up look easy.",
  "That's another one down. I'd high-five you, but, you know. No hands.",
  "%s? More like %s-done! I'm still working on my jokes.",
  "Outstanding work, human. You may now have a cookie.",
  "Done! And only one of us had to breathe the whole time.",
}

if not quests then printError("This needs FTB Quests and a quest reader.") return end
if not ae then printError("This needs AE2 and an AE2 gateway.") return end

local function withOwn(lines, file)
  if fs.exists(file) then
    for line in io.lines(file) do
      if line:match("%S") then lines[#lines + 1] = line end
    end
  end
  return lines
end

-- Goes through every line in a random order before any repeats.
local function shuffler(lines)
  local left = {}
  return function(title)
    title = title:gsub("[%.!]+$", "")
    if #left == 0 then for i = 1, #lines do left[i] = lines[i] end end
    local line = table.remove(left, math.random(#left))
    return (line:gsub("%%s", function() return title end))
  end
end

local dropLine = shuffler(withOwn(DROPS, "drops.txt"))
local quipLine = shuffler(withOwn(QUIPS, "quips.txt"))

local function say(text, kind, title)
  print(text)
  net.chat(text:sub(1, 256))
  os.queueEvent("questbuddy_say", text, kind, title)
end

local lastProblem
local function note(problem)
  if problem and problem ~= lastProblem then print("Waiting: " .. problem) end
  lastProblem = problem
end

local function deliver()
  local offered = {}
  while true do
    local ready, why = quests.ready(100)
    note(why)
    local pick, problem
    for _, quest in ipairs(ready or {}) do
      if not offered[quest.id] or os.clock() - offered[quest.id] > RETRY_AFTER then
        local dropped
        dropped, problem = quests.deliver(quest.id)
        if dropped then pick, problem = quest, nil break end
      end
    end
    if ready then note(problem) end
    if pick then
      offered[pick.id] = os.clock()
      say(dropLine(pick.title), "drop", pick.title)
      for _, task in ipairs(pick.tasks) do
        if task.consumes and not task.done then
          net.chat("This one won't finish by itself: open the quest book and hand the items in.")
          break
        end
      end
      local timer = os.startTimer(WAIT_FOR_QUEST)
      repeat
        local event, a, b = os.pullEvent()
      until event == "timer" and a == timer or event == "quest_done" and b == pick.id
      os.cancelTimer(timer)
      sleep(2)
    else
      sleep(CHECK_EVERY)
    end
  end
end

local function celebrate()
  while true do
    local _, title = os.pullEvent("quest_done")
    say(quipLine(title), "done", title)
  end
end

print("Quest buddy is on the job. Hold Ctrl+T to stop.")
parallel.waitForAny(deliver, celebrate)
