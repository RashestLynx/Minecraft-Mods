package dev.livingbiomes;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

final class BiomesCommand {
    private static final String[] WINDS = {"east", "west", "south", "north"};
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var wind = literal("wind");
        for (int i = 0; i < WINDS.length; i++) {
            String name = WINDS[i];
            int[] d = DIRECTIONS[i];
            wind.then(literal(name).executes(c -> run(c, "The wind now blows " + name + ".", k -> {
                k.data.sim.windX = d[0];
                k.data.sim.windZ = d[1];
            })));
        }
        dispatcher.register(literal("biomes").requires(s -> s.hasPermission(2))
            .then(literal("start")
                .executes(c -> run(c, "This strips every biome in the overworld down to bare stone, for good. "
                    + "Back up the world first, then run /biomes start confirm", k -> {}))
                .then(literal("confirm").executes(c -> {
                    Climate k = LivingBiomes.climate(c.getSource().getServer());
                    if (k.data.started) return run(c, "It has already started. To begin again: /biomes wipe confirm", x -> {});
                    var at = c.getSource().getPosition();
                    boolean sea = k.aimWind((int) at.x, (int) at.z);
                    return run(c, "Every biome is being deleted. Now watch the clouds." + (sea ? ""
                        : " There's no open sea within 500 blocks, so no rain will reach here. Try nearer a coast."), Climate::start);
                })))
            .then(literal("wipe")
                .executes(c -> run(c, "This sends all land back to bare stone and day 0. Run /biomes wipe confirm", k -> {}))
                .then(literal("confirm").executes(c -> run(c, "So, naturally, every biome was deleted again.", Climate::wipe))))
            .then(literal("pause").executes(c -> run(c, "The rain is paused.", k -> k.data.paused = true)))
            .then(literal("resume").executes(c -> run(c, "The rain is moving again.", k -> k.data.paused = false)))
            .then(literal("speed").then(argument("times", IntegerArgumentType.integer(1, 20)).executes(c -> {
                int n = IntegerArgumentType.getInteger(c, "times");
                return run(c, "Time runs at " + n + "x.", k -> k.data.speed = n);
            })))
            .then(literal("reach").then(argument("blocks", IntegerArgumentType.integer(32, 480)).executes(c -> {
                int n = IntegerArgumentType.getInteger(c, "blocks");
                return run(c, "Rain now reaches about " + n + " blocks inland.", k -> k.data.sim.reach = n);
            })))
            .then(wind)
            .then(literal("status").executes(c -> {
                Climate k = LivingBiomes.climate(c.getSource().getServer());
                var sim = k.data.sim;
                return run(c, !k.data.started ? "Not started. Nothing in this world has been changed."
                    : "Day " + sim.day() + ", " + sim.clouds.size() + " clouds, " + sim.patches.size() + " chunks known, "
                    + k.pending() + " waiting to be painted, reach " + sim.reach + ", speed " + k.data.speed + (k.data.paused ? ", paused" : ""), x -> {});
            })));
    }

    private static int run(CommandContext<CommandSourceStack> c, String message, Consumer<Climate> action) {
        Climate climate = LivingBiomes.climate(c.getSource().getServer());
        action.accept(climate);
        climate.data.setDirty();
        c.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }
}
