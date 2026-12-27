package dev.livingseasons.metal;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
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
		if (recipe.isEmpty()) return;
		ItemStack out = recipe.get().value().assemble(in, level.registryAccess());
		resultSlots.setRecipeUsed(recipe.get());
		resultSlots.setItem(0, out);
		setRemoteSlot(0, out);
		player.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, out));
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(where, player, Metals.GUNSMITH_TABLE);
	}
}
