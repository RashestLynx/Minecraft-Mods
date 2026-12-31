package dev.livingseasons.arms;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.util.Unit;
import net.minecraft.world.phys.Vec3;

/** Shoots one thing out of the pockets, and what it shoots goes off where it hits. */
public class Launcher extends Item implements HeldLevel {
	private final String shoots;
	private final float power, stray;
	private final int reload;

	public Launcher(Properties props, String shoots, float power, float stray, int reload) {
		super(props);
		this.shoots = shoots;
		this.power = power;
		this.stray = stray;
		this.reload = reload;
	}

	private Item ammo() {
		return Arms.ITEMS.get(shoots);
	}

	private static ItemStack find(Player p, Item what) {
		for (ItemStack s : p.getInventory()) if (s.is(what)) return s;
		return p.hasInfiniteMaterials() ? new ItemStack(what) : ItemStack.EMPTY;
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		ItemStack gun = p.getItemInHand(hand), shot = find(p, ammo());
		if (shot.isEmpty()) {
			if (!level.isClientSide()) {
				p.displayClientMessage(Component.translatable("living_seasons.needs", ammo().getName(new ItemStack(ammo()))), true);
				level.playSound(null, p.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.7F, 1.4F);
			}
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel server) {
			boolean rocket = shoots.equals("launcher_rocket");
			Projectile.spawnProjectileFromRotation((l, who, s) -> new ThrownBomb(l, who, s, true), server, shot.copyWithCount(1), p, 0, power, stray);
			shot.consume(1, p);
			gun.hurtAndBreak(1, p, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
			server.playSound(null, p.blockPosition(), rocket ? SoundEvents.FIREWORK_ROCKET_LAUNCH : SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, rocket ? 3 : 1.5F, rocket ? 0.6F : 0.7F);
			// The flame leaves at the back, so nobody is thrown over.
			Vec3 back = p.getEyePosition().subtract(p.getLookAngle().scale(1.2));
			if (rocket) server.sendParticles(ParticleTypes.CLOUD, back.x, back.y - 0.2, back.z, 20, 0.2, 0.2, 0.2, 0.08);
		}
		p.getCooldowns().addCooldown(gun, reload);
		return InteractionResult.CONSUME;
	}

	/** Shows whether there is a rocket for it. */
	@Override
	public void inventoryTick(ItemStack s, ServerLevel level, Entity who, EquipmentSlot slot) {
		if (!shoots.equals("launcher_rocket") || !(who instanceof Player p)) return;
		boolean empty = p.getCooldowns().isOnCooldown(s) || find(p, ammo()).isEmpty();
		if (empty == s.has(Arms.EMPTY)) return;
		if (empty) s.set(Arms.EMPTY, Unit.INSTANCE);
		else s.remove(Arms.EMPTY);
	}
}
