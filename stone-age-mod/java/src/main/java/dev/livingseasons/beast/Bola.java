package dev.livingseasons.beast;

import dev.livingseasons.LivingSeasons;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Position;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Stones on cords. Thrown at the legs of something it cannot run, jump or bite until it has torn itself loose. */
public class Bola extends ThrowableItemProjectile {
	/** Ticks it holds: the strong and people get out sooner. */
	public static final int HOLDS = 160, STRONG = 60;
	/** One of this many tears when it hits. */
	private static final int TEARS = 3;

	public static class Tangled extends MobEffect {
		Tangled() {
			super(MobEffectCategory.HARMFUL, 0x9a8a5c);
		}

		@Override
		public boolean shouldApplyEffectTickThisTick(int left, int level) {
			return left % 10 == 0;
		}

		/** Cords fly while it struggles. */
		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(ITEM)), who.getX(), who.getY() + 0.3, who.getZ(), 4, who.getBbWidth() * 0.4, 0.1, who.getBbWidth() * 0.4, 0.03);
			return true;
		}
	}

	public static class Thrown extends Item implements ProjectileItem {
		Thrown(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player who, InteractionHand hand) {
			ItemStack held = who.getItemInHand(hand);
			level.playSound(null, who.getX(), who.getY(), who.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.7F, 0.6F);
			if (level instanceof ServerLevel server) Projectile.spawnProjectileFromRotation(Bola::new, server, held, who, 0, 1.3F, 1);
			who.getCooldowns().addCooldown(held, 30);
			who.awardStat(Stats.ITEM_USED.get(this));
			held.consume(1, who);
			return InteractionResult.SUCCESS;
		}

		@Override
		public Projectile asProjectile(Level level, Position at, ItemStack stack, Direction way) {
			Bola b = new Bola(TYPE, level);
			b.setPos(at.x(), at.y(), at.z());
			b.setItem(stack);
			return b;
		}
	}

	public static final Holder<MobEffect> TANGLED = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("tangled"), new Tangled()
		.addAttributeModifier(Attributes.MOVEMENT_SPEED, LivingSeasons.id("tangled"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
		.addAttributeModifier(Attributes.FLYING_SPEED, LivingSeasons.id("tangled"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
		.addAttributeModifier(Attributes.JUMP_STRENGTH, LivingSeasons.id("tangled"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("bola"));
	public static final EntityType<Bola> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.<Bola>of(Bola::new, MobCategory.MISC).noLootTable().sized(0.5F, 0.4F).clientTrackingRange(4).updateInterval(10).build(KEY));
	public static final Item ITEM = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("bola")), Thrown::new, new Item.Properties().stacksTo(16));

	public Bola(EntityType<? extends Bola> type, Level level) {
		super(type, level);
	}

	public Bola(ServerLevel level, LivingEntity who, ItemStack stack) {
		super(TYPE, who, level, stack);
	}

	public static void init() {
	}

	@Override
	protected Item getDefaultItem() {
		return ITEM;
	}

	public static int holds(LivingEntity who) {
		return who instanceof Player || who.getMaxHealth() >= 50 ? STRONG : HOLDS;
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (!(level() instanceof ServerLevel level) || !(hit.getEntity() instanceof LivingEntity who)) return;
		// It does no harm, but nobody likes it.
		who.hurtServer(level, damageSources().thrown(this, getOwner()), 0);
		// While it is caught another one does not hold it any longer.
		if (!who.hasEffect(TANGLED)) who.addEffect(new MobEffectInstance(TANGLED, holds(who), 0, false, false, true), getOwner());
		who.setDeltaMovement(0, Math.min(0, who.getDeltaMovement().y), 0);
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel level)) return;
		playSound(SoundEvents.LEAD_TIED, 1, 0.8F);
		boolean free = getOwner() instanceof Player p && p.hasInfiniteMaterials();
		if (!free && (hit.getType() != HitResult.Type.ENTITY || random.nextInt(TEARS) != 0)) spawnAtLocation(level, getItem().copyWithCount(1));
		discard();
	}
}
