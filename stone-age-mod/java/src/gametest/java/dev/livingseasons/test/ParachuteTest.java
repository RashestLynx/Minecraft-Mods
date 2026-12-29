package dev.livingseasons.test;

import dev.livingseasons.item.Backpack;
import dev.livingseasons.item.Parachute;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The parachute: made, put on the backpack, colored, opened and closed. */
public class ParachuteTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	@GameTest
	public void aParachuteGoesOnTheBackpackInAnyColor(GameTestHelper h) {
		var l = h.getLevel();
		ItemStack w = new ItemStack(Items.RED_WOOL), s = new ItemStack(Items.STRING), n = ItemStack.EMPTY;
		CraftingInput grid = CraftingInput.of(3, 3, List.of(w, w, w, s, n, s, n, new ItemStack(Items.LEATHER), n));
		check(h, l.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, l).map(r -> r.value().assemble(grid, l.registryAccess()).is(Parachute.PARACHUTE)).orElse(false), "wool, string and leather make one");
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		InteractionHand hand = InteractionHand.MAIN_HAND;
		p.setItemInHand(hand, new ItemStack(Parachute.PARACHUTE));
		p.getItemInHand(hand).use(l, p, hand);
		check(h, p.getItemInHand(hand).is(Parachute.PARACHUTE), "not without a backpack");
		ItemStack pack = new ItemStack(Backpack.BACKPACK);
		new Backpack.Contents(pack).addItem(new ItemStack(Items.FLINT, 9));
		Backpack.wear(p, pack);
		p.getItemInHand(hand).use(l, p, hand);
		check(h, p.getItemInHand(hand).isEmpty() && Backpack.chute(Backpack.worn(p)) == DyeColor.WHITE, "it goes on the one that is worn");
		for (DyeColor c : DyeColor.values()) {
			p.setItemInHand(hand, new ItemStack(DyeItem.byColor(c), 2));
			boolean same = c == DyeColor.WHITE;
			check(h, (Parachute.dye(p, l, hand) == InteractionResult.PASS) == same && Backpack.chute(Backpack.worn(p)) == c && p.getItemInHand(hand).getCount() == (same ? 2 : 1), "dyed " + c.getName());
		}
		ItemStack now = Backpack.worn(p);
		check(h, now.getHoverName().getString().contains("arachute"), "it has a name of its own");
		check(h, now.get(DataComponents.CONTAINER).nonEmptyStream().mapToInt(ItemStack::getCount).sum() == 9, "what was in the backpack still is");
		h.succeed();
	}

	@GameTest(skyAccess = true)
	public void itOpensInTheAirAndCloses(GameTestHelper h) {
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		BlockPos o = h.absolutePos(new BlockPos(2, 0, 2));
		p.setPos(o.getX(), o.getY() + 60, o.getZ());
		p.setOnGround(false);
		ItemStack pack = new ItemStack(Backpack.BACKPACK);
		Backpack.wear(p, pack);
		p.fallDistance = 5;
		press(p);
		check(h, !Parachute.isOpen(p), "a backpack alone does not");
		pack = pack.copy();
		pack.set(DataComponents.BASE_COLOR, DyeColor.BLUE);
		Backpack.wear(p, pack);
		p.fallDistance = 0;
		press(p);
		check(h, !Parachute.isOpen(p), "nor does the jump itself");
		p.fallDistance = 30;
		press(p);
		check(h, Parachute.isOpen(p) && p.fallDistance == 0, "falling, a jump opens it");
		p.fallDistance = 3;
		Parachute.tick(p, false);
		check(h, Parachute.isOpen(p) && p.fallDistance == 0, "one does not fall under it");
		Parachute.tick(p, true);
		check(h, !Parachute.isOpen(p), "sneaking lets go");
		p.fallDistance = 3;
		press(p);
		p.setOnGround(true);
		p.fallDistance = 1;
		Parachute.tick(p, false);
		check(h, !Parachute.isOpen(p) && p.fallDistance == 0, "it closes on the ground, and nothing hurts");
		Vec3 v = new Vec3(0, -2.5, 0);
		double worst = 0;
		for (int i = 0; i < 100; i++) {
			Vec3 next = Parachute.drift(v.add(0, -0.08, 0), 0, 0);
			if (i > 10) worst = Math.max(worst, next.distanceTo(v));
			v = next;
		}
		check(h, v.y > -0.3 && v.y < -0.1 && v.z > 0.2 && Math.abs(v.x) < 1e-6 && worst < 0.05, "down slowly and ahead, smoothly: " + v + " " + worst);
		h.succeed();
	}

	private static void press(Player p) {
		Parachute.open(p);
	}
}
