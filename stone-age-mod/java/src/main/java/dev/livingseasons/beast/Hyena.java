package dev.livingseasons.beast;

import dev.livingdeer.LivingDeer;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.item.WarmArmor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/** Comes in groups at night, and smells raw meat in somebody's pockets from far away. */
public class Hyena extends Beast {
	/** From how far away it goes for somebody without meat, by day and by night, and for somebody with it. */
	public static final int NEAR = 16, NEAR_AT_NIGHT = 26, SMELLS = 40;
	private static final Set<Item> MEAT = Set.of(Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, LivingDeer.VENISON, Beasts.GAME_MEAT);

	public Hyena(EntityType<? extends Hyena> type, Level level) {
		super(type, level, 6);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(24, 4, 0.32, SMELLS);
	}

	/** What is in a backpack does not smell. */
	public static boolean smells(LivingEntity who) {
		return who instanceof Player p && p.getInventory().hasAnyMatching(i -> MEAT.contains(i.getItem()));
	}

	@Override
	protected double sees() {
		return SMELLS;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.predators;
	}

	@Override
	protected @Nullable Vec3 scare(ServerLevel level) {
		return fire(level);
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		if (WarmArmor.holdsTorch(who) || campfire(level, who.blockPosition(), FIRE) != null) return false;
		if (who == getTarget()) return true;
		int near = smells(who) ? SMELLS : Beasts.night(level) ? NEAR_AT_NIGHT : NEAR;
		return distanceToSqr(who) < near * near;
	}

	@Override
	public void setTarget(@Nullable LivingEntity who) {
		if (who != null && getTarget() == null && !level().isClientSide()) playSound(Beasts.LAUGH, 1.5F, getVoicePitch());
		super.setTarget(who);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return Beasts.LAUGH;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 240;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.PUGLIN).hurtSound().value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.PUGLIN).deathSound().value();
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		playSound(SoundEvents.WOLF_STEP, 0.15F, 0.9F);
	}
}
