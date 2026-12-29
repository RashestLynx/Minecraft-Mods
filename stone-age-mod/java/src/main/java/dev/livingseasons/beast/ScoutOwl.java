package dev.livingseasons.beast;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LandOnOwnersShoulderGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/** Lives in the woods. Won over with raw meat, it flies with its owner and shows every enemy it sees. */
public class ScoutOwl extends Parrot {
	/** How far it sees, how often it looks, how long an enemy stays marked, and ticks between two warnings. */
	public static final int SEES = 32, EVERY = 60, MARKS = 100, WARNS = 400;

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("scout_owl"));
	public static final EntityType<ScoutOwl> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.<ScoutOwl>of(ScoutOwl::new, MobCategory.CREATURE).sized(0.6F, 0.95F).eyeHeight(0.75F).clientTrackingRange(8).build(KEY));
	public static final SoundEvent HOOT = Registry.register(BuiltInRegistries.SOUND_EVENT, LivingSeasons.id("beast.hoot"), SoundEvent.createVariableRangeEvent(LivingSeasons.id("beast.hoot")));

	private int warned;

	public ScoutOwl(EntityType<? extends ScoutOwl> type, Level level) {
		super(type, level);
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, Parrot.createAttributes().add(Attributes.MAX_HEALTH, 14));
		SpawnPlacements.register(TYPE, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING, (type, level, why, pos, random) -> level.getRawBrightness(pos, 0) > 0 && (level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES) || level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.ANIMALS_SPAWNABLE_ON)));
		BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_FOREST).or(BiomeSelectors.tag(BiomeTags.IS_TAIGA)), MobCategory.CREATURE, TYPE, 5, 1, 2);
		Item egg = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("scout_owl_spawn_egg")), SpawnEggItem::new, new Item.Properties().spawnEgg(TYPE));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(e -> e.accept(egg));
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.removeAllGoals(g -> g instanceof LandOnOwnersShoulderGoal);
	}

	@Override
	public boolean setEntityOnShoulder(ServerPlayer p) {
		return false;
	}

	@Override
	public boolean isFood(ItemStack s) {
		return false;
	}

	@Override
	public boolean canMate(Animal other) {
		return false;
	}

	@Override
	public InteractionResult mobInteract(Player p, InteractionHand hand) {
		ItemStack held = p.getItemInHand(hand);
		if (held.is(DireWolf.FOOD) && (!isTame() || getHealth() < getMaxHealth())) {
			if (level() instanceof ServerLevel level) {
				usePlayerItem(p, hand, held);
				playSound(net.minecraft.sounds.SoundEvents.PARROT_EAT, 1, 0.7F);
				if (isTame()) heal(4);
				else if (random.nextInt(5) == 0) {
					tame(p);
					level.broadcastEntityEvent(this, (byte) 7);
					p.displayClientMessage(Component.translatable("living_seasons.owl.tame"), true);
				} else level.broadcastEntityEvent(this, (byte) 6);
			}
			return InteractionResult.SUCCESS;
		}
		if (isTame() && isOwnedBy(p) && hand == InteractionHand.MAIN_HAND) {
			if (!level().isClientSide()) setOrderedToSit(!isOrderedToSit());
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (warned > 0) warned--;
		if (isTame() && !isOrderedToSit() && (tickCount + getId()) % EVERY == 0 && getOwner() instanceof Player p && distanceToSqr(p) < SEES * SEES) scout(level, p);
	}

	/** Marks every enemy around, and calls when there is a new one. */
	public int scout(ServerLevel level, Player p) {
		List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SEES, 16, SEES), e -> e.isAlive() && e instanceof Enemy && !(e instanceof Companion c && c.tame()));
		LivingEntity near = null;
		boolean fresh = false;
		for (LivingEntity e : foes) {
			fresh |= !e.hasEffect(MobEffects.GLOWING);
			e.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARKS, 0, false, false));
			if (near == null || p.distanceToSqr(e) < p.distanceToSqr(near)) near = e;
		}
		if (near != null && fresh && warned == 0) {
			warned = WARNS;
			playSound(HOOT, 2, 1.1F);
			int way = Math.floorMod(Math.round((float) (Math.toDegrees(Math.atan2(near.getX() - p.getX(), p.getZ() - near.getZ())) / 90)), 4);
			p.displayClientMessage(Component.translatable("living_seasons.owl.sees." + way, foes.size()), true);
		}
		return foes.size();
	}

	@Override
	public SoundEvent getAmbientSound() {
		return level().isBrightOutside() && random.nextInt(3) > 0 ? null : HOOT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 400;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return net.minecraft.sounds.SoundEvents.PARROT_HURT;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
	}

	/** An owl makes no sound in the air. */
	@Override
	protected void onFlap() {
	}

	@Override
	public float getVoicePitch() {
		return 0.95F + random.nextFloat() * 0.1F;
	}
}
