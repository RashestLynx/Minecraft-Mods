package dev.flintfall;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import java.util.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Building sets, furniture, crops, animal care and everyday gear. */
public final class Homeware {
    static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    static BlockBehaviour.Properties p(MapColor c, float s, SoundType t) { return Reg.props().mapColor(c).strength(s).sound(t); }
    /** Blocks that also come as stairs and slabs. The first two already existed. */
    public static final List<String> SETS = List.of("thatch", "cob", "drystone", "rammed_earth", "wattle_and_daub", "plaster", "ochre_plaster", "sage_plaster", "sky_plaster", "slate_tiles");
    public static final List<String> CROPS = List.of("onion", "cabbage", "turnip", "parsnip", "rye", "soybean", "spelt", "peanut", "amaranth", "fennel", "tomato", "corn", "cucumber", "bell_pepper", "eggplant", "lettuce"), BERRIES = List.of("blueberries", "cranberries", "strawberries", "raspberries", "blackberries", "gooseberries");
    public static final Map<String, Reg<? extends Block>> PLANTS = new LinkedHashMap<>();
    static {
        for (String n : SETS) {
            boolean soft = n.equals("thatch"); Supplier<BlockBehaviour.Properties> pr = () -> p(soft ? MapColor.COLOR_YELLOW : MapColor.STONE, soft ? .5f : 1.3f, soft ? SoundType.GRASS : n.equals("drystone") || n.equals("slate_tiles") ? SoundType.STONE : SoundType.PACKED_MUD);
            if (!soft && !n.equals("cob")) Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(n, () -> new Block(pr.get())));
            Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(n + "_stairs", () -> new StairBlock(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Flintfall.id(n)).defaultBlockState(), pr.get())));
            Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(n + "_slab", () -> new SlabBlock(pr.get())));
        }
        for (String c : CROPS) {
            Supplier<BlockBehaviour.Properties> pr = () -> p(MapColor.PLANT, 0, SoundType.CROP).noCollision().instabreak().pushReaction(PushReaction.DESTROY);
            PLANTS.put(c, Flintfall.BLOCKS.register(c + "_crop", () -> new Crop(c, pr.get().randomTicks())));
            PLANTS.put("wild_" + c, Flintfall.BLOCKS.register("wild_" + c, () -> new Wild(pr.get())));
            Flintfall.ITEMS.registerItem(c + "_seeds", q -> new ItemNameBlockItem(PLANTS.get(c).get(), q));
            boolean raw = List.of("rye", "soybean", "spelt", "amaranth").contains(c);
            Flintfall.ITEMS.registerItem(c, q -> new Item(raw ? q : q.food(new FoodProperties.Builder().nutrition(c.equals("cabbage") ? 4 : 3).saturationModifier(.5f).build())));
        }
        for (String b : BERRIES) {
            PLANTS.put(b, Flintfall.BLOCKS.register(b + "_bush", () -> new Berry(p(MapColor.PLANT, .2f, SoundType.SWEET_BERRY_BUSH).noCollision().randomTicks().pushReaction(PushReaction.DESTROY))));
            Flintfall.ITEMS.registerItem(b, q -> new ItemNameBlockItem(PLANTS.get(b).get(), q.food(new FoodProperties.Builder().nutrition(2).saturationModifier(.3f).build(), net.minecraft.world.item.component.Consumables.defaultFood().consumeSeconds(.8f).build())));
        }
        for (String f : List.of("berry_pie", "meat_pie", "vegetable_pie")) { Flintfall.ITEMS.registerSimpleItem("raw_" + f); Flintfall.ITEMS.registerItem(f, q -> new Item(q.food(new FoodProperties.Builder().nutrition(10).saturationModifier(.8f).build()))); }
        Flintfall.ITEMS.registerItem("jerky", q -> new Item(q.food(new FoodProperties.Builder().nutrition(5).saturationModifier(.7f).build())));
        Flintfall.ITEMS.registerItem("dried_fruit", q -> new Item(q.food(new FoodProperties.Builder().nutrition(3).saturationModifier(.6f).build(), net.minecraft.world.item.component.Consumables.defaultFood().consumeSeconds(.8f).build())));
        Flintfall.ITEMS.registerSimpleItem("rope");
        Flintfall.ITEMS.registerItem("watering_can", q -> new Can(q.stacksTo(1).durability(24)));
        Flintfall.ITEMS.registerItem("glider", q -> new Glider(q.stacksTo(1).durability(1200)));
        for (String m : Smithing.HARD) {
            ToolMaterial t = Smithing.tierOf(m);
            for (String h : List.of("prospecting_head", "shear_blade", "arrowheads")) Flintfall.ITEMS.registerSimpleItem(m + "_" + h);
            Flintfall.ITEMS.registerItem(m + "_prospecting_pick", q -> new Prospector(q.pickaxe(t, 1f, -2.8f)));
            Flintfall.ITEMS.registerItem(m + "_shears", q -> new ShearsItem(q.durability(t.durability()).component(net.minecraft.core.component.DataComponents.TOOL, ShearsItem.createToolProperties())));
            float dmg = 2.2f + t.attackDamageBonus() * .35f;
            Flintfall.ITEMS.registerItem(m + "_arrow", q -> new MetalArrow(dmg, q));
        }
        Flintfall.ITEMS.registerItem("longbow", q -> new StrongBow(1.2f, q.durability(520)));
        Flintfall.ITEMS.registerItem("recurve_bow", q -> new StrongBow(1.4f, q.durability(800)));
        Flintfall.ITEMS.registerItem("wooden_shield", q -> new ShieldItem(shield(q, 130)));
        Flintfall.ITEMS.registerItem("banded_shield", q -> new ShieldItem(shield(q, 480)));
        for (var t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) Flintfall.ITEMS.registerItem("fur_" + t.getName(), q -> new Item(q.humanoidArmor(Flintfall.FUR_ARMOR, t).durability(t.getDurability(9))));
    }
    /** Stops blows like the game's own shield. */
    static Item.Properties shield(Item.Properties q, int lasts) {
        var guard = net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS;
        return q.durability(lasts).component(guard, net.minecraft.world.item.Items.SHIELD.components().get(guard)).equippableUnswappable(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
    }
    static BlockBehaviour.Properties wood() { return p(MapColor.WOOD, 1.2f, SoundType.WOOD).noOcclusion(); }
    public static final Reg<Display> SHELF = Flintfall.BLOCKS.register("shelf", () -> new Display(0, wood())), RACK = Flintfall.BLOCKS.register("tool_rack", () -> new Display(1, wood()));
    public static final Reg<Crate> CRATE = Flintfall.BLOCKS.register("crate", () -> new Crate(wood()));
    public static final Reg<ModBlocks.Storage> TRUNK = Flintfall.BLOCKS.register("trunk", () -> new ModBlocks.Storage(6, wood()));
    public static final Reg<Trough> TROUGH = Flintfall.BLOCKS.register("trough", () -> new Trough(wood())), NEST = Flintfall.BLOCKS.register("nest_box", () -> new Trough(wood()));
    public static final Supplier<BlockEntityType<DisplayBE>> DISPLAY_BE = Flintfall.BES.register("display", () -> Reg.be(DisplayBE::new, Homeware.SHELF.get(), Homeware.RACK.get()));
    public static final Supplier<BlockEntityType<CrateBE>> CRATE_BE = Flintfall.BES.register("crate", () -> Reg.be(CrateBE::new, Homeware.CRATE.get()));
    public static final Supplier<BlockEntityType<TroughBE>> TROUGH_BE = Flintfall.BES.register("trough", () -> Reg.be(TroughBE::new, Homeware.TROUGH.get(), Homeware.NEST.get()));
    static { for (var b : List.of(SHELF, RACK, CRATE, TRUNK, TROUGH, NEST)) Flintfall.ITEMS.registerSimpleBlockItem(b); }
    static void init() {}

    // ---- plants ----
    static boolean isBerry(ItemStack s) { for (String b : BERRIES) if (s.is(Flintfall.item(b))) return true; return false; }
    public static class Crop extends CropBlock {
        final String name;
        Crop(String n, Properties p) { super(p); name = n; }
        @Override protected ItemLike getBaseSeedId() { return Flintfall.item(name + "_seeds"); }
    }
    public static class Wild extends VegetationBlock {
        static final MapCodec<Wild> CODEC = simpleCodec(Wild::new);
        Wild(Properties p) { super(p); }
        @Override protected MapCodec<? extends VegetationBlock> codec() { return CODEC; }
    }
    public static class Berry extends VegetationBlock {
        static final MapCodec<Berry> CODEC = simpleCodec(Berry::new); public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
        Berry(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(AGE, 0)); }
        @Override protected MapCodec<? extends VegetationBlock> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AGE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(AGE) == 0 ? box(3, 0, 3, 13, 8, 13) : box(1, 0, 1, 15, 15, 15); }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (s.getValue(AGE) < 3 && r.nextInt(5) == 0 && l.getRawBrightness(p.above(), 0) >= 9 && Wilds.season(l) != 3) l.setBlock(p, s.cycle(AGE), 2); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (s.getValue(AGE) < 3) return InteractionResult.PASS;
            if (!l.isClientSide()) { popResource(l, p, new ItemStack(asItem(), 2 + l.random.nextInt(3))); l.setBlock(p, s.setValue(AGE, 1), 2); ModBlocks.sound(l, p, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 1); }
            return InteractionResult.SUCCESS;
        }
        @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s, boolean data) { return new ItemStack(asItem()); }
    }

    // ---- shelf, tool rack, drying rack ----
    public static class Display extends ModBlocks.Worksite {
        final int kind;
        Display(int k, Properties p) { super(p); kind = k; registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return true; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DisplayBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            int d = kind == 0 ? 8 : 3; 
            return switch (s.getValue(FACING)) { case NORTH -> box(0, 0, 16 - d, 16, 16, 16); case SOUTH -> box(0, 0, 0, 16, 16, d); case WEST -> box(16 - d, 0, 0, 16, 16, 16); default -> box(0, 0, 0, d, 16, 16); };
        }
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind == 0 ? getShape(s, l, p, c) : Shapes.empty(); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) {
            if (!(l.getBlockEntity(pos) instanceof DisplayBE b)) return;
            Vec3 at = hit.getLocation().subtract(pos.getCenter()); Direction side = st.getValue(FACING).getCounterClockWise();
            b.click(p, held, (at.x * side.getStepX() + at.z * side.getStepZ() > 0 ? 1 : 0) + (at.y > 0 ? 2 : 0));
        }
    }
    public static ItemStack driedFruit(ItemStack s) {
        return s.is(Orchard.FRUIT) || s.is(Items.APPLE) || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Items.MELON_SLICE) || isBerry(s) ? new ItemStack(Flintfall.item("dried_fruit")) : ItemStack.EMPTY;
    }
    public static class DisplayBE extends ModBlocks.SyncedBE {
        public static final int DRY = 4800;
        public final NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY); public int[] time = new int[4];
        public DisplayBE(BlockPos p, BlockState s) { super(DISPLAY_BE.get(), p, s); }
        public int kind() { return ((Display) getBlockState().getBlock()).kind; }
        void click(Player p, ItemStack s, int i) {
            if (!items.get(i).isEmpty()) { ItemStack o = items.get(i); items.set(i, ItemStack.EMPTY); time[i] = 0; ModBlocks.give(p, o); }
            else if (s.isEmpty()) return;
            else if (kind() == 1 && !s.isDamageableItem()) { p.displayClientMessage(Flintfall.msg("tools_only"), true); return; }
            else { items.set(i, s.copyWithCount(kind() == 0 ? s.getCount() : 1)); s.consume(kind() == 0 ? s.getCount() : 1, p); time[i] = 0; }
            ModBlocks.sound(level, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, 1); sync();
        }
        @Override List<ItemStack> contents() { List<ItemStack> o = new ArrayList<>(items); o.removeIf(ItemStack::isEmpty); return o; }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); ContainerHelper.saveAllItems(t, items); t.putIntArray("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); items.clear(); ContainerHelper.loadAllItems(t, items); int[] v = t.getIntArray("time").orElse(new int[0]); if (v.length == 4) time = v; }
    }

    // ---- crate ----
    public static class Crate extends ModBlocks.Worksite {
        Crate(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return true; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new CrateBE(p, s); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof CrateBE b) b.click(p, held); }
    }
    /** Holds 32 stacks of one kind of item. */
    public static class CrateBE extends ModBlocks.SyncedBE {
        public ItemStack kind = ItemStack.EMPTY; public int count;
        public CrateBE(BlockPos p, BlockState s) { super(CRATE_BE.get(), p, s); }
        void click(Player p, ItemStack s) {
            boolean one = p.isSecondaryUseActive();
            if (!s.isEmpty() && (kind.isEmpty() || ItemStack.isSameItemSameComponents(kind, s)) && s.getItem().canFitInsideContainerItems()) { if (kind.isEmpty()) kind = s.copyWithCount(1); int n = Math.min(one ? 1 : s.getCount(), kind.getMaxStackSize() * 32 - count); count += n; s.consume(n, p); }
            else if (s.isEmpty() && count > 0) { int n = Math.min(one ? 1 : kind.getMaxStackSize(), count); ModBlocks.give(p, kind.copyWithCount(n)); count -= n; if (count == 0) kind = ItemStack.EMPTY; }
            ModBlocks.sound(level, worldPosition, SoundEvents.WOOD_HIT, 1.2f); sync();
            p.displayClientMessage(kind.isEmpty() ? Flintfall.msg("crate_empty") : Flintfall.msg("crate", kind.getHoverName(), count, kind.getMaxStackSize() * 32), true);
        }
        @Override List<ItemStack> contents() { List<ItemStack> o = new ArrayList<>(); for (int c = count; c > 0; c -= kind.getMaxStackSize()) o.add(kind.copyWithCount(Math.min(c, kind.getMaxStackSize()))); return o; }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.store("kind", ItemStack.OPTIONAL_CODEC, kind); t.putInt("count", count); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); kind = t.read("kind", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); count = kind.isEmpty() ? 0 : t.getIntOr("count", 0); }
    }

    // ---- trough and nest box ----
    public static class Trough extends ModBlocks.Worksite {
        Trough(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new TroughBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(1, 0, 1, 15, 8, 15); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof TroughBE k && a.getGameTime() % 100 == 0) k.work(); }; }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof TroughBE b) b.click(p, held); }
    }
    static final TagKey<Item> FEED = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("feed"));
    public static class TroughBE extends ModBlocks.SyncedBE {
        /** Portions of feed, or eggs in a nest box. */
        public int amount, time;
        public TroughBE(BlockPos p, BlockState s) { super(TROUGH_BE.get(), p, s); }
        boolean nest() { return getBlockState().is(NEST.get()); }
        void click(Player p, ItemStack s) {
            if (nest()) { if (amount > 0) { ModBlocks.give(p, new ItemStack(Items.EGG, amount)); amount = 0; sync(); } else p.displayClientMessage(Flintfall.msg("nest"), true); return; }
            if (s.is(FEED) && amount < 64) { int n = Math.min(s.getCount(), 64 - amount); amount += n; s.consume(n, p); ModBlocks.sound(level, worldPosition, SoundEvents.CROP_PLANTED, 1); sync(); }
            p.displayClientMessage(Flintfall.msg("trough", amount), true);
        }
        /** Runs every five seconds. */
        public void work() {
            AABB near = new AABB(worldPosition).inflate(6, 3, 6);
            if (nest()) {
                int n = level.getEntitiesOfClass(Chicken.class, near, c -> !c.isBaby()).size();
                if (n > 0 && amount < 8 && (time += Math.min(n, 4)) >= 60) { time = 0; amount++; ModBlocks.sound(level, worldPosition, SoundEvents.CHICKEN_EGG, 1); sync(); }
                setChanged(); return;
            }
            List<Animal> herd = level.getEntitiesOfClass(Animal.class, near, a -> a instanceof Cow || a instanceof Pig || a instanceof Sheep || a instanceof Chicken || a instanceof net.minecraft.world.entity.animal.goat.Goat || a instanceof Rabbit);
            boolean ate = false;
            for (Animal a : herd) {
                if (amount <= 0) break;
                if (a.isBaby()) { if (level.random.nextInt(4) == 0) { a.ageUp(60, true); amount--; ate = true; } }
                else if (herd.size() < 14 && a.getAge() == 0 && a.canFallInLove() && !a.isInLove() && herd.stream().filter(b -> b != a && b.getClass() == a.getClass() && !b.isBaby() && b.getAge() == 0).findAny().isPresent()) { a.setInLove(null); amount--; ate = true; }
            }
            if (ate) { ModBlocks.sound(level, worldPosition, SoundEvents.GENERIC_EAT.value(), .8f); sync(); }
        }
        @Override List<ItemStack> contents() { return amount == 0 ? List.of() : List.of(new ItemStack(nest() ? Items.EGG : Items.WHEAT, amount)); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("amount", amount); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); amount = t.getIntOr("amount", 0); time = t.getIntOr("time", 0); }
    }

    // ---- gear ----
    /** Still a working pickaxe, but right-clicking stone tells you what ore is close. */
    static class Prospector extends Item {
        Prospector(Properties p) { super(p); }
        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel(); Player p = c.getPlayer(); BlockPos at = c.getClickedPos();
            if (p == null || !l.getBlockState(at).is(BlockTags.MINEABLE_WITH_PICKAXE)) return InteractionResult.PASS;
            if (!l.isClientSide()) {
                p.displayClientMessage(survey(l, at), false); p.getCooldowns().addCooldown(c.getItemInHand(), 30);
                c.getItemInHand().hurtAndBreak(1, p, (c.getHand()).asEquipmentSlot()); l.playSound(null, at, SoundEvents.NETHERITE_BLOCK_HIT, SoundSource.BLOCKS, 1, 1.4f);
            }
            return InteractionResult.SUCCESS;
        }
    }
    static final TagKey<Block> ORES = TagKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "ores"));
    public static Component survey(Level l, BlockPos at) {
        Map<String, Integer> n = new HashMap<>(); Map<String, Component> names = new HashMap<>();
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-10, -10, -10), at.offset(10, 10, 10))) {
            BlockState s = l.getBlockState(q); if (!s.is(ORES)) continue;
            String k = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().replace("deepslate_", ""); n.merge(k, 1, Integer::sum); if (!names.containsKey(k) || !s.getBlock().getDescriptionId().contains("deepslate")) names.put(k, s.getBlock().getName());
        }
        if (n.isEmpty()) return Flintfall.msg("no_ore");
        var o = Component.empty(); boolean[] any = {false};
        n.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(6).forEach(e -> { if (any[0]) o.append(", "); any[0] = true; int v = e.getValue(); o.append(names.get(e.getKey())).append(" (").append(Flintfall.msg(v > 25 ? "much" : v > 8 ? "some" : "little")).append(")"); });
        return Flintfall.msg("survey", o);
    }
    static class MetalArrow extends ArrowItem {
        final float damage;
        MetalArrow(float d, Properties p) { super(p); damage = d; }
        @Override public AbstractArrow createArrow(Level l, ItemStack ammo, LivingEntity who, ItemStack weapon) { Arrow a = new Arrow(l, who, ammo.copyWithCount(1), weapon); a.setBaseDamage(damage); return a; }
        @Override public Projectile asProjectile(Level l, Position p, ItemStack s, Direction d) { Arrow a = new Arrow(l, p.x(), p.y(), p.z(), s.copyWithCount(1), null); a.setBaseDamage(damage); a.pickup = AbstractArrow.Pickup.ALLOWED; return a; }
    }
    static class StrongBow extends BowItem {
        final float pull;
        StrongBow(float f, Properties p) { super(p); pull = f; }
        @Override protected void shootProjectile(LivingEntity who, Projectile a, int i, float v, float spread, float angle, LivingEntity target) { super.shootProjectile(who, a, i, v * pull, spread * .8f, angle, target); }
    }
    /** Hold it while falling to glide. */
    public static void glide(Player p) { Glider.glide(p); }
    static class Glider extends Item {
        Glider(Properties p) { super(p); }
        /** Runs on both sides for whoever holds one: the client moves the player, the server wears it down. */
        static void glide(Player p) {
            ItemStack s = p.getMainHandItem().getItem() instanceof Glider ? p.getMainHandItem() : p.getOffhandItem(); if (!(s.getItem() instanceof Glider) || p.onGround() || p.isInWater() || p.getAbilities().flying || p.isPassenger() || p.getDeltaMovement().y > -.1) return;
            Vec3 v = p.getDeltaMovement(), look = p.getLookAngle(); double dive = Math.max(0, -look.y);
            p.setDeltaMovement(v.x * .92 + look.x * (.045 + dive * .05), Math.max(v.y, -.11 - dive * .35), v.z * .92 + look.z * (.045 + dive * .05)); p.resetFallDistance();
            if (!p.level().isClientSide() && p.tickCount % 20 == 0) s.hurtAndBreak(1, p, s == p.getMainHandItem() ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        }
    }
    /** Its durability bar is the water left inside. */
    static class Can extends Item {
        Can(Properties p) { super(p); }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h); BlockHitResult r = getPlayerPOVHitResult(l, p, ClipContext.Fluid.SOURCE_ONLY);
            if (r.getType() != HitResult.Type.BLOCK || !l.getFluidState(r.getBlockPos()).is(FluidTags.WATER)) return InteractionResult.PASS;
            s.setDamageValue(0); p.playSound(SoundEvents.BUCKET_FILL, 1, 1.2f); return InteractionResult.SUCCESS;
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel(); BlockPos at = c.getClickedPos(); if (l.getBlockState(at).getBlock() instanceof CropBlock) at = at.below();
            if (!l.getBlockState(at).is(Blocks.FARMLAND)) return InteractionResult.PASS;
            ItemStack s = c.getItemInHand(); if (s.getDamageValue() >= s.getMaxDamage() - 1) { if (!l.isClientSide() && c.getPlayer() != null) c.getPlayer().displayClientMessage(Flintfall.msg("can_empty"), true); return InteractionResult.FAIL; }
            if (l instanceof ServerLevel sl) {
                for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
                    BlockState f = l.getBlockState(q); if (!f.is(Blocks.FARMLAND)) continue;
                    l.setBlock(q, f.setValue(FarmBlock.MOISTURE, 7), 2); BlockPos u = q.above().immutable(); BlockState k = l.getBlockState(u);
                    if (k.getBlock() instanceof CropBlock && l.random.nextInt(3) == 0) k.randomTick(sl, u, l.random);
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, q.getX() + .5, q.getY() + 1.2, q.getZ() + .5, 4, .3, .1, .3, 0);
                }
                if (c.getPlayer() == null || !c.getPlayer().hasInfiniteMaterials()) s.setDamageValue(s.getDamageValue() + 1);
                ModBlocks.sound(l, at, SoundEvents.WEATHER_RAIN, 1.4f);
            }
            return InteractionResult.SUCCESS;
        }
    }
    private Homeware() {}
}
