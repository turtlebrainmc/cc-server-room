# CC: Server Room

Real networking for ComputerCraft. Connect computers and turtles with routers, switches, Ethernet cable and WiFi, then talk by name with one line of Lua.

**Early development.** Version 0.6.0 has wired networks, WiFi, AE2 storage access, power over Ethernet, a quest book reader and quest deliveries.

Needs Minecraft 1.21.1, NeoForge 21.1 or newer, and CC: Tweaked 1.113.1 or newer. Applied Energistics 2 and FTB Quests are optional. They add the AE2 gateway and the quest reader. Install it on both the server and every player's game.

## Download

[Download cc-server-room-1.21.1-0.6.0.jar](https://github.com/turtlebrainmc/cc-server-room/raw/main/downloads/cc-server-room-1.21.1-0.6.0.jar) and put it in your `mods` folder. This is an early test version, so back up any world you care about.

## Build a network

1. Place one **router**. Each network needs exactly one.
2. Run **Ethernet cable** to your computers and turtles, or place them right against the router.
3. Add a **switch** when you run out of ports. A router serves 4 computers and each switch adds 8.

The front lights work like real gear. A port flickers green for each computer or turtle plugged in, and empty ports stay dark. The blue light in the bottom corner means the network is up. Each device uses a port on the closest switch or router, or on another one if that is full.

Cables of different colors don't connect to each other. Every color connects to routers, switches and computers. Right-click a router or switch to see who is online. Rename a router in an anvil to name its network.

## Add WiFi

1. Hang an **access point** on a wall, ceiling or floor and connect it to your network by cable. The cable can come from any side, or through the wall behind it. It uses one port and reaches 64 blocks.
2. Craft a **WiFi card** onto a turtle or pocket computer.
3. Your own turtles and pocket computers join by themselves. A turtle that drives out of range goes offline and rejoins when it comes back.

**Letting other players in:** nobody else can join until you set a password. On a computer that is plugged in by cable, run `net.setPassword("your password")`. They run `net.join("your network", "your password")` once on each device. Changing the password disconnects everyone who used the old one.

## Connect AE2 storage

1. Place an **AE2 gateway** touching your Ethernet cable, switch or router. It uses one port.
2. Connect an ME cable to any side of it. It uses one ME channel and a little power.
3. Put a **chest** beside the gateway. Items you export land there.

Its crystal lights up when both sides are connected. Right-click it to see what's wrong if it stays dark. A turtle that touches the gateway can export straight into its own inventory.

Computers on a cable and the owner's own turtles and pocket computers can use storage. Guests who joined WiFi with a password can only send messages.

## Power machines with PoE

1. Swap a switch for a **PoE switch**, or add one anywhere on the network. It does everything a switch does.
2. Feed it power (FE) from any mod's generator or cable, into any side. The amber light means it has some stored.
3. Click a **smart plug** onto a machine and run Ethernet cable to the plug.

The plug passes power to the machine behind it. Its ring is green when it works, amber when something is wrong and grey when it's off. Right-click it to switch it on or off.

**On anything that takes no power, a plug is a redstone lever** you can flip from Lua. Put it anywhere a lever would go: on a lamp, a door, a piston, or a wall with redstone behind it. This works on an ordinary switch too, with no power needed. Plugs start out on, so think before putting one on TNT.

- Each port sends up to 256 FE per tick, so big machines still need proper power cables.
- A plug takes a port on a PoE switch when there is one. Ordinary switches and routers send no power, only redstone control.
- Turtles plugged into a PoE switch recharge by themselves, for 200 FE per block of movement.
- Many machines hold power of their own, so one may keep running for a while after its plug turns off. `plug.signal` can help if the machine responds to redstone.
- A plug names itself after its machine. Rename it from Lua or in an anvil.

## Read the quest book

1. Place a **quest reader** touching your Ethernet cable, switch or router. It uses one port.
2. That's all. It reads the FTB Quests book of whoever placed the router, and their team.

Computers can see what's next, what each quest needs and what's finished. Quests still complete the normal way, so for most item quests you have to pick the items up. Quest buddy can bring them to you.

## Get quest items dropped on you

With a quest reader and an AE2 gateway on the same network, run this on any computer in it:

```
questbuddy
```

It looks for quests your storage already has all the items for, drops the items on your head, and says something in chat when the quest finishes. Then it moves on to the next one.

- It delivers to whoever placed the router. You have to be in WiFi range, or within 16 blocks of the gateway, with room in your pack.
- Items come out of your AE2 storage. Nothing is made from thin air, and you keep the items afterwards.
- A well-stocked system can finish a lot of quests in a row. Hold Ctrl+T to stop it.
- Quests that take the items from you still need you to hand them in from the quest book. Tasks that only count items you craft are skipped.
- Add your own jokes to `quips.txt` (quest finished) and `drops.txt` (delivery), one per line. `%s` becomes the quest's name.
- To start it with the computer, put `shell.run("questbuddy")` in `startup.lua`.

Other programs on the same computer can listen for its `questbuddy_say` event: the text, then `drop` or `done`, then the quest's name.

## Lua commands

A computer's name is its label (`label set chopper`). Without one it is `computer-5` or `turtle-5`. If two share a label, the newer one gets its ID added.

| Command | Returns |
| --- | --- |
| `net.send(name, message)` | `true` |
| `net.broadcast(message)` | how many computers it went to |
| `net.receive([seconds])` | the sender's name and the message |
| `net.devices()` | a list of `{ name, id, turtle, wifi, me }` |
| `net.name()` | this computer's name on the network |
| `net.status()` | a table: `online`, `problem`, `name`, `wifi`, `signal`, `network`, `ports`, `portsUsed`, `devices` |
| `net.signal()` | WiFi strength from 1 to 100 |
| `net.scan()` | networks in range as `{ name, signal, locked }`, strongest first |
| `net.join(network, [password])` | `true` |
| `net.chat(message)` | `true`; shows up to 256 characters in the network owner's chat. Not for WiFi guests |
| `net.setPassword([password])` | `true`; leave the password out to clear it |

With an AE2 gateway on the network, every computer on it also gets these:

| Command | Returns |
| --- | --- |
| `ae.count(item)` | how many are stored; fluids count in millibuckets |
| `ae.list([search])` | a list of `{ name, label, count, type, craftable }`, most first |
| `ae.export(item, [count], [side])` | how many moved out of storage, and a reason if fewer than asked |
| `ae.import([item], [count], [side])` | how many moved into storage; with no item it takes everything |
| `ae.drop(item, [count])` | how many it dropped on the network's owner, who must be nearby |
| `ae.craft(item, [count])` | `true` once AE2 starts the job |
| `ae.crafting(item)` | how many are on order, 0 when done |
| `ae.status()` | a table: `online`, `problem`, `types`, `power`, `maxPower`, `powerUse`, `cpus`, `freeCpus` |

Item names look like `minecraft:coal`, or just `coal` for Minecraft's own items. A side is `up`, `down`, `north`, `south`, `east` or `west` of the gateway. Crafting needs a pattern and a crafting CPU, as usual in AE2.

A turtle parked beside the gateway can refuel itself:

```lua
if turtle.getFuelLevel() < 100 then
  local got, why = ae.export("coal", 16)
  if got then turtle.refuel() else print("No coal: " .. why) end
end
```

Smart plugs add these. WiFi guests can't use them:

| Command | Returns |
| --- | --- |
| `plug.list()` | a list of `{ name, machine, mode, on, ok, problem, power, stored, capacity, signal }` |
| `plug.get(name)` | the same table for one plug |
| `plug.on(name)`, `plug.off(name)` | `true` |
| `plug.power(name)` | FE per tick over the last second |
| `plug.signal(name, strength)` | `true`; the redstone signal while on: `true`, `false` or 0 to 15. Leave the strength out to go back to normal |
| `plug.rename(name, newName)` | `true` |

A quest reader adds these. WiFi guests can't use them:

| Command | Returns |
| --- | --- |
| `quests.next([limit], [chapter])` | quests to work on now with their tasks, and how many there are in all |
| `quests.get(title or id)` | everything about one quest: tasks, description, what it still needs, rewards |
| `quests.find(text)` | quests with this in the title, and how many there are in all |
| `quests.ready([limit])` | open quests that storage has every item for. Needs an AE2 gateway |
| `quests.deliver(title or id)` | drops the items a quest still needs on the network's owner. Needs an AE2 gateway |
| `quests.chapters()` | a list of `{ title, id, done, total, open, progress }` |
| `quests.rewards()` | finished quests with rewards waiting |
| `quests.status()` | a table: `online`, `problem`, `done`, `total`, `progress` |

Each quest has `title`, `id`, `chapter`, `done`, `open`, `optional`, `progress` and `reward`. Each task has `type`, `title`, `done`, `progress` and `count`, and item tasks add `item` and `consumes`. A task that takes a whole kind of item, like any log, has `any` in place of `item`, and `quests.get` adds examples of what counts as `item` and `options`. When a quest is finished, every computer on the network gets a `quest_done` event with its title and id.

This lists what is missing for the next quests, using AE2 storage:

```lua
for _, quest in ipairs(quests.next(5)) do
  print(quest.title)
  for _, task in ipairs(quest.tasks) do
    if task.item and not task.done then
      local have = ae.count(task.item) or 0
      print("  " .. task.item .. ": " .. have .. " of " .. task.count)
    end
  end
end
```

This runs a smelter only while there is iron to smelt:

```lua
while true do
  if (ae.count("raw_iron") or 0) > 0 then plug.on("energized smelter") else plug.off("energized smelter") end
  sleep(5)
end
```

When something fails you get `nil` and a plain reason, such as `no free port, add a switch`. Messages can be text, numbers, true/false or tables. Each one also arrives as a `net_message` event with the sender and message.

Like all ComputerCraft events, messages that arrive during `sleep` are lost. Use `parallel` to listen while doing other work.

## Changes

- **0.6.0:** Quest deliveries: the `questbuddy` program, `quests.ready`, `quests.deliver`, `ae.drop` and `net.chat`. Fixed quests that take any of several items, which could stop the quest commands with an error on a server.
- **0.5.0:** Quest reader and the `quests` commands. Smart plugs work as redstone levers on anything that takes no power, even without PoE.
- **0.4.0:** PoE switch, smart plug and the `plug` commands. Turtles recharge on a PoE switch. Fixed `ae.count` giving an old number right after moving items.
- **0.3.0:** AE2 gateway and the `ae` commands. Turtles fall back to WiFi when a switch they touch is full.
- **0.2.0:** WiFi: access point, WiFi card, passwords. Fixed a moment of "still connecting" after a turtle moves.
- **0.1.1:** port lights show how many devices are plugged in, plus a blue connected light.
- **0.1.0:** first test version.

## Settings

`world/serverconfig/ccserverroom-server.toml` has PoE power per port, the cost of turtle fuel, WiFi range, an option for walls to block WiFi, ports per router and switch, network size, message size and messages per second.

## Building

`gradle build` makes the mod file in `build/libs`. `gradle runGameTestServer` runs the tests with real ComputerCraft computers and a real ME network. Add `-PnoAe2` or `-PnoQuests` to test without those mods. `-PquestBook=/path/to/config/ftbquests/quests` reads a real modpack's book, and `-PquestBookMod=/path/to/a.jar,/path/to/b.jar` adds mods it needs. Use `-PmekanismJar=/path/to/Mekanism.jar` to run a real Mekanism smelter from a plug. `python3 tools/make_assets.py` redraws the art and rewrites the recipes.

Written with help from Claude. MIT license.
