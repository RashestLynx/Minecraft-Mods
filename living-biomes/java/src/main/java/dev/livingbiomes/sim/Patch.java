package dev.livingbiomes.sim;

/** One chunk of rain bookkeeping: 4x4 cells, each cell 4x4 blocks (the resolution biomes are stored at). */
public final class Patch {
    /** 16 nibbles, 0 (bone dry) to 8 (soaked). */
    public long moisture;
    /** Moisture each cell was last painted at in the world. */
    public long painted;
    /** Bit set = the cell's surface is water. */
    public int water;
    public final short[] height = new short[16];
    /** The last step this chunk's weather was up to date, or -1 if it never has been. */
    public long lastStep = -1;
    /** False while terrain is only guessed from the world generator. */
    public boolean sampled;
    /** True once the original biome has been deleted from the chunk. */
    public boolean stripped;

    public static int get(long nibbles, int i) { return (int) (nibbles >>> (i * 4)) & 15; }

    public static long set(long nibbles, int i, int v) {
        return nibbles & ~(15L << (i * 4)) | (long) v << (i * 4);
    }

    public boolean isWater(int i) { return (water >> i & 1) != 0; }

    public boolean isSea() { return water == 0xFFFF; }

    /** Wetting shows at once; drying shows only after two lost drops, so forests don't flicker. */
    public boolean needsPaint(int i) {
        if (isWater(i)) return false;
        int m = get(moisture, i), p = get(painted, i);
        return m > p || m <= p - 2 || (m == 0 && p != 0);
    }

    public boolean needsPaint() {
        if (moisture == painted) return false;
        for (int i = 0; i < 16; i++) if (needsPaint(i)) return true;
        return false;
    }
}
