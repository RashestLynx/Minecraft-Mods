package dev.livingseasons.test;

import dev.livingfurniture.block.StorageBlock;
import dev.livingfurniture.block.StoveBlock;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.metal.ArcFurnaceEntity;
import dev.livingseasons.metal.GunsmithMenu;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/** Ores are mined like the game's own, the arc furnace melts and mixes everything, and only the gunsmith makes parts of guns. */
public class MetalsTest {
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

	private static Item item(String name) {
		return BuiltInRegistries.ITEM.getOptional(LivingSeasons.id(name)).orElseThrow();
	}

	@GameTest
	public void oresAreMinedLikeOthers(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
		var player = helper.makeMockPlayer(GameType.SURVIVAL);
		var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		check(Metals.ORE_BLOCKS.size() == 32, "16 ores, each in stone and deepslate", Metals.ORE_BLOCKS.size());
		for (int i = 0; i < Metals.ORE_BLOCKS.size(); i++) {
			Block b = Metals.ORE_BLOCKS.get(i), like = i % 2 == 0 ? Blocks.IRON_ORE : Blocks.DEEPSLATE_IRON_ORE;
			BlockState s = b.defaultBlockState();
			String name = BuiltInRegistries.BLOCK.getKey(b).getPath();
			boolean iron = s.is(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL);
			ItemStack stone = new ItemStack(Items.STONE_PICKAXE), good = new ItemStack(iron ? Items.IRON_PICKAXE : Items.STONE_PICKAXE);
			Item raw = item("raw_" + name.replace("deepslate_", "").replace("_ore", ""));
			player.getInventory().setSelectedItem(ItemStack.EMPTY);
			boolean hand = player.hasCorrectToolForDrops(s);
			player.getInventory().setSelectedItem(new ItemStack(Items.WOODEN_PICKAXE));
			boolean wood = player.hasCorrectToolForDrops(s);
			player.getInventory().setSelectedItem(new ItemStack(Items.DIAMOND_SHOVEL));
			boolean shovel = player.hasCorrectToolForDrops(s);
			player.getInventory().setSelectedItem(good);
			boolean right = player.hasCorrectToolForDrops(s);
			float speed = s.getDestroyProgress(player, level, at), usual = like.defaultBlockState().getDestroyProgress(player, level, at);
			player.getInventory().setSelectedItem(stone);
			boolean low = player.hasCorrectToolForDrops(s);
			check(!hand && !wood && !shovel && right && low == !iron, name + " needs a pickaxe, " + (iron ? "iron" : "stone") + " or better", hand + " " + wood + " " + shovel + " " + right + " " + low);
			check(speed == usual, name + " takes as long as iron ore", speed + " " + usual);
			var loot = Block.getDrops(s, level, at, null, player, good);
			check(loot.size() == 1 && loot.getFirst().is(raw) && loot.getFirst().getCount() == 1, name + " drops one raw lump", loot);
			ItemStack silk = good.copy();
			silk.enchant(enchantments.getOrThrow(Enchantments.SILK_TOUCH), 1);
			var whole = Block.getDrops(s, level, at, null, player, silk);
			check(whole.size() == 1 && whole.getFirst().is(b.asItem()), name + " comes whole with silk touch", whole);
			ItemStack lucky = good.copy();
			lucky.enchant(enchantments.getOrThrow(Enchantments.FORTUNE), 3);
			int got = 0;
			for (int n = 0; n < 200; n++) for (ItemStack d : Block.getDrops(s, level, at, null, player, lucky)) got += d.getCount();
			check(got > 350 && got < 550, name + " drops about 2.2 times as much with fortune III", got);
		}
		done(helper);
	}

	/** Puts these into a new furnace and looks this many times. What is left, by item. */
	private static Map<Item, Integer> melt(ServerLevel level, BlockPos at, int looks, ItemStack... in) {
		level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(at, Metals.ARC_FURNACE.defaultBlockState());
		var furnace = (ArcFurnaceEntity) level.getBlockEntity(at);
		for (int i = 0; i < in.length; i++) furnace.setItem(i, in[i]);
		for (int i = 0; i < looks; i++) furnace.look(level, at, level.getBlockState(at));
		Map<Item, Integer> left = new HashMap<>();
		for (int i = 0; i < furnace.getContainerSize(); i++) if (!furnace.getItem(i).isEmpty()) left.merge(furnace.getItem(i).getItem(), furnace.getItem(i).getCount(), Integer::sum);
		furnace.clearContent();
		return left;
	}

	@GameTest
	public void theFurnaceMelts(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
		check(Metals.ALLOYS.size() == 21, "21 mixes", Metals.ALLOYS.size());
		for (Metals.Alloy a : Metals.ALLOYS) {
			List<ItemStack> in = new ArrayList<>();
			a.needs().forEach(n -> in.add(new ItemStack(n.any()[0], n.count())));
			in.add(new ItemStack(Items.CHARCOAL));
			var cold = melt(level, at, 5, in.stream().map(ItemStack::copy).toArray(ItemStack[]::new));
			check(cold.getOrDefault(a.out(), 0) == (a.hot() ? 0 : a.count()), a.out() + (a.hot() ? " does not melt over charcoal" : " over charcoal"), cold);
			in.set(in.size() - 1, new ItemStack(Items.BLAZE_ROD));
			var hot = melt(level, at, 5, in.toArray(ItemStack[]::new));
			check(hot.getOrDefault(a.out(), 0) == a.count() && hot.size() == 1, a.out() + " over a blaze rod", hot);
		}
		Set<Item> seen = new HashSet<>();
		for (Metals.Ore o : Metals.ORES) {
			for (int n = 0; n < (o.ingot() == null ? 8 : 12); n++) {
				var out = melt(level, at, 64 * 5, new ItemStack(o.raw(), 64), new ItemStack(Items.BLAZE_ROD, 64));
				if (o.ingot() != null && n == 0) check(out.getOrDefault(o.ingot(), 0) == 64 && !out.containsKey(o.raw()), "64 " + o.raw() + " make 64 ingots", out);
				seen.addAll(out.keySet());
			}
			if (o.hot()) check(!melt(level, at, 10, new ItemStack(o.raw()), new ItemStack(Items.COAL, 9)).containsKey(o.ingot()), o.raw() + " does not melt over coal", "");
		}
		for (Metals.Ore o : Metals.ORES) for (Metals.Side s : o.sides()) check(seen.contains(s.what()), s.what() + " turns up in " + o.raw(), "");
		var short1 = melt(level, at, 10, new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.COAL));
		check(short1.getOrDefault(Items.COAL, 0) == 1 && short1.getOrDefault(Items.IRON_INGOT, 0) == 2, "one coal is not both fuel and steel", short1);
		var two = melt(level, at, 10, new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.COAL, 2));
		check(two.equals(Map.of(Metals.of("steel"), 2)), "two are", two);
		var lava = melt(level, at, 5, new ItemStack(Metals.of("tungsten"), 1), new ItemStack(Metals.of("steel"), 2), new ItemStack(Items.LAVA_BUCKET));
		check(lava.equals(Map.of(Metals.of("tungsten_steel"), 3, Items.BUCKET, 1)), "lava leaves its bucket", lava);
		var mixed = melt(level, at, 10, new ItemStack(Items.COAL, 3), new ItemStack(item("raw_tungsten")), new ItemStack(item("raw_tin"), 2));
		check(mixed.getOrDefault(Metals.of("tin"), 0) == 2 && mixed.getOrDefault(item("raw_tungsten"), 0) == 1, "what cannot melt does not hold up the rest", mixed);
		level.setBlockAndUpdate(at, Metals.ARC_FURNACE.defaultBlockState());
		var furnace = (ArcFurnaceEntity) level.getBlockEntity(at);
		furnace.setItem(0, new ItemStack(Items.RAW_IRON));
		furnace.setItem(1, new ItemStack(Items.CHARCOAL));
		furnace.look(level, at, level.getBlockState(at));
		check(level.getBlockState(at).getValue(StoveBlock.LIT) && level.getBlockState(at).getLightEmission() == 14, "it glows while it melts", "");
		level.setBlockAndUpdate(at, level.getBlockState(at).setValue(StorageBlock.OPEN, true));
		for (int i = 0; i < 9; i++) furnace.look(level, at, level.getBlockState(at));
		check(furnace.getItem(0).is(Items.RAW_IRON), "and waits while somebody has it open", furnace.getItem(0));
		done(helper);
	}

	@GameTest(maxTicks = 100)
	public void flashlight(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 0));
		var player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.CREATIVE);
		player.getAbilities().flying = true;
		for (int z = 0; z < 6; z++) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(at.offset(0, y, z), Blocks.AIR.defaultBlockState());
		for (int y = 0; y < 3; y++) level.setBlockAndUpdate(at.offset(0, y, 6), Blocks.STONE.defaultBlockState());
		player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		// The game turns every new head a few degrees at random, enough to miss the wall.
		player.setYHeadRot(0);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		player.setItemInHand(hand, new ItemStack(dev.livingseasons.item.Flashlight.FLASHLIGHT));
		BlockPos eye = BlockPos.containing(player.getEyePosition()), spot = eye.south(5);
		java.util.function.Function<BlockPos, Integer> light = p -> level.getBlockState(p).getLightEmission();
		helper.runAtTickTime(5, () -> {
			check(light.apply(spot) == 0 && light.apply(eye) == 0, "off, it is dark", light.apply(spot) + " " + light.apply(eye));
			player.getMainHandItem().use(level, player, hand);
			dev.livingseasons.block.HeldLightBlock.follow(level, player);
			check(light.apply(spot) == 14 && light.apply(eye) == 8, "on, it lights the wall it points at", light.apply(spot) + " " + light.apply(eye));
		});
		helper.runAtTickTime(20, () -> {
			dev.livingseasons.block.HeldLightBlock.follow(level, player);
			check(light.apply(spot) == 14, "and stays on", light.apply(spot));
			player.getMainHandItem().use(level, player, hand);
			dev.livingseasons.block.HeldLightBlock.follow(level, player);
		});
		helper.runAtTickTime(35, () -> {
			check(level.getBlockState(spot).isAir() && level.getBlockState(eye).isAir(), "off again, nothing is left behind", level.getBlockState(spot));
			player.discard();
			done(helper);
		});
	}

	@GameTest
	public void gunsmith(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
		level.setBlockAndUpdate(at, Metals.GUNSMITH_TABLE.defaultBlockState());
		var player = helper.makeMockServerPlayerInLevel();
		var where = ContainerLevelAccess.create(level, at);
		var recipes = level.recipeAccess().getRecipes().stream().filter(r -> r.value().getType() == Metals.GUNSMITHING).toList();
		check(recipes.size() == 69, "69 recipes: 14 parts, 45 guns, attachments and kinds of shots, 3 launchers and rockets, a crossbow, a taser, a tranquilizer gun, a mortar and 2 turrets", recipes.size());
		for (var r : recipes) {
			var shape = (net.minecraft.world.item.crafting.ShapedRecipe) r.value();
			var table = new GunsmithMenu(1, player.getInventory(), where);
			var plain = new CraftingMenu(2, player.getInventory(), where);
			for (int i = 0; i < shape.getIngredients().size(); i++) {
				var need = shape.getIngredients().get(i);
				if (need.isEmpty()) continue;
				int slot = 1 + i / shape.getWidth() * 3 + i % shape.getWidth();
				ItemStack one = new ItemStack(need.get().items().findFirst().orElseThrow());
				table.getSlot(slot).set(one.copy());
				plain.getSlot(slot).set(one.copy());
			}
			ItemStack made = table.getSlot(0).getItem().copy();
			check(BuiltInRegistries.ITEM.getKey(made.getItem()).getPath().equals(r.id().identifier().getPath()), "the gunsmith makes " + r.id().identifier().getPath(), made);
			check(plain.getSlot(0).getItem().isEmpty(), "a crafting table does not", plain.getSlot(0).getItem());
			player.getInventory().clearContent();
			table.quickMoveStack(player, 0);
			boolean used = true;
			for (int i = 1; i < 10; i++) used &= table.getSlot(i).getItem().isEmpty();
			check(used && player.getInventory().countItem(made.getItem()) == made.getCount(), "taking it uses up what went in", player.getInventory().countItem(made.getItem()));
		}
		var table = new GunsmithMenu(1, player.getInventory(), where);
		table.getSlot(1).set(new ItemStack(Items.OAK_LOG));
		check(table.getSlot(0).getItem().is(Items.OAK_PLANKS), "everything ordinary can be crafted there too", table.getSlot(0).getItem());
		for (String n : List.of("arc_furnace", "gunsmith_table", "steel_block", "steel_ingot_from_block", "tin_ingot_from_smelting", "tin_ingot_from_blasting", "metal_handbook"))
			check(level.recipeAccess().byKey(net.minecraft.resources.ResourceKey.create(Registries.RECIPE, LivingSeasons.id(n))).isPresent(), "recipe " + n, "");
		check(level.recipeAccess().getRecipes().stream().noneMatch(r -> r.value().getType() == RecipeType.SMELTING && r.id().identifier().getPath().startsWith("tungsten")), "no plain furnace melts tungsten", "");
		player.discard();
		done(helper);
	}

	@GameTest
	public void spears(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		check(Metals.SPEARS.size() == 12, "twelve spears", Metals.SPEARS.size());
		for (Item spear : Metals.SPEARS) {
			String name = BuiltInRegistries.ITEM.getKey(spear).getPath();
			ItemStack ingot = new ItemStack(item(name.replace("_spear", "_ingot"))), stick = new ItemStack(Items.STICK), none = ItemStack.EMPTY, one = new ItemStack(spear);
			var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(none, none, ingot, none, stick, none, stick, none, none));
			ItemStack made = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level).map(r -> r.value().assemble(grid, level.registryAccess())).orElse(none);
			check(made.is(spear) && made.getCount() == 1, name + " is crafted", made);
			check(one.is(net.minecraft.tags.ItemTags.SPEARS) && one.isValidRepairItem(ingot) && !one.isValidRepairItem(stick) && one.getMaxStackSize() == 1 && one.isDamageableItem()
				&& enchantments.getOrThrow(Enchantments.SHARPNESS).value().canEnchant(one) && enchantments.getOrThrow(Enchantments.LUNGE).value().canEnchant(one), name + " is a spear like the others", one.getComponents().keySet().size());
			check(one.getComponents().keySet().equals(new ItemStack(Items.IRON_SPEAR).getComponents().keySet()), name + " can do what an iron one can", one.getMaxDamage());
			// Held, it makes its bearer that much stronger, and it hurts what stands in front.
			var player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, one);
			one.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (a, m) -> player.getAttribute(a).addOrUpdateTransientModifier(m));
			double hits = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
			check(hits >= 2 && hits <= 6, name + " hits", hits);
		}
		done(helper);
	}
}
