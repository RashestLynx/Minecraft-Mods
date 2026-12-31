package dev.livingseasons.test;

import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import dev.livingseasons.metal.GunsmithMenu;
import dev.livingseasons.metal.GunsmithRecipe;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Every gun and attachment is made at the gunsmith's, fits, shoots and reloads. And trees come down in one piece. */
public class GunsTest {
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

	private static String id(Item i) {
		return BuiltInRegistries.ITEM.getKey(i).getPath();
	}

	@SuppressWarnings("removal")
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer p = helper.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		return p;
	}

	private static int count(ServerPlayer p, Item i) {
		int n = 0;
		for (int k = 0; k < p.getInventory().getContainerSize(); k++) if (p.getInventory().getItem(k).is(i)) n += p.getInventory().getItem(k).getCount();
		return n;
	}

	private static GunsmithMenu table(GameTestHelper helper, ServerPlayer p) {
		BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
		helper.getLevel().setBlockAndUpdate(at, Metals.GUNSMITH_TABLE.defaultBlockState());
		return new GunsmithMenu(1, p.getInventory(), ContainerLevelAccess.create(helper.getLevel(), at));
	}

	@GameTest
	public void everythingIsMadeAtTheGunsmiths(GameTestHelper helper) {
		ServerPlayer p = player(helper);
		GunsmithMenu menu = table(helper, p);
		Set<String> made = new HashSet<>(), needed = new HashSet<>();
		int recipes = 0;
		for (var holder : helper.getLevel().recipeAccess().getRecipes()) {
			if (!(holder.value() instanceof GunsmithRecipe r)) continue;
			recipes++;
			String want = holder.id().identifier().getPath();
			for (int i = 0; i < r.getIngredients().size(); i++) {
				var in = r.getIngredients().get(i);
				Item one = in.map(x -> x.items().findFirst().orElseThrow().value()).orElse(Items.AIR);
				if (one != Items.AIR && BuiltInRegistries.ITEM.getKey(one).getNamespace().equals("living_seasons")) needed.add(id(one));
				menu.getSlot(1 + i % r.getWidth() + i / r.getWidth() * 3).set(new ItemStack(one));
			}
			menu.slotsChanged(null);
			ItemStack out = menu.getSlot(0).getItem().copy();
			made.add(id(out.getItem()));
			p.getInventory().clearContent();
			menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
			boolean empty = true;
			for (int i = 1; i < 10; i++) empty &= menu.getSlot(i).getItem().isEmpty();
			if (!id(out.getItem()).equals(want) || count(p, out.getItem()) != out.getCount() || !empty) check(false, want + " is made", out + " got " + count(p, out.getItem()));
			for (int i = 1; i < 10; i++) menu.getSlot(i).set(ItemStack.EMPTY);
		}
		check(recipes == 14 + 45 + 4 + 6, "every recipe of the table gives what it should", recipes);
		check(Guns.ALL.size() == 30 && made.containsAll(Guns.ITEMS.keySet()), "30 guns, 11 attachments and 5 kinds of ammo can all be made", Guns.ITEMS.size());
		needed.removeIf(n -> made.contains(n) || n.equals("gas_tank") || Metals.of(n.replace("_ingot", "")) != null);
		// Batteries and plastic come out of the Chemistry Lab.
		needed.removeIf(n -> dev.livingseasons.lab.Chemistry.RECIPES.stream().anyMatch(r -> r.outs().stream().anyMatch(o -> o.what().stream().anyMatch(i -> id(i).equals(n)))));
		check(needed.isEmpty(), "and all they need can be made, too", needed);
		done(helper);
	}

	@GameTest
	public void attachmentsGoOnAndComeOff(GameTestHelper helper) {
		ServerPlayer p = player(helper);
		GunsmithMenu menu = table(helper, p);
		int pairs = 0, bad = 0, refused = 0;
		for (Gun g : Guns.ALL) for (String a : Guns.PLACES.keySet()) {
			p.getInventory().clearContent();
			menu.getSlot(1).set(new ItemStack(g));
			menu.getSlot(5).set(new ItemStack(Guns.ITEMS.get(a)));
			menu.slotsChanged(null);
			ItemStack out = menu.getSlot(0).getItem().copy();
			if (!g.kind.fits().contains(a)) {
				refused++;
				if (!out.isEmpty()) bad++;
			} else {
				pairs++;
				menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
				if (!Guns.on(out, Guns.PLACES.get(a)).equals(a) || count(p, g) != 1 || !menu.getSlot(5).getItem().isEmpty()) bad++;
				// The gun alone: it comes off again.
				p.getInventory().clearContent();
				menu.getSlot(5).set(out);
				menu.slotsChanged(null);
				menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
				if (count(p, g) != 1 || count(p, Guns.ITEMS.get(a)) != 1) bad++;
			}
			for (int i = 1; i < 10; i++) menu.getSlot(i).set(ItemStack.EMPTY);
		}
		check(bad == 0 && pairs == 198, "every attachment goes on every gun it fits and comes off again", pairs + " fit, " + refused + " do not, " + bad + " wrong");
		p.getInventory().clearContent();
		String[] all = {"scope", "suppressor", "drum_magazine", "foregrip"};
		ItemStack ak = new ItemStack(Guns.ITEMS.get("ak_47"));
		menu.getSlot(1).set(ak);
		for (int i = 0; i < 4; i++) menu.getSlot(2 + i).set(new ItemStack(Guns.ITEMS.get(all[i])));
		menu.slotsChanged(null);
		ItemStack full = menu.getSlot(0).getItem().copy();
		check(Gun.shots(full) == 75 && Guns.on(full, "muzzle").equals("suppressor") && Guns.on(full, "under").equals("foregrip"), "four at once, one on each place", Gun.shots(full));
		check(Gun.kick(full, p) < Gun.kick(ak, p), "a foregrip kicks less", Gun.kick(full, p));
		for (int i = 1; i < 10; i++) menu.getSlot(i).set(ItemStack.EMPTY);
		// Swapping gives back the old one and the shots that no longer fit.
		full.set(Guns.LOADED, 75);
		menu.getSlot(1).set(full);
		menu.getSlot(2).set(new ItemStack(Guns.ITEMS.get("extended_magazine")));
		menu.slotsChanged(null);
		menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
		check(count(p, Guns.ITEMS.get("drum_magazine")) == 1 && count(p, Guns.ITEMS.get("rifle_round")) == 30, "swapping a magazine gives back the old one and the shots left over", count(p, Guns.ITEMS.get("rifle_round")));
		menu.getSlot(1).set(new ItemStack(Guns.ITEMS.get("mauser_98k")));
		menu.getSlot(2).set(new ItemStack(Guns.ITEMS.get("bayonet")));
		menu.slotsChanged(null);
		check(menu.getSlot(0).getItem().has(DataComponents.ATTRIBUTE_MODIFIERS), "a bayonet stabs", menu.getSlot(0).getItem());
		for (int i = 1; i < 10; i++) menu.getSlot(i).set(ItemStack.EMPTY);
		done(helper);
	}

	@GameTest(maxTicks = 400)
	public void everyGunShoots(GameTestHelper helper) {
		ServerLevel l = helper.getLevel();
		ServerPlayer p = player(helper);
		p.setNoGravity(true);
		BlockPos at = helper.absolutePos(new BlockPos(1, 40, 1));
		p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		for (Gun g : Guns.ALL) {
			var pig = EntityType.IRON_GOLEM.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			pig.setNoAi(true);
			pig.setNoGravity(true);
			pig.snapTo(at.getX() + 0.5, at.getY() - 0.5, at.getZ() + 4.5);
			l.addFreshEntity(pig);
			p.setYRot(0);
			p.setXRot(0);
			p.setYHeadRot(0);
			p.getInventory().clearContent();
			ItemStack s = new ItemStack(g);
			p.setItemInHand(InteractionHand.MAIN_HAND, s);
			Item ammo = Guns.ITEMS.get(g.kind.ammo());
			g.use(l, p, InteractionHand.MAIN_HAND);
			boolean dry = !s.has(Guns.READY);
			for (int n = g.kind.shots() + 5; n > 0; n -= 64) p.getInventory().add(new ItemStack(ammo, Math.min(64, n)));
			g.use(l, p, InteractionHand.MAIN_HAND);
			boolean loading = s.has(Guns.READY) && s.getOrDefault(Guns.LOADED, 0) == 0;
			s.set(Guns.READY, l.getGameTime());
			g.inventoryTick(s, l, p, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
			int in = s.getOrDefault(Guns.LOADED, 0), left = count(p, ammo);
			float was = pig.getHealth();
			int shots;
			if (g.kind.auto()) {
				g.use(l, p, InteractionHand.MAIN_HAND);
				// One second of holding on.
				for (int t = 0; t < 20; t++) g.onUseTick(l, p, s, 72000 - t);
				shots = (int) g.kind.rate();
				p.stopUsingItem();
			} else {
				g.use(l, p, InteractionHand.MAIN_HAND);
				shots = 1;
			}
			float hurt = was - pig.getHealth(), want = Math.min(was, shots * g.kind.damage());
			int used = in - s.getOrDefault(Guns.LOADED, 0);
			check(dry && loading && in == g.kind.shots() && left == 5 && used == shots && Math.abs(hurt - want) <= want * 0.25F + 0.01F, id(g) + " loads " + in + ", shoots " + shots + " in a go and hurts", hurt + " of " + want + ", left " + left + ", used " + used);
			pig.discard();
		}
		done(helper);
	}

	private static void tree(ServerLevel l, BlockPos at, int high, Block log, Block leaf) {
		l.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, high - 2, -2), at.offset(2, high, 2))) l.setBlockAndUpdate(q, leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
		for (int y = 0; y < high; y++) l.setBlockAndUpdate(at.above(y), log.defaultBlockState());
	}

	private static int logs(ServerLevel l, BlockPos at, Block log) {
		int n = 0;
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-3, 0, -3), at.offset(3, 12, 3))) if (l.getBlockState(q).is(log)) n++;
		return n;
	}

	private static void chop(ServerLevel l, ServerPlayer p, BlockPos at) {
		p.gameMode.destroyBlock(at);
	}

	@GameTest(maxTicks = 260)
	public void treesTipOver(GameTestHelper helper) {
		ServerLevel l = helper.getLevel();
		ServerPlayer p = player(helper);
		p.setNoGravity(true);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		BlockPos o = helper.absolutePos(new BlockPos(1, 180, 1)), w = o.offset(0, 25, 0);
		net.minecraft.world.entity.npc.villager.Villager[] who = new net.minecraft.world.entity.npc.villager.Villager[3];
		int[] at = {-5, -5, 3};
		for (int i = 0; i < 2; i++) {
			BlockPos b = i == 0 ? o : w;
			for (BlockPos q : BlockPos.betweenClosed(b.offset(-5, -1, -11), b.offset(5, -1, 5))) l.setBlockAndUpdate(q, Blocks.GRASS_BLOCK.defaultBlockState());
			tree(l, b, 7, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
		}
		// The second tree stands before a wall.
		for (BlockPos q : BlockPos.betweenClosed(w.offset(-3, 0, -3), w.offset(3, 4, -3))) l.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
		for (int i = 0; i < 3; i++) {
			who[i] = net.minecraft.world.entity.EntityType.VILLAGER.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			who[i].setNoAi(true);
			BlockPos b = i == 1 ? w : o;
			who[i].snapTo(b.getX() + 0.5, b.getY(), b.getZ() + 0.5 + at[i], 0, 0);
			l.addFreshEntity(who[i]);
		}
		for (BlockPos b : new BlockPos[]{o, w}) {
			p.teleportTo(b.getX() + 0.5, b.getY(), b.getZ() + 2.5);
			chop(l, p, b);
		}
		helper.runAfterDelay(15, () -> {
			check(who[0].isAlive() && logs(l, o, Blocks.OAK_LOG) == 0, "it takes a moment to fall", who[0].getHealth());
		});
		helper.runAfterDelay(120, () -> {
			check(!who[0].isAlive(), "it crushes whoever it lands on", who[0].getHealth());
			check(who[1].isAlive() && who[1].getHealth() == 20, "a wall stops it", who[1].getHealth());
			check(who[2].getHealth() == 20 && p.getHealth() == 20, "nobody behind it is hurt", who[2].getHealth());
			var wood = l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(16, 6, 16)).stream().filter(e -> e.getItem().is(Items.OAK_LOG)).toList();
			double far = wood.stream().mapToDouble(e -> o.getZ() + 0.5 - e.getZ()).max().orElse(0);
			check(wood.stream().mapToInt(e -> e.getItem().getCount()).sum() == 7 && far > 4 && far < 9, "every log lies where it landed", wood.size() + " piles, the last " + far + " blocks off");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void treesFallInOnePiece(GameTestHelper helper) {
		ServerLevel l = helper.getLevel();
		ServerPlayer p = player(helper);
		BlockPos o = helper.absolutePos(new BlockPos(1, 60, 1));
		p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 2.5);
		p.setNoGravity(true);
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		p.setItemInHand(InteractionHand.MAIN_HAND, axe);
		AABB around = new AABB(o).inflate(14);
		tree(l, o, 6, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
		p.setShiftKeyDown(true);
		chop(l, p, o);
		check(logs(l, o, Blocks.OAK_LOG) == 5, "sneaking takes one block", logs(l, o, Blocks.OAK_LOG));
		p.setShiftKeyDown(false);
		chop(l, p, o.above(3));
		check(logs(l, o, Blocks.OAK_LOG) == 4, "so does cutting higher up", logs(l, o, Blocks.OAK_LOG));
		tree(l, o, 6, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
		l.getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
		int worn = axe.getDamageValue();
		chop(l, p, o);
		check(logs(l, o, Blocks.OAK_LOG) == 0 && axe.getDamageValue() - worn == 6, "cutting the foot brings it all down", "axe wears " + (axe.getDamageValue() - worn));
		// Four trunks: it stands until the last is through.
		BlockPos b = o.offset(0, 25, 0);
		for (int i = 0; i < 4; i++) for (int y = 0; y < 8; y++) l.setBlockAndUpdate(b.offset(i & 1, y, i >> 1), Blocks.DARK_OAK_LOG.defaultBlockState());
		p.teleportTo(b.getX() + 0.5, b.getY(), b.getZ() + 2.5);
		int[] stands = new int[4];
		for (int i = 0; i < 4; i++) {
			chop(l, p, b.offset(i & 1, 0, i >> 1));
			stands[i] = logs(l, b, Blocks.DARK_OAK_LOG);
		}
		check(stands[2] == 29 && stands[3] == 0, "a big one falls once all four trunks are cut", Arrays.toString(stands));
		// A post with planks on it is a house.
		BlockPos h = b.offset(0, 25, 0);
		for (int y = 0; y < 4; y++) l.setBlockAndUpdate(h.above(y), Blocks.OAK_LOG.defaultBlockState());
		l.setBlockAndUpdate(h.offset(1, 2, 0), Blocks.OAK_PLANKS.defaultBlockState());
		p.teleportTo(h.getX() + 0.5, h.getY(), h.getZ() + 2.5);
		chop(l, p, h);
		check(logs(l, h, Blocks.OAK_LOG) == 3, "the post of a house stays", logs(l, h, Blocks.OAK_LOG));
		BlockPos c = h.offset(0, 25, 0);
		for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) l.setBlockAndUpdate(c.offset(x, y, 0), Blocks.SPRUCE_LOG.defaultBlockState());
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 2.5);
		chop(l, p, c.offset(1, 0, 0));
		check(logs(l, c, Blocks.SPRUCE_LOG) == 15, "a wall of logs stays", logs(l, c, Blocks.SPRUCE_LOG));
		helper.runAfterDelay(120, () -> {
			int leaves = 0;
			for (BlockPos q : BlockPos.betweenClosed(o.offset(-3, 0, -3), o.offset(3, 12, 3))) if (l.getBlockState(q).is(Blocks.OAK_LEAVES)) leaves++;
			check(leaves == 0, "and its leaves come down after it", leaves);
			done(helper);
		});
	}
}
