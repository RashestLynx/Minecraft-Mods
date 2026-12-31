package dev.livingseasons.lab;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.block.ModBlocks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What happens when one goes off: a crater that opens from the middle outward, scorched land around it, and radiation for three days. */
public class Nukes {
	/** How wide the crater is, from its middle. */
	public static final int MINI = 12, NUKE = 24, HYDROGEN = 40, GIANT = 80;
	/** Ticks until the radiation is gone. */
	public static final int FADES = 72000;
	/** So much further than the crater the heat reaches, and the blast and the radiation. */
	private static final double SCORCH = 1.7, REACH = 2;
	/** Columns of blocks dug in one tick. */
	private static final int DIG = 160;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	/** dug: columns done so far, from the middle. */
	public record Blast(BlockPos at, int radius, long since, int dug, boolean breaks) {
		static final Codec<Blast> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("at").forGetter(Blast::at),
			Codec.INT.fieldOf("radius").forGetter(Blast::radius),
			Codec.LONG.fieldOf("since").forGetter(Blast::since),
			Codec.INT.fieldOf("dug").forGetter(Blast::dug),
			Codec.BOOL.fieldOf("breaks").forGetter(Blast::breaks)).apply(i, Blast::new));
	}

	private static final AttachmentType<List<Blast>> BLASTS = AttachmentRegistry.createPersistent(LivingSeasons.id("blasts"), Blast.CODEC.listOf());
	/** Every column within reach of a blast this wide, the closest first. */
	private static final Map<Integer, List<int[]>> COLUMNS = new HashMap<>();

	public static void init() {
	}

	private static List<int[]> columns(int radius) {
		return COLUMNS.computeIfAbsent(radius, r -> {
			int far = (int) Math.ceil(r * SCORCH);
			List<int[]> all = new ArrayList<>();
			for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) if (x * x + z * z <= far * far) all.add(new int[]{x, z});
			all.sort(java.util.Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
			return all;
		});
	}

	public static List<Blast> blasts(ServerLevel level) {
		return level.getAttachedOrElse(BLASTS, List.of());
	}

	/** How radioactive a place is, 0 to 1. */
	public static float fallout(ServerLevel level, double x, double y, double z) {
		float most = 0;
		for (Blast b : blasts(level)) {
			double d = Math.sqrt(b.at.distToCenterSqr(x, y, z)) / (b.radius * REACH), age = (level.getGameTime() - b.since) / (double) FADES;
			if (d < 1 && age < 1) most = Math.max(most, (float) ((1 - d) * (1 - age)));
		}
		return most;
	}

	public static void detonate(ServerLevel level, BlockPos at, int radius) {
		detonate(level, at, radius, true);
	}

	/** Without `breaks` it leaves every block as it is, also what is only lying around. */
	public static void detonate(ServerLevel level, BlockPos at, int radius, boolean breaks) {
		List<Blast> all = new ArrayList<>(blasts(level));
		all.add(new Blast(at.immutable(), radius, level.getGameTime(), 0, breaks && SeasonConfig.INSTANCE.nukesBreakLand));
		level.setAttached(BLASTS, List.copyOf(all));
		Vec3 mid = at.getCenter();
		hurt(level, mid, radius, breaks);
		for (var p : level.players()) {
			level.sendParticles(p, Chemistry.NUKE_CLOUD, true, true, mid.x, mid.y, mid.z, 0, radius, 0, 0, 1);
			double far = p.position().distanceTo(mid);
			if (far > 400) continue;
			// From where they stand, so that it carries. Sound takes its time.
			float loud = (float) Math.clamp(1.6 - far / 300, 0.3, 1.5);
			Vec3 from = p.getEyePosition().add(mid.subtract(p.getEyePosition()).normalize().scale(Math.min(far, 8)));
			dev.livingseasons.world.SeasonEngine.later(1 + (int) (far / 17), () -> {
				level.playSound(null, from.x, from.y, from.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, loud * 2, 0.5F);
				level.playSound(null, from.x, from.y, from.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, loud * 2, 0.5F);
			});
		}
	}

	private static void hurt(ServerLevel level, Vec3 mid, int radius, boolean breaks) {
		double reach = radius * REACH;
		for (Entity e : level.getEntities((Entity) null, new AABB(mid, mid).inflate(reach), e -> !e.isSpectator())) {
			double d = e.position().distanceTo(mid) / reach;
			if (d >= 1) continue;
			if (!breaks && !(e instanceof LivingEntity)) continue;
			if (e instanceof ItemEntity) {
				if (d < 0.5) e.discard();
				continue;
			}
			if (!(e instanceof LivingEntity who)) {
				if (d < 0.5) e.hurtServer(level, level.damageSources().explosion(null, null), 1000);
				continue;
			}
			double power = 1 - d;
			boolean sheltered = level.clip(new ClipContext(mid, who.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() != HitResult.Type.MISS;
			float damage = (float) (250 * power * power * power * (sheltered ? 0.4 : 1));
			who.hurtServer(level, level.damageSources().explosion(null, null), damage);
			Vec3 away = who.position().subtract(mid).multiply(1, 0, 1).normalize();
			who.push(away.x * power * 3, power * 1.5, away.z * power * 3);
			who.hurtMarked = true;
			if (!sheltered && breaks) who.igniteForSeconds((float) (8 * power));
		}
	}

	public static void tick(ServerLevel level) {
		List<Blast> all = blasts(level);
		if (all.isEmpty()) return;
		List<Blast> next = new ArrayList<>();
		boolean changed = false;
		for (Blast b : all) {
			List<int[]> columns = columns(b.radius);
			if (b.breaks && b.dug < columns.size()) {
				int to = b.dug;
				while (to < Math.min(columns.size(), b.dug + DIG) && awake(level, b.at.offset(columns.get(to)[0], 0, columns.get(to)[1]))) to++;
				for (int i = b.dug; i < to; i++) dig(level, b, columns.get(i)[0], columns.get(i)[1]);
				b = new Blast(b.at, b.radius, b.since, to, true);
				changed = true;
			}
			if (level.getGameTime() - b.since < FADES) next.add(b);
			else changed = true;
		}
		if (changed) level.setAttached(BLASTS, List.copyOf(next));
	}

	/** Whoever is far enough away to live has left that land asleep. So it is woken for a moment, a few chunks at a time. */
	private static boolean awake(ServerLevel level, BlockPos p) {
		if (level.hasChunkAt(p)) return true;
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(p), 2);
		return false;
	}

	private static void dig(ServerLevel level, Blast b, int dx, int dz) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(b.at.getX() + dx, 0, b.at.getZ() + dz);
		if (!level.hasChunkAt(p)) return;
		RandomSource random = level.random;
		// Its rim is ragged.
		double d = Math.sqrt(dx * dx + dz * dz) / b.radius + (random.nextDouble() - 0.5) * 0.06;
		int top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) - 1, b.at.getY() + b.radius * 3 / 2);
		if (d >= 1) {
			scorch(level, p, top, b.at.getY() - b.radius, 1 - (d - 1) / (SCORCH - 1), random);
			return;
		}
		int bottom = Math.max(level.getMinY() + 1, b.at.getY() - (int) Math.round(b.radius * 0.5 * (1 - d * d)) - random.nextInt(2));
		BlockState fill = Blocks.AIR.defaultBlockState();
		for (int y = top; y >= bottom; y--) {
			BlockState s = level.getBlockState(p.setY(y));
			// A lake stays a lake, only deeper.
			if (s.is(Blocks.WATER)) fill = Blocks.WATER.defaultBlockState();
			if (s.isAir() || s == fill || s.getDestroySpeed(level, p) < 0) continue;
			level.setBlock(p, fill, QUIET);
		}
		BlockState floor = level.getBlockState(p.setY(bottom - 1));
		if (floor.getDestroySpeed(level, p) >= 0 && !floor.isAir() && floor.getFluidState().isEmpty() && random.nextInt(3) > 0) {
			int r = random.nextInt(20);
			level.setBlock(p, (r < 1 && d < 0.6 ? Blocks.MAGMA_BLOCK : r < 9 ? Blocks.BLACKSTONE : r < 14 ? Blocks.TUFF : Blocks.GRAVEL).defaultBlockState(), QUIET);
		}
		if (fill.isAir() && random.nextInt(40) == 0) burn(level, p.above());
		// Water and lava that were cut open run in.
		if (d > 0.8) for (int y = top; y >= bottom; y--) for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
			BlockPos q = p.setY(y).relative(side);
			var f = level.getFluidState(q);
			if (!f.isEmpty()) level.scheduleTick(q, f.getType(), 5);
		}
	}

	/** Leaves and grass burn away, glass bursts. The closer, the more of it. */
	private static void scorch(ServerLevel level, BlockPos.MutableBlockPos p, int top, int bottom, double heat, RandomSource random) {
		for (int y = top; y >= bottom; y--) {
			BlockState s = level.getBlockState(p.setY(y));
			if (s.isAir()) continue;
			boolean soft = s.is(BlockTags.LEAVES) || s.canBeReplaced() && s.getFluidState().isEmpty() || s.getSoundType() == SoundType.GLASS || s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS) || s.is(Blocks.SNOW) || s.is(ModBlocks.LEAF_PILE);
			if (soft) {
				if (random.nextDouble() < heat * 1.4) level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
				continue;
			}
			if (s.is(BlockTags.LOGS)) {
				if (random.nextDouble() < heat * 0.15) burn(level, p.relative(net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(random)));
				continue;
			}
			if (s.is(BlockTags.DIRT) && random.nextDouble() < heat * 1.2) {
				level.setBlock(p, (level.dimension() == Level.OVERWORLD ? ModBlocks.BURNED_GROUND : Blocks.COARSE_DIRT).defaultBlockState(), QUIET);
				if (random.nextDouble() < heat * 0.08) burn(level, p.above());
			}
			return;
		}
	}

	private static void burn(ServerLevel level, BlockPos p) {
		if (level.getBlockState(p).isAir()) level.setBlock(p, BaseFireBlock.getState(level, p), Block.UPDATE_ALL);
	}
}
