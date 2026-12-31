package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.age.Ages;
import dev.livingseasons.age.Locks;
import dev.livingseasons.arms.ThrownBomb;
import dev.livingseasons.feral.Feral;
import dev.livingseasons.feral.Ferals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Every age has its own enemies, and they fight cleverer every time. */
public class FoeTest {
	private static void check(GameTestHelper h, boolean ok, String what) {
		if (!ok) {
			System.out.println("[claim FAIL] " + what);
			h.fail(Component.literal(what));
		}
		System.out.println("[claim ok]   " + what);
	}

	private static BlockPos field(ServerLevel l, int x) {
		BlockPos o = new BlockPos(x, 180, 9000);
		for (int cx = -3; cx <= 3; cx++) for (int cz = -3; cz <= 3; cz++) l.setChunkForced((x >> 4) + cx, (9000 >> 4) + cz, true);
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-42, -1, -42), o.offset(42, -1, 42))) l.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		return o;
	}

	private static ServerPlayer player(ServerLevel l, BlockPos at, int age) {
		ServerPlayer p = GearTest.player(l, at, 0, 0);
		EveryAge.none(p);
		Ages.reach(p, "axe");
		Ages.reach(p, "fire");
		for (int i = 0; i <= age; i++) Ages.reach(p, Locks.AGES.get(i));
		Ages.tell(p);
		return p;
	}

	private static Feral foe(ServerLevel l, Feral.Kind k, BlockPos at, LivingEntity after) {
		Feral f = Ferals.FOLK.get(k).create(l, EntitySpawnReason.EVENT);
		f.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		f.finalizeSpawn(l, l.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
		l.addFreshEntity(f);
		if (after != null) f.setTarget(after);
		return f;
	}

	private static void clear(ServerLevel l, BlockPos o, ServerPlayer p) {
		for (Feral f : l.getEntitiesOfClass(Feral.class, new AABB(o).inflate(80))) f.discard();
		for (AbstractHorse f : l.getEntitiesOfClass(AbstractHorse.class, new AABB(o).inflate(80))) f.discard();
		p.connection.disconnect(Component.literal("done"));
	}

	@GameTest
	public void everyAgeHasItsOwn(GameTestHelper h) {
		for (int age = 0; age < Locks.AGES.size(); age++) for (Feral.Role r : Feral.Role.values()) {
			Feral.Kind k = Feral.Kind.of(age, r);
			check(h, Ferals.FOLK.containsKey(k) && k.weapon() != net.minecraft.world.item.Items.AIR && Locks.age(k.weapon()) <= age, k.name + " carries what belongs to its age: " + k.weapon());
		}
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void campsAndArmiesFollowTheAge(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos o = field(l, 40000);
		ServerPlayer p = player(l, o.offset(-38, 0, 0), 0);
		p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
		h.runAfterDelay(30, () -> {
			check(h, Ferals.age(p) == 0, "in the Stone Age come ferals");
			Ferals.build(l, o.offset(20, 0, 0));
			List<Feral> first = l.getEntitiesOfClass(Feral.class, new AABB(o).inflate(60));
			check(h, first.size() >= 6 && first.stream().allMatch(f -> f.kind.age == 0), "a camp of ferals");
			Ages.reach(p, "axe");
			Ages.reach(p, "fire");
			for (String a : new String[]{"bronze", "iron"}) Ages.reach(p, a);
			Ages.tell(p);
			check(h, Ferals.age(p) == 2, "now it is the Iron Age");
			// They only change while nobody sees it.
			for (int y = 0; y < 5; y++) for (int z = -42; z <= 42; z++) l.setBlock(o.offset(-20, y, z), Blocks.STONE.defaultBlockState(), 2);
		});
		h.runAfterDelay(80, () -> {
			List<Feral> now = l.getEntitiesOfClass(Feral.class, new AABB(o).inflate(60));
			check(h, now.size() >= 6 && now.stream().allMatch(f -> f.kind.age == 2) && now.stream().filter(f -> f.kind == Feral.Kind.BLACK_KNIGHT).count() == 1, "knights have taken the place of the ferals: " + now.size());
			List<Feral> came = Ferals.arrive(l, o, 6, 2);
			check(h, came.size() == 6 && came.stream().filter(f -> f.getVehicle() instanceof AbstractHorse).count() == 4, "an army comes, most of it on horseback: " + came.size());
			clear(l, o, p);
			h.succeed();
		});
	}

	@GameTest(maxTicks = 520)
	public void shieldsAndHorses(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos o = field(l, 41000);
		ServerPlayer p = player(l, o, 2);
		Feral raider = foe(l, Feral.Kind.BRONZE_RAIDER, o.offset(6, 0, 0), p);
		List<Feral> army = Ferals.arrive(l, o, 3, 2);
		// Those with a name do not slip away by day.
		army.forEach(f -> {
			f.setTarget(p);
			f.setCustomName(Component.literal("rider"));
		});
		boolean[] seen = new boolean[3];
		Map<Feral, Set<Integer>> sides = new HashMap<>();
		h.onEachTick(() -> {
			p.setHealth(p.getMaxHealth());
			if (!raider.isAlive()) return;
			if (raider.isBlocking() && raider.getTicksUsingItem() > 8 && !seen[0]) {
				float was = raider.getHealth();
				raider.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
				raider.setYHeadRot(raider.getYRot());
				raider.invulnerableTime = 0;
				raider.hurtServer(l, l.damageSources().playerAttack(p), 8);
				seen[0] = raider.getHealth() == was;
			}
			if (raider.swinging) seen[1] = true;
			for (Feral f : army) if (f.isPassenger() && f.distanceTo(p) < 22) sides.computeIfAbsent(f, k -> new HashSet<>()).add((int) Math.floor((Math.atan2(f.getZ() - p.getZ(), f.getX() - p.getX()) + Math.PI) / (Math.PI / 2)));
			if (!l.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(o).inflate(30)).isEmpty()) seen[2] = true;
		});
		h.runAfterDelay(500, () -> {
			check(h, seen[0], "a shield that is up stops a blow");
			check(h, seen[1], "and between they strike");
			check(h, seen[2], "the horsemen shoot arrows");
			check(h, sides.values().stream().anyMatch(s -> s.size() >= 3), "and ride around whoever they are after: " + sides.values());
			clear(l, o, p);
			h.succeed();
		});
	}

	@GameTest(maxTicks = 420)
	public void gunfights(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos o = field(l, 42000);
		ServerPlayer p = player(l, o, 5);
		for (int[] w : new int[][]{{14, 6}, {14, -6}, {8, 12}}) for (int y = 0; y < 3; y++) for (int d = -2; d <= 2; d++) l.setBlock(o.offset(w[0], y, w[1] + d), Blocks.STONE.defaultBlockState(), 2);
		List<Feral> band = new ArrayList<>();
		for (int i = 0; i < 4; i++) band.add(foe(l, i == 3 ? Feral.Kind.TRENCH_SOLDIER : Feral.Kind.MERCENARY, o.offset(16, 0, i * 3 - 4), p));
		int[] hits = new int[3];
		float[] last = {p.getHealth()};
		h.onEachTick(() -> {
			if (p.getHealth() < last[0]) hits[0]++;
			p.setHealth(p.getMaxHealth());
			last[0] = p.getHealth();
			if (!l.getEntitiesOfClass(ThrownBomb.class, new AABB(o).inflate(30)).isEmpty()) hits[1]++;
			// It looks towards them, so whoever is at the other side has gone around.
			p.setYRot(-90);
			p.setYHeadRot(-90);
			for (Feral f : band) if (f.isAlive() && f.getX() < p.getX() - 3) hits[2]++;
			for (Feral f : band) f.setTarget(p);
		});
		h.runAfterDelay(400, () -> {
			check(h, hits[0] > 3, "they hit: " + hits[0]);
			check(h, hits[1] > 0, "they throw grenades");
			check(h, hits[2] > 0, "some come from behind: " + hits[2]);
			check(h, band.stream().filter(Feral::isAlive).count() >= 2, "and do not blow up their own people");
			clear(l, o, p);
			h.succeed();
		});
	}
}
