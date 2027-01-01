package dev.livingseasons.invent;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** A camera that takes black and white pictures of what one sees. A picture is a map that shows something else, so it goes into a frame. */
public final class Photos {
	/** How wide and high a picture is. */
	public static final int SIZE = 128;
	public static final Item CAMERA = Invent.item("photo_camera", Camera::new, new Item.Properties().durability(200).repairable(TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/photo_camera"))));
	public static final Item PHOTO = Invent.item("photograph", MapItem::new, new Item.Properties());
	/** Set by the client: looks through the lens, and sends what is there. */
	public static Runnable shutter = () -> {
	};

	private Photos() {
	}

	/** What the client saw, in the colors of a map. */
	public record Taken(byte[] picture) implements CustomPacketPayload {
		public static final Type<Taken> TYPE = new Type<>(LivingSeasons.id("photo"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Taken> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(SIZE * SIZE), Taken::picture, Taken::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private static ItemStack paper(Player p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.PAPER)) return p.getInventory().getItem(i);
		return ItemStack.EMPTY;
	}

	private static boolean ready(Player p) {
		return p.hasInfiniteMaterials() || !paper(p).isEmpty();
	}

	static class Camera extends Item {
		Camera(Properties p) {
			super(p);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (!ready(p)) {
				if (!level.isClientSide()) p.displayClientMessage(Machines.text("paper"), true);
				return InteractionResult.FAIL;
			}
			if (level.isClientSide()) shutter.run();
			return InteractionResult.CONSUME;
		}
	}

	/** Makes a picture of it, for a sheet of paper, if they hold a camera. */
	public static boolean develop(ServerPlayer p, byte[] picture) {
		InteractionHand hand = p.getMainHandItem().is(CAMERA) ? InteractionHand.MAIN_HAND : p.getOffhandItem().is(CAMERA) ? InteractionHand.OFF_HAND : null;
		if (hand == null || picture.length != SIZE * SIZE || !ready(p) || p.getCooldowns().isOnCooldown(p.getItemInHand(hand))) return false;
		ServerLevel level = p.level();
		paper(p).consume(1, p);
		p.getCooldowns().addCooldown(p.getItemInHand(hand), 20);
		p.getItemInHand(hand).hurtAndBreak(1, p, hand);
		MapItemSavedData data = MapItemSavedData.createFresh(0, 0, (byte) 0, false, false, level.dimension()).locked();
		System.arraycopy(picture, 0, data.colors, 0, picture.length);
		MapId id = level.getFreeMapId();
		level.setMapData(id, data);
		ItemStack photo = new ItemStack(PHOTO);
		photo.set(DataComponents.MAP_ID, id);
		level.playSound(null, p.blockPosition(), SoundEvents.SPYGLASS_STOP_USING, SoundSource.PLAYERS, 1, 1.5F);
		if (!p.getInventory().add(photo)) p.drop(photo, false);
		return true;
	}

	static void init() {
		PayloadTypeRegistry.playC2S().register(Taken.TYPE, Taken.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Taken.TYPE, (t, c) -> develop(c.player(), t.picture));
	}
}
