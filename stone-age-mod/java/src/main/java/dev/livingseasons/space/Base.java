package dev.livingseasons.space;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.drive.Fuel;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What a moon base is made of. An oxygenator melts ice into oxygen while it has power, and fills the sealed room it stands in.
 * Solar panels make power, cells keep it for the night, and tethers carry both as far as somebody plants them.
 */
public class Base {
	/** How far apart two things may stand to be connected, how near to a tether one breathes, and how many blocks of air fill a room at most. */
	public static final int REACH = 8, NEAR = 6, ROOM = 4000;
	/** Oxygen is counted in ticks of one person's breath, power in ticks of one oxygenator. */
	public static final int ICE = 12000, HOLDS = 96000, CELL = 48000, OWN = 2400, FUEL = 12000;

	enum Kind { OXYGENATOR, SOLAR, CELL, TETHER }

	private static final BlockBehaviour.Properties metal() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6).sound(SoundType.METAL);
	}

	public static final Block PAD = block("launch_pad", LaunchPad::new, metal().noOcclusion().lightLevel(s -> s.getValue(LaunchPad.PART) % 2 == 1 && s.getValue(LaunchPad.PART) != 5 ? 10 : 0)), HULL = block("hull_panel", Block::new, metal()), WINDOW = block("hull_window", TransparentBlock::new, metal().strength(1, 6).sound(SoundType.GLASS).noOcclusion().isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)),
		AIRLOCK = block("airlock_door", Airlock::new, metal().noOcclusion().isViewBlocking((s, l, p) -> false)),
		OXYGENATOR = block("oxygenator", p -> new Machine(Kind.OXYGENATOR, p), metal().noOcclusion().lightLevel(s -> s.getValue(Machine.LIT) ? 9 : 0)), SOLAR = block("solar_panel", p -> new Machine(Kind.SOLAR, p), metal().noOcclusion()),
		POWER_CELL = block("power_cell", p -> new Machine(Kind.CELL, p), metal().noOcclusion()), TETHER = block("oxygen_tether", p -> new Machine(Kind.TETHER, p), metal().strength(0.4F).noOcclusion().noCollision().lightLevel(s -> s.getValue(Machine.LIT) ? 12 : 0));
	public static final BlockEntityType<Node> NODES = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("moon_base"), FabricBlockEntityTypeBuilder.create(Node::new, OXYGENATOR, SOLAR, POWER_CELL, TETHER).build());

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties p) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), make, p);
		Items.registerBlock(b);
		return b;
	}

	/** All that are loaded, by world. */
	private static final Map<ResourceKey<Level>, Map<BlockPos, Node>> ALL = new HashMap<>();

	private static Map<BlockPos, Node> all(Level level) {
		Map<BlockPos, Node> in = ALL.computeIfAbsent(level.dimension(), k -> new HashMap<>());
		in.values().removeIf(n -> n.isRemoved() || n.getLevel() != level);
		return in;
	}

	/** The oxygenator whose air fills this spot. */
	public static @org.jspecify.annotations.Nullable Node airAt(ServerLevel level, BlockPos p) {
		long at = p.asLong();
		for (Node n : all(level).values()) if (n.runs && n.air.contains(at)) return n;
		return null;
	}

	/** The oxygenator that somebody here is connected to by a tether. */
	public static @org.jspecify.annotations.Nullable Node lineAt(ServerLevel level, Vec3 p) {
		for (Node n : all(level).values()) if ((n.kind() == Kind.TETHER || n.kind() == Kind.OXYGENATOR) && n.from != null && n.from.runs && !n.from.isRemoved() && Vec3.atCenterOf(n.getBlockPos()).distanceToSqr(p) < NEAR * NEAR) return n.from;
		return null;
	}

	/** Air does not get through whole blocks, nor through a closed airlock. */
	static boolean tight(BlockGetter level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.getBlock() instanceof Airlock ? !s.getValue(Airlock.OPEN) : !s.isAir() && s.isCollisionShapeFullBlock(level, p);
	}

	/** As many side by side as one likes make one door. They open and close together, and by themselves behind nobody: mind the air. */
	public static class Airlock extends Block {
		public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

		Airlock(Properties p) {
			super(p);
			registerDefaultState(defaultBlockState().setValue(OPEN, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(OPEN);
		}

		@Override
		protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return s.getValue(OPEN) ? Shapes.empty() : Shapes.block();
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			boolean open = !s.getValue(OPEN);
			Set<BlockPos> door = new LinkedHashSet<>(List.of(pos));
			ArrayDeque<BlockPos> next = new ArrayDeque<>(door);
			while (!next.isEmpty() && door.size() < 32) {
				BlockPos q = next.poll();
				for (Direction d : Direction.values()) if (level.getBlockState(q.relative(d)).is(this) && door.add(q.relative(d))) next.add(q.relative(d));
			}
			for (BlockPos q : door) level.setBlock(q, level.getBlockState(q).setValue(OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			level.playSound(null, pos, open ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.6F, 1.3F);
			if (Moon.on(level)) level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.5F);
			return InteractionResult.SUCCESS;
		}
	}

	public static class Machine extends Block implements EntityBlock {
		public static final BooleanProperty LIT = BlockStateProperties.LIT;
		private static final VoxelShape POST = Block.box(5, 0, 5, 11, 16, 11), PANEL = Shapes.or(Block.box(0, 10, 0, 16, 11.5, 16), Block.box(4, 0, 4, 12, 1, 12), Block.box(7, 1, 7, 9, 10, 9));
		final Kind kind;

		Machine(Kind kind, Properties p) {
			super(p);
			this.kind = kind;
			registerDefaultState(defaultBlockState().setValue(LIT, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(LIT);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return kind == Kind.TETHER ? POST : kind == Kind.SOLAR ? PANEL : Shapes.block();
		}

		@Override
		public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
			return new Node(pos, s);
		}

		@Override
		public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
			return !(level instanceof ServerLevel l) ? null : (a, pos, state, e) -> {
				if (e instanceof Node n) n.tick(l);
			};
		}

		@Override
		protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			// Building goes on where somebody sneaks, and with what is no use to it.
			if (kind != Kind.OXYGENATOR && held.getItem() instanceof net.minecraft.world.item.BlockItem) return InteractionResult.TRY_WITH_EMPTY_HAND;
			if (level instanceof ServerLevel l && level.getBlockEntity(pos) instanceof Node n) n.used(l, p, held);
			return InteractionResult.SUCCESS;
		}
	}

	public static class Node extends BlockEntity {
		private int oxygen, power, told;
		private long seen = -1;
		/** Counted from the oxygenator: whether it works, and where its air is. */
		boolean runs, sealed;
		LongOpenHashSet air = new LongOpenHashSet();
		/** The oxygenator this one is connected to. */
		@org.jspecify.annotations.Nullable Node from;

		public Node(BlockPos pos, BlockState s) {
			super(NODES, pos, s);
		}

		Kind kind() {
			return ((Machine) getBlockState().getBlock()).kind;
		}

		public int oxygen() {
			return oxygen;
		}

		public int power() {
			return power;
		}

		public boolean runs() {
			return runs;
		}

		public boolean sealed() {
			return sealed;
		}

		/** For tests as well. */
		public void put(int oxygen, int power) {
			this.oxygen = Mth.clamp(oxygen, 0, HOLDS);
			this.power = Mth.clamp(power, 0, kind() == Kind.CELL ? CELL : OWN);
			setChanged();
		}

		void breathed(int by) {
			if (Moon.on(level)) put(oxygen - by, power);
		}

		/** Sun on the panel. */
		private boolean sunny(ServerLevel l) {
			return l.canSeeSky(worldPosition.above()) && (Moon.on(l) ? Moon.sun(l.getDayTime()) > 0.02 : l.dimension() == Level.OVERWORLD && l.isBrightOutside() && !l.isRaining());
		}

		private void lit(ServerLevel l, boolean on) {
			if (getBlockState().getValue(Machine.LIT) != on) l.setBlock(worldPosition, getBlockState().setValue(Machine.LIT, on), Block.UPDATE_CLIENTS);
		}

		void tick(ServerLevel l) {
			all(l).put(worldPosition, this);
			if (kind() == Kind.TETHER) {
				if (l.getGameTime() % 10 == 0) lit(l, from != null && !from.isRemoved() && from.runs);
				if (l.getGameTime() - seen > 45) from = null;
				return;
			}
			if (kind() == Kind.OXYGENATOR && (l.getGameTime() + worldPosition.hashCode()) % 20 == 0) work(l);
		}

		/** Everything within reach of one another, from here. Another oxygenator counts for itself. */
		private List<Node> net(ServerLevel l) {
			Map<BlockPos, Node> left = new HashMap<>(all(l));
			left.remove(worldPosition);
			List<Node> net = new ArrayList<>(List.of(this));
			for (int i = 0; i < net.size(); i++) {
				BlockPos at = net.get(i).worldPosition;
				if (i > 0 && net.get(i).kind() == Kind.OXYGENATOR) continue;
				for (var it = left.values().iterator(); it.hasNext(); ) {
					Node n = it.next();
					if (n.worldPosition.distSqr(at) > REACH * REACH) continue;
					net.add(n);
					it.remove();
				}
			}
			return net;
		}

		/** Once a second. */
		public void work(ServerLevel l) {
			long now = l.getGameTime();
			List<Node> net = net(l);
			int made = 0;
			for (Node n : net) {
				if (n.kind() == Kind.TETHER && (n.from == null || n.from == this || !n.from.runs || now - n.seen > 45)) {
					n.from = this;
					n.seen = now;
				}
				// One panel feeds one oxygenator.
				if (n.kind() == Kind.SOLAR && (n.from == this || now - n.seen > 45)) {
					n.from = this;
					n.seen = now;
					if (n.sunny(l)) made += 40;
				}
			}
			from = this;
			power += made - 20;
			for (Node n : net) if (n.kind() == Kind.CELL) {
				int move = power > OWN ? Math.min(power - OWN, CELL - n.power) : power < 20 ? -Math.min(n.power, 20 - power + 100) : 0;
				if (move == 0) continue;
				n.put(0, n.power + move);
				power -= move;
			}
			boolean powered = power >= 0, moon = Moon.on(l), was = sealed;
			power = Mth.clamp(power, 0, OWN);
			if (moon && powered) breathed(1 + air.size() / 200);
			runs = powered && (!moon || oxygen > 0);
			lit(l, runs);
			setChanged();
			if (!moon) return;
			LongOpenHashSet room = room(l);
			sealed = room != null;
			air = room == null ? new LongOpenHashSet() : room;
			if (was && !sealed && runs) {
				l.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 0.8F);
				l.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, 30, 1.5, 0.6, 1.5, 0.05);
				for (var p : l.players()) if (p.blockPosition().closerThan(worldPosition, 24)) Moon.say(p, "leak");
			}
		}

		/** All the air around it as far as walls go, or null if it gets out somewhere. */
		private @org.jspecify.annotations.Nullable LongOpenHashSet room(ServerLevel l) {
			LongOpenHashSet in = new LongOpenHashSet();
			LongArrayFIFOQueue next = new LongArrayFIFOQueue();
			in.add(worldPosition.asLong());
			next.enqueue(worldPosition.asLong());
			BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
			while (!next.isEmpty()) {
				long at = next.dequeueLong();
				for (Direction d : Direction.values()) {
					q.set(BlockPos.of(at)).move(d);
					if (in.contains(q.asLong()) || !l.isLoaded(q)) continue;
					if (tight(l, q)) continue;
					if (in.size() >= ROOM || q.getY() >= l.getHeight(Heightmap.Types.MOTION_BLOCKING, q.getX(), q.getZ())) return null;
					in.add(q.asLong());
					next.enqueue(q.asLong());
				}
			}
			return in.size() < 2 ? null : in;
		}

		void used(ServerLevel l, Player p, ItemStack held) {
			boolean moon = Moon.on(l);
			if (kind() == Kind.SOLAR) Moon.say(p, sunny(l) ? "sun" : "dark");
			else if (kind() == Kind.CELL) Moon.say(p, "cell", power * 100 / CELL);
			else if (kind() == Kind.TETHER) Moon.say(p, from != null && from.runs ? "tether_on" : "tether_off");
			else if (held.is(Moon.ICE.asItem()) || held.is(Items.ICE) || held.is(Items.PACKED_ICE)) {
				if (oxygen > HOLDS - ICE / 2) Moon.say(p, "iced");
				else {
					held.consume(1, p);
					put(oxygen + ICE, power);
					l.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.7F, 1.3F);
					status(p, moon);
				}
			} else if (!runs) Moon.say(p, power <= 0 ? "unpowered" : moon && oxygen <= 0 ? "dry" : "unpowered");
			else if (held.is(Moon.AIR_TANK) && held.isDamaged()) {
				int by = moon ? Math.min(held.getDamageValue(), oxygen / 20) : held.getDamageValue();
				held.setDamageValue(held.getDamageValue() - by);
				breathed(by * 20);
				l.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8F, 1.5F);
				Moon.say(p, "tank");
			} else if (held.is(Fuel.JET) || held.is(Fuel.EMPTY) && moon) {
				// Oxygen makes kerosene burn without air. Ice is oxygen and hydrogen, which burns on its own.
				int needs = held.is(Fuel.JET) ? FUEL : FUEL * 2;
				if (moon && oxygen < needs) Moon.say(p, held.is(Fuel.JET) ? "dry" : "more_ice");
				else {
					Fuel.swap(p, held, Moon.ROCKET_FUEL);
					breathed(needs);
					l.playSound(null, worldPosition, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 0.8F);
				}
			} else status(p, moon);
		}

		private void status(Player p, boolean moon) {
			told = air.size();
			Moon.say(p, "status", moon ? oxygen * 100 / HOLDS : 100, power * 100 / OWN, !moon ? Moon.word("earthly") : sealed ? Moon.word("sealed", told) : Moon.word("open"));
		}

		@Override
		protected void saveAdditional(ValueOutput out) {
			super.saveAdditional(out);
			out.putInt("oxygen", oxygen);
			out.putInt("power", power);
		}

		@Override
		protected void loadAdditional(ValueInput in) {
			super.loadAdditional(in);
			oxygen = in.getIntOr("oxygen", 0);
			power = in.getIntOr("power", 0);
		}
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> {
			for (Block b : List.of(PAD, HULL, WINDOW, AIRLOCK, OXYGENATOR, SOLAR, POWER_CELL, TETHER)) e.accept(b);
		});
	}
}
