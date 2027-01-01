package dev.livingseasons.invent;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.invent.Device.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongs;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What the machines do. */
public final class Machines {
	/** How far a generator lights bulbs, how long one coal lasts, and how much coal goes into it. */
	public static final int REACH = 24, COAL = 4800, FULL = COAL * 16;
	/** How much metal goes into a steam engine, and how long that takes. */
	public static final int LOAD = 8, STEAM = 100;
	/** How far a camera sees, a telegraph is heard and a computer knows. */
	static final double SEES = 12, HEARD = 16, KNOWS = 48;
	private static final List<ResourceKey<JukeboxSong>> STATIONS = List.of(JukeboxSongs.CAT, JukeboxSongs.BLOCKS, JukeboxSongs.STAL, JukeboxSongs.MELLOHI, JukeboxSongs.OTHERSIDE);
	private static final Set<Item> BURNS = Set.of(Items.COAL, Items.CHARCOAL);

	private record Seen(UUID owner, Component what, BlockPos at) {
	}

	private static final List<Seen> SEEN = new ArrayList<>();
	/** Whom which camera has already told about. */
	private static final Map<BlockPos, Map<UUID, Long>> TOLD = new HashMap<>();

	private Machines() {
	}

	static void stop() {
		SEEN.clear();
		TOLD.clear();
	}

	static MutableComponent text(String key, Object... with) {
		return Component.translatable("living_seasons.invent." + key, with);
	}

	private static void say(ServerPlayer p, String key, Object... with) {
		p.displayClientMessage(text(key, with), true);
	}

	private static void sound(ServerLevel level, BlockPos pos, SoundEvent what, float volume, float pitch) {
		level.playSound(null, pos, what, SoundSource.BLOCKS, volume, pitch);
	}

	private static Spot spot(ServerLevel level, BlockPos pos, Kind kind) {
		return Spot.at(level, pos) instanceof Spot s && s.kind().equals(kind.id()) ? s : Spot.fresh(pos, kind.id());
	}

	/** The generators nearby that run. */
	public static List<Spot> power(ServerLevel level, BlockPos pos) {
		return Spot.all(level, Kind.GENERATOR.id()).stream().filter(s -> s.until() > level.getGameTime() && s.pos().closerThan(pos, REACH + 0.5)).toList();
	}

	/** @return when to look again, 0 for never */
	static int tick(ServerLevel level, BlockPos pos, BlockState s, Kind kind) {
		switch (kind) {
			case RECORD_PLAYER -> spins(level, pos, s);
			case LIGHT_BULB, COMPUTER -> lit(level, pos, s, !power(level, pos).isEmpty());
			case GENERATOR -> {
				boolean on = spot(level, pos, kind).until() > level.getGameTime();
				lit(level, pos, s, on);
				if (on && level.random.nextInt(3) == 0) sound(level, pos, SoundEvents.MINECART_RIDING, 0.12F, 0.7F);
				if (on) level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.6, 2, 0.1, 0.1, 0.1, 0.01);
			}
			case STEAM_ENGINE -> {
				Spot at = spot(level, pos, kind);
				if (at.count() == 0) {
					lit(level, pos, s, false);
					return 0;
				}
				if (at.until() > level.getGameTime()) {
					level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 1, 0.1, 0, 0.1, 0.02);
					sound(level, pos, SoundEvents.PISTON_EXTEND, 0.3F, 0.6F);
					return 10;
				}
				Identifier made = Invent.melts().get(Identifier.parse(at.item()));
				Spot.put(level, at.with("", 0));
				lit(level, pos, s, false);
				if (made != null) Block.popResource(level, pos.above(), new ItemStack(BuiltInRegistries.ITEM.getValue(made), at.count() * 2));
				sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.4F);
				return 0;
			}
			case SECURITY_CAMERA -> watch(level, pos);
			default -> {
				return 0;
			}
		}
		return 20;
	}

	private static void lit(ServerLevel level, BlockPos pos, BlockState s, boolean on) {
		if (s.getValue(Device.LIT) != on) level.setBlock(pos, s.setValue(Device.LIT, on), Block.UPDATE_ALL);
	}

	/** It was broken: what was in it comes out, and the music ends. */
	static void gone(ServerLevel level, Spot was) {
		if (was.kind().equals(Kind.RADIO.id()) && was.count() > 0) level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, was.pos(), 0);
		if (was.kind().equals(Kind.RECORD_PLAYER.id()) && was.count() > 0) {
			level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, was.pos(), 0);
			Block.popResource(level, was.pos(), new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(was.item()))));
		}
		if (was.kind().equals(Kind.STEAM_ENGINE.id()) && was.count() > 0) Block.popResource(level, was.pos(), new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(was.item())), was.count()));
		TOLD.remove(was.pos());
	}

	static void use(ServerLevel level, BlockPos pos, BlockState s, Kind kind, ServerPlayer p, ItemStack held) {
		switch (kind) {
			case RECORD_PLAYER -> record(level, pos, s, p, held);
			case SUNDIAL -> {
				if (!level.canSeeSky(pos.above()) || !level.isBrightOutside() || level.isRaining()) say(p, "no_sun");
				else say(p, "time", clock(level.getDayTime()));
			}
			case STEAM_ENGINE -> steam(level, pos, s, p, held);
			case TELEGRAPH -> {
				List<Spot> others = Spot.all(level, kind.id()).stream().filter(o -> !o.pos().equals(pos)).toList();
				if (others.isEmpty()) {
					say(p, "alone");
					return;
				}
				Component what = held.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) ? held.getHoverName() : text("sos", pos.getX(), pos.getY(), pos.getZ());
				ticks(level, pos);
				for (ServerPlayer q : level.players()) if (others.stream().anyMatch(o -> o.pos().closerToCenterThan(q.position(), HEARD))) q.sendSystemMessage(text("wire", what));
				others.stream().filter(o -> level.isLoaded(o.pos())).forEach(o -> ticks(level, o.pos()));
				say(p, "sent", others.size());
			}
			case GENERATOR -> {
				Spot at = spot(level, pos, kind);
				long now = level.getGameTime(), till = Math.max(now, at.until());
				boolean block = held.is(Items.COAL_BLOCK);
				if ((BURNS.contains(held.getItem()) || block) && till + COAL <= now + FULL) {
					held.consume(1, p);
					till = Math.min(now + FULL, till + (block ? 9L : 1L) * COAL);
					Spot.put(level, at.running(till));
					lit(level, pos, s, true);
					sound(level, pos, SoundEvents.FLINTANDSTEEL_USE, 0.8F, 0.7F);
					level.scheduleTick(pos, s.getBlock(), 20);
				}
				if (till > now) say(p, "fuel", minutes(till - now));
				else say(p, "no_fuel");
			}
			case RADIO -> {
				Spot at = spot(level, pos, kind);
				int next = (at.count() + 1) % (STATIONS.size() + 1);
				Spot.put(level, at.with("", next));
				sound(level, pos, SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.4F);
				level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0);
				if (next == 0) say(p, "radio_off");
				else {
					var songs = level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG);
					Holder<JukeboxSong> song = songs.getOrThrow(STATIONS.get(next - 1));
					level.levelEvent(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, pos, songs.getId(song.value()));
					say(p, "playing", song.value().description());
				}
			}
			case LIGHT_BULB -> {
				if (power(level, pos).isEmpty()) say(p, "dark");
			}
			case SECURITY_CAMERA -> {
				Spot.put(level, spot(level, pos, kind).of(p.getUUID()));
				say(p, "camera_on");
			}
			case COMPUTER -> {
				if (power(level, pos).isEmpty()) say(p, "dark");
				else p.openDialog(Holder.direct(new NoticeDialog(new CommonDialogData(text("computer"), Optional.empty(), true, false, DialogAction.CLOSE, screen(level, pos, p).stream().<DialogBody>map(c -> new PlainMessage(c, 300)).toList(), List.of()), NoticeDialog.DEFAULT_ACTION)));
			}
		}
	}

	private static @org.jspecify.annotations.Nullable Holder<JukeboxSong> song(ServerLevel level, ItemStack disc) {
		return JukeboxSong.fromStack(level.registryAccess(), disc).orElse(null);
	}

	/** One disc goes in, an empty hand takes it out again. */
	private static void record(ServerLevel level, BlockPos pos, BlockState s, ServerPlayer p, ItemStack held) {
		Spot at = spot(level, pos, Kind.RECORD_PLAYER);
		if (at.count() > 0) {
			ItemStack out = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(at.item())));
			level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0);
			Spot.put(level, at.with("", 0).running(0));
			lit(level, pos, level.getBlockState(pos), false);
			if (!p.getInventory().add(out)) Block.popResource(level, pos.above(), out);
			sound(level, pos, SoundEvents.ITEM_PICKUP, 0.5F, 0.8F);
			return;
		}
		if (song(level, held) == null) {
			say(p, "no_disc");
			return;
		}
		Spot.put(level, at.with(BuiltInRegistries.ITEM.getKey(held.getItem()).toString(), 1).running(0));
		say(p, "playing", song(level, held).value().description());
		held.consume(1, p);
		if (power(level, pos).isEmpty()) say(p, "dark");
		spins(level, pos, s);
	}

	/** Begins again when the disc is over, as long as there is power. */
	private static void spins(ServerLevel level, BlockPos pos, BlockState s) {
		Spot at = spot(level, pos, Kind.RECORD_PLAYER);
		boolean on = at.count() > 0 && !power(level, pos).isEmpty();
		if (on && at.until() <= level.getGameTime()) {
			Holder<JukeboxSong> song = song(level, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(at.item()))));
			if (song == null) return;
			Spot.put(level, at.running(level.getGameTime() + song.value().lengthInTicks()));
			level.levelEvent(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, pos, level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).getId(song.value()));
		} else if (!on && at.until() > 0) {
			Spot.put(level, at.running(0));
			level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0);
		}
		if (level.getBlockState(pos).is(s.getBlock())) lit(level, pos, level.getBlockState(pos), on);
		if (on) level.sendParticles(ParticleTypes.NOTE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1, 0.2, 0, 0.2, 1);
	}

	private static void ticks(ServerLevel level, BlockPos pos) {
		sound(level, pos, SoundEvents.NOTE_BLOCK_HAT.value(), 1.5F, 1.8F);
		sound(level, pos, SoundEvents.LEVER_CLICK, 1.5F, 2);
	}

	private static int minutes(long ticks) {
		return (int) Math.max(1, Math.round(ticks / 1200.0));
	}

	/** Like on a real sundial, only the hour. */
	public static String clock(long day) {
		int h = (int) ((Math.floorMod(day, 24000L) + 500) / 1000 + 6) % 24;
		return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM");
	}

	private static void steam(ServerLevel level, BlockPos pos, BlockState s, ServerPlayer p, ItemStack held) {
		Spot at = spot(level, pos, Kind.STEAM_ENGINE);
		Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
		if (at.count() > 0) say(p, "steam_busy");
		else if (held.isEmpty() || !Invent.melts().containsKey(id)) say(p, "raw");
		else {
			ItemStack coal = ItemStack.EMPTY;
			for (int i = 0; i < p.getInventory().getContainerSize() && coal.isEmpty(); i++) if (BURNS.contains(p.getInventory().getItem(i).getItem())) coal = p.getInventory().getItem(i);
			if (coal.isEmpty() && !p.hasInfiniteMaterials()) {
				say(p, "coal");
				return;
			}
			int many = Math.min(LOAD, held.getCount());
			coal.consume(1, p);
			held.consume(many, p);
			Spot.put(level, at.with(id.toString(), many).running(level.getGameTime() + STEAM));
			lit(level, pos, s, true);
			sound(level, pos, SoundEvents.FLINTANDSTEEL_USE, 0.8F, 0.7F);
			level.scheduleTick(pos, s.getBlock(), 10);
		}
	}

	// ---------------------------------------------------------------- what is around

	/** Everything dangerous, the nearest first. */
	static List<LivingEntity> enemies(ServerLevel level, Vec3 at, double within) {
		return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, within * 2, within * 2, within * 2), e -> e instanceof Enemy && e.isAlive() && !e.isInvisible() && e.distanceToSqr(at) <= within * within).stream()
			.sorted(Comparator.comparingDouble(e -> e.distanceToSqr(at))).toList();
	}

	/** Zombie 3, Creeper 1 */
	static Component count(List<LivingEntity> all) {
		Map<String, Integer> n = new LinkedHashMap<>();
		Map<String, Component> names = new HashMap<>();
		for (LivingEntity e : all) {
			String k = e.getType().getDescriptionId();
			n.merge(k, 1, Integer::sum);
			names.put(k, e.getType().getDescription());
		}
		MutableComponent c = Component.empty();
		n.forEach((k, many) -> c.append(c.getSiblings().isEmpty() ? "" : ", ").append(names.get(k)).append(" " + many));
		return c;
	}

	private static void watch(ServerLevel level, BlockPos pos) {
		Spot at = Spot.at(level, pos);
		if (at == null || at.owner().isEmpty()) return;
		Vec3 eye = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(level.getBlockState(pos).getValue(Device.FACING).getUnitVec3i()).scale(-0.6)).add(0, 0.2, 0);
		Map<UUID, Long> told = TOLD.computeIfAbsent(pos.immutable(), k -> new HashMap<>());
		told.values().removeIf(t -> t + 1200 < level.getGameTime());
		for (LivingEntity e : enemies(level, eye, SEES)) {
			if (told.containsKey(e.getUUID()) || !sees(level, eye, e)) continue;
			told.put(e.getUUID(), level.getGameTime());
			SEEN.add(new Seen(at.owner().get(), e.getType().getDescription(), pos.immutable()));
			if (SEEN.size() > 60) SEEN.removeFirst();
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(at.owner().get());
			if (p != null) p.sendSystemMessage(text("camera", pos.getX(), pos.getY(), pos.getZ(), e.getType().getDescription()));
			sound(level, pos, SoundEvents.NOTE_BLOCK_BIT.value(), 0.5F, 1.8F);
		}
	}

	private static boolean sees(ServerLevel level, Vec3 eye, Entity e) {
		return level.clip(new ClipContext(eye, e.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS;
	}

	/** What the computer shows. */
	public static List<Component> screen(ServerLevel level, BlockPos pos, ServerPlayer p) {
		List<Component> out = new ArrayList<>();
		List<Spot> power = power(level, pos);
		out.add(text("power", power.size(), minutes(power.stream().mapToLong(Spot::until).min().orElse(0) - level.getGameTime())));
		List<LivingEntity> near = enemies(level, Vec3.atCenterOf(pos), KNOWS);
		out.add(near.isEmpty() ? text("clear", (int) KNOWS) : text("enemies", (int) KNOWS, count(near)));
		List<Seen> mine = SEEN.stream().filter(s -> s.owner.equals(p.getUUID())).toList();
		if (mine.isEmpty()) out.add(text("no_seen"));
		for (int i = mine.size() - 1; i >= Math.max(0, mine.size() - 6); i--) out.add(text("seen", mine.get(i).what, mine.get(i).at.getX(), mine.get(i).at.getY(), mine.get(i).at.getZ()));
		return out;
	}
}
