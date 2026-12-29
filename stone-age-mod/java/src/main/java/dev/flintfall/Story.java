package dev.flintfall;

import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.*;
import net.minecraft.world.phys.BlockHitResult;

/** Traders, the Great Engine and its Warden. Ruins and journal pages are data files. */
public final class Story {
    public static final TagKey<Structure> VAULT = TagKey.create(Registries.STRUCTURE, Flintfall.id("vault"));
    public static final Reg<EntityType<Trader>> TRADER = Flintfall.ENTITIES.register("trader", () -> EntityType.Builder.of(Trader::new, MobCategory.MISC).sized(.6f, 1.9f).clientTrackingRange(10).build(Reg.entityKey()));
    public static final Reg<EntityType<Warden>> WARDEN = Flintfall.ENTITIES.register("rust_warden", () -> EntityType.Builder.of(Warden::new, MobCategory.MONSTER).sized(.7f, 1.95f).fireImmune().clientTrackingRange(12).build(Reg.entityKey()));
    public static final Reg<Engine> ENGINE = Flintfall.BLOCKS.register("great_engine", () -> new Engine(Reg.props().mapColor(MapColor.METAL).strength(-1, 3600000).noLootTable().sound(SoundType.COPPER).noOcclusion().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 15 : 3)));
    public static final Reg<Ward> WARD = Flintfall.BLOCKS.register("storm_ward", () -> new Ward(Reg.props().mapColor(MapColor.GOLD).strength(2).sound(SoundType.COPPER).noOcclusion().lightLevel(s -> 9)));
    public static final Reg<Block> CRACKED = Flintfall.BLOCKS.register("cracked_vessel", () -> new Block(Reg.props().mapColor(MapColor.TERRACOTTA_ORANGE).strength(.3f).sound(SoundType.DECORATED_POT).noOcclusion()));
    public static final Supplier<BlockEntityType<EngineBE>> ENGINE_BE = Flintfall.BES.register("great_engine", () -> Reg.be(EngineBE::new, ENGINE.get()));
    static {
        for (var b : List.of(ENGINE, WARD, CRACKED)) Flintfall.ITEMS.registerSimpleBlockItem(b);
        Flintfall.ITEMS.registerItem("engine_heart", p -> new Item(p.stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
        Flintfall.ITEMS.registerItem("trader_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(TRADER.get())));
        Flintfall.ITEMS.registerItem("rust_warden_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(WARDEN.get())));
    }
    static void init() {}
    public static void attributes(Ents e) {
        e.put(TRADER.get(), Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, .45).add(Attributes.MAX_HEALTH, 40));
        e.put(WARDEN.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 160).add(Attributes.MOVEMENT_SPEED, .25).add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ARMOR, 8).add(Attributes.KNOCKBACK_RESISTANCE, .9).add(Attributes.ATTACK_KNOCKBACK, 1.2).add(Attributes.SCALE, 1.7).add(Attributes.STEP_HEIGHT, 1));
    }

    // ---- traders ----
    public static final List<String> KINDS = List.of("farmer", "smith", "tailor", "treasure");
    public static class Trader extends AbstractVillager {
        static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Trader.class, EntityDataSerializers.INT);
        long restock;
        public Trader(EntityType<? extends Trader> t, Level l) { super(t, l); entityData.set(KIND, random.nextInt(KINDS.size())); setPersistenceRequired(); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(KIND, 0); }
        public int kind() { return Math.floorMod(entityData.get(KIND), KINDS.size()); }
        public void kind(int k) { entityData.set(KIND, k); offers = null; }
        @Override protected Component getTypeName() { return Component.translatable("entity.flintfall.trader." + KINDS.get(kind())); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this)); goalSelector.addGoal(1, new TradeWithPlayerGoal(this)); goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this)); goalSelector.addGoal(2, new PanicGoal(this, .6));
            goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, .5)); goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, .4)); goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 6));
        }
        @Override public void aiStep() { super.aiStep(); if (!level().isClientSide() && !hasHome()) setHomeTo(blockPosition(), 6); }
        @Override public InteractionResult mobInteract(Player p, InteractionHand h) {
            if (p.getItemInHand(h).getItem() instanceof SpawnEggItem || !isAlive() || isTrading()) return super.mobInteract(p, h);
            if (!level().isClientSide()) {
                long now = level().getGameTime();
                if (offers != null && now >= restock) { for (MerchantOffer o : offers) o.resetUses(); restock = now + 72000; }
                if (getOffers().isEmpty()) return InteractionResult.CONSUME;
                setTradingPlayer(p); openTradingScreen(p, getDisplayName(), 1);
            }
            return InteractionResult.SUCCESS;
        }
        @Override public boolean showProgressBar() { return false; }
        @Override protected void rewardTradeXp(MerchantOffer o) { }
        @Override public AgeableMob getBreedOffspring(ServerLevel l, AgeableMob o) { return null; }
        @Override public boolean removeWhenFarAway(double d) { return false; }
        static Item it(String n) { return n.contains(":") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(n)) : Flintfall.item(n); }
        void buy(String n, int c, int gears) { offers.add(new MerchantOffer(new ItemCost(it(n), c), new ItemStack(it("rusty_gear"), gears), 8, 0, 0)); }
        void sell(String n, int c, int gears) { offers.add(new MerchantOffer(new ItemCost(it("rusty_gear"), gears), new ItemStack(it(n), c), 5, 0, 0)); }
        @Override protected void updateTrades(ServerLevel sl) {
            if (offers == null) offers = new MerchantOffers();
            restock = level().getGameTime() + 72000;
            switch (kind()) {
                case 0 -> { buy("minecraft:wheat", 16, 2); buy("cheese", 3, 2); buy("cider_jug", 1, 2); buy("pickled_vegetables", 6, 2); sell("flax_seeds", 4, 1); sell("minecraft:pumpkin_seeds", 3, 1); sell("minecraft:apple", 6, 1); sell("salt", 6, 1); sell("skep", 1, 4); }
                case 1 -> { buy("copper_plate", 2, 2); buy("silver_ingot", 1, 4); buy("minecraft:gold_ingot", 1, 5); buy("minecraft:charcoal", 16, 1); sell("tin_nugget", 5, 2); sell("zinc_nugget", 5, 2); sell("bismuth_nugget", 5, 2); sell("minecraft:raw_iron", 4, 4); sell("bronze_hammer", 1, 9); }
                case 2 -> { buy("linen", 4, 3); buy("minecraft:leather", 3, 3); buy("minecraft:string", 12, 1); sell("linen_sack", 1, 5); sell("linen_chestplate", 1, 8); sell("linen_bandage", 3, 2); sell("minecraft:white_wool", 4, 2); sell("backpack", 1, 16); }
                default -> { buy("electrum_ingot", 1, 7); buy("spirits_jug", 1, 4); buy("blue_cheese", 3, 3); sell("bronze_chisel", 1, 8); sell("brass_lantern", 2, 4); sell("chrono_gear", 1, 14); map(VAULT, "vault_map", 12); map(Frost.LOOM_HALL, "loom_map", 18); }
            }
        }
        void map(TagKey<Structure> what, String name, int gears) {
            if (!(level() instanceof ServerLevel l) || !l.getServer().getWorldData().worldGenOptions().generateStructures()) return;
            BlockPos b = l.findNearestMapStructure(what, blockPosition(), 60, false); if (b == null) return;
            ItemStack m = MapItem.create(l, b.getX(), b.getZ(), (byte) 2, true, true); MapItem.renderBiomePreviewMap(l, m);
            MapItemSavedData.addTargetDecoration(m, b, "+", MapDecorationTypes.RED_X); m.set(DataComponents.ITEM_NAME, Component.translatable("item.flintfall." + name));
            offers.add(new MerchantOffer(new ItemCost(it("rusty_gear"), gears), m, 3, 0, 0));
        }
        /** New land saves the traders in it while it is still being made. Looking for their maps then would wait for that same land forever, so they get their goods when somebody first asks. */
        private boolean saves;
        @Override public MerchantOffers getOffers() { return offers == null && saves ? new MerchantOffers() : super.getOffers(); }
        @Override public void addAdditionalSaveData(ValueOutput t) { saves = true; try { super.addAdditionalSaveData(t); } finally { saves = false; } t.putInt("Kind", kind()); t.putLong("Restock", restock); }
        @Override public void readAdditionalSaveData(ValueInput t) { super.readAdditionalSaveData(t); if (t.contains("Kind")) entityData.set(KIND, t.getIntOr("Kind", 0)); restock = t.getLongOr("Restock", 0); }
        @Override protected SoundEvent getAmbientSound() { return isTrading() ? SoundEvents.WANDERING_TRADER_TRADE : SoundEvents.WANDERING_TRADER_AMBIENT; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.WANDERING_TRADER_HURT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.WANDERING_TRADER_DEATH; }
    }

    // ---- the warden ----
    public static class Warden extends Wilds.Rustwalker {
        final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.flintfall.rust_warden"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
        boolean called;
        public Warden(EntityType<? extends Warden> t, Level l) { super(t, l); xpReward = 120; setPersistenceRequired(); }
        @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); bar.addPlayer(p); }
        @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }
        @Override protected void customServerAiStep(ServerLevel sl) {
            super.customServerAiStep(sl); bar.setProgress(getHealth() / getMaxHealth());
            if (!called && getHealth() < getMaxHealth() / 2) { called = true; for (int i = 0; i < 3; i++) Wilds.RUSTWALKER.get().spawn((ServerLevel) level(), blockPosition().offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2), EntitySpawnReason.MOB_SUMMONED); playSound(SoundEvents.RAVAGER_ROAR, 2, .6f); }
            // Every five seconds it slams the ground.
            if (tickCount % 100 == 0 && getTarget() != null && distanceToSqr(getTarget()) < 49) {
                ((ServerLevel) level()).sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, getX(), getY() + .3, getZ(), 8, 2, .1, 2, 0); playSound(SoundEvents.ANVIL_LAND, 1.5f, .5f);
                for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(4, 1, 4))) if (p.onGround() && p.hurtServer((ServerLevel) level(), damageSources().mobAttack(this), 5)) { p.push(0, .6, 0); p.hurtMarked = true; }
            }
        }
        @Override public float getVoicePitch() { return .35f; }
        @Override public void addAdditionalSaveData(ValueOutput t) { super.addAdditionalSaveData(t); t.putBoolean("called", called); }
        @Override public void readAdditionalSaveData(ValueInput t) { super.readAdditionalSaveData(t); called = t.getBooleanOr("called", false); }
    }

    // ---- the engine ----
    public static final List<String> PARTS = List.of("brass_plate", "black_bronze_plate", "electrum_plate", "steel_plate");
    public static class Engine extends ModBlocks.Worksite {
        Engine(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ModBlocks.LIT, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ModBlocks.LIT); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new EngineBE(p, s); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof EngineBE b) b.click(p, held); }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, net.minecraft.util.RandomSource r) { if (s.getValue(ModBlocks.LIT)) for (int i = 0; i < 3; i++) l.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, p.getX() + r.nextDouble(), p.getY() + 1, p.getZ() + r.nextDouble(), 0, .08, 0); }
    }
    public static class EngineBE extends ModBlocks.SyncedBE {
        int parts; boolean woken;
        public EngineBE(BlockPos p, BlockState s) { super(ENGINE_BE.get(), p, s); }
        void click(Player p, ItemStack s) {
            ServerLevel l = (ServerLevel) level;
            if (getBlockState().getValue(ModBlocks.LIT)) { p.displayClientMessage(Flintfall.msg("engine_runs"), true); return; }
            for (int i = 0; i < 4; i++) if ((parts & 1 << i) == 0 && s.is(Flintfall.item(PARTS.get(i)))) {
                parts |= 1 << i; s.consume(1, p); ModBlocks.sound(l, worldPosition, SoundEvents.ANVIL_USE, .7f); sync();
                if (parts == 15 && !woken) wake(l, p);
                else p.displayClientMessage(Flintfall.msg("engine_parts", Integer.bitCount(parts)), true);
                return;
            }
            if (parts == 15 && s.is(Flintfall.item("engine_heart"))) {
                s.consume(1, p); l.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, true), 3);
                Wilds.Storm st = Wilds.Storm.get(l); st.calm = true; st.ends = 0; st.next = 0; st.setDirty();
                l.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3, .6f); Wilds.tell(l, "engine_restored");
                for (ServerPlayer q : l.players()) if (q.distanceToSqr(worldPosition.getCenter()) < 4096) { var a = l.getServer().getAdvancements().get(Flintfall.id("guide/ending")); if (a != null) q.getAdvancements().award(a, "done"); }
                return;
            }
            StringJoiner need = new StringJoiner(", "); for (int i = 0; i < 4; i++) if ((parts & 1 << i) == 0) need.add(new ItemStack(Flintfall.item(PARTS.get(i))).getHoverName().getString());
            p.displayClientMessage(parts == 15 ? Flintfall.msg("engine_heart") : Flintfall.msg("engine_needs", need.toString()), true);
        }
        void wake(ServerLevel l, Player p) {
            BlockPos at = worldPosition.relative(p.getDirection().getOpposite(), 4);
            for (int i = 0; i < 4 && !l.getBlockState(at).isAir(); i++) at = at.above();
            if (WARDEN.get().spawn(l, at, EntitySpawnReason.TRIGGERED) == null) return;
            woken = true; setChanged(); Wilds.tell(l, "warden"); l.playSound(null, at, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5f, .7f);
        }
        @Override List<ItemStack> contents() { return List.of(); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("parts", parts); t.putBoolean("woken", woken); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); parts = t.getIntOr("parts", 0); woken = t.getBooleanOr("woken", false); }
    }
    /** Keeps rustwalkers from appearing within 48 blocks. */
    public static class Ward extends Block {
        Ward(Properties p) { super(p); }
        @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, net.minecraft.world.phys.shapes.CollisionContext c) { return box(3, 0, 3, 13, 14, 13); }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState o, boolean m) { if (l instanceof ServerLevel sl && l.dimension() == Level.OVERWORLD) { var st = Wilds.Storm.get(sl); st.wards.add(p.asLong()); st.setDirty(); } }
        @Override protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel sl, BlockPos p, boolean m) { if (sl.dimension() == Level.OVERWORLD) { var st = Wilds.Storm.get(sl); st.wards.remove(p.asLong()); st.setDirty(); } super.affectNeighborsAfterRemoval(s, sl, p, m); }
    }
    private Story() {}
}
