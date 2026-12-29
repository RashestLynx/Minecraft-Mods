package dev.flintfall;

import java.util.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.*;

/** Chapter two: the Loom Hall, its three braziers and the Pale Weaver who spins the cold. */
public final class Frost {
    public static final TagKey<Structure> LOOM_HALL = TagKey.create(Registries.STRUCTURE, Flintfall.id("loom_hall"));
    public static final Reg<EntityType<Weaver>> WEAVER = Flintfall.ENTITIES.register("pale_weaver", () -> EntityType.Builder.of(Weaver::new, MobCategory.MONSTER).sized(1.1f, 2.9f).fireImmune().clientTrackingRange(12).build(Reg.entityKey()));
    static BlockBehaviour.Properties p(MapColor c) { return Reg.props().mapColor(c).noOcclusion(); }
    public static final Reg<Brazier> BRAZIER = Flintfall.BLOCKS.register("ember_brazier", () -> new Brazier(p(MapColor.METAL).strength(-1, 3600000).noLootTable().sound(SoundType.COPPER).lightLevel(s -> s.getValue(ModBlocks.LIT) ? 15 : 0)));
    public static final Reg<Cocoon> COCOON = Flintfall.BLOCKS.register("frozen_cocoon", () -> new Cocoon(p(MapColor.ICE).strength(-1, 3600000).noLootTable().sound(SoundType.GLASS).lightLevel(s -> 5)));
    public static final Reg<Dial> DIAL = Flintfall.BLOCKS.register("season_dial", () -> new Dial(p(MapColor.GOLD).strength(2).sound(SoundType.COPPER).lightLevel(s -> 7)));
    static {
        for (var b : List.of(BRAZIER, COCOON, DIAL)) Flintfall.ITEMS.registerSimpleBlockItem(b);
        Flintfall.ITEMS.registerItem("ember_seed", q -> new Item(q.stacksTo(16).rarity(Rarity.RARE).fireResistant())); Flintfall.ITEMS.registerItem("weavers_thread", q -> new Item(q.rarity(Rarity.EPIC)));
        Flintfall.ITEMS.registerItem("pale_weaver_spawn_egg", q -> new SpawnEggItem(q.spawnEgg(WEAVER.get())));
        Flintfall.ITEMS.registerItem("thread_cloak", q -> new Item(q.humanoidArmor(Flintfall.CLOAK_ARMOR, ArmorType.CHESTPLATE).durability(700).rarity(Rarity.EPIC)));
    }
    static void init() {}

    /** Holds an ember seed for good once given one; the Weaver can only snuff the flame. */
    public static class Brazier extends Block {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty SEED = net.minecraft.world.level.block.state.properties.BooleanProperty.create("seed");
        Brazier(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ModBlocks.LIT, false).setValue(SEED, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ModBlocks.LIT, SEED); }
        @Override protected InteractionResult useItemOn(ItemStack i, BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult hit) {
            if (h != InteractionHand.MAIN_HAND || s.getValue(ModBlocks.LIT)) return InteractionResult.PASS;
            boolean seed = s.getValue(SEED); if (!seed && !i.is(Flintfall.item("ember_seed"))) { if (!l.isClientSide()) pl.displayClientMessage(Flintfall.msg("brazier"), true); return InteractionResult.SUCCESS; }
            if (!l.isClientSide()) {
                if (!seed) i.consume(1, pl); l.setBlock(p, s.setValue(SEED, true).setValue(ModBlocks.LIT, true), 3); ModBlocks.sound(l, p, SoundEvents.FIRECHARGE_USE, .8f);
                if (lit((ServerLevel) l, p, 20).size() >= 3) for (BlockPos q : BlockPos.betweenClosed(p.offset(-20, -8, -20), p.offset(20, 8, 20))) if (l.getBlockState(q).is(COCOON.get())) { hatch((ServerLevel) l, q.immutable()); break; }
            }
            return InteractionResult.SUCCESS;
        }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, net.minecraft.util.RandomSource r) { if (s.getValue(ModBlocks.LIT)) for (int i = 0; i < 2; i++) l.addParticle(ParticleTypes.FLAME, p.getX() + .3 + r.nextDouble() * .4, p.getY() + 1, p.getZ() + .3 + r.nextDouble() * .4, 0, .04, 0); }
    }
    public static List<BlockPos> lit(Level l, BlockPos c, int r) { List<BlockPos> o = new ArrayList<>(); for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -8, -r), c.offset(r, 8, r))) { BlockState s = l.getBlockState(q); if (s.is(BRAZIER.get()) && s.getValue(ModBlocks.LIT)) o.add(q.immutable()); } return o; }
    public static Weaver hatch(ServerLevel l, BlockPos p) {
        l.removeBlock(p, false); l.levelEvent(2001, p, Block.getId(Blocks.BLUE_ICE.defaultBlockState())); Weaver w = WEAVER.get().spawn(l, p, EntitySpawnReason.TRIGGERED); if (w != null) { w.home = p; Wilds.tell(l, "weaver"); l.playSound(null, p, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 3, .4f); } return w;
    }
    public static class Cocoon extends Block {
        Cocoon(Properties p) { super(p); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) { if (!l.isClientSide()) pl.displayClientMessage(Flintfall.msg("cocoon", lit(l, p, 20).size()), true); return InteractionResult.SUCCESS; }
    }
    /** Turns the year to the next season. */
    public static class Dial extends Block {
        Dial(Properties p) { super(p); }
        @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, net.minecraft.world.phys.shapes.CollisionContext c) { return box(1, 0, 1, 15, 8, 15); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (l instanceof ServerLevel sl && l.dimension() == Level.OVERWORLD) {
                if (!pl.isSecondaryUseActive()) pl.displayClientMessage(Flintfall.msg("dial", Component.translatable("season.flintfall." + List.of("spring", "summer", "autumn", "winter").get(Wilds.season(l)))), true); else { turn(sl); ModBlocks.sound(l, p, SoundEvents.BEACON_POWER_SELECT, .7f); }
            }
            return InteractionResult.SUCCESS;
        }
        /** Same time of day, first day of the next season. */
        public static void turn(ServerLevel l) { dev.livingseasons.world.SeasonEngine.setYear((Wilds.season(l) + 1) % 4); }
    }

    /** Floats, throws ice, and puts out the braziers. She can hardly be hurt unless at least two are burning. */
    public static class Weaver extends Monster {
        final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.flintfall.pale_weaver"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
        public BlockPos home;
        public Weaver(EntityType<? extends Weaver> t, Level l) { super(t, l); xpReward = 200; setNoGravity(true); setPersistenceRequired(); }
        @Override protected void registerGoals() { goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 30)); targetSelector.addGoal(1, new HurtByTargetGoal(this)); targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false)); }
        BlockPos home() { return home == null ? home = blockPosition() : home; }
        public boolean exposed() { return lit(level(), home(), 20).size() >= 2; }
        @Override public boolean hurtServer(ServerLevel on, DamageSource s, float a) {
            if (!s.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && !exposed()) { a *= .1f; if (s.getEntity() instanceof Player p) p.displayClientMessage(Flintfall.msg("weaver_shield"), true); playSound(SoundEvents.AMETHYST_BLOCK_HIT, 1, 1.6f); }
            return super.hurtServer(on, s, a);
        }
        @Override protected void customServerAiStep(ServerLevel sl) {
            super.customServerAiStep(sl); ServerLevel l = (ServerLevel) level(); bar.setProgress(getHealth() / getMaxHealth()); LivingEntity t = getTarget(); boolean rage = getHealth() < getMaxHealth() / 2;
            Vec3 want = t == null ? Vec3.atBottomCenterOf(home()).add(0, 1.5, 0) : t.position().add(position().subtract(t.position()).multiply(1, 0, 1).normalize().yRot(.5f).scale(8)).add(0, 1.6 + Math.sin(tickCount * .05), 0);
            if (want.distanceToSqr(Vec3.atCenterOf(home())) > 200) want = Vec3.atCenterOf(home()); Vec3 d = want.subtract(position()); setDeltaMovement(getDeltaMovement().scale(.85).add(d.normalize().scale(Math.min(.05, d.length() * .02))));
            if (tickCount % 20 == 0) { l.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.5, getZ(), 14, 1.5, 1, 1.5, .02); for (Player p : l.getEntitiesOfClass(Player.class, getBoundingBox().inflate(2.5))) { p.hurt(damageSources().freeze(), 3); chill(p, 60); } }
            if (tickCount % 240 == 0) { var on = lit(l, home(), 20); if (!on.isEmpty()) { BlockPos b = on.get(random.nextInt(on.size())); l.setBlock(b, l.getBlockState(b).setValue(ModBlocks.LIT, false), 3); l.playSound(null, b, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, .6f); Wilds.tell(l, "snuffed"); } }
            if (t == null) return;
            if (tickCount % (rage ? 45 : 65) == 0 && hasLineOfSight(t)) { for (int i = -1; i <= 1; i++) throwIce(t, i * .16f); if (rage) for (int i = -2; i <= 2; i += 4) throwIce(t, i * .16f); playSound(SoundEvents.SNOWBALL_THROW, 1.5f, .5f); }
            if (tickCount % 200 == 100 && t.onGround() && l.getBlockState(t.blockPosition()).isAir()) l.setBlock(t.blockPosition(), Blocks.COBWEB.defaultBlockState(), 3);
        }
        void throwIce(LivingEntity t, float turn) { Snowball s = new Ice(level(), this); Vec3 v = t.getEyePosition().subtract(0, .5, 0).subtract(s.position()).yRot(turn); s.shoot(v.x, v.y + v.horizontalDistance() * .06, v.z, 1.35f, 1); level().addFreshEntity(s); }
        static void chill(LivingEntity e, int n) { e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 60, e.getTicksFrozen() + n)); }
        @Override public void die(DamageSource s) {
            super.die(s); if (!(level() instanceof ServerLevel l)) return; var st = Wilds.Storm.get(l); st.thawed = true; st.setDirty(); Wilds.tell(l, "weaver_dead");
            for (ServerPlayer q : l.players()) if (q.distanceToSqr(this) < 4096) { var a = l.getServer().getAdvancements().get(Flintfall.id("guide/thaw")); if (a != null) q.getAdvancements().award(a, "done"); }
        }
        @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); bar.addPlayer(p); }
        @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }
        @Override public boolean causeFallDamage(double a, float b, DamageSource d) { return false; }
        @Override public void addAdditionalSaveData(ValueOutput t) { super.addAdditionalSaveData(t); t.putLong("home", home().asLong()); }
        @Override public void readAdditionalSaveData(ValueInput t) { super.readAdditionalSaveData(t); if (t.contains("home")) home = BlockPos.of(t.getLongOr("home", 0)); }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.PLAYER_HURT_FREEZE; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.GLASS_BREAK; }
        @Override public float getVoicePitch() { return .5f; }
    }
    static class Ice extends Snowball {
        Ice(Level l, Weaver w) { super(l, w, new ItemStack(Items.ICE)); }
        @Override protected void onHitEntity(EntityHitResult r) {
            super.onHitEntity(r); if (level() instanceof ServerLevel l && r.getEntity() instanceof LivingEntity t && t != getOwner()) { t.hurtServer(l, damageSources().thrown(this, getOwner()), 5); Weaver.chill(t, 70); }
        }
    }
    public static void attributes(Ents e) { e.put(WEAVER.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 240).add(Attributes.ARMOR, 6).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, .8)); }
    private Frost() {}
}
