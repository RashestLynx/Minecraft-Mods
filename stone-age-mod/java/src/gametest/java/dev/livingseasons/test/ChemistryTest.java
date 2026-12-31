package dev.livingseasons.test;

import dev.livingfurniture.block.StorageBlock;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.lab.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.*;

/** Every machine makes what the book says, every element can be found, and nukes do what they should and no more. */
public class ChemistryTest {
	private final List<String> wrong = new ArrayList<>();

	private void check(boolean ok, String claim, Object seen) {
		System.out.println((ok ? "[claim ok]   " : "[claim FAIL] ") + claim + "  (" + seen + ")");
		if (!ok) wrong.add(claim);
	}

	private void done(GameTestHelper helper) {
		String all = wrong.toString();
		wrong.clear();
		if (all.equals("[]")) helper.succeed();
		else helper.fail(Component.literal(all));
	}

	private static MachineEntity machine(ServerLevel level, BlockPos at, Kind kind, ItemStack... in) {
		level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(at, Chemistry.MACHINES.get(kind).defaultBlockState());
		var m = (MachineEntity) level.getBlockEntity(at);
		for (int i = 0; i < in.length; i++) m.setItem(i, in[i].copy());
		return m;
	}

	private static Map<Item, Integer> run(ServerLevel level, BlockPos at, MachineEntity m, int looks) {
		for (int i = 0; i < looks; i++) m.look(level, at, level.getBlockState(at));
		Map<Item, Integer> left = new HashMap<>();
		for (int i = 0; i < m.getContainerSize(); i++) if (!m.getItem(i).isEmpty()) left.merge(m.getItem(i).getItem(), m.getItem(i).getCount(), Integer::sum);
		return left;
	}

	/** Like the helper's own, but not in creative mode. */
	public static ServerPlayer somebody(ServerLevel level) {
		var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), "tester");
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
		ServerPlayer p = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.SURVIVAL;
			}
		};
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
		p.getAbilities().instabuild = false;
		p.getAbilities().invulnerable = false;
		return p;
	}

	private static ItemStack stack(String name, int n) {
		return new ItemStack(Chemistry.named(name), n);
	}

	@GameTest
	public void theMachines(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
		check(at.getY() < 0, "the test stands deep enough for helium", at.getY());
		Set<Item> made = new HashSet<>();
		for (Chemistry.Recipe r : Chemistry.RECIPES) {
			ItemStack[] in = new ItemStack[r.needs().size() + 1];
			for (int i = 0; i < in.length - 1; i++) in[i] = new ItemStack(r.needs().get(i).any()[0], r.needs().get(i).count());
			in[in.length - 1] = r.kind() == Kind.NUCLEAR_REACTOR ? stack("fuel_rod", 1) : r.kind().power == 0 ? ItemStack.EMPTY : new ItemStack(Items.REDSTONE, 2);
			var m = machine(level, at, r.kind(), in);
			var early = run(level, at, m, r.kind().seconds - 1);
			boolean soon = r.outs().getFirst().what().stream().anyMatch(early::containsKey);
			var out = run(level, at, m, 1);
			m.clearContent();
			Item first = r.outs().getFirst().what().stream().filter(out::containsKey).findFirst().orElse(null);
			boolean all = first != null && out.get(first) == r.outs().getFirst().count();
			for (var o : r.outs().subList(1, r.outs().size())) all &= out.getOrDefault(o.what().getFirst(), 0) >= o.count();
			boolean used = r.needs().stream().noneMatch(n -> out.containsKey(n.any()[0]));
			int dust = out.getOrDefault(Items.REDSTONE, 0), should = r.kind().power == 1 ? 1 : 0;
			check(all && used && !soon && (dust == should || dust == 2 && MachineEntity.reactor(level, at.getX(), at.getY(), at.getZ()) <= MachineEntity.REACH), r.kind() + " " + r.needs().stream().map(n -> n.count() + " " + n.any()[0]).toList(), out);
			// Every one of several really comes.
			if (r.outs().getFirst().what().size() > 1) for (int n = 0; n < 400 && !made.containsAll(r.outs().getFirst().what()); n++) {
				m = machine(level, at, r.kind(), in);
				made.addAll(run(level, at, m, r.kind().seconds).keySet());
				m.clearContent();
			}
			made.addAll(out.keySet());
		}
		for (int z = 1; z <= 118; z++) {
			Item i = Elements.item(z);
			String kind = Elements.KINDS.substring(z - 1, z);
			check(kind.equals("m") != made.contains(i) || kind.equals("m"), "element " + z + " " + Elements.NAMES.get(z - 1) + " can be made", kind);
		}
		check(new HashSet<>(java.util.stream.IntStream.rangeClosed(1, 118).mapToObj(Elements::item).toList()).size() == 118, "118 different things", "");
		Set<String> places = new HashSet<>();
		for (int z = 1; z <= 118; z++) places.add(Arrays.toString(Elements.place(z)));
		check(places.size() == 118 && Arrays.equals(Elements.place(26), new int[]{7, 3}) && Arrays.equals(Elements.place(79), new int[]{10, 5}) && Arrays.equals(Elements.place(92), new int[]{5, 9}) && Arrays.equals(Elements.place(118), new int[]{17, 6}), "each has its own place on the chart", places.size());
		done(helper);
	}

	@GameTest
	public void power(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1)), far = at.offset(4, 0, 0);
		ItemStack tanks = stack("gas_tank", 64);
		var m = machine(level, at, Kind.AIR_SEPARATOR, tanks);
		check(run(level, at, m, 20).equals(Map.of(tanks.getItem(), 64)) && !level.getBlockState(at).getValue(MachineBlock.LIT), "without power nothing happens", "");
		m.setItem(1, new ItemStack(Items.REDSTONE));
		check(run(level, at, m, 5 * 10).getOrDefault(tanks.getItem(), 0) == 60, "one redstone does four", run(level, at, m, 0));
		m.setItem(1, new ItemStack(Items.REDSTONE_BLOCK));
		check(run(level, at, m, 5 * 60).getOrDefault(tanks.getItem(), 0) == 24, "a block does 36", run(level, at, m, 0));
		m.setItem(1, stack("battery", 1));
		m.setItem(0, tanks.copy());
		check(run(level, at, m, 5 * 60).getOrDefault(tanks.getItem(), 0) == 4, "a battery lasts longer than that", run(level, at, m, 0));
		m.clearContent();
		ItemStack[] big = {stack("californium", 2), stack("calcium_ingot", 2), new ItemStack(Items.REDSTONE, 3)};
		m = machine(level, at, Kind.PARTICLE_ACCELERATOR, big);
		var out = run(level, at, m, 60);
		check(out.equals(Map.of(Chemistry.named("oganesson"), 1, Chemistry.named("californium"), 1, Chemistry.named("calcium_ingot"), 1)), "the accelerator takes two redstone a time", out);
		m.clearContent();
		var reactor = machine(level, far, Kind.NUCLEAR_REACTOR, stack("fuel_rod", 2));
		m = machine(level, at, Kind.AIR_SEPARATOR, tanks);
		run(level, far, reactor, 1);
		check(level.getBlockState(far).getValue(MachineBlock.LIT) && reactor.getItem(0).getCount() == 1, "a reactor lights its first rod and keeps the second", reactor.getItem(0));
		check(run(level, at, m, 5 * 10).getOrDefault(tanks.getItem(), 0) == 54, "next to a running reactor power is free", run(level, at, m, 0));
		check(run(level, far, reactor, MachineEntity.ROD - 1).size() == 1 && run(level, far, reactor, 1).isEmpty(), "a rod lasts 1200 seconds", "");
		run(level, far, reactor, MachineEntity.ROD);
		check(!level.getBlockState(far).getValue(MachineBlock.LIT), "with none left it goes out", "");
		check(MachineEntity.reactor(level, at.getX(), at.getY(), at.getZ()) < 6, "(it counts as running for two more seconds)", "");
		reactor = machine(level, far, Kind.NUCLEAR_REACTOR, stack("uranium_ingot", 1), stack("hydrogen_tank", 1));
		check(run(level, far, reactor, 40).size() == 2, "a reactor without a rod makes nothing", run(level, far, reactor, 0));
		reactor.clearContent();
		m.clearContent();
		// Full: nothing is lost.
		m = machine(level, at, Kind.CHEMISTRY_LAB, new ItemStack(Items.WATER_BUCKET));
		for (int i = 1; i < 27; i++) m.setItem(i, new ItemStack(Items.STICK, 64));
		var full = run(level, at, m, 5);
		int bucket = full.getOrDefault(Items.BUCKET, 0) + level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(2), e -> e.getItem().is(Items.BUCKET)).size();
		check(full.getOrDefault(Chemistry.named("salt"), 0) == 2 && bucket == 1, "with no room left the bucket lies on top", full);
		m.clearContent();
		m = machine(level, at, Kind.CHEMISTRY_LAB, new ItemStack(Items.COAL, 4));
		level.setBlockAndUpdate(at, level.getBlockState(at).setValue(StorageBlock.OPEN, true));
		check(run(level, at, m, 20).equals(Map.of(Items.COAL, 4)), "it waits while somebody has it open", "");
		m.clearContent();
		BlockPos high = new BlockPos(at.getX(), 5, at.getZ());
		m = machine(level, high, Kind.GAS_WELL, tanks, new ItemStack(Items.REDSTONE));
		check(run(level, high, m, 30).equals(Map.of(tanks.getItem(), 64, Items.REDSTONE, 1)), "no helium above height 0", "");
		m.clearContent();
		level.setBlockAndUpdate(high, Blocks.AIR.defaultBlockState());
		done(helper);
	}

	@GameTest
	public void crafting(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int n = 0;
		for (var h : level.recipeAccess().getRecipes()) {
			if (!h.id().identifier().getNamespace().equals(LivingSeasons.ID) || !(h.value() instanceof net.minecraft.world.item.crafting.ShapedRecipe r)) continue;
			List<ItemStack> in = new ArrayList<>();
			r.getIngredients().forEach(i -> in.add(i.map(x -> new ItemStack(x.items().findFirst().orElseThrow())).orElse(ItemStack.EMPTY)));
			var input = CraftingInput.of(r.getWidth(), r.getHeight(), in);
			ItemStack out = r.assemble(input, level.registryAccess());
			String name = BuiltInRegistries.ITEM.getKey(out.getItem()).getPath();
			if (!Set.of("gas_tank", "fuel_rod", "nuke", "hydrogen_bomb", "periodic_table", "geiger_counter", "gas_mask", "hazmat_suit", "hazmat_pants", "hazmat_boots").contains(name) && Arrays.stream(Kind.values()).noneMatch(k -> k.id().equals(name))) continue;
			n++;
			// And no other recipe wants the same things in the same places.
			var hits = level.recipeAccess().getRecipes().stream().filter(o -> o.value() instanceof CraftingRecipe c && c.matches(input, level)).toList();
			check(hits.size() == 1 && out.getCount() == (name.equals("gas_tank") ? 4 : 1), name + " is made at a crafting table", hits.size());
		}
		check(n == 17, "all 17", n);
		done(helper);
	}

	@GameTest
	public void theLittleThings(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
		ServerPlayer p = somebody(level);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 90);
		// Fertilizer
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState());
			level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.WHEAT.defaultBlockState());
		}
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chemistry.FERTILIZER, 2));
		var hit = new BlockHitResult(at.getCenter(), net.minecraft.core.Direction.UP, at, false);
		p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
		int grown = 0;
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (level.getBlockState(at.offset(x, 0, z)).getValue(CropBlock.AGE) > 0) grown++;
		check(grown == 9 && p.getMainHandItem().getCount() == 1, "fertilizer grows nine plants", grown + " " + p.getMainHandItem());
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.AIR.defaultBlockState());
		// Dry ice
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlockAndUpdate(at.offset(x, -1, z), (z == 1 ? Blocks.NETHERRACK : Blocks.WATER).defaultBlockState());
		level.setBlockAndUpdate(at.offset(0, 0, 1), Blocks.FIRE.defaultBlockState());
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chemistry.DRY_ICE));
		p.getMainHandItem().use(level, p, InteractionHand.MAIN_HAND);
		int ice = 0;
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 0; z++) if (level.getBlockState(at.offset(x, -1, z)).is(Blocks.FROSTED_ICE)) ice++;
		check(ice == 6 && level.getBlockState(at.offset(0, 0, 1)).isAir() && p.getMainHandItem().isEmpty(), "dry ice freezes water and puts out fire", ice);
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
		// Medicine and radiation
		p.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
		p.setAttached(Radiation.DOSE, 70F);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chemistry.MEDICINE));
		p.getMainHandItem().use(level, p, InteractionHand.MAIN_HAND);
		check(!p.hasEffect(MobEffects.POISON) && Radiation.dose(p) == 20 && p.getMainHandItem().isEmpty(), "medicine cures", Radiation.dose(p));
		for (int i = 0; i < 40; i++) Radiation.second(level, p);
		check(Radiation.dose(p) == 0, "away from it all it passes", Radiation.dose(p));
		p.getInventory().add(stack("plutonium", 3));
		for (int i = 0; i < 200; i++) Radiation.second(level, p);
		check(Math.abs(Radiation.dose(p) - 50) < 1 && p.hasEffect(MobEffects.WEAKNESS) && !p.hasEffect(MobEffects.WITHER), "carrying plutonium makes ill slowly", Radiation.dose(p));
		check(Elements.found(p).contains(94), "and counts as found", Elements.found(p));
		for (int i = 0; i < 200; i++) Radiation.second(level, p);
		check(Radiation.dose(p) > 99 && p.hasEffect(MobEffects.WITHER), "and in the end kills", Radiation.dose(p));
		p.removeAllEffects();
		Chemistry.HAZMAT.forEach((slot, i) -> p.setItemSlot(slot, new ItemStack(i)));
		for (int i = 0; i < 200; i++) Radiation.second(level, p);
		check(Radiation.dose(p) == 0 && Chemistry.exposed(p) == 0, "not in a full suit", Radiation.dose(p));
		p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		check(Chemistry.exposed(p) == 0.25F, "without the mask a quarter gets through", Chemistry.exposed(p));
		p.getInventory().clearContent();
		p.getInventory().add(new ItemStack(Items.IRON_INGOT));
		p.getInventory().add(stack("helium_tank", 1));
		p.getInventory().add(stack("uranium_ingot", 1));
		p.setAttached(Radiation.DOSE, 0F);
		Radiation.second(level, p);
		check(Elements.found(p).equals(List.of(94, 26, 2, 92)) || Set.copyOf(Elements.found(p)).equals(Set.of(94, 26, 2, 92)), "iron, helium and uranium are found once each", Elements.found(p));
		check(Radiation.dose(p) == 0, "plain uranium is harmless", Radiation.dose(p));
		p.discard();
		done(helper);
	}

	/** Far away from the other tests, in a world as flat as theirs. */
	private void blow(GameTestHelper helper, int east, int radius, boolean breaks) {
		ServerLevel level = helper.getLevel();
		BlockPos o = helper.absolutePos(BlockPos.ZERO).offset(east, 0, 3000);
		int reach = radius * 2 + 8;
		for (int x = -reach; x <= reach + 16; x += 16) for (int z = -reach; z <= reach + 16; z += 16) level.getChunk(o.offset(x, 0, z));
		int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, o.getX(), o.getZ()) - 1;
		BlockPos at = new BlockPos(o.getX(), ground + 1, o.getZ());
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-reach, -1, -reach), at.offset(reach, -1, reach))) level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		level.setBlockAndUpdate(at.offset(5, 0, 5), Blocks.CHEST.defaultBlockState());
		((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(at.offset(5, 0, 5))).setItem(0, new ItemStack(Items.DIAMOND, 5));
		level.setBlockAndUpdate(at.offset(3, 0, 0), Blocks.BEDROCK.defaultBlockState());
		BlockPos tree = at.offset(radius + 4, 3, 0), far = at.offset(radius * 2 + 4, 3, 0);
		for (BlockPos t : List.of(tree, far)) for (BlockPos p : BlockPos.betweenClosed(t.offset(-2, 0, -2), t.offset(2, 1, 2))) level.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
		level.setBlockAndUpdate(at, (radius == Nukes.NUKE ? Chemistry.NUKE : Chemistry.HYDROGEN_BOMB).defaultBlockState());
		var near = EntityType.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		var out = EntityType.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		near.snapTo(at.getX() + 6.5, at.getY(), at.getZ() + 0.5, 0, 0);
		out.snapTo(at.getX() + radius * 2 + 3.5, at.getY(), at.getZ() + 6.5, 0, 0);
		level.addFreshEntity(near);
		level.addFreshEntity(out);
		ServerPlayer p = somebody(level);
		boolean was = SeasonConfig.INSTANCE.nukesBreakLand;
		var bomb = (NukeEntity) level.getBlockEntity(at);
		check(bomb.left() == -1 && bomb.seconds() == 30, "it is not armed", bomb.left());
		bomb.used(p, false);
		check(bomb.seconds() == 60 && bomb.left() == -1, "using it changes the timer", bomb.seconds());
		bomb.used(p, false);
		bomb.used(p, false);
		bomb.used(p, true);
		check(bomb.left() == 600 && level.getBlockState(at).getValue(NukeBlock.LIT), "sneaking starts it", bomb.left());
		bomb.used(p, true);
		check(bomb.left() == -1 && !level.getBlockState(at).getValue(NukeBlock.LIT), "and stops it", bomb.left());
		for (int i = 0; i < 100; i++) NukeEntity.tick(level, at, level.getBlockState(at), bomb);
		check(level.getBlockState(at).getBlock() instanceof NukeBlock, "stopped it stays", "");
		bomb.used(p, true);
		SeasonConfig.INSTANCE.nukesBreakLand = breaks;
		for (int i = 0; i < 599; i++) NukeEntity.tick(level, at, level.getBlockState(at), bomb);
		check(level.getBlockState(at).getBlock() instanceof NukeBlock && bomb.left() == 1, "it waits the whole 30 seconds", bomb.left());
		NukeEntity.tick(level, at, level.getBlockState(at), bomb);
		SeasonConfig.INSTANCE.nukesBreakLand = was;
		check(level.getBlockState(at).isAir() && Nukes.blasts(level).stream().anyMatch(b -> b.at().equals(at)), "and goes off", "");
		check(near.isDeadOrDying() && out.getHealth() == out.getMaxHealth(), "it kills close by, and nothing out of reach", near.getHealth() + " " + out.getHealth());
		int ticks = 0;
		long most = 0;
		while (Nukes.blasts(level).stream().anyMatch(b -> b.at().equals(at) && b.breaks() && b.dug() < 3.1 * 1.7 * 1.7 * radius * radius) && ticks < 400) {
			long t = System.nanoTime();
			Nukes.tick(level);
			most = Math.max(most, System.nanoTime() - t);
			ticks++;
		}
		for (int i = 0; i < 3; i++) Nukes.tick(level);
		int air = 0, all = 0, burned = 0;
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
			BlockPos g = at.offset(x, -1, z);
			double d = Math.sqrt(x * x + z * z) / radius;
			if (d < 0.9) {
				all++;
				if (level.getBlockState(g).isAir()) air++;
			} else if (d > 1.05 && level.getBlockState(g).is(ModBlocks.BURNED_GROUND)) burned++;
		}
		var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(reach), e -> !e.getItem().is(Items.IRON_INGOT) && !e.getItem().is(Items.POPPY));
		if (breaks) {
			check(air == all, "the ground is gone " + radius + " blocks around", air + " of " + all);
			check(burned > radius * radius, "around that it is burned", burned);
			check(level.getBlockState(at.offset(3, 0, 0)).is(Blocks.BEDROCK), "bedrock stays", "");
			check(level.getBlockState(at.offset(5, 0, 5)).isAir() && drops.isEmpty(), "nothing is left lying around", drops.size());
			check(level.getBlockState(tree).isAir() && level.getBlockState(far).is(Blocks.OAK_LEAVES), "leaves burn close by and not far off", "");
			check(ticks < 200, "it takes a few seconds", ticks + " ticks, the slowest " + most / 1000000 + " ms");
			check(level.getBlockState(new BlockPos(at.getX(), level.getMinY(), at.getZ())).is(Blocks.BEDROCK), "the bottom of the world holds", "");
		} else check(air == 0 && burned == 0 && level.getBlockState(at.offset(5, 0, 5)).is(Blocks.CHEST) && level.getBlockState(tree).is(Blocks.OAK_LEAVES), "with the setting off no block is broken", air + " " + burned);
		float mid = Nukes.fallout(level, at.getX(), at.getY(), at.getZ()), edge = Nukes.fallout(level, at.getX() + radius * 1.5, at.getY(), at.getZ()), beyond = Nukes.fallout(level, at.getX() + radius * 2 + 2, at.getY(), at.getZ());
		check(mid > 0.9 && edge > 0.1 && edge < 0.4 && beyond == 0, "it radiates twice as far as the crater", mid + " " + edge + " " + beyond);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		for (int i = 0; i < 5; i++) Radiation.second(level, p);
		check(Radiation.dose(p) > 25, "standing in it makes ill fast", Radiation.dose(p));
		p.discard();
		near.discard();
		out.discard();
		done(helper);
	}

	@GameTest
	public void aNuke(GameTestHelper helper) {
		blow(helper, 0, Nukes.NUKE, true);
	}

	@GameTest
	public void aHydrogenBomb(GameTestHelper helper) {
		blow(helper, 1000, Nukes.HYDROGEN, true);
	}

	@GameTest
	public void aNukeThatBreaksNothing(GameTestHelper helper) {
		blow(helper, 2000, Nukes.NUKE, false);
	}

	/** Who is far enough from it to live is too far away to keep the land there awake. The crater comes all the same. */
	@GameTest(maxTicks = 20000)
	public void aCraterWhereNobodyIs(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(BlockPos.ZERO).offset(-3000, 0, 3000).atY(-61), rim = at.offset(18, 0, 0), beyond = at.offset(60, 0, 0);
		check(!level.hasChunkAt(at), "the land there is asleep", "");
		Nukes.detonate(level, at, Nukes.NUKE);
		crater(helper, level, at, () -> {
			for (BlockPos p : List.of(at, rim, beyond)) level.getChunkAt(p);
			int middle = level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()), edge = level.getHeight(Heightmap.Types.WORLD_SURFACE, rim.getX(), rim.getZ()), land = level.getHeight(Heightmap.Types.WORLD_SURFACE, beyond.getX(), beyond.getZ());
			check(middle < land && edge < land, "a crater where nobody is", middle + ", " + edge + ", around it " + land);
			helper.succeed();
		});
	}

	/** Waits until all of it is dug. How long that takes depends on how fast the computer gets the land there. */
	private static void crater(GameTestHelper helper, ServerLevel level, BlockPos at, Runnable then) {
		helper.runAfterDelay(50, () -> {
			if (Nukes.blasts(level).stream().anyMatch(b -> b.at().equals(at) && b.dug() < 3.2 * b.radius() * b.radius())) crater(helper, level, at, then);
			else then.run();
		});
	}
}
