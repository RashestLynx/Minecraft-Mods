package dev.livingseasons.drive;

import dev.livingseasons.block.HeldLightBlock;
import dev.livingseasons.space.Base;
import dev.livingseasons.space.Moon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A car for the moon: two seats, wheels of wire, a battery that the sun fills, light ahead of it, and air for whoever rides in a suit. */
public class Rover extends Car {
	/** What its battery holds. Driving takes two a tick; the sun gives one, a base nearby four. */
	public static final int BATTERY = 24000, SUN = 1, BASE = 4;
	public static final double FASTEST = 0.6;

	private Component from = Component.empty();

	public Rover(EntityType<? extends Rover> type, Level level) {
		super(type, level);
	}

	@Override
	protected int tank() {
		return BATTERY;
	}

	@Override
	protected double fast() {
		return FASTEST;
	}

	@Override
	protected int uses() {
		return 2;
	}

	@Override
	protected boolean works() {
		return true;
	}

	@Override
	protected int seats() {
		return 2;
	}

	/** Whether those who ride in a suit breathe its air. */
	public boolean gives() {
		return percent() > 0;
	}

	/** Once a second: what fills the battery here. */
	public int charges(ServerLevel l) {
		if (Base.lineAt(l, position()) != null || Base.airAt(l, blockPosition().above()) != null) return BASE;
		BlockPos top = BlockPos.containing(getX(), getY() + 1.6, getZ());
		boolean sun = l.canSeeSky(top) && (Moon.on(l) ? Moon.sun(l.getDayTime()) > 0.02 : l.dimension() == Level.OVERWORLD && l.isBrightOutside() && !l.isRaining());
		return sun ? SUN : 0;
	}

	@Override
	protected void serve(ServerLevel l) {
		if (tickCount % 20 == 0) {
			int by = charges(l);
			if (by > 0) fill(left() + by * 20);
			from = by == 0 ? Component.empty() : Vehicles.word(by == BASE ? "at_base" : "in_sun");
		}
		super.serve(l);
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		if (driver() != null && gives() && tickCount % 2 == 0) for (int far : new int[]{3, 9}) HeldLightBlock.shine(l, BlockPos.containing(getX() + ahead.x * far, getY() + 1.2, getZ() + ahead.z * far), far == 3 ? 14 : 11);
	}

	@Override
	protected Component dials(long speed) {
		return Component.empty().append(Vehicles.word("rover_hud", speed, percent())).append(from);
	}

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		if (level().isClientSide()) return InteractionResult.SUCCESS;
		if (p.isSecondaryUseActive()) open(p);
		else if (!p.startRiding(this)) return InteractionResult.PASS;
		else if (driver() == p) say(p, powered() ? "rover" : "flat");
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected Vec3 seat(int n) {
		return new Vec3(n == 0 ? 0.36 : -0.36, 0.66, -0.2);
	}

	@Override
	protected Item getDropItem() {
		return Vehicles.ROVER_ITEM;
	}
}
