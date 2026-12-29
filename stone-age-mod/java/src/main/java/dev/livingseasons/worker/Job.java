package dev.livingseasons.worker;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * What a hired villager can do, what it carries in its hands, and who sells its egg. Nobody sells those from hunter on:
 * they are survivors, who come along when they are set free and live in a hut of yours.
 */
public enum Job {
	FARMER("farmer", Items.IRON_HOE, VillagerProfession.FARMER),
	BREEDER("breeder", Items.WHEAT, VillagerProfession.SHEPHERD),
	COOK("cook", Items.BREAD, VillagerProfession.BUTCHER),
	HUNTER("hunter", Items.BOW, null),
	HEALER("healer", Items.FERN, null),
	CRAFTER("crafter", Items.FLINT, null),
	TAMER("tamer", Items.LEAD, null),
	/** Free, but without a hut. */
	SURVIVOR("survivor", Items.AIR, null),
	/** Tied up by the ferals. */
	CAPTIVE("captive", Items.AIR, null);

	public final String name;
	public final Item tool;
	public final @Nullable ResourceKey<VillagerProfession> sells;

	Job(String name, Item tool, @Nullable ResourceKey<VillagerProfession> sells) {
		this.name = name;
		this.tool = tool;
		this.sells = sells;
	}

	/** Works for food, not for gold. */
	public boolean survivor() {
		return sells == null;
	}

	/** Has a hut of its own kind. */
	public boolean settles() {
		return survivor() && this != SURVIVOR && this != CAPTIVE;
	}

	static Job of(String name) {
		for (Job j : values()) if (j.name.equals(name)) return j;
		return FARMER;
	}
}
