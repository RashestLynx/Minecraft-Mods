package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.item.Gps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;

/** Places are kept, and the way to them is shown. */
public class GpsTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static void tell(ServerPlayer p, int what, int which, String name, int x, int z) {
		Gps.told(p, new Gps.Told(what, which, name, x, z));
	}

	@GameTest
	public void placesAreKept(GameTestHelper h) {
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		dev.livingseasons.space.Moon.satellites(h.getLevel().getServer(), 4);
		tell(p, Gps.Told.PIN, 0, "  Home ", 0, 0);
		tell(p, Gps.Told.ADD, 0, "", 5000, -70);
		check(h, Gps.pins(p).all().size() == 2 && Gps.pins(p).all().get(0).name().equals("Home") && Gps.pins(p).all().get(0).x() == p.getBlockX() && Gps.pins(p).all().get(1).z() == -70, "two places: " + Gps.pins(p));
		tell(p, Gps.Told.RENAME, 1, "Mine", 0, 0);
		tell(p, Gps.Told.GO, 1, "", 0, 0);
		check(h, Gps.pins(p).target().name().equals("Mine") && Gps.guide(p).getString().contains("Mine"), "it guides: " + Gps.guide(p).getString());
		tell(p, Gps.Told.DELETE, 0, "", 0, 0);
		check(h, Gps.pins(p).target().name().equals("Mine"), "still to the same place after one before it is gone");
		tell(p, Gps.Told.FLY, 0, "", 0, 0);
		tell(p, Gps.Told.GO, 7, "", 0, 0);
		check(h, Gps.pins(p).to() == 0, "what is not there cannot be chosen");
		tell(p, Gps.Told.STOP, 0, "", 0, 0);
		check(h, Gps.pins(p).target() == null && Gps.guide(p).getString().isEmpty(), "no longer guided");
		tell(p, Gps.Told.ADD, 0, "Near", p.getBlockX() + 3, p.getBlockZ());
		tell(p, Gps.Told.GO, 1, "", 0, 0);
		Gps.tick(p);
		check(h, Gps.pins(p).target() == null, "whoever is there is no longer guided");
		for (int i = 0; i < 60; i++) tell(p, Gps.Told.PIN, 0, "P" + i, 0, 0);
		check(h, Gps.pins(p).all().size() == Gps.MOST, "fifty are the most");
		p.discard();
		h.succeed();
	}

	@GameTest
	public void theArrowsPointThere(GameTestHelper h) {
		String s = Gps.arrow(0, 0) + Gps.arrow(Gps.way(-5, 0), 0) + Gps.arrow(Gps.way(5, 0), 0) + Gps.arrow(180, 0) + Gps.arrow(-170, 170);
		check(h, s.equals("↑→←↓↑"), "arrows: " + s);
		check(h, h.getLevel().recipeAccess().getRecipes().stream().anyMatch(r -> r.id().identifier().getPath().equals("gps")), "it is craftable");
		h.succeed();
	}

	@GameTest
	public void theHelicopterLandsThere(GameTestHelper h) {
		Aircraft a = Aircraft.HELICOPTER.create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos o = h.absolutePos(BlockPos.ZERO);
		a.snapTo(o.getX(), 150, o.getZ(), 0, 0);
		BlockPos to = o.offset(40, 0, 30);
		int i = 0;
		for (; i < 1500 && !(a.onGround() && i > 100); i++) {
			a.setDeltaMovement(a.guided(to));
			a.go();
		}
		double far = Math.hypot(a.getX() - to.getX() - 0.5, a.getZ() - to.getZ() - 0.5);
		check(h, a.onGround() && far < 3, "it is there: " + far + " at " + a.position() + " after " + i);
		h.succeed();
	}
}
