package dev.livingbiomes.sim;

public final class Cloud {
    public final int id;
    /** Cell coordinates (block / 4). */
    public int x, z;
    /** Drops carried, 0 to 8. */
    public int level;
    /** Ground height under the cloud. */
    public int ground;
    public boolean raining, filling;

    public Cloud(int id, int x, int z, int level, int ground) {
        this.id = id;
        this.x = x;
        this.z = z;
        this.level = level;
        this.ground = ground;
    }
}
