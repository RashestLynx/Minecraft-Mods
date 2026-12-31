package dev.livingseasons.arms;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.gun.Guns;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A gun on three legs that looks for monsters by itself. Use it with rounds or an Ammo Box to fill it, sneak and use it to take them out. */
public class Turret extends BaseEntityBlock {
	/** Its rounds, half hearts a hit, blocks it sees, ticks between two shots, degrees it turns in a tick, and the part of its shots that hit. */
	public record Kind(String ammo, float damage, double range, int every, float turns, float hits, String sound, float pitch) {
	}

	public static final Kind SNIPER = new Kind("heavy_round", 18, 48, 50, 5, 1, "heavy", 0.95F), MACHINE_GUN = new Kind("rifle_round", 5, 20, 3, 14, 0.7F, "rifle", 1.1F);
	public static final int HOLDS = 256;
	private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 16, 13);
	public final Kind kind;

	public Turret(Properties props, Kind kind) {
		super(props);
		this.kind = kind;
	}

	public Item ammo() {
		return Guns.ITEMS.get(kind.ammo);
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(p -> new Turret(p, kind));
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
		return new TurretEntity(pos, s);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return createTickerHelper(type, Arms.TURRET, TurretEntity::tick);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity who, ItemStack item) {
		super.setPlacedBy(level, pos, s, who, item);
		if (who != null && level.getBlockEntity(pos) instanceof TurretEntity t) t.placed(who);
	}

	private void say(Player p, TurretEntity t) {
		Component name = ammo().getName(new ItemStack(ammo()));
		p.displayClientMessage(t.rounds() == 0 ? Component.translatable("living_seasons.turret.empty", name) : Component.translatable("living_seasons.turret.has", name, t.rounds(), HOLDS), true);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack s, BlockState b, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		boolean box = s.getItem() instanceof AmmoBox;
		if (!box && !s.is(ammo())) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof TurretEntity t) {
			int room = HOLDS - t.rounds(), n = box ? AmmoBox.from(s, ammo(), room) : Math.min(room, s.getCount());
			if (!box) s.consume(n, p);
			if (n > 0) {
				t.add(n);
				level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 1, 0.8F);
			}
			say(p, t);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof TurretEntity t) {
			if (p.isShiftKeyDown()) for (ItemStack out : t.empty()) p.getInventory().placeItemBackInInventory(out);
			say(p, t);
		}
		return InteractionResult.SUCCESS;
	}
}
