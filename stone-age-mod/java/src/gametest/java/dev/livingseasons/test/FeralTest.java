package dev.livingseasons.test;

import dev.livingseasons.beast.Bola;
import dev.livingseasons.feral.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The ferals: a camp from its first day to the day it changes hands, raids, and the traps. */
public class FeralTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static List<Feral> folk(ServerLevel l, BlockPos at) {
		return l.getEntitiesOfClass(Feral.class, new AABB(at).inflate(14), t -> t.isAlive() && at.equals(t.camp()));
	}

	private static void use(ServerLevel l, BlockPos at, Player p, ItemStack with) {
		p.setItemInHand(InteractionHand.MAIN_HAND, with);
		var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
		l.getBlockState(at).useItemOn(with, l, p, InteractionHand.MAIN_HAND, hit);
	}

	@GameTest
	public void aCampChangesHands(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3)).above(90);
		Ferals.Camp c = Ferals.build(l, at);
		check(h, l.getBlockState(at).getValue(BonfireBlock.FIRE) == 1, "their fire burns");
		check(h, l.getBlockEntity(at.offset(0, 0, -5)) instanceof ChestBlockEntity box && box.getLootTable() != null, "there is a chest with something in it");
		List<Feral> all = folk(l, at);
		check(h, all.size() >= 6 && all.stream().filter(t -> t.kind.role == Feral.Role.LEADER).count() == 1, "people live there: " + all.size());
		check(h, all.stream().noneMatch(t -> t.getMainHandItem().isEmpty()), "and they are armed");
		check(h, all.stream().allMatch(t -> t.goals().size() > 5), "and know what to do");
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		use(l, at, p, new ItemStack(Items.TORCH));
		check(h, l.getBlockState(at).getValue(BonfireBlock.FIRE) == 1 && !Ferals.safe(l, at), "it cannot be taken while the alpha stands");
		Feral alpha = all.stream().filter(t -> t.kind.role == Feral.Role.LEADER).findFirst().orElseThrow();
		alpha.hurtServer(l, l.damageSources().playerAttack(p), 5000);
		check(h, l.getBlockState(at).getValue(BonfireBlock.FIRE) == 0, "without the alpha the fire goes out");
		check(h, !l.getEntitiesOfClass(ItemEntity.class, alpha.getBoundingBox().inflate(4)).isEmpty(), "the alpha leaves something");
		use(l, at, p, new ItemStack(Items.STICK));
		check(h, l.getBlockState(at).getValue(BonfireBlock.FIRE) == 0, "a stick lights nothing");
		use(l, at, p, new ItemStack(Items.TORCH));
		check(h, l.getBlockState(at).getValue(BonfireBlock.FIRE) == 2 && Ferals.camp(l, at).yours(), "a torch makes it yours");
		check(h, Ferals.safe(l, at.offset(40, 0, 0)) && !Ferals.safe(l, at.offset(60, 0, 0)), "it is safe around it");
		check(h, dev.livingseasons.beast.Beast.campfire(l, at.offset(3, 0, 0), 8) != null, "animals fear the fire");
		folk(l, at).forEach(net.minecraft.world.entity.Entity::discard);
		l.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		check(h, Ferals.camp(l, at) == null, "without the fire there is no camp");
		h.succeed();
	}

	@GameTest
	public void raidsGrow(GameTestHelper h) {
		check(h, Ferals.strength(0, false) == 2 && Ferals.strength(2, false) == 4 && Ferals.strength(9, true) == 7, "more every time, and in winter");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void stakesHurt(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
		h.setBlock(2, 2, 2, Ferals.STAKES);
		h.setBlock(5, 2, 5, Ferals.STAKES);
		LivingEntity cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(2, 2, 2));
		Feral t = Ferals.FOLK.get(Feral.Kind.BRAWLER).create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos at = h.absolutePos(new BlockPos(5, 2, 5));
		t.setNoAi(true);
		t.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		t.livesAt(at);
		h.getLevel().addFreshEntity(t);
		h.runAfterDelay(15, () -> {
			check(h, cow.getHealth() < cow.getMaxHealth(), "a cow gets hurt");
			check(h, t.getHealth() == t.getMaxHealth(), "the people of a camp know their own");
			t.discard();
			h.setBlock(2, 1, 2, Blocks.AIR);
			h.assertBlockNotPresent(Ferals.STAKES, new BlockPos(2, 2, 2));
			h.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aSnareHolds(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
		BlockPos at = new BlockPos(3, 2, 3);
		h.setBlock(at, Ferals.SNARE);
		LivingEntity cow = h.spawnWithNoFreeWill(EntityType.COW, at);
		h.runAfterDelay(10, () -> {
			check(h, cow.hasEffect(Bola.TANGLED) && cow.getHealth() == cow.getMaxHealth(), "it is caught, not hurt");
			check(h, !h.getBlockState(at).getValue(TrapBlock.Snare.SET), "the snare is sprung");
			cow.discard();
			Player p = h.makeMockPlayer(GameType.SURVIVAL);
			BlockPos a = h.absolutePos(at);
			h.getBlockState(at).useWithoutItem(h.getLevel(), p, new BlockHitResult(Vec3.atCenterOf(a), Direction.UP, a, false));
			check(h, h.getBlockState(at).getValue(TrapBlock.Snare.SET), "a touch sets it again");
			h.succeed();
		});
	}
}
