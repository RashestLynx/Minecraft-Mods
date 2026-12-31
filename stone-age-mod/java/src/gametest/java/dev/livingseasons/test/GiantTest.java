package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import dev.livingseasons.item.Cozy;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** The giants of the seasons, their trophies, and rest in a cozy room. */
public class GiantTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static Giant put(GameTestHelper h, Giant.Kind kind, EntitySpawnReason why) {
		Giant g = Beasts.GIANTS.get(kind).create(h.getLevel(), why);
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		g.snapTo(at.getX() + 0.5, at.getY() + 40, at.getZ() + 0.5, 0, 0);
		g.setNoGravity(true);
		g.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(at), why, null);
		g.setPersistenceRequired();
		h.getLevel().addFreshEntity(g);
		return g;
	}

	private static ServerPlayer person(GameTestHelper h) {
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		return p;
	}

	@GameTest
	public void theyAreGiants(GameTestHelper h) {
		for (Giant.Kind k : Giant.Kind.values()) {
			Giant g = put(h, k, EntitySpawnReason.COMMAND);
			check(h, g.getMaxHealth() >= 140 && g.getHealth() == g.getMaxHealth() && g.getScale() >= 1.6F && g.getBbHeight() > 2.4F, k + " is big and tough: " + g.getMaxHealth() + " " + g.getBbHeight());
			g.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(h.makeMockPlayer(GameType.SURVIVAL)), 5000);
			var trophy = Giants.TROPHIES.get(k).asItem();
			check(h, h.getLevel().getEntitiesOfClass(ItemEntity.class, g.getBoundingBox().inflate(4)).stream().anyMatch(e -> e.getItem().is(trophy)), k + " leaves its trophy");
		}
		h.succeed();
	}

	@GameTest
	public void aFallenOneStaysAway(GameTestHelper h) {
		Giant.Kind now = Giants.now(), other = Giant.Kind.values()[(now.ordinal() + 1) % 4];
		check(h, Giants.may(h.getLevel(), now) && !Giants.may(h.getLevel(), other), "only the one of the season comes");
		Giant egg = put(h, now, EntitySpawnReason.SPAWN_ITEM_USE);
		egg.kill(h.getLevel());
		check(h, Giants.may(h.getLevel(), now), "one out of an egg does not count");
		put(h, now, EntitySpawnReason.NATURAL).kill(h.getLevel());
		check(h, Giants.fallen(h.getLevel(), now) && !Giants.may(h.getLevel(), now), "none after it has fallen");
		check(h, !Giants.fallen(h.getLevel(), other), "the next season has its own");
		h.succeed();
	}

	@GameTest
	public void theBigBlow(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
		for (Giant.Kind k : Giant.Kind.values()) {
			LivingEntity near = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 2, 3));
			near.setOnGround(true);
			Giant g = put(h, k, EntitySpawnReason.COMMAND);
			g.strike(h.getLevel(), near.position());
			check(h, near.getHealth() < near.getMaxHealth(), k + " hits everybody around");
			if (k == Giant.Kind.EMBER_SABERTOOTH) check(h, near.isOnFire(), "and sets them alight");
			if (k == Giant.Kind.FROST_MAMMOTH) check(h, near.hasEffect(MobEffects.SLOWNESS), "and freezes them");
			near.discard();
			LivingEntity far = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 2, 3));
			far.setOnGround(true);
			g.strike(h.getLevel(), far.position().add(k.reach + 1, 0, 0));
			check(h, far.getHealth() == far.getMaxHealth(), k + " misses those who got away");
			if (k.season() >= 2) {
				far.setOnGround(false);
				g.strike(h.getLevel(), far.position());
				check(h, far.getHealth() == far.getMaxHealth(), k + " misses those who jump");
			}
			far.discard();
			g.discard();
		}
		h.succeed();
	}

	@GameTest
	public void onePowerAtATime(GameTestHelper h) {
		ServerPlayer p = person(h);
		Giants.touch(p, Giant.Kind.ELDER_BEAR);
		check(h, p.hasEffect(MobEffects.STRENGTH), "the bear makes strong");
		Giants.touch(p, Giant.Kind.FROST_MAMMOTH);
		check(h, !p.hasEffect(MobEffects.STRENGTH) && p.hasEffect(Giants.WARMTH), "the mammoth takes its place");
		p.removeAllEffects();
		Giants.keep(p);
		check(h, p.hasEffect(Giants.WARMTH), "it stays on");
		Giants.touch(p, Giant.Kind.FROST_MAMMOTH);
		Giants.keep(p);
		check(h, !p.hasEffect(Giants.WARMTH) && !p.hasAttached(Giants.POWER), "a second touch switches it off");
		p.discard();
		h.succeed();
	}

	@GameTest(maxTicks = 2000)
	public void furnitureMakesCozy(GameTestHelper h) {
		String[] names = {"living_furniture:oak_chair=seat", "living_furniture:red_couch=seat", "living_furniture:oak_table=table", "living_furniture:lamp=light", "living_furniture:oak_dresser=storage", "minecraft:red_bed=bed", "minecraft:white_carpet=rug",
			"minecraft:potted_poppy=plant", "living_seasons:elder_bear_trophy=trophy", "minecraft:chest=storage", "minecraft:crafting_table=null", "minecraft:sea_lantern=null", "minecraft:stone=null", "living_furniture:toilet=null"};
		for (String n : names) {
			String[] s = n.split("=");
			check(h, BuiltInRegistries.BLOCK.containsKey(Identifier.parse(s[0])) && s[1].equals("" + Cozy.kind(BuiltInRegistries.BLOCK.getValue(Identifier.parse(s[0])))), n);
		}
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 6, z, Blocks.STONE);
		h.setBlock(3, 2, 5, Blocks.CAMPFIRE);
		h.setBlock(5, 2, 5, Blocks.WHITE_CARPET);
		h.setBlock(1, 2, 1, BuiltInRegistries.BLOCK.getValue(Identifier.parse("living_furniture:oak_chair")));
		ServerPlayer p = person(h);
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		// The light under the new roof takes a moment, on a slow computer a long one.
		h.startSequence().thenIdle(20).thenWaitUntil(() -> check(h, !h.getLevel().canSeeSky(at) && !h.getLevel().canSeeSky(at.above()), "it is dark under the roof")).thenExecute(() -> {
			for (int i = 0; i < 12; i++) Cozy.tick(h.getLevel(), p);
			check(h, !p.hasEffect(Cozy.COZY), "two kinds are not enough");
			h.setBlock(5, 2, 1, Giants.TROPHIES.get(Giant.Kind.ELDER_BEAR));
			for (int i = 0; i < 12; i++) Cozy.tick(h.getLevel(), p);
			check(h, p.hasEffect(Cozy.COZY) && p.getEffect(Cozy.COZY).getDuration() >= 7000, "three are: " + Cozy.around(h.getLevel(), at));
			p.removeAllEffects();
			h.setBlock(3, 2, 5, Blocks.AIR);
			for (int i = 0; i < 12; i++) Cozy.tick(h.getLevel(), p);
			check(h, !p.hasEffect(Cozy.COZY), "nothing without a fire");
			p.discard();
			h.succeed();
		});
	}
}
