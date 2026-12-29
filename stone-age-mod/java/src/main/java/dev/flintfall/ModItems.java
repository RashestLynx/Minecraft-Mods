package dev.flintfall;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class ModItems {
    /** Uses up one point of durability when the tool is an ingredient, instead of eating it. */
    public static ItemStack worn(ItemStack s) {
        ItemStack r = s.copyWithCount(1);
        r.setDamageValue(r.getDamageValue() + 1);
        return r.getDamageValue() >= r.getMaxDamage() ? ItemStack.EMPTY : r;
    }
    public static final net.minecraft.tags.TagKey<Item> CHOPPERS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("choppers"));
    public static class Chopper extends AxeItem {
        public Chopper(ToolMaterial t, float damage, float speed, Properties p) { super(t, damage, speed, p); }
        @Override public ItemStack getRecipeRemainder(ItemStack s) { return worn(s); }
    }
    public static class Hammer extends Item {
        final ToolMaterial tier; public Hammer(ToolMaterial t, Properties p) { super(p); tier = t; }
        @Override public ItemStack getRecipeRemainder(ItemStack s) { return worn(s); }
    }
    /** Stab with it, or hold right-click and let go to throw. */
    public static class Spear extends Item {
        final ToolMaterial tier; public Spear(ToolMaterial t, Properties p) { super(p); tier = t; }
        @Override public ItemUseAnimation getUseAnimation(ItemStack s) { return ItemUseAnimation.SPEAR; }
        @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 72000; }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            p.startUsingItem(h);
            return InteractionResult.CONSUME;
        }
        @Override public boolean releaseUsing(ItemStack s, Level l, LivingEntity e, int left) {
            if (!(e instanceof Player p) || getUseDuration(s, e) - left < 10) return false;
            if (!l.isClientSide()) {
                s.hurtAndBreak(2, p, (p.getUsedItemHand()).asEquipmentSlot());
                if (s.isEmpty()) return false;
                SpearEntity t = new SpearEntity(l, p, s.copyWithCount(1), 4 + tier.attackDamageBonus());
                t.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 1.8f, 1);
                if (p.hasInfiniteMaterials()) t.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                l.addFreshEntity(t);
                l.playSound(null, t, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7f, 1.2f);
            }
            if (!p.hasInfiniteMaterials()) s.shrink(1);
            return true;
        }
    }
    public static class Poultice extends Item {
        final float heal;
        public Poultice(Properties p, float h) { super(p); heal = h; }
        @Override public ItemUseAnimation getUseAnimation(ItemStack s) { return ItemUseAnimation.BRUSH; }
        @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 40; }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            if (p.getHealth() >= p.getMaxHealth() && !p.hasEffect(dev.livingseasons.care.Wounds.BLEEDING) && !p.hasEffect(dev.livingseasons.care.Wounds.INFECTION)) return InteractionResult.PASS;
            p.startUsingItem(h);
            return InteractionResult.CONSUME;
        }
        @Override public ItemStack finishUsingItem(ItemStack s, Level l, LivingEntity e) {
            if (!l.isClientSide()) { e.removeEffect(dev.livingseasons.care.Wounds.BLEEDING); if (heal < 6) e.removeEffect(dev.livingseasons.care.Wounds.INFECTION); e.heal(heal); e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0)); }
            s.consume(1, e);
            return s;
        }
    }
    public static class Vessel extends Item {
        public Vessel(Properties p) { super(p); }
        @Override public void appendHoverText(ItemStack s, TooltipContext c, net.minecraft.world.item.component.TooltipDisplay td, java.util.function.Consumer<Component> out, TooltipFlag f) { Component d = describe(s); if (d != null) out.accept(d); }
        static Component crucible(Flintfall.Melt m) {
            var o = Component.empty(); boolean any = false;
            for (int i = 0; i < 6; i++) if (m.parts().get(i) > 0) { if (any) o.append(", "); any = true; o.append(Component.translatable("metal.flintfall." + Flintfall.PURE.get(i))).append(" " + m.parts().get(i)); }
            return Flintfall.msg("crucible", o, m.total());
        }
        static Component describe(ItemStack s) {
            var m = s.get(Flintfall.MELT.get());
            if (m != null && m.total() > 0) return m.molten() && m.metal() != null
                ? Flintfall.msg("molten", Component.translatable("metal.flintfall." + m.metal()), m.total() / 10) : crucible(m);
            var w = s.get(Flintfall.STEW.get());
            if (w != null && w.servings() > 0) return Flintfall.msg("pot_ready", w.servings());
            if (w != null && w.count() > 0) return Flintfall.msg("pot", w.count());
            return null;
        }
    }
    private ModItems() {}
}
