# CC: Server Room

Real networking for ComputerCraft. Wire computers and turtles together with routers, switches and Ethernet cable, then talk by name with one line of Lua.

**Early development.** Version 0.1.1 has wired networks only. WiFi and AE2 storage access come next.

Needs Minecraft 1.21.1, NeoForge 21.1 or newer, and CC: Tweaked 1.113.1 or newer. Install it on both the server and every player's game.

## Download

[Download cc-server-room-1.21.1-0.1.1.jar](https://github.com/turtlebrainmc/cc-server-room/raw/main/downloads/cc-server-room-1.21.1-0.1.1.jar) and put it in your `mods` folder. This is an early test version, so back up any world you care about.

## Build a network

1. Place one **router**. Each network needs exactly one.
2. Run **Ethernet cable** to your computers and turtles, or place them right against the router.
3. Add a **switch** when you run out of ports. A router serves 4 computers and each switch adds 8.

The front lights work like real gear. A port flickers green for each computer or turtle plugged in, and empty ports stay dark. The blue light in the bottom corner means the network is up. Each device uses a port on the closest switch or router, or on another one if that is full.

Cables of different colors don't connect to each other. Every color connects to routers, switches and computers. Right-click a router or switch to see who is online. Rename a router in an anvil to name its network.

## Lua commands

A computer's name is its label (`label set chopper`). Without one it is `computer-5` or `turtle-5`. If two share a label, the newer one gets its ID added.

| Command | Returns |
| --- | --- |
| `net.send(name, message)` | `true` |
| `net.broadcast(message)` | how many computers it went to |
| `net.receive([seconds])` | the sender's name and the message |
| `net.devices()` | a list of `{ name, id, turtle, me }` |
| `net.name()` | this computer's name on the network |
| `net.status()` | a table: `online`, `problem`, `name`, `network`, `ports`, `devices` |

When something fails you get `nil` and a plain reason, such as `no free port, add a switch`. Messages can be text, numbers, true/false or tables. Each one also arrives as a `net_message` event with the sender and message.

Like all ComputerCraft events, messages that arrive during `sleep` are lost. Use `parallel` to listen while doing other work.

## Changes

- **0.1.1:** port lights show how many devices are plugged in, plus a blue connected light.
- **0.1.0:** first test version.

## Settings

`world/serverconfig/ccserverroom-server.toml` has ports per router and switch, network size, message size and messages per second.

## Building

`gradle build` makes the mod file in `build/libs`. `gradle runGameTestServer` runs the tests with real ComputerCraft computers. `python3 tools/make_assets.py` redraws the art and rewrites the recipes.

Written with help from Claude. MIT license.
