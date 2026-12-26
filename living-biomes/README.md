# Living Biomes

Deletes every biome in the overworld, then lets clouds grow them back with one rule:

> Fill up over the sea, then give one drop to any block drier than you.

A Minecraft mod for Java Edition. A Bedrock version isn't out yet.

![Jungle grown back under the rain clouds](docs/jungle.jpg)

## Download

| | For | Direct download |
|---|---|---|
| **Java** | Minecraft Java Edition 1.21.1 with [Fabric](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api) | [living-biomes-1.0.0+mc1.21.1.jar](https://github.com/RashestLynx/Minecraft-Mods/raw/main/living-biomes/download/living-biomes-1.0.0+mc1.21.1.jar) |

Put the jar and Fabric API in your `mods` folder. On a server, both the server and every player need it.

## Starting

Nothing changes until you ask. **Starting is permanent for that world, so back it up first.** Stand near a coast, then:

    /biomes start confirm
    /biomes speed 20

![The land stripped to stone, with the first sand on the coast](docs/bare-stone.jpg)

| Command | What it does |
|---|---|
| `/biomes start confirm` | Strip the land to stone and start the rain. The wind is aimed from the nearest sea. |
| `/biomes wipe confirm` | Back to bare stone and day 0 |
| `/biomes speed 1-20` | Fast-forward |
| `/biomes wind north/south/east/west` | The direction the wind blows towards |
| `/biomes reach 32-480` | About how many blocks inland the rain gets on flat land (default 300) |
| `/biomes pause`, `resume`, `status` | |

**N** toggles the moisture numbers, **H** the day counter and wind arrow. Both can be rebound in Controls.

## How it works

Each 4x4 patch of land holds 0 to 8 drops: 0 stone, 1 desert, 2-3 savanna, 4 plains, 5-6 forest, 7-8 jungle.
Land slowly dries out, so rain only gets so far inland. Clouds can carry less the higher they climb, so mountains
soak one side and leave a desert on the other. Drying slows every summer, so the rain line creeps forward and
falls back over a 360-day year.

The whole overworld is affected. Weather is simulated live within 512 blocks of each player; anywhere further is
stripped and grown to the current day as soon as someone gets there. The Nether and End are left alone.

![Land nobody had visited before, reached on day 1,991](docs/new-land.jpg)

Only natural blocks are changed, and anything built shields the ground beneath it. Raw dirt, sand, stone, snow or
leaves used in a build count as natural. The lists are block tags in [`data/living_biomes/tags/block`](java/src/main/resources/data/living_biomes/tags/block), so a data pack can change them.

## Build it yourself

```
cd java
./gradlew build      # needs Java 21, writes the jar to java/build/libs
```

This is an unofficial fan mod, not made or approved by Mojang or Microsoft.
