package dev.livingseasons.world;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.block.ModBlocks;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/** Holes in the ice to fish through, and houses of snow that keep people warm. */
public class DeepWinter {
	/** Ticks a hole somebody chopped stays open: a day. */
	private static final int OPEN = 24000;
	private static final Map<BlockPos, Long> HOLES = new HashMap<>();

	public static final Item SHELTER = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("snow_shelter")), Shelter::new, new Item.Properties().stacksTo(4));

	public static void init() {
		UseBlockCallback.EVENT.register((p, level, hand, hit) -> {
			BlockPos pos = hit.getBlockPos();
			BlockState s = level.getBlockState(pos);
			var held = p.getItemInHand(hand);
			if (p.isSpectator() || !held.is(ItemTags.AXES) || !(s.is(Blocks.ICE) || s.is(ModBlocks.THIN_ICE)) || !level.mayInteract(p, pos)) return InteractionResult.PASS;
			if (level instanceof ServerLevel server) {
				chop(server, pos, s);
				held.hurtAndBreak(1, p, hand == net.minecraft.world.InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
			}
			return InteractionResult.SUCCESS;
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> HOLES.clear());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(SHELTER));
	}

	/** Through the ice, down to the water. */
	public static void chop(ServerLevel level, BlockPos pos, BlockState ice) {
		boolean water = level.getFluidState(pos.below()).is(FluidTags.WATER) || ChunkMemory.of(level.getChunkAt(pos)).get(pos) != null || ice.is(ModBlocks.THIN_ICE);
		ChunkMemory.of(level.getChunkAt(pos)).forget(pos);
		level.setBlockAndUpdate(pos, water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
		level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1, 0.8F);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ice), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 24, 0.3, 0.1, 0.3, 0.05);
		if (water && level.dimension() == Level.OVERWORLD) HOLES.put(pos.immutable(), level.getGameTime() + OPEN);
	}

	/** Whether somebody keeps this hole open. */
	public static boolean hole(ServerLevel level, BlockPos pos) {
		Long until = HOLES.get(pos);
		if (until == null) return false;
		if (level.getGameTime() < until) return true;
		HOLES.remove(pos);
		return false;
	}

	private static boolean snow(Level level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.PACKED_ICE);
	}

	/** Inside walls and under a roof of snow. One way out may stay open. */
	public static boolean snug(Level level, Player p) {
		BlockPos eye = BlockPos.containing(p.getEyePosition());
		boolean roof = false;
		for (int i = 1; i <= 3 && !roof; i++) roof = snow(level, eye.above(i));
		if (!roof) return false;
		int walls = 0;
		for (Direction d : Direction.Plane.HORIZONTAL) for (int i = 1; i <= 4; i++) if (snow(level, eye.relative(d, i))) {
			walls++;
			break;
		}
		return walls >= 3;
	}

	/** Builds a round house of snow around the middle, open on one side. */
	public static void build(ServerLevel level, BlockPos mid, Direction door) {
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			int far = Math.abs(x) + Math.abs(z);
			boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2, way = x == door.getStepX() * 2 && z == door.getStepZ() * 2;
			if (far == 4) continue;
			BlockPos p = mid.offset(x, 0, z);
			for (int y = 0; y < 2; y++) level.setBlockAndUpdate(p.above(y), edge && !way ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(p.above(2), !edge || way ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
			if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) level.setBlockAndUpdate(p.below(), Blocks.SNOW_BLOCK.defaultBlockState());
		}
		level.playSound(null, mid, SoundEvents.SNOW_PLACE, SoundSource.BLOCKS, 1.5F, 0.8F);
	}

	private static class Shelter extends Item {
		Shelter(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			BlockPos at = c.getClickedPos();
			if (!level.getBlockState(at).canBeReplaced()) at = at.above();
			BlockPos mid = at.relative(c.getHorizontalDirection(), 3);
			String no = level.dimension() == Level.NETHER ? "melts" : !dev.livingseasons.camp.Camp.fits(level, mid) ? "no_room" : null;
			if (no != null) {
				if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable("living_seasons.camp." + no), true);
				return InteractionResult.FAIL;
			}
			build(level, mid, c.getHorizontalDirection().getOpposite());
			c.getItemInHand().consume(1, c.getPlayer());
			return InteractionResult.SUCCESS_SERVER;
		}
	}
}
