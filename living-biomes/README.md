# Living Biomes

Deletes every biome in the overworld, then lets clouds grow them back with one rule:

> Fill up over the sea, then give one drop to any block drier than you.

A Minecraft mod for Java and Bedrock.

[![Watch the Living Biomes video](https://i.ytimg.com/vi/ZjeweiTVG8Q/maxresdefault.jpg)](https://www.youtube.com/watch?v=ZjeweiTVG8Q)

**[Watch the video on YouTube](https://www.youtube.com/watch?v=ZjeweiTVG8Q)** (1:01, filmed in the Java version) · [Short](https://www.youtube.com/shorts/AoxwZIuxN1M) (0:21)

![Jungle grown back under the rain clouds](docs/jungle.jpg)

## Download

| | For | Direct download |
|---|---|---|
| **Java** | Minecraft Java Edition 1.21.1 with [Fabric](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api) | [living-biomes-1.0.1+mc1.21.1.jar](https://github.com/RashestLynx/Minecraft-Mods/raw/main/living-biomes/download/living-biomes-1.0.1+mc1.21.1.jar) |
| **Bedrock** | Bedrock 1.26.30 (also written 26.30) or newer | [living-biomes-1.1.1-bedrock.mcaddon](https://github.com/RashestLynx/Minecraft-Mods/raw/main/living-biomes/download/living-biomes-1.1.1-bedrock.mcaddon) |

**Java:** put the jar and Fabric API in your `mods` folder. On a server, both the server and every player need it.

**Bedrock:** open the file and Minecraft imports it. Then edit your world, add **Living Biomes** under Behavior Packs, and check
that **Living Biomes Resources** is on under Resource Packs. No experiments needed.

## Starting

The whole overworld has to be dry and dead before the rain can grow it back.

- **Java:** nothing changes until you start it.
- **Bedrock:** the overworld is bare rock as soon as you add the pack, before you start the rain. In a world you already play in,
  that includes land you explored, wherever nobody has changed anything. **Back up the world before you add the pack.**

**Starting is permanent for that world, so back it up first.** Stand near a coast, then:

    /biomes start confirm
    /biomes speed 20      (Bedrock: /biomes_speed 20)

![The land stripped to stone, with the first sand on the coast](docs/bare-stone.jpg)

| Java | Bedrock | What it does |
|---|---|---|
| `/biomes start confirm` | the same | Strip the land to stone and start the rain. The wind is aimed from the nearest sea. |
| `/biomes wipe confirm` | the same | Back to bare stone and day 0 |
| `/biomes speed 1-20` | `/biomes_speed 1-20` | Fast-forward |
| `/biomes wind north/south/east/west` | `/biomes_wind north/south/east/west` | The direction the wind blows towards |
| `/biomes reach 32-480` | `/biomes_reach 32-480` | About how many blocks inland the rain gets on flat land (default 300) |
| `/biomes pause`, `resume`, `status` | the same | |
| **N** key | `/biomes_numbers off/small/normal/big` | The moisture numbers |
| **H** key | `/biomes hud` | The day counter and wind arrow |

The Java keys can be rebound in Controls. On Bedrock you need to be an operator to use the commands.

## How it works

Each 4x4 patch of land holds 0 to 8 drops: 0 stone, 1 desert, 2-3 savanna, 4 plains, 5-6 forest, 7-8 jungle.
Land slowly dries out, so rain only gets so far inland. Clouds can carry less the higher they climb, so mountains
soak one side and leave a desert on the other. Drying slows every summer, so the rain line creeps forward and
falls back over a 360-day year.

The whole overworld is affected. Weather is simulated live around each player, within 512 blocks on Java and about 100
on Bedrock; anywhere further is stripped and grown to the current day as soon as someone gets there. The Nether and End are left alone.

![Land nobody had visited before, reached on day 1,991](docs/new-land.jpg)

Only natural blocks are changed, and anything built shields the ground beneath it. Raw dirt, sand, stone, snow or
leaves used in a build count as natural. The lists are block tags in [`data/living_biomes/tags/block`](java/src/main/resources/data/living_biomes/tags/block), so a data pack can change them.
On Bedrock they are in [`blocks.js`](bedrock/behavior/scripts/blocks.js).

### What is different on Bedrock

- Bedrock doesn't let add-ons change a biome itself, only its blocks. The old biome's name, grass color, weather and animals stay.
- **Land generates as bare rock everywhere**, as soon as the add-on is on the world, even before `/biomes start confirm`.
  Start a new world with it and the whole overworld is stone from the first second, all the way to the horizon.
- In a world you already played in, chunks where something was built or changed stay as they were until you start. Then the nature in
  them is stripped too, out to about 500 blocks around you, nearest first. That takes a few minutes. Land further away follows when
  you get there.
- Snowy land is just warm enough for rain, so snow doesn't cover the rock again. Frozen seas and rivers can still hold ice.
- There are half as many clouds, and the normal Minecraft clouds are hidden while the resource pack is on.
- The trees are Bedrock's own, so a jungle looks a little different.

## Build it yourself

```
cd java
./gradlew build      # needs Java 21, writes the jar to java/build/libs
```

```
python3 tools/package.py                      # writes the Bedrock .mcaddon to download
python3 tools/bare_world.py <server folder>   # after a game update: rebuilds the bare biomes from the game's own files
node --test bedrock/test/rule.test.mjs        # checks the rain rule
```

This is an unofficial fan mod, not made or approved by Mojang or Microsoft.
