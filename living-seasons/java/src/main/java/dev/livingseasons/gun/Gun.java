package dev.livingseasons.gun;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Use it to shoot, hold on for the ones that keep going. An empty one loads itself. */
public class Gun extends Item {
	/** How far monsters hear a shot, and with a suppressor. */
	private static final double LOUD = 40, QUIET = 8;

	/** Set by the game that draws: somebody here has just fired. */
	public static Consumer<Player> fired = p -> {};

	public final Guns.Kind kind;

	public Gun(Properties props, Guns.Kind kind) {
		super(props);
		this.kind = kind;
	}

	private static boolean has(ItemStack gun, String attachment) {
		return Guns.on(gun, Guns.PLACES.get(attachment)).equals(attachment);
	}

	/** How many shots fit in, with the magazine that is on. */
	public static int shots(ItemStack gun) {
		int n = ((Gun) gun.getItem()).kind.shots();
		return has(gun, "drum_magazine") ? n * 5 / 2 : has(gun, "extended_magazine") ? n * 3 / 2 : n;
	}

	/** How many times bigger things look: 1 without a scope or while not crouching. */
	public static float zoom(LivingEntity e) {
		ItemStack s = e.getMainHandItem();
		if (!e.isCrouching() || !(s.getItem() instanceof Gun)) return 1;
		return has(s, "long_range_scope") ? 8 : has(s, "scope") ? 3 : 1;
	}

	/** Degrees a shot may stray. */
	public static float spread(ItemStack gun, LivingEntity e) {
		float d = ((Gun) gun.getItem()).kind.spread();
		boolean low = e.isCrouching();
		if (has(gun, "red_dot_sight")) d *= 0.7F;
		if (has(gun, "laser_sight") && !low) d *= 0.5F;
		if (low) d *= has(gun, "bipod") ? 0.15F : zoom(e) > 1 ? 0.3F : 0.6F;
		return e.isSprinting() ? d * 1.6F : d;
	}

	/** Degrees the view jumps up. */
	public static float kick(ItemStack gun, LivingEntity e) {
		float d = ((Gun) gun.getItem()).kind.kick();
		if (has(gun, "compensator")) d *= 0.5F;
		if (has(gun, "foregrip")) d *= 0.67F;
		if (has(gun, "bipod") && e != null && e.isCrouching()) d *= 0.2F;
		return d;
	}

	private int pause() {
		return Math.max(1, Math.round(20 / kind.rate()));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack s = player.getItemInHand(hand);
		if (s.has(Guns.READY)) return InteractionResult.FAIL;
		if (s.getOrDefault(Guns.LOADED, 0) <= 0) {
			if (player instanceof ServerPlayer p) reload(p, s);
			return InteractionResult.FAIL;
		}
		if (kind.auto()) player.startUsingItem(hand);
		else {
			shoot(level, player, s, true);
			player.getCooldowns().addCooldown(s, pause());
		}
		return InteractionResult.CONSUME;
	}

	@Override
	public void onUseTick(Level level, LivingEntity e, ItemStack s, int left) {
		int t = getUseDuration(s, e) - left;
		if (!(e instanceof Player p)) return;
		// The fastest ones fire more than once in a tick.
		int n = (int) ((t + 1) * kind.rate() / 20) - (int) (t * kind.rate() / 20), left0 = s.getOrDefault(Guns.LOADED, 0);
		for (int i = 0; i < Math.min(n, left0); i++) shoot(level, p, s, i == 0);
		if (n > 0 && left0 <= 0 && !level.isClientSide()) p.releaseUsingItem();
	}

	@Override
	public boolean releaseUsing(ItemStack s, Level level, LivingEntity e, int left) {
		// Letting go and pressing again is never faster than holding on.
		if (e instanceof Player p) p.getCooldowns().addCooldown(s, pause());
		return false;
	}

	@Override
	public int getUseDuration(ItemStack s, LivingEntity e) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack s) {
		return ItemUseAnimation.NONE;
	}

	private void shoot(Level level, Player player, ItemStack gun, boolean first) {
		if (!(level instanceof ServerLevel l)) {
			if (player.isLocalPlayer()) {
				player.setXRot(Math.max(-90, player.getXRot() - kick(gun, player)));
				if (first) fired.accept(player);
			}
			return;
		}
		gun.set(Guns.LOADED, gun.getOrDefault(Guns.LOADED, 0) - 1);
		Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
		boolean quiet = has(gun, "suppressor");
		if (first) ShotPayload.tell(player);
		if (first) l.playSound(null, eye.x, eye.y, eye.z, Guns.SOUNDS.get(quiet ? "suppressed" : kind.sound()), SoundSource.PLAYERS, quiet ? 0.6F : 3, kind.pitch() * (0.97F + l.random.nextFloat() * 0.06F));
		Vec3 end = eye.add(look.scale(1.3)).add(look.cross(new Vec3(0, 1, 0)).normalize().scale(0.25)).add(0, -0.2, 0);
		if (!quiet && first) l.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, kind.ammo().equals("musket_ball") ? 14 : 2, 0.04, 0.04, 0.04, 0.01);
		Map<Entity, Float> hits = new HashMap<>();
		double stray = Math.tan(Math.toRadians(spread(gun, player)));
		for (int i = 0; i < kind.pellets(); i++) {
			Vec3 way = look.add(new Vec3(l.random.nextGaussian(), l.random.nextGaussian(), l.random.nextGaussian()).scale(stray * 0.5)).normalize();
			Vec3 to = eye.add(way.scale(kind.range()));
			var wall = l.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
			var hit = ProjectileUtil.getEntityHitResult(l, player, eye, to, player.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1), e -> !e.isSpectator() && e.isPickable() && e != player && !player.isPassengerOfSameVehicle(e), 0.1F);
			if (hit != null) hits.merge(hit.getEntity(), kind.damage() / kind.pellets(), Float::sum);
			else if (wall.getType() != HitResult.Type.MISS) l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, l.getBlockState(wall.getBlockPos())), to.x, to.y, to.z, 4, 0.05, 0.05, 0.05, 0.05);
		}
		DamageSource source = new DamageSource(l.registryAccess().getOrThrow(Guns.BULLET), player);
		hits.forEach((e, damage) -> {
			// Every shot counts, however fast they come.
			e.invulnerableTime = 0;
			e.hurtServer(l, source, damage);
		});
		l.gameEvent(player, GameEvent.PROJECTILE_SHOOT, eye);
		if (!player.isCreative() && !player.isSpectator()) for (Monster m : l.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(quiet ? QUIET : LOUD), m -> m.getTarget() == null)) m.setTarget(player);
	}

	private Component ammo() {
		return Guns.ITEMS.get(kind.ammo()).getName(new ItemStack(Guns.ITEMS.get(kind.ammo())));
	}

	/** Starts changing the magazine, if there is anything to put in. */
	public void reload(ServerPlayer p, ItemStack s) {
		if (s.has(Guns.READY) || s.getOrDefault(Guns.LOADED, 0) >= shots(s)) return;
		boolean any = p.hasInfiniteMaterials() || p.getInventory().contains(i -> i.is(Guns.ITEMS.get(kind.ammo())));
		p.level().playSound(null, p.blockPosition(), Guns.SOUNDS.get(any ? "reload" : "empty"), SoundSource.PLAYERS, 0.7F, 1);
		if (!any) {
			p.displayClientMessage(Component.translatable("living_seasons.gun.needs", ammo()).withStyle(ChatFormatting.RED), true);
			p.getCooldowns().addCooldown(s, 10);
			return;
		}
		int ticks = Math.round(kind.reload() * 20);
		s.set(Guns.READY, p.level().getGameTime() + ticks);
		p.getCooldowns().addCooldown(s, ticks);
		p.displayClientMessage(Component.translatable("living_seasons.gun.reloading"), true);
	}

	@Override
	public void inventoryTick(ItemStack s, ServerLevel level, Entity e, EquipmentSlot slot) {
		Long ready = s.get(Guns.READY);
		if (ready == null) return;
		if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND || !(e instanceof ServerPlayer p)) {
			s.remove(Guns.READY);
			return;
		}
		if (level.getGameTime() < ready) return;
		s.remove(Guns.READY);
		int room = shots(s) - s.getOrDefault(Guns.LOADED, 0), got = p.hasInfiniteMaterials() ? room : 0;
		for (int i = 0; i < p.getInventory().getContainerSize() && got < room; i++) {
			ItemStack a = p.getInventory().getItem(i);
			if (!a.is(Guns.ITEMS.get(kind.ammo()))) continue;
			int n = Math.min(room - got, a.getCount());
			a.shrink(n);
			got += n;
		}
		s.set(Guns.LOADED, s.getOrDefault(Guns.LOADED, 0) + got);
	}

	private static Component names(java.util.stream.Stream<String> items) {
		return Component.literal(items.map(a -> Component.translatable("item.living_seasons." + a).getString()).collect(Collectors.joining(", ")));
	}

	@Override
	public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("living_seasons.gun.damage", (int) kind.damage(), Math.round(60 / (kind.shots() == 1 ? kind.reload() + 1 : 1 / kind.rate()))).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("living_seasons.gun.shots", s.getOrDefault(Guns.LOADED, 0), shots(s), ammo()).withStyle(ChatFormatting.GRAY));
		Guns.ON.keySet().stream().map(place -> Guns.on(s, place)).filter(a -> !a.isEmpty()).forEach(a -> lines.accept(Component.literal("+ ").append(Component.translatable("item.living_seasons." + a)).withStyle(ChatFormatting.GREEN)));
		// Three to a line, or the box gets wider than the screen.
		for (int i = 0; i < kind.fits().size(); i += 3) {
			Component three = names(kind.fits().stream().skip(i).limit(3));
			lines.accept((i == 0 ? Component.translatable("living_seasons.gun.fits", three) : Component.literal("  ").append(three)).withStyle(ChatFormatting.DARK_GRAY));
		}
	}
}
