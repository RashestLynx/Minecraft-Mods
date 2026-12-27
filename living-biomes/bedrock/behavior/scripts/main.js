import { CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus, Player, system, world } from "@minecraft/server";
import * as Climate from "./climate.js";
import * as Show from "./show.js";
import { sim, state } from "./climate.js";

const WINDS = { north: [0, -1], south: [0, 1], east: [1, 0], west: [-1, 0] };
const SIZES = { off: 0, small: 0.5, normal: 1, big: 2 };

system.beforeEvents.startup.subscribe(({ customCommandRegistry: registry }) => {
  const { Enum, Integer } = CustomCommandParamType;
  /** Each setting is a command of its own, because a Bedrock command can't take a number after one word and text after another. */
  const command = (name, description, action, mandatoryParameters, optionalParameters = []) =>
    registry.registerCommand(
      { name: `lb:${name}`, description, permissionLevel: CommandPermissionLevel.GameDirectors, cheatsRequired: false, mandatoryParameters, optionalParameters },
      (origin, ...values) => {
        const who = origin.sourceEntity ?? origin.initiator, player = who instanceof Player ? who : undefined;
        const say = (words) => (player?.isValid ? player.sendMessage(words) : console.warn(words));
        const [order, value] = action ? [action, values[0]] : values;
        system.run(() => run(order, value, player, say).catch((e) => console.warn(`Living Biomes: ${e} ${e.stack}`)));
        return { status: CustomCommandStatus.Success };
      },
    );
  registry.registerEnum("lb:action", ["start", "wipe", "pause", "resume", "hud", "status"]);
  registry.registerEnum("lb:sure", ["confirm"]);
  registry.registerEnum("lb:direction", Object.keys(WINDS));
  registry.registerEnum("lb:size", Object.keys(SIZES));
  command("biomes", "Living Biomes: delete every biome and let the clouds grow them back", undefined, [{ name: "lb:action", type: Enum }], [{ name: "lb:sure", type: Enum }]);
  command("biomes_speed", "Living Biomes: how fast time runs, 1 to 20", "speed", [{ name: "times", type: Integer }]);
  command("biomes_reach", "Living Biomes: how many blocks inland the rain gets, 32 to 480", "reach", [{ name: "blocks", type: Integer }]);
  command("biomes_wind", "Living Biomes: which way the wind blows", "wind", [{ name: "lb:direction", type: Enum }]);
  command("biomes_numbers", "Living Biomes: size of the floating numbers", "numbers", [{ name: "lb:size", type: Enum }]);
});

function inRange(n, low, high, say) {
  if (n >= low && n <= high) return true;
  say(`Give a whole number from ${low} to ${high}.`);
}

/** The server console lets words through that the chat would refuse. */
function oneOf(word, choices, say) {
  if (Object.hasOwn(choices, word)) return true;
  say(`Choose one of: ${Object.keys(choices).join(", ")}.`);
}

let starting = false;

async function run(action, value, player, say) {
  switch (action) {
    case "start": {
      if (state.started) return say("It has already started. To begin again: /biomes wipe confirm");
      if (value !== "confirm") return say("This strips every biome in the Overworld down to bare stone, for good. Back up the world first, then: /biomes start confirm");
      if (starting) return;
      starting = true;
      say("Looking for the nearest sea...");
      try {
        const sea = await Climate.start(player?.location ?? world.getDefaultSpawnLocation());
        say("Every biome is being deleted. Now watch the clouds." + (sea ? "" : " There's no open sea within 450 blocks, so no rain will reach here. Try nearer a coast."));
      } finally {
        starting = false;
      }
      return;
    }
    case "wipe":
      if (!state.started) return say("It hasn't started yet: /biomes start");
      if (value !== "confirm") return say("This sends all land back to bare stone and day 0. To do it: /biomes wipe confirm");
      Climate.wipe();
      return say("So, naturally, every biome was deleted again.");
    case "speed":
      if (!inRange(value, 1, 20, say)) return;
      state.speed = value;
      say(`Time runs at ${value}x.`);
      break;
    case "reach":
      if (!inRange(value, 32, 480, say)) return;
      sim.reach = value;
      say(`Rain now reaches about ${value} blocks inland.`);
      break;
    case "wind":
      if (!oneOf(value, WINDS, say)) return;
      Climate.setWind(...WINDS[value]);
      say(`The wind now blows ${value}.`);
      break;
    case "pause":
    case "resume":
      state.paused = action === "pause";
      say(state.paused ? "The rain is paused." : "The rain is moving again.");
      break;
    case "numbers":
      if (!oneOf(value, SIZES, say)) return;
      state.numbers = SIZES[value];
      Show.resetNumbers();
      say(`Numbers: ${value}.`);
      break;
    case "hud":
      state.hud = !state.hud;
      say(`The day and wind are ${state.hud ? "shown" : "hidden"}.`);
      break;
    default:
      return say(
        !state.started
          ? "The rain hasn't started yet. Land is bare rock wherever nobody has changed anything. To begin: /biomes start confirm"
          : `Day ${sim.day}, ${sim.clouds.length} clouds, ${sim.patches.size} chunks known, ${Climate.pending()} waiting to be painted, reach ${sim.reach}, speed ${state.speed}${state.paused ? ", paused" : ""}`,
      );
  }
  Climate.remember();
}

world.afterEvents.worldLoad.subscribe(() => {
  Climate.open();
  Show.open();
});
system.beforeEvents.shutdown.subscribe(() => Climate.close());
