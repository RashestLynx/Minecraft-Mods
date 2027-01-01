package dev.livingseasons.air;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.drive.Vehicles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A crafting table that also knows the parts of planes and helicopters, and how they go together. */
public class VehicleBench extends HorizontalDirectionalBlock {
	/** Before the block, which asks for it at once. */
	private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 11, 0, 16, 13, 16), Block.box(1, 0, 1, 15, 11, 15));
	public static final RecipeType<CraftingRecipe> BUILDING = Registry.register(BuiltInRegistries.RECIPE_TYPE, LivingSeasons.id("vehicle_building"), new RecipeType<CraftingRecipe>() {
		@Override
		public String toString() {
			return "living_seasons:vehicle_building";
		}
	});
	public static final RecipeSerializer<Plan> PLAN = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("vehicle_building"), new Reads());
	/** No page of the recipe book shows these: an ordinary crafting table could not make them. */
	private static final RecipeBookCategory PAGE = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, LivingSeasons.id("vehicle_building"), new RecipeBookCategory());
	public static final Block BLOCK = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("vehicle_workbench")), VehicleBench::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6).sound(SoundType.METAL).noOcclusion());
	private static final Component TITLE = Component.translatable("container.living_seasons.vehicle_workbench");

	public VehicleBench(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	static void init() {
		Items.registerBlock(BLOCK);
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(VehicleBench::new);
	}

	/** Sneaking shows what is made here, and how. */
	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		if (player.isSecondaryUseActive()) plans(server).forEach(line -> player.displayClientMessage(line, false));
		else player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new Menu(id, inventory, ContainerLevelAccess.create(level, pos)), TITLE));
		return InteractionResult.SUCCESS;
	}

	public static List<Component> plans(ServerLevel level) {
		List<Component> all = new ArrayList<>(List.of(Component.translatable("living_seasons.aircraft.bench").withStyle(ChatFormatting.YELLOW)));
		var made = new ArrayList<>(Aircraft.PARTS);
		made.add(Aircraft.PLANE_ITEM);
		made.addAll(Vehicles.CAR_PARTS);
		made.add(Aircraft.HELICOPTER_ITEM);
		made.add(Vehicles.CAR_ITEM);
		made.addAll(dev.livingseasons.drive.Fuel.MACHINES);
		made.addAll(dev.livingseasons.space.Moon.PARTS);
		made.add(dev.livingseasons.space.Rocket.ROCKET_ITEM);
		made.add(dev.livingseasons.space.Moon.SATELLITE);
		made.add(Vehicles.ROVER_WHEEL);
		made.add(Vehicles.ROVER_ITEM);
		made.addAll(Vehicles.TRAIN_PARTS);
		made.addAll(List.of(Vehicles.LOCOMOTIVE_ITEM, Vehicles.PASSENGER_ITEM, Vehicles.FREIGHT_ITEM));
		for (var item : made) for (var r : level.recipeAccess().getRecipes()) if (r.value() instanceof Plan p && p.result.is(item)) {
			MutableComponent line = Component.empty().append(item.getName(p.result).copy().withStyle(ChatFormatting.AQUA)).append(": ");
			for (int y = 0; y < p.pattern.height(); y++) {
				if (y > 0) line.append(Component.literal(" / ").withStyle(ChatFormatting.DARK_GRAY));
				for (int x = 0; x < p.pattern.width(); x++) {
					if (x > 0) line.append(", ");
					Optional<Ingredient> in = p.pattern.ingredients().get(x + y * p.pattern.width());
					line.append(in.<Component>map(i -> i.items().findFirst().map(h -> h.value().getName(new ItemStack(h))).orElse(Component.literal("?"))).orElse(Component.literal("-")));
				}
			}
			all.add(line);
		}
		return all;
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(FACING);
	}

	/** Players see the window of a crafting table. Only the server knows that more can be made here. */
	public static class Menu extends CraftingMenu {
		private final ContainerLevelAccess where;

		public Menu(int id, Inventory inventory, ContainerLevelAccess where) {
			super(id, inventory, where);
			this.where = where;
		}

		@Override
		public void slotsChanged(Container c) {
			super.slotsChanged(c);
			if (!getResultSlot().getItem().isEmpty() || !(owner() instanceof ServerPlayer player)) return;
			var in = craftSlots.asCraftInput();
			var level = player.level();
			var recipe = level.recipeAccess().getRecipeFor(BUILDING, in, level).orElse(null);
			if (recipe == null) return;
			ItemStack out = recipe.value().assemble(in, level.registryAccess());
			resultSlots.setRecipeUsed(recipe);
			resultSlots.setItem(0, out);
			setRemoteSlot(0, out);
			player.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, out));
		}

		@Override
		public boolean stillValid(Player player) {
			return stillValid(where, player, BLOCK);
		}
	}

	/** A shaped recipe for this workbench alone. */
	public static class Plan extends ShapedRecipe {
		private final ShapedRecipePattern pattern;
		private final ItemStack result;

		public Plan(ShapedRecipePattern pattern, ItemStack result) {
			super("", CraftingBookCategory.MISC, pattern, result, false);
			this.pattern = pattern;
			this.result = result;
		}

		@Override
		public RecipeSerializer<Plan> getSerializer() {
			return PLAN;
		}

		@Override
		public RecipeType<CraftingRecipe> getType() {
			return BUILDING;
		}

		@Override
		public RecipeBookCategory recipeBookCategory() {
			return PAGE;
		}
	}

	private static class Reads implements RecipeSerializer<Plan> {
		private static final MapCodec<Plan> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern), ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)).apply(i, Plan::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, Plan> STREAM = StreamCodec.composite(ShapedRecipePattern.STREAM_CODEC, r -> r.pattern, ItemStack.STREAM_CODEC, r -> r.result, Plan::new);

		@Override
		public MapCodec<Plan> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, Plan> streamCodec() {
			return STREAM;
		}
	}
}
