package dev.flintfall;

import dev.flintfall.Flintfall.*;
import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.*;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

public final class ModBlocks {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final IntegerProperty KILN_STAGE = IntegerProperty.create("stage", 0, 3), FIRE_STAGE = IntegerProperty.create("stage", 0, 4);

    static ItemStack fired(ItemStack s) {
        if (s.is(Flintfall.item("firewood"))) return new ItemStack(Items.CHARCOAL);
        var k = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());
        if (s.is(Flintfall.item("raw_crucible"))) return new ItemStack(Flintfall.item("crucible"));
        if (!k.getNamespace().equals(Flintfall.ID) || !k.getPath().startsWith("raw_")) return null;
        return new ItemStack(switch (k.getPath()) {
            case "raw_brick" -> Items.BRICK;
            case "raw_flower_pot" -> Items.FLOWER_POT;
            case "raw_bowl" -> Flintfall.item("clay_bowl");
            default -> Flintfall.item(k.getPath().substring(4));
        });
    }
    static void give(Player p, ItemStack s) { if (!s.isEmpty() && !p.getInventory().add(s)) p.drop(s, false); }
    static void sound(Level l, BlockPos p, SoundEvent s, float pitch) { l.playSound(null, p, s, SoundSource.BLOCKS, 0.7f, pitch); }

    /** Tries to light something with the held item. null = that item can't light fires. */
    static Boolean spark(ItemStack s, Player p, Level l, BlockPos pos) {
        boolean starter = s.is(Flintfall.item("firestarter"));
        if (!starter && !s.is(Items.FLINT_AND_STEEL) && !s.is(Items.TORCH)) return null;
        if (s.isDamageableItem()) s.hurtAndBreak(1, p, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        boolean ok = !starter || l.random.nextFloat() < 0.4f;
        sound(l, pos, ok ? SoundEvents.FIRECHARGE_USE : SoundEvents.BRUSH_GENERIC, 1.2f);
        ((net.minecraft.server.level.ServerLevel) l).sendParticles(ParticleTypes.SMOKE, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 5, .1, .1, .1, .01);
        return ok;
    }

    // ================= shared base =================
    public abstract static class SyncedBE extends BlockEntity {
        SyncedBE(BlockEntityType<?> t, BlockPos p, BlockState s) { super(t, p, s); }
        void sync() { setChanged(); if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        abstract List<ItemStack> contents();
        @Override public void preRemoveSideEffects(BlockPos p, BlockState s) { super.preRemoveSideEffects(p, s); if (level != null && !level.isClientSide()) for (ItemStack i : contents()) Block.popResource(level, p, i.copy()); }
    }
    /** A block that sits on the ground, keeps things in a block entity and answers clicks even while sneaking. */
    public abstract static class Worksite extends Block implements EntityBlock {
        Worksite(Properties p) { super(p); }
        abstract void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit);
        @Override protected InteractionResult useItemOn(ItemStack s, BlockState st, Level l, BlockPos pos, Player p, InteractionHand h, BlockHitResult hit) {
            if (h != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!l.isClientSide()) click(st, l, pos, p, s, hit);
            return InteractionResult.SUCCESS;
        }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP); }
        @Override protected BlockState updateShape(BlockState s, LevelReader l, net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos p, Direction d, BlockPos np, BlockState n, RandomSource rnd) {
            return d == Direction.DOWN && !canSurvive(s, l, p) ? Blocks.AIR.defaultBlockState() : s;
        }
    }
    static void smoke(Level l, BlockPos p, RandomSource r, double h) {
        if (r.nextInt(8) == 0) l.playLocalSound(p.getX() + .5, p.getY() + .5, p.getZ() + .5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.6f + r.nextFloat(), 0.8f, false);
        l.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX() + .3 + r.nextFloat() * .4, p.getY() + h, p.getZ() + .3 + r.nextFloat() * .4, 0, 0.06, 0);
    }

    // ================= things lying on the ground =================
    public static class Loose extends Block {
        final Supplier<Item> item;
        Loose(Supplier<Item> i, Properties p) { super(p); item = i; }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(2, 0, 2, 14, 3, 14); }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP); }
        @Override protected BlockState updateShape(BlockState s, LevelReader l, net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos p, Direction d, BlockPos np, BlockState n, RandomSource rnd) { return canSurvive(s, l, p) ? s : Blocks.AIR.defaultBlockState(); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (!l.isClientSide()) {
                for (ItemStack i : getDrops(s, (net.minecraft.server.level.ServerLevel) l, p, null)) give(pl, i);
                l.removeBlock(p, false);
                sound(l, p, SoundEvents.ITEM_PICKUP, 1.4f);
            }
            return InteractionResult.SUCCESS;
        }
        @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s, boolean data) { return new ItemStack(item.get()); }
    }

    // ================= chipping stone and shaping clay =================
    public static class Workpiece extends Worksite {
        Workpiece(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new WorkpieceBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            int h = l.getBlockEntity(p) instanceof WorkpieceBE w && w.isClay() ? Math.min(16, w.layer * 2 + 2) : 2;
            return box(0, 0, 0, 16, h, 16);
        }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) {
            if (l.getBlockEntity(pos) instanceof WorkpieceBE w) w.work(p, held, hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)));
        }
    }
    public static class WorkpieceBE extends SyncedBE {
        String material = "flint"; int pattern, layer, budget; boolean started;
        /** Cells currently filled on the active layer. */
        long cells;
        /** Clay balls used, so breaking an unfinished piece gives them back. */
        int used = 1;
        boolean done;
        public WorkpieceBE(BlockPos p, BlockState s) { super(Flintfall.WORKPIECE_BE.get(), p, s); }
        boolean isClay() { return material.equals("clay"); }
        Patterns.Pattern shape() { var l = Patterns.BY_MATERIAL.get(material); return l.get(Math.floorMod(pattern, l.size())); }
        long target() { var a = shape().layers(); return a[Math.min(layer, a.length - 1)]; }
        ItemStack result() { return new ItemStack(Flintfall.item(shape().item()), shape().count()); }
        void begin(String m) { material = m; cells = isClay() ? 0 : -1L; budget = isClay() ? 24 : 0; sync(); }
        void tell(Player p) { p.displayClientMessage(Flintfall.msg("pattern", result().getHoverName()), true); }
        @Override List<ItemStack> contents() {
            return done ? List.of() : List.of(new ItemStack(switch (material) { case "clay" -> Items.CLAY_BALL; case "stone" -> Flintfall.item("loose_stone"); default -> Items.FLINT; }, used));
        }
        void work(Player p, ItemStack held, Vec3 at) {
            if (p.isSecondaryUseActive()) {
                if (!started) { pattern++; sync(); }
                tell(p); return;
            }
            if (!material.equals(ModEvents.material(held))) { tell(p); return; }
            long todo = isClay() ? target() & ~cells : cells & ~target();
            int cell = nearest(todo, at.x * 8 - .5, at.z * 8 - .5, isClay() ? 3 : 1.6);
            if (cell < 0) return;
            started = true;
            if (isClay()) {
                int cx = cell % 8, cz = cell / 8;
                for (int dz = 0; dz < 3; dz++) for (int dx = 0; dx < 3; dx++) {
                    int x = cx + dx, z = cz + dz;
                    if (x > 7 || z > 7 || (todo & bit(x, z)) == 0) continue;
                    if (budget == 0) { if (held.isEmpty() || p.hasInfiniteMaterials() && held.isEmpty()) break; held.consume(1, p); used++; budget = 24; }
                    cells |= bit(x, z); budget--;
                }
                sound(level, worldPosition, SoundEvents.GRAVEL_PLACE, 1.3f);
                if ((target() & ~cells) == 0) { layer++; cells = 0; if (layer >= shape().layers().length) { finish(p); return; } }
            } else {
                cells &= ~bit(cell % 8, cell / 8);
                int more = nearest(cells & ~target(), cell % 8, cell / 8, 1.5); if (more >= 0) cells &= ~(1L << more); // each strike takes two bits
                cells = connected(cells, target()); // waste cut off from the shape falls away
                sound(level, worldPosition, SoundEvents.STONE_HIT, 1.4f + level.random.nextFloat() * .3f);
                ((net.minecraft.server.level.ServerLevel) level).sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(contents().get(0).getItem())),
                    worldPosition.getX() + at.x, worldPosition.getY() + .15, worldPosition.getZ() + at.z, 4, .05, .02, .05, .04);
                if (cells == target()) { finish(p); return; }
            }
            sync();
        }
        /** The cell a careful player would click next. */
        public int nextCell() { long todo = isClay() ? target() & ~cells : cells & ~target(); return todo == 0 ? 0 : Long.numberOfTrailingZeros(todo); }
        void finish(Player p) {
            done = true;
            ItemStack r = result();
            sound(level, worldPosition, SoundEvents.ITEM_PICKUP, .8f);
            level.removeBlock(worldPosition, false);
            give(p, r);
        }
        static long bit(int x, int z) { return 1L << (z * 8 + x); }
        static int nearest(long m, double x, double z, double max) {
            int best = -1; double bd = max * max;
            for (int i = 0; i < 64; i++) if ((m >>> i & 1) != 0) { double d = Mth2(i % 8 - x) + Mth2(i / 8 - z); if (d <= bd) { bd = d; best = i; } }
            return best;
        }
        private static double Mth2(double v) { return v * v; }
        static long connected(long all, long seed) {
            long cur = seed & all, prev;
            do { prev = cur; cur |= ((cur & 0x7f7f7f7f7f7f7f7fL) << 1 | (cur & 0xfefefefefefefefeL) >>> 1 | cur << 8 | cur >>> 8) & all; } while (cur != prev);
            return cur;
        }
        @Override protected void saveAdditional(ValueOutput t) {
            super.saveAdditional(t); t.putString("material", material); t.putInt("pattern", pattern); t.putInt("layer", layer); t.putInt("budget", budget); t.putInt("used", used); t.putLong("cells", cells); t.putBoolean("started", started);
        }
        @Override protected void loadAdditional(ValueInput t) {
            super.loadAdditional(t); material = t.getStringOr("material", ""); if (!Patterns.BY_MATERIAL.containsKey(material)) material = "flint";
            pattern = t.getIntOr("pattern", 0); layer = t.getIntOr("layer", 0); budget = t.getIntOr("budget", 0); used = Math.max(1, t.getIntOr("used", 0)); cells = t.getLongOr("cells", 0); started = t.getBooleanOr("started", false);
        }
    }

    // ================= pit kiln =================
    public static class Kiln extends Worksite {
        Kiln(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(LIT, false).setValue(KILN_STAGE, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(LIT, KILN_STAGE); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new KilnBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { int g = s.getValue(KILN_STAGE); return box(0, 0, 0, 16, g == 0 ? 4 : g == 3 ? 12 : 9, 16); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof KilnBE k) k.tick(); }; }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (s.getValue(LIT)) smoke(l, p, r, 1.1); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof KilnBE k) k.click(p, held); }
    }
    public static class KilnBE extends SyncedBE {
        static final int BURN = 20 * 90;
        final NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
        int grass, sticks, wood, time;
        public KilnBE(BlockPos p, BlockState s) { super(Flintfall.KILN_BE.get(), p, s); }
        boolean lit() { return getBlockState().getValue(LIT); }
        boolean add(ItemStack s, Player p) {
            if (fired(s) == null) return false;
            for (int i = 0; i < 4; i++) if (items.get(i).isEmpty()) { items.set(i, s.copyWithCount(1)); s.consume(1, p); sync(); return true; }
            return false;
        }
        int take(ItemStack s, Player p, int need) { int n = Math.min(need, s.getCount()); s.consume(n, p); return n; }
        void click(Player p, ItemStack s) {
            if (lit()) { p.displayClientMessage(Flintfall.msg("kiln_time", (BURN - time) / 20), true); return; }
            // Firewood fills the kiln as something to char first, and only counts as fuel once straw and sticks are on top.
            if (grass == 0 && add(s, p)) { sound(level, worldPosition, SoundEvents.DECORATED_POT_PLACE, 1); return; }
            boolean used = true;
            if (s.is(Flintfall.item("dry_grass")) && grass < 4) grass += take(s, p, 4 - grass);
            else if (s.is(Items.STICK) && grass == 4 && sticks < 4) sticks += take(s, p, 4 - sticks);
            else if (s.is(ItemTags.LOGS) && sticks == 4 && wood < 4) wood = Math.min(4, wood + 2 * take(s, p, (5 - wood) / 2));
            else if (s.is(Flintfall.item("firewood")) && sticks == 4 && wood < 4) wood += take(s, p, 4 - wood);
            else if (s.isEmpty() && grass == 0) {
                for (int i = 3; i >= 0; i--) if (!items.get(i).isEmpty()) { give(p, items.get(i)); items.set(i, ItemStack.EMPTY); break; }
                if (items.stream().allMatch(ItemStack::isEmpty)) { level.removeBlock(worldPosition, false); return; }
            } else used = false;
            if (used) sound(level, worldPosition, SoundEvents.GRASS_PLACE, .9f);
            if (wood == 4 && !used) {
                if (!walled()) { p.displayClientMessage(Flintfall.msg("kiln_pit"), true); return; }
                Boolean ok = spark(s, p, level, worldPosition);
                if (ok != null) { if (ok) light(); return; }
            }
            level.setBlock(worldPosition, getBlockState().setValue(KILN_STAGE, wood > 0 ? 3 : sticks > 0 ? 2 : grass > 0 ? 1 : 0), 3);
            sync();
            p.displayClientMessage(wood == 4 ? Flintfall.msg(walled() ? "kiln_ready" : "kiln_pit") : Flintfall.msg("kiln_need", 4 - grass, 4 - sticks, 4 - wood), true);
        }
        void light() { level.setBlock(worldPosition, getBlockState().setValue(LIT, true), 3); setChanged(); }
        boolean walled() { for (Direction d : Direction.Plane.HORIZONTAL) { BlockPos q = worldPosition.relative(d); if (!level.getBlockState(q).isFaceSturdy(level, q, d.getOpposite())) return false; } return true; }
        void tick() {
            if (!lit()) return;
            setChanged();
            if (++time < BURN) return;
            for (int i = 0; i < 4; i++) { ItemStack f = items.get(i).isEmpty() ? null : fired(items.get(i)); if (f != null) items.set(i, f); }
            grass = sticks = wood = 0; Block.popResource(level, worldPosition, new ItemStack(Flintfall.item("potash"), 2));
            sound(level, worldPosition, SoundEvents.FIRE_EXTINGUISH, 1);
            level.removeBlock(worldPosition, false); // drops the fired pieces
        }
        @Override List<ItemStack> contents() {
            List<ItemStack> o = new ArrayList<>(items); o.removeIf(ItemStack::isEmpty);
            if (!lit()) {
                if (grass > 0) o.add(new ItemStack(Flintfall.item("dry_grass"), grass));
                if (sticks > 0) o.add(new ItemStack(Items.STICK, sticks));
                if (wood > 0) o.add(new ItemStack(Flintfall.item("firewood"), wood));
            }
            return o;
        }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); ContainerHelper.saveAllItems(t, items); t.putInt("grass", grass); t.putInt("sticks", sticks); t.putInt("wood", wood); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); items.clear(); ContainerHelper.loadAllItems(t, items); grass = t.getIntOr("grass", 0); sticks = t.getIntOr("sticks", 0); wood = t.getIntOr("wood", 0); time = t.getIntOr("time", 0); }
    }

    // ================= firepit =================
    public static class Firepit extends Worksite {
        Firepit(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(LIT, false).setValue(FIRE_STAGE, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(LIT, FIRE_STAGE); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new FirepitBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(0, 0, 0, 16, 5, 16); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof FirepitBE k) k.tick(); }; }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (s.getValue(LIT)) smoke(l, p, r, .8); }
        @Override protected void entityInside(BlockState s, Level l, BlockPos p, net.minecraft.world.entity.Entity e, net.minecraft.world.entity.InsideBlockEffectApplier fx, boolean in) { if (s.getValue(LIT) && e instanceof net.minecraft.world.entity.LivingEntity) e.hurt(l.damageSources().campfire(), 1); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof FirepitBE k) k.click(p, held); }
    }
    public static class FirepitBE extends SyncedBE {
        ItemStack slot = ItemStack.EMPTY, fuel = ItemStack.EMPTY;
        int burn, progress, maxTemp = 750; float temp = 20;
        /** Ticks of extra air left from a bellows. */
        int boost;
        int heatCap() { return maxTemp + (boost > 0 ? 400 : 0); }
        public FirepitBE(BlockPos p, BlockState s) { super(Flintfall.FIREPIT_BE.get(), p, s); }
        boolean lit() { return getBlockState().getValue(LIT); }
        int stage() { return getBlockState().getValue(FIRE_STAGE); }
        static boolean hot(ItemStack s) { return s.is(Items.CHARCOAL) || s.is(Items.COAL); }
        RecipeHolder<CampfireCookingRecipe> cooking(ItemStack s) { return ((net.minecraft.server.level.ServerLevel) level).recipeAccess().getRecipeFor(RecipeType.CAMPFIRE_COOKING, new SingleRecipeInput(s), level).orElse(null); }
        void say(Player p, String k, Object... a) { p.displayClientMessage(Flintfall.msg(k, a), true); }
        void click(Player p, ItemStack s) {
            if (stage() < 4) {
                if (s.is(Flintfall.item("firewood"))) {
                    int n = Math.min(s.getCount(), 4 - stage()); s.consume(n, p);
                    level.setBlock(worldPosition, getBlockState().setValue(FIRE_STAGE, stage() + n), 3);
                    sound(level, worldPosition, SoundEvents.WOOD_PLACE, 1);
                    if (stage() == 4) burn = 800;
                }
                if (stage() == 4) say(p, "firepit_light"); else say(p, "firepit_build", stage());
                return;
            }
            if (!lit()) {
                if ((burn > 0 || !fuel.isEmpty())) { Boolean ok = spark(s, p, level, worldPosition); if (ok != null) { if (ok) setLit(true); return; } }
            }
            boolean crucible = slot.is(Flintfall.item("crucible")), pot = slot.is(Flintfall.item("cooking_pot"));
            if (slot.isEmpty() && s.getItem() instanceof ModItems.Vessel) { slot = s.copyWithCount(1); s.shrink(1); progress = 0; sync(); return; }
            int nug = Flintfall.nugget(s);
            if (crucible && nug >= 0) {
                Melt m = slot.getOrDefault(Flintfall.MELT.get(), Melt.EMPTY);
                int n = Math.min(p.isSecondaryUseActive() || nug > 0 ? 1 : s.getCount(), 40 - m.total());
                if (n > 0) { s.consume(n, p); m = m.add(nug, n); slot.set(Flintfall.MELT.get(), m); slot.set(DataComponents.MAX_STACK_SIZE, 1); progress = 0; sound(level, worldPosition, SoundEvents.CHAIN_PLACE, 1.4f); sync(); }
                p.displayClientMessage(ModItems.Vessel.crucible(m), true); return;
            }
            Stew w = slot.getOrDefault(Flintfall.STEW.get(), Stew.EMPTY);
            FoodProperties f = s.get(DataComponents.FOOD);
            if (pot && w.servings() > 0 && s.is(Flintfall.item("clay_bowl"))) {
s.consume(1, p); Homestead.serve(slot, w, p); sync(); return;
            }
            if (pot && w.servings() > 0 && s.is(Flintfall.item("crock")) && !s.has(Flintfall.STEW.get())) { s.set(Flintfall.STEW.get(), w); slot.remove(Flintfall.STEW.get()); sound(level, worldPosition, SoundEvents.GENERIC_SPLASH, 1.3f); sync(); return; }
            int pf = Orchard.potFood(s);
            if (pot && w.servings() == 0 && pf > 0) {
                if (w.count() < 4) { w = new Stew(w.count() + 1, w.nutrition() + pf, w.saturation() + (f == null ? 2 : f.saturation()), 0, w.mix() + Orchard.letter(s)); slot.set(Flintfall.STEW.get(), w); s.consume(1, p); progress = 0; sound(level, worldPosition, SoundEvents.GENERIC_SPLASH, 1.6f); sync(); }
                say(p, "pot", w.count()); return;
            }
            if (slot.isEmpty() && (cooking(s) != null || Smithing.metal(s) != null)) { int n = Math.min(4, s.getCount()); slot = s.copyWithCount(n); s.consume(n, p); progress = 0; sync(); return; }
            int bt = level.fuelValues().burnDuration(s);
            if (bt > 0 && !s.is(Items.LAVA_BUCKET) && (fuel.isEmpty() || ItemStack.isSameItemSameComponents(fuel, s) && fuel.getCount() < 16)) {
                int n = Math.min(s.getCount(), p.isSecondaryUseActive() ? 1 : 16 - fuel.getCount());
                fuel = s.copyWithCount(fuel.getCount() + n); s.consume(n, p); sound(level, worldPosition, SoundEvents.WOOD_PLACE, 1); sync(); status(p); return;
            }
            if (s.isEmpty() && !slot.isEmpty()) { give(p, slot); slot = ItemStack.EMPTY; progress = 0; sync(); return; }
            status(p);
        }
        void status(Player p) {
            Component d = slot.isEmpty() ? null : ModItems.Vessel.describe(slot);
            Melt m = slot.get(Flintfall.MELT.get());
            if (m != null && m.total() > 0 && m.metal() == null) say(p, "bad_mix");
            else if (Smithing.metal(slot) != null) { if (Smithing.hot(slot, level)) say(p, "glowing"); else if (heatCap() < Smithing.heatFor(Smithing.metal(slot))) say(p, "need_charcoal"); else say(p, "temp", (int) temp, fuel.getCount()); }
            else if (m != null && m.total() > 0 && !m.molten() && lit() && heatCap() < 1000) say(p, "need_charcoal");
            else if (d != null) p.displayClientMessage(d.copy().append("  ").append(Flintfall.msg("temp", (int) temp, fuel.getCount())), true);
            else say(p, "temp", (int) temp, fuel.getCount());
        }
        void setLit(boolean b) { level.setBlock(worldPosition, getBlockState().setValue(LIT, b), 3); setChanged(); }
        void tick() {
            if (lit()) {
                // Charcoal takes over from slower, cooler wood as soon as it is added.
                if (hot(fuel) && maxTemp < 1000) burn = 0;
                if (--burn <= 0) {
                    if (fuel.isEmpty()) { setLit(false); maxTemp = 750; burn = 0; sound(level, worldPosition, SoundEvents.FIRE_EXTINGUISH, 1); sync(); return; }
                    maxTemp = hot(fuel) ? 1200 : 750; burn = Math.max(20, level.fuelValues().burnDuration(fuel)); fuel.shrink(1); if (fuel.isEmpty()) fuel = ItemStack.EMPTY;
                }
                if (boost > 0) boost--;
                temp += temp < heatCap() ? boost > 0 ? 5 : 2.5f : -1f;
                if (!slot.isEmpty()) cook();
                setChanged();
            } else if (temp > 20) temp = Math.max(20, temp - 1);
        }
        void cook() {
            String fm = Smithing.metal(slot);
            if (fm != null) {
                if (temp < Smithing.heatFor(fm)) return;
                if (++progress == 100 || progress > 100 && progress % 600 == 0) { boolean first = progress == 100; Smithing.heat(slot, level); if (first) sound(level, worldPosition, SoundEvents.LAVA_POP, 1.2f); sync(); }
                return;
            }
            if (slot.is(Flintfall.item("crucible"))) {
                Melt m = slot.getOrDefault(Flintfall.MELT.get(), Melt.EMPTY);
                if (m.molten() || m.metal() == null || temp < m.meltingPoint()) return;
                if (++progress >= 200) { slot.set(Flintfall.MELT.get(), new Melt(m.parts(), true)); progress = 0; sound(level, worldPosition, SoundEvents.LAVA_POP, .8f); sync(); }
            } else if (slot.is(Flintfall.item("cooking_pot"))) {
                Stew w = slot.getOrDefault(Flintfall.STEW.get(), Stew.EMPTY);
                if (w.count() == 0 || w.servings() > 0 || temp < 150) return;
                if (++progress >= 300) {
                    // Every food makes one serving, and cooking together makes each serving better than eating it plain.
                    slot.set(Flintfall.STEW.get(), new Stew(w.count(), Math.min(20, Math.round(w.nutrition() * 1.5f / w.count()) + w.count() + Math.max(1, (int) w.mix().chars().distinct().count())), Math.min(20, w.saturation() * 1.5f / w.count() + w.count()), w.count(), w.mix()));
                    progress = 0; sound(level, worldPosition, SoundEvents.BREWING_STAND_BREW, 1); sync();
                }
            } else {
                var r = cooking(slot);
                if (r == null || temp < 150) return;
                if (++progress >= r.value().cookingTime()) { if (slot.is(Flintfall.item("water_jug"))) Block.popResource(level, worldPosition.above(), new ItemStack(Flintfall.item("jug"))); ItemStack o = r.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(slot), level.registryAccess()); slot = o.copyWithCount(o.getCount() * slot.getCount()); progress = 0; sync(); }
            }
        }
        @Override List<ItemStack> contents() {
            List<ItemStack> o = new ArrayList<>(List.of(slot, fuel)); o.removeIf(ItemStack::isEmpty);
            int st = stage(); boolean unburnt = st < 4 || !lit() && burn >= 800;
            if (unburnt) { o.add(new ItemStack(Flintfall.item("dry_grass"))); if (st > 0) o.add(new ItemStack(Flintfall.item("firewood"), st)); }
            return o;
        }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.store("slot", ItemStack.OPTIONAL_CODEC, slot); t.store("fuel", ItemStack.OPTIONAL_CODEC, fuel); t.putInt("burn", burn); t.putInt("progress", progress); t.putInt("max", maxTemp); t.putFloat("temp", temp); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); slot = t.read("slot", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); fuel = t.read("fuel", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); burn = t.getIntOr("burn", 0); progress = t.getIntOr("progress", 0); maxTemp = t.getIntOr("max", 0); temp = t.getFloatOr("temp", 0); }
    }

    // ================= molds =================
    public static class Mold extends Worksite {
        final String shape;
        Mold(String s, Properties p) { super(p); shape = s; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new MoldBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(1, 0, 1, 15, 3, 15); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof MoldBE k) k.tick(); }; }
        @Override protected InteractionResult useItemOn(ItemStack s, BlockState st, Level l, BlockPos pos, Player p, InteractionHand h, BlockHitResult hit) {
            // Let people place molds and other blocks next to a mold while sneaking.
            if (p.isSecondaryUseActive() && s.getItem() instanceof BlockItem) return InteractionResult.PASS;
            return super.useItemOn(s, st, l, pos, p, h, hit);
        }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof MoldBE k) k.click(p, held); }
    }
    public static class MoldBE extends SyncedBE {
        static final int COOL = 200;
        String metal = ""; int time;
        public MoldBE(BlockPos p, BlockState s) { super(Flintfall.MOLD_BE.get(), p, s); }
        String shape() { return ((Mold) getBlockState().getBlock()).shape; }
        ItemStack casting() {
            String s = shape();
            if (s.equals("ingot")) return new ItemStack(Flintfall.ingot(metal));
            return new ItemStack(Flintfall.item(metal + "_" + (s.equals("blade") ? "blade_head" : s)));
        }
        void click(Player p, ItemStack s) {
            if (!metal.isEmpty()) {
                if (time < COOL) { p.displayClientMessage(Flintfall.msg("cooling"), true); return; }
                give(p, casting()); metal = ""; time = 0; sound(level, worldPosition, SoundEvents.ITEM_PICKUP, 1); sync(); return;
            }
            Melt m = s.get(Flintfall.MELT.get());
            if (m == null || !m.molten() || m.total() < 10 || m.metal() == null) { p.displayClientMessage(Flintfall.msg("mold_need"), true); return; }
            if (!shape().equals("ingot") && !Flintfall.CAST.containsKey(m.metal())) { p.displayClientMessage(Flintfall.msg("soft_metal"), true); return; }
            metal = m.metal(); time = 0;
            m = m.pour(); if (m.total() == 0) { s.remove(Flintfall.MELT.get()); if (s.is(Flintfall.item("crucible"))) s.set(DataComponents.MAX_STACK_SIZE, s.getItem().getDefaultMaxStackSize()); } else s.set(Flintfall.MELT.get(), m);
            sound(level, worldPosition, SoundEvents.BUCKET_EMPTY_LAVA, 1.3f); sync();
        }
        void tick() { if (!metal.isEmpty() && time < COOL) { time++; if (time == COOL) { sound(level, worldPosition, SoundEvents.FIRE_EXTINGUISH, 1.5f); sync(); } else setChanged(); } }
        @Override List<ItemStack> contents() { return metal.isEmpty() || time < COOL ? List.of() : List.of(casting()); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putString("metal", metal); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); metal = t.getStringOr("metal", ""); time = t.getIntOr("time", 0); }
    }

    // ================= the machine side of the quern, and the lamp =================
    public static class QuernBE extends SyncedBE {
        int wheat, turns; float power, charge;
        public QuernBE(BlockPos p, BlockState s) { super(Flintfall.QUERN_BE.get(), p, s); }
        public void fill(Player p, ItemStack s) {
            int n = Math.min(s.getCount(), 64 - wheat); wheat += n; s.consume(n, p); sound(level, worldPosition, SoundEvents.CROP_PLANTED, 1);
            p.displayClientMessage(Flintfall.msg("quern", wheat), true); sync();
        }
        void crank() { if (++turns >= 4) { turns = 0; wheat--; Block.popResourceFromFace(level, worldPosition, level.getBlockState(worldPosition.above()).isAir() ? Direction.UP : Direction.Plane.HORIZONTAL.getRandomDirection(level.random), new ItemStack(Flintfall.item("flour"))); } }
        public void tick() {
            if (level.getGameTime() % 20 == 0) power = Machines.speed(level, worldPosition);
            if (wheat > 0 && (charge += power) >= 20) { charge = 0; sound(level, worldPosition, SoundEvents.GRINDSTONE_USE, .6f); crank(); sync(); }
        }
        @Override List<ItemStack> contents() { return wheat == 0 ? List.of() : List.of(new ItemStack(Items.WHEAT, wheat)); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("wheat", wheat); t.putInt("turns", turns); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); wheat = t.getIntOr("wheat", 0); turns = t.getIntOr("turns", 0); }
    }
    public static class Lamp extends Block {
        Lamp(Properties p) { super(p); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(4, 0, 4, 14, 4, 12); }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (r.nextInt(3) == 0) l.addParticle(ParticleTypes.SMOKE, p.getX() + .8, p.getY() + .5, p.getZ() + .5, 0, 0, 0); }
    }

    // ================= baskets and vessels =================
    public static class Storage extends Block implements EntityBlock {
        final int rows;
        Storage(int r, Properties p) { super(p); rows = r; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new StorageBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return rows == 6 ? box(1, 0, 1, 15, 14, 15) : rows == 1 ? box(1, 0, 1, 15, 11, 15) : box(2, 0, 2, 14, 15, 14); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return null;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (!l.isClientSide() && l.getBlockEntity(p) instanceof StorageBE b) pl.openMenu(b);
            return InteractionResult.SUCCESS;
        }
    }
    public static class StorageBE extends BaseContainerBlockEntity implements dev.livingseasons.world.Spoilage.Pantry {
        /** Clay keeps food cool, best of all in a dark cellar. */
        @Override public int slower() { return rows() != 3 ? 1 : level != null && !level.canSeeSky(worldPosition.above()) && level.getMaxLocalRawBrightness(worldPosition.above()) < 8 ? 4 : 2; }
        NonNullList<ItemStack> items; long last;
        public StorageBE(BlockPos p, BlockState s) { super(Flintfall.STORAGE_BE.get(), p, s); items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY); }
        int rows() { return ((Storage) getBlockState().getBlock()).rows; }
        @Override public int getContainerSize() { return rows() * 9; }
        @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
        @Override protected NonNullList<ItemStack> getItems() { return items; }
        @Override protected void setItems(NonNullList<ItemStack> i) { items = i; }
        @Override protected AbstractContainerMenu createMenu(int id, Inventory inv) { return rows() == 6 ? ChestMenu.sixRows(id, inv, this) : rows() == 1 ? new ChestMenu(MenuType.GENERIC_9x1, id, inv, this, 1) : new ChestMenu(MenuType.GENERIC_9x3, id, inv, this, 3); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); ContainerHelper.saveAllItems(t, items); t.putLong("last", last); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); last = t.getLongOr("last", 0); items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY); ContainerHelper.loadAllItems(t, items); }
    }
    private ModBlocks() {}
}
