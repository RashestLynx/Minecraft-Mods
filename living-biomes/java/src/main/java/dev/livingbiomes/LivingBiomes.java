package dev.livingbiomes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

public class LivingBiomes implements ModInitializer {
    public static final String ID = "living_biomes";

    private static Climate climate;

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    /** The overworld's climate, created on first use. */
    public static Climate climate(MinecraftServer server) {
        if (climate == null) climate = new Climate(server.overworld());
        return climate;
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(SkyPayload.TYPE, SkyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(GroundPayload.TYPE, GroundPayload.CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> BiomesCommand.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(LivingBiomes::climate);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> climate = null);
        ServerTickEvents.END_SERVER_TICK.register(server -> climate(server).tick());
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (level.dimension() == Level.OVERWORLD && climate != null) climate.onChunkLoad(chunk.getPos());
        });
    }
}
