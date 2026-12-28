package dev.livingseasons.lab;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The machines: how many seconds a job takes, how much power, and their shape. */
public enum Kind {
	CHEMISTRY_LAB(5, 0, Shapes.or(Block.box(0, 0, 1, 16, 16, 16), Block.box(0, 16, 3, 16, 24, 16))),
	AIR_SEPARATOR(5, 1, Shapes.or(Block.box(1, 0, 1, 15, 16, 15), Block.box(3, 16, 3, 13, 24, 13))),
	ELECTROLYZER(5, 1, Shapes.or(Block.box(0, 0, 2, 16, 16, 14), Block.box(3, 16, 7, 13, 19, 9))),
	GAS_WELL(10, 1, Shapes.or(Block.box(1, 0, 1, 15, 16, 15), Block.box(2, 16, 2, 14, 24, 14))),
	CENTRIFUGE(15, 1, Shapes.or(Block.box(1, 0, 1, 15, 16, 15), Block.box(3.6, 16, 3.6, 14, 24, 12.4))),
	NUCLEAR_REACTOR(10, 0, Shapes.or(Block.box(0, 0, 0, 16, 16, 16), Block.box(0, 16, 0, 16, 24, 16))),
	PARTICLE_ACCELERATOR(20, 8, Shapes.or(Block.box(0, 0, 3.8, 16, 16, 12), Block.box(0, 16, 4, 16, 19, 12)));

	public final int seconds, power;
	public final VoxelShape shape;

	Kind(int seconds, int power, VoxelShape shape) {
		this.seconds = seconds;
		this.power = power;
		this.shape = shape;
	}

	public String id() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
