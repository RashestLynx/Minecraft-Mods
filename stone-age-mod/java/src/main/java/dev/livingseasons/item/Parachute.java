package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** A parachute on the backpack. Jumping while one falls opens it, sneaking lets go of it. */
public class Parachute extends Item {
	/** Blocks a tick: how fast one sinks, and how fast one drifts. */
	public static final double SINKS = 0.17, GLIDES = 0.4;
	private static final int HIGH = 4;

	public static final AttachmentType<Boolean> OPEN = AttachmentRegistry.create(LivingSeasons.id("parachute"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	public static final Item PARACHUTE = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("parachute")), Parachute::new, new Item.Properties().stacksTo(1));
	/** Only ever drawn: each computer has its own over everybody whose parachute is open. */
	public static final EntityType<Canopy> CANOPY = canopy();

	public Parachute(Properties p) {
		super(p);
	}

	private static EntityType<Canopy> canopy() {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("parachute"));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Canopy>of(Canopy::new, MobCategory.MISC).noLootTable().noSave().noSummon().sized(4, 4).build(key));
	}

	public static class Canopy extends Entity {
		public Player owner;
		public float opened, openedO;

		public Canopy(EntityType<? extends Canopy> type, Level level) {
			super(type, level);
			noPhysics = true;
		}

		/** Exactly where its owner is, also between two ticks. */
		@Override
		public void tick() {
			if (owner == null) return;
			openedO = opened;
			opened += (1 - opened) * 0.3F;
			setPos(owner.position());
			xo = xOld = owner.xo;
			yo = yOld = owner.yo;
			zo = zOld = owner.zo;
			yRotO = owner.yBodyRotO;
			setYRot(owner.yBodyRot);
		}

		@Override
		protected void defineSynchedData(SynchedEntityData.Builder b) {
		}

		@Override
		protected void readAdditionalSaveData(ValueInput in) {
		}

		@Override
		protected void addAdditionalSaveData(ValueOutput out) {
		}

		@Override
		public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
			return false;
		}

		@Override
		public boolean isPickable() {
			return false;
		}
	}

	public static boolean isOpen(Player p) {
		return p.getAttachedOrElse(OPEN, false);
	}

	private static void say(Player p, String key, Object... with) {
		p.displayClientMessage(Component.translatable("living_seasons.parachute." + key, with), true);
	}

	private static boolean falls(Player p) {
		return p.isAlive() && !p.isSpectator() && !p.onGround() && !p.isInWater() && !p.isInLava() && !p.getAbilities().flying && !p.isPassenger() && !p.onClimbable() && !p.isSleeping();
	}

	/** Whether there is room below to open it. */
	private static boolean high(Player p) {
		return p.level().noCollision(p, p.getBoundingBox().expandTowards(0, -HIGH, 0));
	}

	/** Somebody pressed jump in the air. Their own computer tells: however short they press it, it counts. */
	public record Jump() implements CustomPacketPayload {
		public static final Type<Jump> TYPE = new Type<>(LivingSeasons.id("parachute"));
		public static final StreamCodec<ByteBuf, Jump> CODEC = StreamCodec.unit(new Jump());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Whether a jump would open it now. */
	public static boolean ready(Player p) {
		return !isOpen(p) && Backpack.chute(Backpack.worn(p)) != null && falls(p) && p.fallDistance > 0 && high(p);
	}

	public static void open(Player p) {
		if (!ready(p)) return;
		p.setAttached(OPEN, true);
		p.stopFallFlying();
		p.resetFallDistance();
		p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.PLAYERS, 1, 0.7F);
		say(p, "open");
	}

	/** Once a tick for everybody. */
	public static void tick(Player p, boolean sneak) {
		if (isOpen(p)) {
			if (Backpack.chute(Backpack.worn(p)) == null || sneak || !falls(p)) {
				p.removeAttached(OPEN);
				Backpack.rustle(p);
			}
			// Also in the tick in which one lands.
			if (!sneak) p.resetFallDistance();
		}
	}

	/** How somebody under an open one moves: down slowly, and to where they look. */
	public static Vec3 drift(Vec3 v, float yaw, float ahead) {
		double goes = GLIDES * (1 + 0.7 * Mth.clamp(ahead, -0.8, 1)), turn = yaw * Mth.DEG_TO_RAD;
		return new Vec3(v.x + (-Math.sin(turn) * goes - v.x) * 0.1, v.y < -SINKS ? v.y + (-SINKS - v.y) * 0.4 : v.y, v.z + (Math.cos(turn) * goes - v.z) * 0.1);
	}

	private static void set(Player p, DyeColor c) {
		ItemStack pack = Backpack.worn(p).copy();
		pack.set(DataComponents.BASE_COLOR, c);
		Backpack.wear(p, pack);
		Backpack.rustle(p);
	}

	/** Onto the backpack one wears. */
	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (Backpack.worn(p).isEmpty()) say(p, "no_pack");
		else if (Backpack.chute(Backpack.worn(p)) != null) say(p, "has");
		else {
			p.getItemInHand(hand).consume(1, p);
			set(p, DyeColor.WHITE);
			say(p, "on");
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Any dye, while it is worn. */
	public static InteractionResult dye(Player p, Level level, InteractionHand hand) {
		ItemStack s = p.getItemInHand(hand);
		DyeColor now = p.isSpectator() ? null : Backpack.chute(Backpack.worn(p));
		if (now == null || !(s.getItem() instanceof DyeItem dye) || dye.getDyeColor() == now) return InteractionResult.PASS;
		if (!level.isClientSide()) {
			s.consume(1, p);
			set(p, dye.getDyeColor());
			say(p, "dyed", Component.translatable("color.minecraft." + dye.getDyeColor().getName()));
		}
		return InteractionResult.SUCCESS;
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(PARACHUTE);
			ItemStack pack = new ItemStack(Backpack.BACKPACK);
			pack.set(DataComponents.BASE_COLOR, DyeColor.RED);
			e.accept(pack);
		});
		UseItemCallback.EVENT.register(Parachute::dye);
		PayloadTypeRegistry.playC2S().register(Jump.TYPE, Jump.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Jump.TYPE, (payload, context) -> open(context.player()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) tick(p, p.getLastClientInput().shift());
		});
	}
}
