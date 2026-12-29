package dev.flintfall;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/** Notes kept with a player: food groups, class, steadiness. */
public final class Data {
    private static final AttachmentType<CompoundTag> NOTES = AttachmentRegistry.create(Flintfall.id("notes"), b -> b.persistent(CompoundTag.CODEC).initializer(CompoundTag::new).copyOnDeath());
    static CompoundTag of(Entity e) { return e.getAttachedOrCreate(NOTES); }
    static void init() {}
    private Data() {}
}
