package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Two needles on wires. Whoever they hit falls over and twitches. */
public class Taser extends Item implements HeldLevel {
	public static final double RANGE = 8;
	public static final int SHOTS = 10, PAUSE = 60;
	public static final ResourceKey<DamageType> SHOCK = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("shock"));

	public Taser(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (!(level instanceof ServerLevel server)) return InteractionResult.CONSUME;
		ItemStack s = p.getItemInHand(hand);
		if (!Power.on(p, s)) {
			p.displayClientMessage(Component.translatable("living_seasons.battery"), true);
			server.playSound(null, p.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.7F, 1.6F);
			return InteractionResult.FAIL;
		}
		Power.use(p, s);
		p.getCooldowns().addCooldown(s, PAUSE);
		Vec3 eye = p.getEyePosition(), look = p.getViewVector(1), to = eye.add(look.scale(RANGE));
		var wall = server.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(server, p, eye, to, p.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1), e -> !e.isSpectator() && e.isPickable() && !p.isPassengerOfSameVehicle(e), 0.2F);
		if (hit != null) to = hit.getLocation();
		server.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.8F, 1.8F);
		// The wires
		Vec3 hold = eye.add(look.cross(new Vec3(0, 1, 0)).normalize().scale(0.25)).add(0, -0.25, 0).add(look.scale(0.6));
		double far = to.distanceTo(hold);
		for (double d = 0; d < far; d += 0.35) {
			Vec3 at = hold.lerp(to, d / far);
			server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y - Math.sin(d / far * Math.PI) * 0.12, at.z, 1, 0, 0, 0, 0);
		}
		if (hit != null && hit.getEntity() instanceof LivingEntity e) shock(server, p, e);
		return InteractionResult.CONSUME;
	}

	public static boolean shock(ServerLevel level, Player by, LivingEntity e) {
		if (Down.big(e)) {
			by.displayClientMessage(Component.translatable("living_seasons.down.big"), true);
			return false;
		}
		if (!Down.can(e)) return false;
		e.invulnerableTime = 0;
		// Where players may not hurt each other this does nothing either, and a shield stops the needles.
		if (!e.hurtServer(level, new DamageSource(level.registryAccess().getOrThrow(SHOCK), by), 1) || !Down.drop(e, false)) return false;
		level.playSound(null, e.blockPosition(), SoundEvents.BEE_LOOP_AGGRESSIVE, SoundSource.PLAYERS, 1, 1.9F);
		for (int t = 0; t < Down.TASED - Down.RISES; t += 5) dev.livingseasons.world.SeasonEngine.later(1 + t, () -> {
			if (e.isAlive() && Down.is(e) && e.level() == level) sparks(level, e);
		});
		return true;
	}

	/** Sparks around whoever lies there. */
	static void sparks(ServerLevel level, Entity e) {
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 0.3, e.getZ(), 3, e.getBbWidth() * 0.5, 0.15, e.getBbWidth() * 0.5, 0.1);
	}

	@Override
	public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Power.left(s).copy().withStyle(ChatFormatting.GRAY));
	}
}
