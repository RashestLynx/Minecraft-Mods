package dev.livingseasons.metal;

import dev.livingseasons.gun.Guns;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Players see the window of a crafting table. Only the server knows that more can be made here. */
public class GunsmithMenu extends CraftingMenu {
	private final ContainerLevelAccess where;

	public GunsmithMenu(int id, Inventory inventory, ContainerLevelAccess where) {
		super(id, inventory, where);
		this.where = where;
	}

	@Override
	public void slotsChanged(Container c) {
		super.slotsChanged(c);
		if (!getResultSlot().getItem().isEmpty() || !(owner() instanceof ServerPlayer player)) return;
		var in = craftSlots.asCraftInput();
		var level = player.level();
		var recipe = level.recipeAccess().getRecipeFor(Metals.GUNSMITHING, in, level);
		ItemStack out = recipe.map(r -> r.value().assemble(in, level.registryAccess())).orElseGet(() -> Guns.join(craftSlots.getItems()));
		if (out.isEmpty()) return;
		resultSlots.setRecipeUsed(recipe.orElse(null));
		resultSlots.setItem(0, out);
		setRemoteSlot(0, out);
		player.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, out));
	}

	/** Attachments that come off a gun go back to the player. */
	@Override
	protected Slot addResultSlot(Player player, int x, int y) {
		return addSlot(new ResultSlot(player, craftSlots, resultSlots, 0, x, y) {
			@Override
			public void onTake(Player p, ItemStack taken) {
				var left = Guns.leftover(craftSlots.getItems());
				super.onTake(p, taken);
				left.forEach(s -> p.getInventory().placeItemBackInInventory(s));
			}
		});
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(where, player, Metals.GUNSMITH_TABLE);
	}
}
