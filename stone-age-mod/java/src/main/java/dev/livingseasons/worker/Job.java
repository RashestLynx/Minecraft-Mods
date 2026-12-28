package dev.livingseasons.worker;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** What a hired villager can do, what it carries in its hands, and who sells its egg. */
public enum Job {
	FARMER("farmer", Items.IRON_HOE, VillagerProfession.FARMER),
	BREEDER("breeder", Items.WHEAT, VillagerProfession.SHEPHERD),
	COOK("cook", Items.BREAD, VillagerProfession.BUTCHER);

	public final String name;
	public final Item tool;
	public final ResourceKey<VillagerProfession> sells;

	Job(String name, Item tool, ResourceKey<VillagerProfession> sells) {
		this.name = name;
		this.tool = tool;
		this.sells = sells;
	}

	static Job of(String name) {
		for (Job j : values()) if (j.name.equals(name)) return j;
		return FARMER;
	}
}
