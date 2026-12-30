package dev.livingseasons.block;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.item.Flashlight;
import dev.livingseasons.item.WarmArmor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** The light of a torch or a flashlight in somebody's hand. Invisible, follows them around, and goes out by itself once they have gone. */
public class HeldLightBlock extends Block {
	public static final IntegerProperty LEVEL = BlockStateProperties.LEVEL;
	public static final MapCodec<HeldLightBlock> CODEC = simpleCodec(HeldLightBlock::new);

	public HeldLightBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(LEVEL, 14));
	}

	/** Where each player's light falls right now, and how bright. */
	private static final Map<ServerPlayer, Map<BlockPos, Integer>> SHINING = new WeakHashMap<>();

	/** Called every tick for every player. */
	public static void follow(ServerLevel level, ServerPlayer p) {
		Map<BlockPos, Integer> lights = new HashMap<>();
		if (!p.isSpectator()) {
			if (WarmArmor.holdsTorch(p) && !dev.livingseasons.space.Moon.on(level)) lights.put(BlockPos.containing(p.getEyePosition()), 14);
			Flashlight.shine(p, at -> free(level.getBlockState(at)), lights);
		}
		if (lights.isEmpty()) {
			SHINING.remove(p);
			return;
		}
		SHINING.put(p, lights);
		lights.forEach((at, bright) -> {
			BlockState was = level.getBlockState(at);
			if (!free(was) || was.is(ModBlocks.HELD_LIGHT) && was.getValue(LEVEL) >= bright) return;
			level.setBlock(at, ModBlocks.HELD_LIGHT.defaultBlockState().setValue(LEVEL, bright), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
			level.scheduleTick(at, ModBlocks.HELD_LIGHT, 4);
		});
	}

	private static boolean free(BlockState s) {
		return s.isAir() || s.is(ModBlocks.HELD_LIGHT);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		int bright = 0;
		for (ServerPlayer p : level.players()) bright = Math.max(bright, SHINING.getOrDefault(p, Map.of()).getOrDefault(pos, 0));
		if (bright != state.getValue(LEVEL)) level.setBlock(pos, bright == 0 ? Blocks.AIR.defaultBlockState() : state.setValue(LEVEL, bright), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		if (bright > 0) level.scheduleTick(pos, this, 4);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(LEVEL);
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
