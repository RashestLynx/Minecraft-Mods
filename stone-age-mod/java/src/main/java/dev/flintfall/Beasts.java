package dev.flintfall;

import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/** Wild animals, and the things that live in the deep. */
public final class Beasts {
    static <T extends Entity> Reg<EntityType<T>> reg(String n, EntityType.EntityFactory<T> f, MobCategory c, float w, float h) { return Flintfall.ENTITIES.register(n, () -> EntityType.Builder.of(f, c).sized(w, h).clientTrackingRange(10).build(Reg.entityKey())); }
    public static final Reg<EntityType<Ringtail>> RINGTAIL = reg("ringtail", Ringtail::new, MobCategory.CREATURE, .6f, .6f);
    public static final Reg<EntityType<Clatterling>> CLATTERLING = reg("clatterling", Clatterling::new, MobCategory.MONSTER, .7f, .5f);
    public static final Reg<EntityType<Watchlight>> WATCHLIGHT = reg("watchlight", Watchlight::new, MobCategory.MONSTER, .8f, 1.2f);
    static {
        egg("ringtail", RINGTAIL, 0x77736c, 0x24211f); egg("clatterling", CLATTERLING, 0x8a5a30, 0xd8a848); egg("watchlight", WATCHLIGHT, 0x3a4a48, 0xffb040);
    }
    static void egg(String n, java.util.function.Supplier<? extends EntityType<? extends Mob>> t, int a, int b) { Flintfall.ITEMS.registerItem(n + "_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(t.get()))); }
    static void init() {}
    static boolean rust(Entity e) { return e instanceof Clatterling || e instanceof Watchlight; }

    /** Shy: bolts from anyone who isn't sneaking. */
    /** Small thief that runs off with food left on the ground. */
    public static class Ringtail extends Animal {
        public Ringtail(EntityType<? extends Ringtail> t, Level l) { super(t, l); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this)); goalSelector.addGoal(1, new PanicGoal(this, 1.6)); goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, 6, 1.1, 1.4, p -> !p.isShiftKeyDown() && !((Player) p).isCreative()));
            goalSelector.addGoal(3, new BreedGoal(this, 1)); goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1)); goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        }
        @Override public void aiStep() {
            super.aiStep(); if (level().isClientSide() || tickCount % 10 != 0) return;
            ItemEntity best = null; for (ItemEntity i : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(9, 3, 9))) if (i.getItem().has(DataComponents.FOOD) && (best == null || distanceToSqr(i) < distanceToSqr(best))) best = i;
            if (best == null) return;
            if (distanceToSqr(best) < 2.2) { best.getItem().shrink(1); if (best.getItem().isEmpty()) best.discard(); else best.setItem(best.getItem().copy()); heal(2); playSound(SoundEvents.FOX_EAT, 1, 1.2f); } else getNavigation().moveTo(best, 1.25);
        }
        @Override public boolean isFood(ItemStack s) { return s.is(Orchard.FRUIT) || s.is(Items.EGG); }
        @Override public AgeableMob getBreedOffspring(ServerLevel l, AgeableMob o) { return RINGTAIL.get().create(l, EntitySpawnReason.BREEDING); }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.FOX_SNIFF; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.FOX_HURT; }
    }
    /** Pack hunter of dry country. Leaves people alone by day unless they look weak. */
    /** Beetles built out of scrap. One is a nuisance; they are never one. */
    public static class Clatterling extends Monster {
        public Clatterling(EntityType<? extends Clatterling> t, Level l) { super(t, l); xpReward = 3; }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this)); goalSelector.addGoal(2, new LeapAtTargetGoal(this, .35f)); goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false)); goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
            targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers()); targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.CHAIN_STEP; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.COPPER_HIT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.COPPER_BREAK; }
    }
    /** A drifting lamp that never fights. When it sees you it opens its shutters and calls for help. */
    public static class Watchlight extends Monster {
        int alarm;
        public Watchlight(EntityType<? extends Watchlight> t, Level l) { super(t, l); setNoGravity(true); xpReward = 12; }
        @Override protected void registerGoals() { goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 20)); targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true)); }
        @Override public void aiStep() {
            super.aiStep(); if (level().isClientSide()) return; BlockPos b = blockPosition(); boolean low = !level().getBlockState(b.below()).getCollisionShape(level(), b.below()).isEmpty() || !level().getBlockState(b.below(2)).getCollisionShape(level(), b.below(2)).isEmpty();
            Vec3 v = getDeltaMovement().scale(.8).add(0, (low && level().getBlockState(b.above(2)).isAir() ? .02 : -.004) + Math.sin(tickCount * .08) * .004, 0);
            if (getTarget() != null && distanceToSqr(getTarget()) > 100) v = v.add(getTarget().position().subtract(position()).normalize().multiply(.015, 0, .015)); setDeltaMovement(v);
            if (getTarget() == null || !hasLineOfSight(getTarget())) { alarm = Math.max(0, alarm - 1); return; }
            if (++alarm == 40 || alarm > 40 && alarm % 200 == 0) ring();
        }
        public int ring() {
            playSound(SoundEvents.BELL_BLOCK, 2.5f, .5f); ServerLevel l = (ServerLevel) level(); int n = l.getEntitiesOfClass(Clatterling.class, getBoundingBox().inflate(24)).size(), made = 0;
            for (int i = 0; i < 12 && made < 2 && n + made < 6; i++) { BlockPos p = blockPosition().offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4); while (p.getY() > getY() - 6 && l.getBlockState(p.below()).isAir()) p = p.below(); if (l.getBlockState(p).isAir() && l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP) && CLATTERLING.get().spawn(l, p, EntitySpawnReason.MOB_SUMMONED) != null) made++; }
            return made;
        }
        @Override public boolean causeFallDamage(double a, float b, DamageSource d) { return false; }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.LANTERN_HIT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.GLASS_BREAK; }
    }

    public static void attributes(Ents e) {
e.put(RINGTAIL.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, .26));
        e.put(CLATTERLING.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, .3).add(Attributes.ATTACK_DAMAGE, 2.5).add(Attributes.ARMOR, 5)); e.put(WATCHLIGHT.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.MOVEMENT_SPEED, .1).add(Attributes.FOLLOW_RANGE, 18).add(Attributes.ARMOR, 6));
    }
    public static void placements(Ents e) {
        var on = SpawnPlacementTypes.ON_GROUND; var hm = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        e.register(RINGTAIL.get(), on, hm, Animal::checkAnimalSpawnRules);
        e.register(CLATTERLING.get(), on, hm, (t, l, r, p, rnd) -> p.getY() < 10 && Monster.checkMonsterSpawnRules(t, l, r, p, rnd)); e.register(WATCHLIGHT.get(), on, hm, (t, l, r, p, rnd) -> p.getY() < 0 && Monster.checkMonsterSpawnRules(t, l, r, p, rnd));
    }
    private Beasts() {}
}
