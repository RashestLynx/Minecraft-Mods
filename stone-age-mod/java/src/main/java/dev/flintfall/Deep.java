package dev.flintfall;

import com.mojang.serialization.Codec;
import net.minecraft.world.entity.monster.spider.Spider;
import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.*;
import net.minecraft.world.phys.*;

/** Soil, diet, panning, classes, steadiness, rifts, waygates and more creatures. */
public final class Deep {
    
    public static final Rule SOIL = new Rule(c -> c.soil), DIET = new Rule(c -> c.diet), STEADY = new Rule(c -> c.steadiness), RIFTS = new Rule(c -> c.rifts);
    public static final Supplier<DataComponentType<Integer>> PAN = Flintfall.COMPONENTS.register("pan_load", () -> DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Reg<EntityType<Rift>> RIFT = Flintfall.ENTITIES.register("rift", () -> EntityType.Builder.<Rift>of(Rift::new, MobCategory.MISC).sized(1.6f, 2.6f).fireImmune().clientTrackingRange(8).updateInterval(20).build(Reg.entityKey()));
    public static final Reg<EntityType<Bear>> BEAR = Flintfall.ENTITIES.register("brown_bear", () -> EntityType.Builder.of(Bear::new, MobCategory.CREATURE).sized(1.4f, 1.4f).clientTrackingRange(10).build(Reg.entityKey()));
    public static final Reg<EntityType<Mite>> MITE = Flintfall.ENTITIES.register("rust_mite", () -> EntityType.Builder.of(Mite::new, MobCategory.MONSTER).sized(.8f, .5f).clientTrackingRange(8).build(Reg.entityKey()));
    public static final Reg<EntityType<Slinger>> SLINGER = Flintfall.ENTITIES.register("rust_slinger", () -> EntityType.Builder.of(Slinger::new, MobCategory.MONSTER).sized(.6f, 1.9f).clientTrackingRange(8).build(Reg.entityKey()));
    public static final Reg<Gate> GATE = Flintfall.BLOCKS.register("waygate", () -> new Gate(Reg.props().mapColor(MapColor.METAL).strength(6, 1200).sound(SoundType.COPPER).noOcclusion().noLootTable().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 12 : 0)));
    public static final Reg<Oven> OVEN = Flintfall.BLOCKS.register("clay_oven", () -> new Oven(Reg.props().mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.5f).sound(SoundType.PACKED_MUD).noOcclusion().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 11 : 0)));
    public static final Supplier<BlockEntityType<GateBE>> GATE_BE = Flintfall.BES.register("waygate", () -> Reg.be(GateBE::new, Deep.GATE.get()));
    public static final Supplier<BlockEntityType<OvenBE>> OVEN_BE = Flintfall.BES.register("clay_oven", () -> Reg.be(OvenBE::new, Deep.OVEN.get()));
    static {
        Flintfall.ITEMS.registerSimpleBlockItem(GATE); Flintfall.ITEMS.registerSimpleBlockItem(OVEN);
        for (String n : List.of("potash", "compost", "rich_soil_mix")) Flintfall.ITEMS.registerItem(n, p -> new Fertilizer(n, p));
        Flintfall.ITEMS.registerItem("wooden_pan", p -> new Pan(p.stacksTo(1)));
        Flintfall.ITEMS.registerItem("chrono_gear", p -> new ChronoGear(p.stacksTo(16).rarity(Rarity.RARE)));
        Flintfall.ITEMS.registerItem("brown_bear_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(BEAR.get()))); Flintfall.ITEMS.registerItem("rust_mite_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(MITE.get()))); Flintfall.ITEMS.registerItem("rust_slinger_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(SLINGER.get())));
    }
    static void init() {}

    // ================= soil =================
    static final String[] NPK = {"n", "p", "k"};
    /** Which nutrient a crop eats: 0 nitrogen, 1 phosphorus, 2 potassium. */
    public static int eats(BlockState s) {
        String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        for (String k : List.of("onion", "parsnip", "peanut", "pumpkin", "melon", "potato", "beetroot")) if (n.contains(k)) return 1;
        for (String k : List.of("carrot", "flax", "soybean", "fennel")) if (n.contains(k)) return 2;
        return 0;
    }
    public static class Soil extends SavedData {
        /** n, p, k, natural level, all in tenths of a percent; then the day time (in quarter days) they were last updated. */
        final Map<Long, int[]> plots = new LinkedHashMap<>();
        static final Codec<Soil> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(Codec.LONG.listOf().fieldOf("pos").forGetter(s -> List.copyOf(s.plots.keySet())), Codec.INT.listOf().fieldOf("v").forGetter(s -> s.plots.values().stream().flatMapToInt(Arrays::stream).boxed().toList()))
            .apply(i, (k, v) -> { Soil s = new Soil(); for (int n = 0; n < k.size() && n * 5 + 4 < v.size(); n++) s.plots.put(k.get(n), v.subList(n * 5, n * 5 + 5).stream().mapToInt(x -> x).toArray()); return s; }));
        static final SavedDataType<Soil> TYPE = new SavedDataType<>("flintfall_soil", Soil::new, CODEC, net.minecraft.util.datafix.DataFixTypes.LEVEL);
        public static Soil get(ServerLevel l) { return l.getDataStorage().computeIfAbsent(TYPE); }
        /** Current nutrients, after catching up on natural recovery: about 6% a day when empty, 2% under a crop. */
        public int[] at(ServerLevel l, BlockPos p) {
            int now = (int) (l.getGameTime() / 6000);
            int[] v = plots.computeIfAbsent(p.asLong(), k -> { var in = l.getBiome(p); int b = !in.value().hasPrecipitation() ? 250 : in.is(BiomeTags.IS_FOREST) || in.is(BiomeTags.IS_JUNGLE) || in.value().getBaseTemperature() == .8f && in.is(BiomeTags.HAS_SWAMP_HUT) ? 650 : 500; return new int[]{b, b, b, b, now}; });
            int gain = (now - v[4]) * (l.getBlockState(p.above()).isAir() ? 15 : 5);
            if (gain > 0) { for (int i = 0; i < 3; i++) if (v[i] < v[3]) v[i] = Math.min(v[3], v[i] + gain); v[4] = now; setDirty(); }
            return v;
        }
        public void add(ServerLevel l, BlockPos p, int n, int ph, int k) { int[] v = at(l, p), a = {n, ph, k}; for (int i = 0; i < 3; i++) v[i] = Math.clamp(v[i] + a[i], 0, 1000); setDirty(); }
    }
    /** Poor soil slows a crop down; exhausted soil stops it. */
    public static boolean starves(ServerLevel l, BlockPos at, BlockState s) {
        if (!SOIL.on() || !l.getBlockState(at.below()).is(Blocks.FARMLAND)) return false;
        int v = Soil.get(l).at(l, at.below())[eats(s)];
        return v < 350 && l.random.nextInt(350) >= v;
    }
    public static void grown(ServerLevel l, BlockPos at, BlockState s) {
        BlockPos p = at.below(); if (!SOIL.on() || !l.getBlockState(p).is(Blocks.FARMLAND)) return;
        int k = eats(s); Soil.get(l).add(l, p, k == 0 ? -45 : 0, k == 1 ? -45 : 0, k == 2 ? -45 : 0);
    }
    /** Bone meal feeds the soil instead of making crops jump. True if it did. */
    public static boolean boneMeal(UseOnContext c) {
        Level w = c.getLevel(); BlockPos p = w.getBlockState(c.getClickedPos()).getBlock() instanceof CropBlock ? c.getClickedPos().below() : null;
        if (p == null || !w.getBlockState(p).is(Blocks.FARMLAND) || !SOIL.on()) return false;
        if (w instanceof ServerLevel l) { c.getItemInHand().shrink(1); Soil.get(l).add(l, p, 20, 300, 0); puff(l, p); if (c.getPlayer() != null) report(l, p, c.getPlayer()); }
        return true;
    }
    static void puff(ServerLevel l, BlockPos p) { l.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.getX() + .5, p.getY() + 1.2, p.getZ() + .5, 8, .3, .1, .3, 0); ModBlocks.sound(l, p, SoundEvents.BONE_MEAL_USE, 1); }
    static void report(ServerLevel l, BlockPos p, Player pl) { int[] v = Soil.get(l).at(l, p); pl.displayClientMessage(Flintfall.msg("soil", v[0] / 10, v[1] / 10, v[2] / 10), true); }
    /** An empty hand feels the soil, sneaking. */
    public static void inspect(Player pl, Level w, InteractionHand h, BlockPos at) {
        if (!(w instanceof ServerLevel l) || !SOIL.on() || h != InteractionHand.MAIN_HAND || !pl.isSecondaryUseActive() || !pl.getMainHandItem().isEmpty()) return;
        BlockPos p = l.getBlockState(at).getBlock() instanceof CropBlock ? at.below() : at; if (l.getBlockState(p).is(Blocks.FARMLAND)) report(l, p, pl);
    }
    static class Fertilizer extends Item {
        final String kind;
        Fertilizer(String k, Properties p) { super(p); kind = k; }
        @Override public InteractionResult useOn(UseOnContext c) {
            BlockPos p = c.getClickedPos(); if (c.getLevel().getBlockState(p).getBlock() instanceof CropBlock) p = p.below(); if (!c.getLevel().getBlockState(p).is(Blocks.FARMLAND)) return InteractionResult.PASS;
            if (c.getLevel() instanceof ServerLevel l) {
                Soil s = Soil.get(l);
                switch (kind) { case "potash" -> s.add(l, p, 0, 0, 600); case "compost" -> s.add(l, p, 400, 80, 80); default -> { int[] v = s.at(l, p); v[3] = 800; s.add(l, p, 300, 300, 300); } }
                puff(l, p); c.getItemInHand().shrink(1); if (c.getPlayer() != null) report(l, p, c.getPlayer());
            }
            return InteractionResult.SUCCESS;
        }
    }

    // ================= panning =================
    static class Pan extends Item {
        Pan(Properties p) { super(p); }
        @Override public ItemUseAnimation getUseAnimation(ItemStack s) { return ItemUseAnimation.BRUSH; }
        @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 60; }
        @Override public void appendHoverText(ItemStack s, TooltipContext c, net.minecraft.world.item.component.TooltipDisplay td, java.util.function.Consumer<Component> o, TooltipFlag f) { o.accept(Flintfall.msg("pan_load", s.getOrDefault(PAN.get(), 0))); }
        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel(); ItemStack s = c.getItemInHand(); BlockState b = l.getBlockState(c.getClickedPos());
            if (s.getOrDefault(PAN.get(), 0) > 0 || !(b.is(BlockTags.SAND) || b.is(Blocks.GRAVEL))) return InteractionResult.PASS;
            if (!l.isClientSide()) { l.levelEvent(2001, c.getClickedPos(), Block.getId(b)); l.removeBlock(c.getClickedPos(), false); s.set(PAN.get(), 8); if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Flintfall.msg("pan_wet"), true); }
            return InteractionResult.SUCCESS;
        }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (s.getOrDefault(PAN.get(), 0) == 0 || !p.isInWater()) { if (!l.isClientSide()) p.displayClientMessage(Flintfall.msg(s.getOrDefault(PAN.get(), 0) == 0 ? "pan_fill" : "pan_wet"), true); return InteractionResult.PASS; }
            p.startUsingItem(h); return InteractionResult.CONSUME;
        }
        @Override public void onUseTick(Level l, LivingEntity e, ItemStack s, int left) { if (left % 12 == 0) l.playSound(null, e.blockPosition(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, .25f, 1.5f); }
        @Override public ItemStack finishUsingItem(ItemStack s, Level l, LivingEntity e) {
            if (!l.isClientSide() && e instanceof Player p) { s.set(PAN.get(), s.getOrDefault(PAN.get(), 1) - 1); p.causeFoodExhaustion(.6f); ItemStack o = sift(l.random); if (!o.isEmpty()) { ModBlocks.give(p, o); l.playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, .6f, 1.2f); } }
            return s;
        }
    }
    /** What one pan of sand or gravel turns up. */
    public static ItemStack sift(RandomSource r) {
        int n = r.nextInt(1000);
        String o = n < 160 ? "loose_stone" : n < 330 ? "copper_nugget" : n < 440 ? "minecraft:flint" : n < 480 ? "minecraft:clay_ball" : n < 515 ? "zinc_nugget" : n < 545 ? "tin_nugget" : n < 560 ? "bismuth_nugget" : n < 575 ? "silver_nugget" : n < 590 ? "minecraft:gold_nugget" : n < 612 ? "rusty_gear" : n < 622 ? "minecraft:lapis_lazuli" : n < 626 ? "chrono_gear" : null;
        return o == null ? ItemStack.EMPTY : new ItemStack(Story.Trader.it(o));
    }

    // ================= diet =================
    public static final List<String> GROUPS = List.of("fruit", "vegetable", "grain", "protein", "dairy");
    static final Map<String, TagKey<Item>> GROUP_TAGS = new LinkedHashMap<>();
    static { for (String g : GROUPS) GROUP_TAGS.put(g, TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("diet/" + g))); }
    public static float diet(Player p, String g) { return Data.of(p).getFloatOr("flintfall_diet_" + g, 0); }
    public static void feed(Player p, ItemStack s, int nutrition) {
        List<String> in = new ArrayList<>(); String mix = s.get(Orchard.MIX.get()); if (mix != null) in = Orchard.groups(mix); else for (var e : GROUP_TAGS.entrySet()) if (s.is(e.getValue())) in.add(e.getKey());
        for (String g : in) Data.of(p).putFloat("flintfall_diet_" + g, Math.min(100, diet(p, g) + nutrition * 2.2f / in.size() * (in.size() > 1 ? 1.5f : 1)));
    }
    public static void ate(LivingEntity who, ItemStack s, int nutrition) {
        if (who instanceof ServerPlayer p && DIET.on()) { feed(p, s, nutrition); refresh(p); }
    }

    // ================= classes =================
    public static final List<String> CLASSES = List.of("commoner", "hunter", "scavenger", "tinkerer", "guardian", "tailor");
    public static String role(Player p) { return Data.of(p).getStringOr("flintfall_class", ""); }
    static void mod(LivingEntity p, Holder<Attribute> a, String id, double v, AttributeModifier.Operation op) { var i = p.getAttribute(a); if (i == null) return; var k = Flintfall.id(id); if (v == 0) i.removeModifier(k); else { var was = i.getModifier(k); if (was == null || was.amount() != v) i.addOrReplacePermanentModifier(new AttributeModifier(k, v, op)); } }
    /** Applies class and diet effects. */
    public static void refresh(Player p) {
        String c = role(p); var add = AttributeModifier.Operation.ADD_VALUE; var mul = AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        mod(p, Attributes.MOVEMENT_SPEED, "class", c.equals("hunter") || c.equals("tinkerer") ? .1 : 0, mul);
        mod(p, Attributes.ATTACK_DAMAGE, "class", switch (c) { case "guardian" -> .3; case "hunter", "scavenger", "tinkerer" -> -.15; default -> 0; }, mul);
        mod(p, Attributes.BLOCK_BREAK_SPEED, "class", switch (c) { case "guardian" -> .1; case "hunter", "tailor" -> -.1; default -> 0; }, mul);
        mod(p, Attributes.MAX_HEALTH, "class", switch (c) { case "guardian" -> 4; case "scavenger", "tinkerer", "tailor" -> -2; default -> 0; }, add);
        double hp = 0; if (DIET.on()) for (String g : GROUPS) hp += diet(p, g) / 50; // up to one heart per food group
        mod(p, Attributes.MAX_HEALTH, "diet", Math.floor(hp), add); if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }
    public static boolean choose(ServerPlayer p, String c, boolean force) {
        if (!CLASSES.contains(c) || !force && !role(p).isEmpty()) return false;
        Data.of(p).putString("flintfall_class", c); refresh(p); p.sendSystemMessage(Flintfall.msg("class_set", Component.translatable("class.flintfall." + c)).copy().withStyle(ChatFormatting.GOLD)); return true;
    }
    public static void joined(ServerPlayer p) {
        if (!Data.of(p).getBooleanOr("flintfall_met", false)) { Data.of(p).putBoolean("flintfall_met", true); p.sendSystemMessage(Component.translatable("msg.flintfall.welcome", Component.keybind("key.flintfall.handbook")).withStyle(ChatFormatting.YELLOW)); } refresh(p); if (!role(p).isEmpty()) return;
        p.sendSystemMessage(Flintfall.msg("class_pick").copy().withStyle(ChatFormatting.GOLD));
        for (String c : CLASSES) p.sendSystemMessage(Component.literal("[").append(Component.translatable("class.flintfall." + c)).append("] ").withStyle(s -> s.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/flintfall class " + c))).append(Component.translatable("class.flintfall." + c + ".info").withStyle(ChatFormatting.GRAY)));
    }
    /** Dying costs half of what you ate, and leaves you a little unsteady. */
    public static void respawned(ServerPlayer p, boolean died) {
        if (died) { var b = Data.of(p); for (String g : GROUPS) b.putFloat("flintfall_diet_" + g, b.getFloatOr("flintfall_diet_" + g, 0) * .5f); b.putInt("flintfall_steady", 700); }
        refresh(p);
    }
    public static float hurt(LivingEntity who, net.minecraft.world.damagesource.DamageSource s, float a) {
        if (!(s.getEntity() instanceof Player p)) return a; String c = role(p); boolean shot = s.getDirectEntity() != p;
        if (shot && c.equals("hunter")) a *= 1.2f; if (shot && c.equals("guardian")) a *= .85f;
        return c.equals("tinkerer") && rusty(who) ? a * 1.45f : a;
    }
    static boolean rusty(Entity e) { return e instanceof Wilds.Rustwalker || e instanceof Mite || Beasts.rust(e); }
    /** A tailor's clothes and armor wear out more slowly. */
    public static float wear(LivingEntity who, float a) { return who instanceof Player p && role(p).equals("tailor") ? a * .75f : a; }
    public static void loot(ServerLevel l, Player p, BlockPos at, BlockState s) { if (role(p).equals("scavenger") && s.is(Story.CRACKED.get()) && l.random.nextInt(100) < 40) Block.popResource(l, at, new ItemStack(Flintfall.item("rusty_gear"), 1 + l.random.nextInt(3))); }

    // ================= steadiness =================
    public record Status(int steady, int drift) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(Flintfall.id("status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Status::steady, ByteBufCodecs.INT, Status::drift, Status::new);
        @Override public Type<Status> type() { return TYPE; }
    }
    /** Last values the server sent, for the gear on screen. */
    public static volatile int shownSteady = 1000, shownDrift = 0;
    public static void payloads() { net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(Status.TYPE, Status.CODEC); }
    public static int steady(Player p) { var d = Data.of(p); return d.contains("flintfall_steady") ? d.getIntOr("flintfall_steady", 0) : 1000; }
    public static void steady(Player p, int v) { Data.of(p).putInt("flintfall_steady", Math.clamp(v, 0, 1000)); }
    /** Change per second: deep places, rifts and storms drain it, open ground restores it. */
    public static int drift(ServerPlayer p) {
        ServerLevel l = p.level(); BlockPos b = p.blockPosition();
        if (l.dimension() != Level.OVERWORLD || Wilds.Storm.get(l).warded(b)) return 4;
        int d = l.canSeeSky(b) || b.getY() > 50 ? 3 : b.getY() > 10 ? 0 : b.getY() > -20 ? -1 : -2;
        for (Rift r : l.getEntitiesOfClass(Rift.class, p.getBoundingBox().inflate(20))) d -= r.distanceTo(p) < 8 ? 8 : 4;
        return p.hasEffect(Wilds.STORM.holder(BuiltInRegistries.MOB_EFFECT)) ? d - 4 : d;
    }
    public static void second(ServerPlayer p) {
        if (p.tickCount % 20 != 0) return;
        if (p.tickCount % 1200 == 0) { for (String g : GROUPS) Data.of(p).putFloat("flintfall_diet_" + g, Math.max(0, diet(p, g) - 1)); refresh(p); }
        int d = 0;
        if (!STEADY.on() || p.isCreative() || p.isSpectator()) steady(p, 1000);
        else {
            d = drift(p); steady(p, steady(p) + d); int s = steady(p);
            if (d < 0 && s < 350 && s + d * -1 >= 350) p.displayClientMessage(Flintfall.msg("unsteady"), true);
            if (s < 250 && p.tickCount % 400 == 0) { p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 140)); p.level().playSound(null, p.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1, .6f); }
            if (s < 120 && p.tickCount % 600 == 0) Wilds.spawnNear(p.level(), p);
            if (s == 0 && p.tickCount % 100 == 0) p.hurt(p.damageSources().magic(), 2);
        }
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, Status.TYPE)) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Status(steady(p), d));
    }
    public static void killed(LivingEntity who, net.minecraft.world.damagesource.DamageSource s) { if (rusty(who) && s.getEntity() instanceof ServerPlayer p) steady(p, steady(p) + (who instanceof Story.Warden ? 1000 : 60)); }
    static class ChronoGear extends Item {
        ChronoGear(Properties p) { super(p); }
        @Override public ItemUseAnimation getUseAnimation(ItemStack s) { return ItemUseAnimation.BOW; }
        @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 50; }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) { p.startUsingItem(h); return InteractionResult.CONSUME; }
        @Override public void onUseTick(Level l, LivingEntity e, ItemStack s, int left) { if (left % 10 == 0) l.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8f, .5f + (50 - left) / 50f); }
        /** Standing: binds your respawn point here. Sneaking: steadies you. */
        @Override public ItemStack finishUsingItem(ItemStack s, Level l, LivingEntity e) {
            if (e instanceof ServerPlayer p) {
                if (p.isShiftKeyDown()) { steady(p, steady(p) + 300); p.displayClientMessage(Flintfall.msg("steadied"), true); }
                else { p.setRespawnPosition(new ServerPlayer.RespawnConfig(net.minecraft.world.level.storage.LevelData.RespawnData.of(l.dimension(), p.blockPosition(), p.getYRot(), 0), true), false); p.displayClientMessage(Flintfall.msg("bound"), true); }
                s.consume(1, p); l.playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1, 1);
            }
            return s;
        }
    }

    // ================= rifts =================
    public static class Rift extends Entity {
        int life = 24000;
        public Rift(EntityType<? extends Rift> t, Level l) { super(t, l); noPhysics = true; }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {}
        @Override protected void readAdditionalSaveData(ValueInput t) { if (t.contains("life")) life = t.getIntOr("life", 0); }
        @Override protected void addAdditionalSaveData(ValueOutput t) { t.putInt("life", life); }
        @Override public boolean hurtServer(ServerLevel l, net.minecraft.world.damagesource.DamageSource d, float a) { return false; }
        @Override public void tick() {
            super.tick();
            if (level().isClientSide()) { if (random.nextInt(2) == 0) level().addParticle(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, getX() + (random.nextDouble() - .5) * 2, getY() + random.nextDouble() * 2.6, getZ() + (random.nextDouble() - .5) * 2, 0, .02, 0); return; }
            ServerLevel l = (ServerLevel) level(); BlockPos b = blockPosition();
            if (--life <= 0 || l.getDifficulty() == Difficulty.PEACEFUL || tickCount % 40 == 0 && l.getBrightness(LightLayer.BLOCK, b) > 9) { discard(); return; }
            if (tickCount % 80 == 0) l.playSound(null, b, SoundEvents.PORTAL_AMBIENT, SoundSource.HOSTILE, .5f, .4f);
            if (tickCount % 500 == 0 && l.isDarkOutside() && l.hasNearbyAlivePlayer(getX(), getY(), getZ(), 40) && l.getEntitiesOfClass(Wilds.Rustwalker.class, getBoundingBox().inflate(25)).size() < 4) {
                BlockPos q = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4)); (random.nextInt(3) == 0 ? SLINGER.get() : Wilds.RUSTWALKER.get()).spawn(l, q, EntitySpawnReason.EVENT);
            }
        }
    }
    public static void rifts(ServerLevel l) {
        if (l.dimension() != Level.OVERWORLD || l.getGameTime() % 1200 != 600 || !l.isDarkOutside() || !RIFTS.on() || l.getDifficulty() == Difficulty.PEACEFUL || Wilds.Storm.get(l).calm || Wilds.early(l, 3)) return;
        for (ServerPlayer p : l.players()) if (!p.isSpectator() && l.random.nextInt(4) == 0) openRift(l, p);
    }
    public static Rift openRift(ServerLevel l, Player p) {
        if (l.getEntitiesOfClass(Rift.class, p.getBoundingBox().inflate(80)).size() >= 2 || Wilds.Storm.get(l).warded(p.blockPosition())) return null;
        for (int i = 0; i < 10; i++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 24 + l.random.nextInt(24); BlockPos b = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
            if (!l.getFluidState(b.below()).isEmpty() || l.getBrightness(LightLayer.BLOCK, b) > 3) continue;
            Rift f = new Rift(RIFT.get(), l); f.setPos(b.getX() + .5, b.getY() + .4, b.getZ() + .5); l.addFreshEntity(f); return f;
        }
        return null;
    }

    // ================= waygates =================
    public static class Gate extends ModBlocks.Worksite {
        Gate(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ModBlocks.LIT, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ModBlocks.LIT); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new GateBE(p, s); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof GateBE b) b.click((ServerPlayer) p, held); }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (s.getValue(ModBlocks.LIT)) for (int i = 0; i < 3; i++) l.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL, p.getX() + r.nextDouble(), p.getY() + 1.2, p.getZ() + r.nextDouble(), 0, .3, 0); }
    }
    public static class GateBE extends ModBlocks.SyncedBE {
        int plates, gears; public BlockPos link;
        public GateBE(BlockPos p, BlockState s) { super(GATE_BE.get(), p, s); }
        void click(ServerPlayer p, ItemStack s) {
            ServerLevel l = (ServerLevel) level;
            if (getBlockState().getValue(ModBlocks.LIT)) { travel(l, p); return; }
            int need = role(p).equals("tinkerer") ? 2 : 3;
            if (plates < 2 && s.is(Flintfall.item("iron_plate"))) { plates++; s.consume(1, p); ModBlocks.sound(l, worldPosition, SoundEvents.ANVIL_USE, 1); }
            else if (gears < need && s.is(Flintfall.item("chrono_gear"))) { gears++; s.consume(1, p); ModBlocks.sound(l, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, .8f); }
            if (plates >= 2 && gears >= need) { l.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, true), 3); ModBlocks.sound(l, worldPosition, SoundEvents.BEACON_ACTIVATE, 1); p.displayClientMessage(Flintfall.msg("gate_ready"), true); }
            else p.displayClientMessage(Flintfall.msg("gate_needs", 2 - plates, Math.max(0, need - gears)), true);
            sync();
        }
        void travel(ServerLevel l, ServerPlayer p) {
            if (link == null || !(l.getBlockEntity(link) instanceof GateBE)) link = partner(l, link);
            if (link == null) { p.displayClientMessage(Flintfall.msg("gate_lost"), true); return; }
            setChanged(); l.playSound(null, worldPosition, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1, .6f);
            p.teleportTo(l, link.getX() + .5, link.getY() + 1.05, link.getZ() + .5, Set.of(), p.getYRot(), p.getXRot(), true); l.playSound(null, link, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1, .6f);
        }
        /** Builds the other end, on dry land far away. */
        public BlockPos partner(ServerLevel l, BlockPos old) {
            for (int i = 0; i < 10; i++) {
                double a = l.random.nextDouble() * Math.PI * 2, r = 900 + l.random.nextInt(1600); BlockPos c = old != null && i == 0 ? old : worldPosition.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
                if (!l.getWorldBorder().isWithinBounds(c)) continue; l.getChunk(c); BlockPos b = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c);
                if (b.getY() <= l.getMinY() + 1 || !l.getFluidState(b.below()).isEmpty()) continue;
                for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, -1, 1))) l.setBlock(q, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, 0, -1), b.offset(1, 3, 1))) l.removeBlock(q, false);
                l.setBlock(b, GATE.get().defaultBlockState().setValue(ModBlocks.LIT, true), 3); if (l.getBlockEntity(b) instanceof GateBE g) { g.link = worldPosition; g.setChanged(); return b; }
            }
            return null;
        }
        @Override List<ItemStack> contents() { return List.of(); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("plates", plates); t.putInt("gears", gears); if (link != null) t.putLong("link", link.asLong()); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); plates = t.getIntOr("plates", 0); gears = t.getIntOr("gears", 0); link = t.contains("link") ? BlockPos.of(t.getLongOr("link", 0)) : null; }
    }

    // ================= clay oven =================
    public static class Oven extends ModBlocks.Worksite {
        Oven(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ModBlocks.LIT, false).setValue(Homeware.FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ModBlocks.LIT, Homeware.FACING); }
        @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c) { return defaultBlockState().setValue(Homeware.FACING, c.getHorizontalDirection().getOpposite()); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new OvenBE(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof OvenBE k) k.tick(); }; }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (s.getValue(ModBlocks.LIT)) ModBlocks.smoke(l, p, r, 1.05); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof OvenBE b) b.click(p, held); }
    }
    /** Bakes four things at once, twice as fast as a firepit, and holds its heat after the fire is out. */
    public static class OvenBE extends ModBlocks.SyncedBE {
        public final NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY); int[] time = new int[4]; int burn, wood; float heat;
        public OvenBE(BlockPos p, BlockState s) { super(OVEN_BE.get(), p, s); }
        ItemStack bakes(ItemStack s) { return s.isEmpty() ? ItemStack.EMPTY : ((net.minecraft.server.level.ServerLevel) level).recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING, new net.minecraft.world.item.crafting.SingleRecipeInput(s), level).map(r -> r.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(s), level.registryAccess()).copy()).orElse(ItemStack.EMPTY); }
        void click(Player p, ItemStack s) {
            boolean lit = getBlockState().getValue(ModBlocks.LIT);
            if (s.is(Flintfall.item("firewood")) && wood < 8) { int n = Math.min(s.getCount(), 8 - wood); wood += n; s.consume(n, p); ModBlocks.sound(level, worldPosition, SoundEvents.WOOD_PLACE, 1); }
            else if (!lit && wood > 0 && (s.is(Flintfall.item("firestarter")) || s.is(Items.FLINT_AND_STEEL) || s.is(Items.TORCH))) { if (ModBlocks.spark(s, p, level, worldPosition)) level.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, true), 3); }
            else if (!bakes(s).isEmpty() && !s.is(Flintfall.item("water_jug"))) { for (int i = 0; i < 4; i++) if (items.get(i).isEmpty()) { items.set(i, s.copyWithCount(1)); time[i] = 0; s.consume(1, p); break; } }
            else if (s.isEmpty()) for (int i = 3; i >= 0; i--) if (!items.get(i).isEmpty()) { ItemStack o = items.get(i); items.set(i, ItemStack.EMPTY); ModBlocks.give(p, o); break; }
            sync(); p.displayClientMessage(Flintfall.msg("oven", (int) (20 + heat), wood), true);
        }
        void tick() {
            if (getBlockState().getValue(ModBlocks.LIT)) { heat = Math.min(300, heat + .5f); if (--burn <= 0) { if (wood > 0) { wood--; burn = 600; } else level.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, false), 3); } } else heat = Math.max(0, heat - .06f);
            if (heat > 130) for (int i = 0; i < 4; i++) { ItemStack o = bakes(items.get(i)); if (o.isEmpty()) continue; if (++time[i] >= 250) { items.set(i, o); time[i] = 0; ModBlocks.sound(level, worldPosition, SoundEvents.FIRE_EXTINGUISH, 1.6f); sync(); } }
            if (heat > 0) setChanged();
        }
        @Override List<ItemStack> contents() { List<ItemStack> o = new ArrayList<>(items); o.removeIf(ItemStack::isEmpty); if (wood > 0) o.add(new ItemStack(Flintfall.item("firewood"), wood)); return o; }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); ContainerHelper.saveAllItems(t, items); t.putIntArray("time", time); t.putInt("burn", burn); t.putInt("wood", wood); t.putFloat("heat", heat); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); items.clear(); ContainerHelper.loadAllItems(t, items); int[] v = t.getIntArray("time").orElse(new int[0]); if (v.length == 4) time = v; burn = t.getIntOr("burn", 0); wood = t.getIntOr("wood", 0); heat = t.getFloatOr("heat", 0); }
    }

    // ================= creatures =================
    public static class Bear extends PolarBear {
        public Bear(EntityType<? extends Bear> t, Level l) { super(t, l); }
        @Override protected void registerGoals() { super.registerGoals(); targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 20, true, false, (p, sl) -> !isBaby() && p.distanceToSqr(this) < 49 && !p.isShiftKeyDown())); }
        @Override public AgeableMob getBreedOffspring(ServerLevel l, AgeableMob o) { return BEAR.get().create(l, EntitySpawnReason.BREEDING); }
    }
    public static class Mite extends Spider {
        public Mite(EntityType<? extends Mite> t, Level l) { super(t, l); }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.SILVERFISH_AMBIENT; }
        @Override public float getVoicePitch() { return .7f; }
    }
    public static class Slinger extends Wilds.Rustwalker implements RangedAttackMob {
        public Slinger(EntityType<? extends Slinger> t, Level l) { super(t, l); }
        @Override protected void registerGoals() { super.registerGoals(); goalSelector.removeAllGoals(g -> g instanceof MeleeAttackGoal); goalSelector.addGoal(2, new RangedAttackGoal(this, 1, 45, 14)); }
        @Override public void performRangedAttack(LivingEntity t, float f) {
            Arrow a = new Arrow(level(), this, new ItemStack(Items.ARROW), null); double x = t.getX() - getX(), y = t.getY(.33) - a.getY(), z = t.getZ() - getZ();
            a.setBaseDamage(1.6); a.shoot(x, y + Math.sqrt(x * x + z * z) * .2, z, 1.5f, 9); playSound(SoundEvents.CROSSBOW_SHOOT, 1, .7f); level().addFreshEntity(a);
        }
    }
    public static void attributes(Ents e) {
        e.put(BEAR.get(), PolarBear.createAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 6));
        e.put(MITE.get(), Spider.createAttributes().add(Attributes.MAX_HEALTH, 9).add(Attributes.ATTACK_DAMAGE, 2.5).add(Attributes.SCALE, .7).add(Attributes.ARMOR, 4));
        e.put(SLINGER.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, .23).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 24).add(Attributes.ARMOR, 1));
    }
    public static void placements(Ents e) {
        var on = SpawnPlacementTypes.ON_GROUND; var hm = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        e.register(BEAR.get(), on, hm, (t, l, r, p, rnd) -> l.getBlockState(p.below()).isValidSpawn(l, p.below(), t) && l.getRawBrightness(p, 0) > 7);
        e.register(MITE.get(), on, hm, (t, l, r, p, rnd) -> p.getY() < 35 && Monster.checkMonsterSpawnRules(t, l, r, p, rnd)); e.register(SLINGER.get(), on, hm, (t, l, r, p, rnd) -> !(r == EntitySpawnReason.NATURAL && Wilds.early(l, 4) && p.getY() > 50) && Monster.checkMonsterSpawnRules(t, l, r, p, rnd));
    }
    private Deep() {}
}
