package dev.livingseasons.drive;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Oil out of the ground, and what a refinery makes of it: gasoline for cars, jet fuel for what flies. */
public class Fuel {
	/** How long a can lasts in a tank, in ticks. */
	public static final int CAN = Aircraft.TANK / 2;
	/** Ticks for a can of oil where there is plenty and elsewhere, for a can of fuel, and how long coal burns. */
	public static final int RICH = 1200, POOR = 3600, COOKS = 600, COAL = 2400;
	private static final int HOLDS = 8;
	private static final Pattern OILY = Pattern.compile("desert|badlands|swamp|beach|ocean");

	public static final Item EMPTY = Aircraft.item("fuel_can", Item::new, 16), CRUDE = Aircraft.item("crude_oil", Item::new, 16), GASOLINE = Aircraft.item("gasoline", Item::new, 16), JET = Aircraft.item("jet_fuel", Item::new, 16);
	public static final Block PUMP = block("oil_pump", Pump::new), REFINERY = block("refinery", p -> new Refinery(p.lightLevel(s -> s.getValue(Refinery.LIT) ? 9 : 0)));
	public static final BlockEntityType<PumpEntity> PUMPS = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("oil_pump"), FabricBlockEntityTypeBuilder.create(PumpEntity::new, PUMP).build());
	public static final BlockEntityType<RefineryEntity> REFINES = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("refinery"), FabricBlockEntityTypeBuilder.create(RefineryEntity::new, REFINERY).build());
	/** Made at the vehicle workbench. */
	public static final List<Item> MACHINES = List.of(PUMP.asItem(), REFINERY.asItem());

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), make, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6).sound(SoundType.METAL).noOcclusion());
		Items.registerBlock(b);
		return b;
	}

	public static boolean isFuel(ItemStack s) {
		return s.is(GASOLINE) || s.is(JET) || s.is(CRUDE);
	}

	/** One of what is held becomes something else. */
	public static void swap(Player p, ItemStack held, Item to) {
		held.consume(1, p);
		if (!p.hasInfiniteMaterials() || held.is(EMPTY)) p.getInventory().placeItemBackInInventory(new ItemStack(to));
	}

	public static boolean oily(String biome) {
		return OILY.matcher(biome).find();
	}

	private static void say(Player p, String key, Object... with) {
		p.displayClientMessage(Component.translatable("living_seasons.fuel." + key, with), true);
	}

	abstract static class Machine extends Block implements EntityBlock {
		Machine(Properties p) {
			super(p);
		}

		abstract void used(Level level, BlockPos pos, Player p, ItemStack held);

		@Override
		protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			if (!level.isClientSide()) used(level, pos, p, held);
			return InteractionResult.SUCCESS;
		}

		@Override
		public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
			return !(level instanceof ServerLevel l) ? null : (a, pos, state, e) -> {
				if (e instanceof PumpEntity b) b.tick(l, state);
				else if (e instanceof RefineryEntity b) b.tick(l, state);
			};
		}
	}

	/** Nods while it draws oil out of the ground. */
	public static class Pump extends Machine {
		public static final IntegerProperty NOD = IntegerProperty.create("nod", 0, 2);

		Pump(Properties p) {
			super(p);
			registerDefaultState(defaultBlockState().setValue(NOD, 0));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(NOD);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return box(0, 0, 1, 16, 16, 15);
		}

		@Override
		public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
			return new PumpEntity(pos, s);
		}

		@Override
		void used(Level level, BlockPos pos, Player p, ItemStack held) {
			if (level.getBlockEntity(pos) instanceof PumpEntity b) b.used(p, held);
		}
	}

	public static class PumpEntity extends BlockEntity {
		public int oil, time;

		public PumpEntity(BlockPos pos, BlockState s) {
			super(PUMPS, pos, s);
		}

		/** It has to stand on the ground itself, not on something built. */
		private String ground(Level l) {
			if (l.dimension() != Level.OVERWORLD) return "dry";
			BlockState s = l.getBlockState(worldPosition.below());
			return s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND) || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || s.is(net.minecraft.tags.BlockTags.TERRACOTTA) || s.is(Blocks.GRAVEL) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CLAY)
				? l.getBiome(worldPosition).unwrapKey().filter(k -> oily(k.identifier().getPath())).map(k -> "rich").orElse("poor") : "ground";
		}

		void used(Player p, ItemStack held) {
			if (held.is(EMPTY) && oil > 0) {
				swap(p, held, CRUDE);
				oil--;
				setChanged();
				level.playSound(null, worldPosition, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 0.7F);
			}
			say(p, ground(level), oil, HOLDS);
		}

		public void tick(ServerLevel l, BlockState s) {
			String on = oil < HOLDS ? ground(l) : "";
			boolean works = on.equals("rich") || on.equals("poor");
			long t = l.getGameTime();
			if (works) {
				setChanged();
				if (++time >= (on.equals("rich") ? RICH : POOR)) {
					time = 0;
					oil++;
					l.playSound(null, worldPosition, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.BLOCKS, 0.6F, 0.6F);
				}
			}
			// Up, level, down, level.
			int nod = works ? (int) (t / 8 % 4) : 0;
			nod = nod == 3 ? 0 : nod == 1 ? 0 : nod == 0 && works ? 1 : nod;
			if (s.getValue(Pump.NOD) != nod) l.setBlock(worldPosition, s.setValue(Pump.NOD, nod), 2);
			if (works && t % 32 == 0) l.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.12F, 0.6F);
		}

		@Override
		protected void saveAdditional(ValueOutput out) {
			super.saveAdditional(out);
			out.putInt("oil", oil);
			out.putInt("time", time);
		}

		@Override
		protected void loadAdditional(ValueInput in) {
			super.loadAdditional(in);
			oil = in.getIntOr("oil", 0);
			time = in.getIntOr("time", 0);
		}
	}

	/** Boils oil over a coal fire. Sneak and use it with an empty hand to choose what comes out. */
	public static class Refinery extends Machine {
		public static final BooleanProperty LIT = BlockStateProperties.LIT;

		Refinery(Properties p) {
			super(p);
			registerDefaultState(defaultBlockState().setValue(LIT, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(LIT);
		}

		@Override
		public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
			return new RefineryEntity(pos, s);
		}

		@Override
		public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
			if (s.getValue(LIT)) level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.8, pos.getY() + 1.3, pos.getZ() + 0.8, 0, 0.04, 0);
		}

		@Override
		void used(Level level, BlockPos pos, Player p, ItemStack held) {
			if (level.getBlockEntity(pos) instanceof RefineryEntity b) b.used(p, held);
		}
	}

	public static class RefineryEntity extends BlockEntity {
		public int crude, gasoline, jet, heat, time;
		public boolean flies;

		public RefineryEntity(BlockPos pos, BlockState s) {
			super(REFINES, pos, s);
		}

		private void sound(SoundEvent s, float pitch) {
			level.playSound(null, worldPosition, s, SoundSource.BLOCKS, 0.8F, pitch);
			setChanged();
		}

		/** Jet fuel takes two cans of oil. */
		private boolean ready() {
			return crude >= (flies ? 2 : 1) && gasoline + jet < HOLDS;
		}

		void used(Player p, ItemStack held) {
			if (held.isEmpty() && p.isSecondaryUseActive()) {
				flies = !flies;
				time = 0;
				sound(SoundEvents.LEVER_CLICK, 1);
			} else if (held.is(CRUDE) && crude < HOLDS) {
				swap(p, held, EMPTY);
				crude++;
				sound(SoundEvents.BUCKET_EMPTY, 0.7F);
			} else if ((held.is(Items.COAL) || held.is(Items.CHARCOAL)) && heat <= COAL * 7) {
				held.consume(1, p);
				heat += COAL;
				sound(SoundEvents.GRAVEL_PLACE, 0.8F);
			} else if (held.is(EMPTY) && gasoline + jet > 0) {
				boolean takesJet = gasoline == 0 || flies && jet > 0;
				if (takesJet) jet--;
				else gasoline--;
				swap(p, held, takesJet ? JET : GASOLINE);
				sound(SoundEvents.BUCKET_FILL, 1);
			}
			say(p, heat == 0 ? "cold" : "refines", crude, gasoline, jet, Component.translatable(flies ? "item.living_seasons.jet_fuel" : "item.living_seasons.gasoline"));
		}

		public void tick(ServerLevel l, BlockState s) {
			boolean on = heat > 0 && ready();
			if (on) {
				heat--;
				setChanged();
				if (++time >= COOKS) {
					time = 0;
					crude -= flies ? 2 : 1;
					if (flies) jet++;
					else gasoline++;
					sound(SoundEvents.BREWING_STAND_BREW, 0.8F);
				}
			}
			if (s.getValue(Refinery.LIT) != on) l.setBlockAndUpdate(worldPosition, s.setValue(Refinery.LIT, on));
		}

		@Override
		protected void saveAdditional(ValueOutput out) {
			super.saveAdditional(out);
			out.putInt("crude", crude);
			out.putInt("gasoline", gasoline);
			out.putInt("jet", jet);
			out.putInt("heat", heat);
			out.putInt("time", time);
			out.putBoolean("flies", flies);
		}

		@Override
		protected void loadAdditional(ValueInput in) {
			super.loadAdditional(in);
			crude = in.getIntOr("crude", 0);
			gasoline = in.getIntOr("gasoline", 0);
			jet = in.getIntOr("jet", 0);
			heat = in.getIntOr("heat", 0);
			time = in.getIntOr("time", 0);
			flies = in.getBooleanOr("flies", false);
		}
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			for (Item i : List.of(EMPTY, CRUDE, GASOLINE, JET)) e.accept(i);
			MACHINES.forEach(e::accept);
		});
	}
}
