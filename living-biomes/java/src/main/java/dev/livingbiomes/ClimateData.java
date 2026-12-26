package dev.livingbiomes;

import dev.livingbiomes.sim.Patch;
import dev.livingbiomes.sim.RainSim;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Random;

/** Everything that has to survive a restart. Clouds don't; the sea makes new ones. */
public class ClimateData extends SavedData {
    public static final Factory<ClimateData> FACTORY = new Factory<>(ClimateData::new, ClimateData::load, DataFixTypes.LEVEL);

    public final RainSim sim = new RainSim(new Random());
    /** Nothing in the world is touched until someone starts it. */
    public boolean started;
    public boolean paused;
    public int speed = 1;

    private static ClimateData load(CompoundTag tag, HolderLookup.Provider registries) {
        ClimateData d = new ClimateData();
        d.started = tag.getBoolean("started");
        d.paused = tag.getBoolean("paused");
        d.speed = Math.max(1, tag.getInt("speed"));
        d.sim.steps = tag.getLong("steps");
        d.sim.reach = tag.getInt("reach");
        d.sim.windX = tag.getInt("windX");
        d.sim.windZ = tag.getInt("windZ");
        for (Tag t : tag.getList("patches", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Patch p = new Patch();
            p.moisture = c.getLong("m");
            p.painted = c.getLong("p");
            p.water = c.getInt("w");
            p.lastStep = c.contains("t") ? c.getLong("t") : -1;
            p.stripped = c.getBoolean("s");
            p.sampled = c.getBoolean("k");
            int[] h = c.getIntArray("h");
            for (int i = 0; i < 16 && i < h.length; i++) p.height[i] = (short) h[i];
            d.sim.patches.put(c.getLong("pos"), p);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("started", started);
        tag.putBoolean("paused", paused);
        tag.putInt("speed", speed);
        tag.putLong("steps", sim.steps);
        tag.putInt("reach", sim.reach);
        tag.putInt("windX", sim.windX);
        tag.putInt("windZ", sim.windZ);
        ListTag list = new ListTag();
        sim.patches.long2ObjectEntrySet().fastForEach(e -> {
            Patch p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putLong("pos", e.getLongKey());
            c.putLong("m", p.moisture);
            c.putLong("p", p.painted);
            c.putInt("w", p.water);
            c.putLong("t", p.lastStep);
            c.putBoolean("s", p.stripped);
            c.putBoolean("k", p.sampled);
            int[] h = new int[16];
            for (int i = 0; i < 16; i++) h[i] = p.height[i];
            c.putIntArray("h", h);
            list.add(c);
        });
        tag.put("patches", list);
        return tag;
    }
}
