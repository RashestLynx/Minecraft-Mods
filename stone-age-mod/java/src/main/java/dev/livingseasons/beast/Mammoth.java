package dev.livingseasons.beast;

import dev.livingseasons.SeasonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Roams the snow in herds and minds nobody, until somebody hurts one of them. Then all of them charge. */
public class Mammoth extends Beast {
	public static final int HERD = 32, GIVES_UP = 40, ANGRY = 600;

	private int angry;

	public Mammoth(EntityType<? extends Mammoth> type, Level level) {
		super(type, level, 20);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(90, 12, 0.22, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 2);
	}

	/** Half as tall as the others. */
	public void young() {
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		getAttribute(Attributes.SCALE).setBaseValue(0.5);
		setHealth(getMaxHealth());
	}

	@Override
	protected double sees() {
		return GIVES_UP;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.predators;
	}

	@Override
	protected Goal attack() {
		return new MeleeAttackGoal(this, 1.7, true);
	}

	/** Goes for nobody by itself. */
	@Override
	protected void addTargets() {
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		return angry > 0 && distanceToSqr(who) < GIVES_UP * GIVES_UP;
	}

	@Override
	public boolean furious() {
		return false;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (angry > 0) angry--;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);
		if (hurt && source.getEntity() instanceof LivingEntity who && !(who instanceof Mammoth) && canAttack(who)) {
			playSound(Beasts.TRUMPET, 3, getVoicePitch());
			List<Mammoth> herd = level.getEntitiesOfClass(Mammoth.class, getBoundingBox().inflate(HERD), Mammoth::isAlive);
			for (Mammoth m : herd) {
				m.angry = ANGRY;
				m.setTarget(who);
			}
		}
		return hurt;
	}

	/** It keeps nobody from sleeping. */
	@Override
	public boolean isPreventingPlayerRest(ServerLevel level, Player p) {
		return getTarget() == p;
	}

	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		return 0;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.RAVAGER_AMBIENT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 300;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return Beasts.TRUMPET;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * (getScale() < 1 ? 1.3F : 0.75F);
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		playSound(SoundEvents.RAVAGER_STEP, 0.15F, 0.8F);
	}
}
