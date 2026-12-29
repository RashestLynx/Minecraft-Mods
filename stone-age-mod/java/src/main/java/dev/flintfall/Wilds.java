package dev.flintfall;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Seasons, cold, rustwalkers and rust storms. */
public final class Wilds {
    public static final Reg.Of<MobEffect> EFFECTS = new Reg.Of<>(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT);
    public static final Reg<MobEffect> STORM = EFFECTS.register("rust_storm", () -> new MobEffect(MobEffectCategory.NEUTRAL, 0xb5562a) {});
    public static final Reg<EntityType<Rustwalker>> RUSTWALKER = Flintfall.ENTITIES.register("rustwalker", () -> EntityType.Builder.of(Rustwalker::new, MobCategory.MONSTER).sized(.6f, 1.9f).clientTrackingRange(8).build(Reg.entityKey()));
    static { Flintfall.ITEMS.registerItem("rustwalker_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(RUSTWALKER.get()))); }
    public static final Rule STORMS = new Rule(c -> c.rustStorms);
    public static void init() {}

    // ---- seasons ----
    /** The first days are gentler: no rust creatures above ground, slower cold. */
    public static boolean early(LevelAccessor l, int days) { return l.getLevelData().getGameTime() < 24000L * days; }
    public static int season(Level l) { return dev.livingseasons.core.SeasonClock.current.season().ordinal(); }
    // ---- storms ----
    public static final int STORM_TICKS = 20 * 180;
    public static class Storm extends SavedData {
        long next, ends; boolean warned;
        /** True once the Great Engine runs again: no more storms. */
        boolean calm;
        /** True once the Pale Weaver is gone: winters are half as cold. */
        boolean thawed; final Set<Long> wards = new HashSet<>();
        boolean warded(BlockPos p) { for (long w : wards) if (BlockPos.of(w).distSqr(p) < 48 * 48) return true; return false; }
        static final Codec<Storm> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("next").forGetter(s -> s.next), Codec.LONG.fieldOf("ends").forGetter(s -> s.ends), Codec.BOOL.fieldOf("warned").forGetter(s -> s.warned), Codec.BOOL.fieldOf("calm").forGetter(s -> s.calm),
            Codec.BOOL.fieldOf("thawed").forGetter(s -> s.thawed), Codec.LONG.listOf().fieldOf("wards").forGetter(s -> List.copyOf(s.wards))).apply(i, (n, e, w, c, t, all) -> { Storm s = new Storm(); s.next = n; s.ends = e; s.warned = w; s.calm = c; s.thawed = t; s.wards.addAll(all); return s; }));
        static final SavedDataType<Storm> TYPE = new SavedDataType<>("flintfall_storm", Storm::new, CODEC, net.minecraft.util.datafix.DataFixTypes.LEVEL);
        static Storm get(ServerLevel l) { return l.getServer().overworld().getDataStorage().computeIfAbsent(TYPE); }
        void schedule(ServerLevel l) { next = l.getGameTime() + 24000L * (8 + l.random.nextInt(7)); warned = false; setDirty(); }
        void begin(ServerLevel l) { ends = l.getGameTime() + STORM_TICKS; next = 0; setDirty(); tell(l, "storm_start"); for (var p : l.players()) l.playSound(null, p.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 2, .5f); }
    }
    public static void tell(ServerLevel l, String k) { for (ServerPlayer p : l.players()) p.sendSystemMessage(Flintfall.msg(k)); }
    /** The Pale Weaver is dead: winters are milder from then on. */
    public static volatile boolean thawed;
    public static void world(ServerLevel l) {
        if (l.dimension() != Level.OVERWORLD || l.getGameTime() % 20 != 0) return;
        Storm s = Storm.get(l); long now = l.getGameTime(); thawed = s.thawed;
        if (s.calm || !STORMS.on()) { s.ends = 0; s.next = 0; return; }
        if (s.ends > 0) {
            if (now >= s.ends) { s.ends = 0; s.schedule(l); tell(l, "storm_end"); return; }
            for (ServerPlayer p : l.players()) {
                p.addEffect(new MobEffectInstance(STORM.holder(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT), 60, 0, true, false));
                if (now % 100 == 0 && !p.isCreative() && !p.isSpectator() && l.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL) spawnNear(l, p);
            }
        } else if (s.next == 0) s.schedule(l);
        else if (now >= s.next) s.begin(l);
        else if (!s.warned && s.next - now < 20 * 60) { s.warned = true; s.setDirty(); tell(l, "storm_warn"); }
    }
    public static boolean spawnNear(ServerLevel l, Player p) {
        if (Storm.get(l).warded(p.blockPosition())) return false;
        if (l.getEntitiesOfClass(Rustwalker.class, p.getBoundingBox().inflate(40)).size() >= 5) return false;
        for (int i = 0; i < 12; i++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 10 + l.random.nextInt(14);
            BlockPos b = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
            if (Math.abs(b.getY() - p.getY()) > 16 || !l.getBlockState(b.below()).isValidSpawn(l, b.below(), RUSTWALKER.get())) continue;
            return RUSTWALKER.get().spawn(l, b, EntitySpawnReason.EVENT) != null;
        }
        return false;
    }
    public static void commands(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> d) {
        var root = net.minecraft.commands.Commands.literal("flintfall");
        var pick = net.minecraft.commands.Commands.literal("class");
        for (String k : Deep.CLASSES) pick.then(net.minecraft.commands.Commands.literal(k).executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); boolean ok = Deep.choose(p, k, net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS).test(c.getSource())); if (!ok) c.getSource().sendFailure(Flintfall.msg("class_done")); return ok ? 1 : 0; }));
        root.then(pick);
        root.then(net.minecraft.commands.Commands.literal("diet").executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); for (String g : Deep.GROUPS) c.getSource().sendSuccess(() -> Component.translatable("diet.flintfall." + g).append(": " + Math.round(Deep.diet(p, g)) + "%"), false); return 1; }));
        root.then(net.minecraft.commands.Commands.literal("rift").requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS)).executes(c -> Deep.openRift(c.getSource().getLevel(), c.getSource().getPlayerOrException()) == null ? 0 : 1));
        root.then(net.minecraft.commands.Commands.literal("storm").requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS)).executes(c -> { ServerLevel l = c.getSource().getServer().overworld(); Storm.get(l).begin(l); return 1; }));
        d.register(root);
    }

    // ---- rustwalker ----
    public static class Rustwalker extends Monster {
        public Rustwalker(EntityType<? extends Rustwalker> t, Level l) { super(t, l); xpReward = 5; }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this)); goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, false)); goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, .7));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8)); goalSelector.addGoal(7, new RandomLookAroundGoal(this));
            targetSelector.addGoal(1, new HurtByTargetGoal(this)); targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.ZOMBIE_VILLAGER_AMBIENT; }
        @Override protected SoundEvent getHurtSound(DamageSource d) { return SoundEvents.IRON_GOLEM_DAMAGE; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.ZOMBIE_VILLAGER_DEATH; }
        @Override public float getVoicePitch() { return .55f + random.nextFloat() * .1f; }
    }
    public static final class Setup {
        static void attributes(Ents e) {
            e.put(RUSTWALKER.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 18).add(Attributes.MOVEMENT_SPEED, .24).add(Attributes.ATTACK_DAMAGE, 3.5).add(Attributes.FOLLOW_RANGE, 28).add(Attributes.ARMOR, 2));
        }
        static void placement(Ents e) {
            e.register(RUSTWALKER.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (t, l, r, p, rnd) -> Monster.checkMonsterSpawnRules(t, l, r, p, rnd) && (r != EntitySpawnReason.NATURAL || !(early(l, 2) && p.getY() > 50) && !(l.getLevel().dimension() == Level.OVERWORLD && Storm.get(l.getLevel()).warded(p))));
        }
    }
    private Wilds() {}
}
