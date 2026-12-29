package dev.flintfall;

import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

public class SpearEntity extends AbstractArrow {
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(SpearEntity.class, EntityDataSerializers.ITEM_STACK);
    private float damage = 4;
    private boolean hit;
    public SpearEntity(EntityType<? extends SpearEntity> t, Level l) { super(t, l); }
    public SpearEntity(Level l, LivingEntity who, ItemStack s, float dmg) {
        super(Flintfall.SPEAR.get(), who, l, s, null);
        damage = dmg; entityData.set(ITEM, s.copy());
    }
    public ItemStack shown() { return entityData.get(ITEM); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(ITEM, ItemStack.EMPTY); }
    @Override protected ItemStack getDefaultPickupItem() { return new ItemStack(Flintfall.item("flint_spear")); }
    @Override protected EntityHitResult findHitEntity(Vec3 a, Vec3 b) { return hit ? null : super.findHitEntity(a, b); }
    @Override protected void onHitEntity(EntityHitResult r) {
        hit = true;
        Entity o = getOwner();
        DamageSource src = damageSources().trident(this, o == null ? this : o);
        r.getEntity().hurt(src, damage);
        setDeltaMovement(getDeltaMovement().multiply(-0.02, -0.1, -0.02));
        playSound(SoundEvents.TRIDENT_HIT, 1, 1.2f);
    }
    @Override public void addAdditionalSaveData(ValueOutput t) { super.addAdditionalSaveData(t); t.putFloat("spear_damage", damage); t.putBoolean("spear_hit", hit); }
    @Override public void readAdditionalSaveData(ValueInput t) {
        super.readAdditionalSaveData(t); damage = t.getFloatOr("spear_damage", 0); hit = t.getBooleanOr("spear_hit", false); entityData.set(ITEM, getPickupItemStackOrigin().copy());
    }
}
