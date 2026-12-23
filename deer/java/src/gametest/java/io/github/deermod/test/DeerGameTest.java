package io.github.deermod.test;

import io.github.deermod.Deer;
import io.github.deermod.DeerMod;
import io.github.deermod.Reindeer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.Vec3;

public class DeerGameTest {
	private static final BlockPos CENTER = new BlockPos(4, 1, 4);

	private static void check(final GameTestHelper helper, final boolean ok, final String message) {
		if (!ok) {
			throw helper.assertionException(message);
		}
	}

	private static int count(final GameTestHelper helper, final Item item) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(3)).stream()
			.filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
	}

	private static void use(final Player player, final net.minecraft.world.entity.Entity target, final Item item) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, item.getDefaultMaxStackSize()));
		player.interactOn(target, InteractionHand.MAIN_HAND, Vec3.ZERO);
	}

	private static Reindeer tamed(final GameTestHelper helper, final Player player) {
		Reindeer reindeer = helper.spawnWithNoFreeWill(DeerMod.REINDEER, CENTER);
		for (int i = 0; i < 200 && !reindeer.isTame(); i++) {
			use(player, reindeer, Items.GOLDEN_CARROT);
		}

		check(helper, reindeer.isTame(), "golden carrots should tame a reindeer");
		return reindeer;
	}

	@GameTest
	public void deerDropsVenison(final GameTestHelper helper) {
		helper.kill(helper.spawnWithNoFreeWill(DeerMod.DEER, CENTER));
		helper.succeedWhen(() -> {
			int n = count(helper, DeerMod.VENISON);
			check(helper, n >= 1 && n <= 3, "expected 1-3 raw venison, got " + n);
		});
	}

	@GameTest
	public void burningDeerDropsCookedVenison(final GameTestHelper helper) {
		Deer deer = helper.spawnWithNoFreeWill(DeerMod.DEER, CENTER);
		deer.igniteForSeconds(10);
		helper.runAfterDelay(2, () -> helper.kill(deer));
		helper.succeedWhen(() -> check(helper, count(helper, DeerMod.COOKED_VENISON) >= 1, "expected cooked venison"));
	}

	@GameTest(maxTicks = 260)
	public void furnaceCooksVenison(final GameTestHelper helper) {
		helper.setBlock(CENTER, Blocks.FURNACE);
		AbstractFurnaceBlockEntity furnace = helper.getBlockEntity(CENTER, AbstractFurnaceBlockEntity.class);
		furnace.setItem(0, new ItemStack(DeerMod.VENISON));
		furnace.setItem(1, new ItemStack(Items.COAL));
		helper.succeedWhen(() -> check(helper, furnace.getItem(2).is(DeerMod.COOKED_VENISON), "furnace should make cooked venison"));
	}

	@GameTest
	public void deerNoticesWalkersButNotSneakers(final GameTestHelper helper) {
		Deer deer = helper.spawnWithNoFreeWill(DeerMod.DEER, CENTER);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(deer.position().add(8, 0, 0));
		check(helper, deer.isSpookedBy(player), "a walking player should spook deer");
		player.setShiftKeyDown(true);
		check(helper, !deer.isSpookedBy(player), "a sneaking player 8 blocks away should not");
		player.setPos(deer.position().add(3, 0, 0));
		check(helper, deer.isSpookedBy(player), "a sneaking player 3 blocks away should");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
		check(helper, !deer.isSpookedBy(player), "a player with an apple should not");
		helper.succeed();
	}

	@GameTest
	public void wildReindeerRejectsSaddle(final GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Reindeer reindeer = helper.spawnWithNoFreeWill(DeerMod.REINDEER, CENTER);
		use(player, reindeer, Items.SADDLE);
		check(helper, !reindeer.isSaddled(), "an untamed reindeer must not take a saddle");
		helper.succeed();
	}

	@GameTest
	public void tameSaddleAndUnsaddle(final GameTestHelper helper) {
		Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
		Reindeer reindeer = tamed(helper, player);
		use(player, reindeer, Items.SADDLE);
		check(helper, reindeer.isSaddled(), "a tame reindeer should take a saddle");
		check(helper, player.getMainHandItem().isEmpty(), "the saddle should leave the player's hand");
		use(player, reindeer, Items.SHEARS);
		check(helper, !reindeer.isSaddled(), "shears should take the saddle off");
		helper.succeed();
	}

	@GameTest
	public void saddleDropsOnDeath(final GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Reindeer reindeer = tamed(helper, player);
		use(player, reindeer, Items.SADDLE);
		helper.kill(reindeer);
		helper.succeedWhen(() -> check(helper, count(helper, Items.SADDLE) == 1, "the saddle should drop"));
	}

	@GameTest
	public void breedingMakesTameCalf(final GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Reindeer a = tamed(helper, player);
		Reindeer b = tamed(helper, player);
		check(helper, a.getBreedOffspring(helper.getLevel(), b) instanceof Reindeer calf && calf.isTame(), "calves of tame parents should be tame");
		check(helper, helper.spawn(DeerMod.DEER, CENTER).getBreedOffspring(helper.getLevel(), null) instanceof Deer, "deer should breed");
		helper.succeed();
	}

	@GameTest
	public void noFallDamage(final GameTestHelper helper) {
		Reindeer reindeer = helper.spawnWithNoFreeWill(DeerMod.REINDEER, CENTER);
		check(helper, !reindeer.causeFallDamage(100, 1, helper.getLevel().damageSources().fall()), "reindeer take no fall damage");
		check(helper, reindeer.getHealth() == reindeer.getMaxHealth(), "health should be full");
		helper.succeed();
	}

	private static int spawnWeight(final GameTestHelper helper, final ResourceKey<Biome> biome, final EntityType<?> type) {
		return helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome).value().getAttributes()
			.applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY).getMobsToSpawn(MobCategory.CREATURE).unwrap().stream().filter(w -> w.value().type() == type).mapToInt(Weighted::weight).sum();
	}

	@GameTest
	public void spawnsInTheRightBiomes(final GameTestHelper helper) {
		check(helper, spawnWeight(helper, Biomes.FOREST, DeerMod.DEER) == 10, "deer should spawn in forests");
		check(helper, spawnWeight(helper, Biomes.DESERT, DeerMod.DEER) == 0, "deer should not spawn in deserts");
		check(helper, spawnWeight(helper, Biomes.SNOWY_PLAINS, DeerMod.REINDEER) == 1, "reindeer should rarely spawn in snowy plains");
		check(helper, spawnWeight(helper, Biomes.FOREST, DeerMod.REINDEER) == 0, "reindeer should not spawn in forests");
		helper.succeed();
	}
}
