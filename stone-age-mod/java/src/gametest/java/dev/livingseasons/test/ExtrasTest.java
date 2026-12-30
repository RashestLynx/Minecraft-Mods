package dev.livingseasons.test;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Thermometer;
import dev.livingseasons.core.Weather;
import dev.livingseasons.item.Almanac;
import dev.livingseasons.item.Heat;
import dev.livingseasons.net.SeasonPayload;
import dev.livingseasons.world.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** Crop months, summer heat, hail, sandstorms, lightning rods, firebreaks, the almanac, and the advancements. */
public class ExtrasTest {
	private final List<String> wrong = new ArrayList<>();

	private void check(boolean ok, String claim, Object seen) {
		System.out.println((ok ? "[claim ok]   " : "[claim FAIL] ") + claim + "  (" + seen + ")");
		if (!ok) wrong.add(claim);
	}

	private void done(GameTestHelper h) {
		String all = wrong.toString();
		wrong.clear();
		if (all.equals("[]")) h.succeed();
		else h.fail(Component.literal(all));
	}

	private static SeasonClock in(int month) {
		return new SeasonClock(SeasonClock.stageStart(month, 0.5), 0, 1, 0, false);
	}

	private static SeasonClock sky(int month, boolean hail, boolean wave, boolean sand) {
		return new SeasonClock(SeasonClock.stageStart(month, 0.5), 0, 1, 0, false, false, 0, false, 0, hail, wave, sand);
	}

	/** On top of everything that stands here, under the open sky. */
	private static BlockPos open(GameTestHelper h) {
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		return h.getLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at);
	}

	/** The game's own pretend player is always in creative mode, and neither hail nor heat touches those. */
	private static ServerPlayer survivor(ServerLevel level) {
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "survivor"), false);
		var p = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		return p;
	}

	private static boolean has(ServerPlayer p, String goal) {
		var a = p.level().getServer().getAdvancements().get(dev.livingseasons.LivingSeasons.id(goal));
		return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
	}

	@GameTest
	public void cropsHaveTheirMonths(GameTestHelper h) {
		SeasonClock clock = SeasonClock.current;
		ServerLevel level = h.getLevel();
		BlockPos at = h.absolutePos(new BlockPos(2, 2, 2));
		try {
			SeasonConfig.INSTANCE.cropSeasons = true;
			String wheat = "", pumpkin = "";
			for (int m = 0; m < 12; m++) {
				wheat += CropSeasons.inSeason(Blocks.WHEAT, m) ? "+" : "-";
				pumpkin += CropSeasons.inSeason(Blocks.PUMPKIN_STEM, m) ? "+" : "-";
			}
			check(wheat.equals("--++++------") && pumpkin.equals("------+++---"), "wheat from May to August, pumpkins from September to November", wheat + " " + pumpkin);
			check(CropSeasons.when(Blocks.CARROTS).equals("March to May, September to October"), "carrots twice a year", CropSeasons.when(Blocks.CARROTS));
			for (int m = 0; m < 9; m++) {
				int n = 0;
				for (Block b : CropSeasons.all()) if (CropSeasons.inSeason(b, m)) n++;
				check(n > 0, "something grows in " + SeasonClock.MONTHS[m], n);
			}
			int[] waits = new int[3];
			var s = Blocks.WHEAT.defaultBlockState();
			for (int i = 0; i < 4000; i++) {
				SeasonClock.current = in(3);
				if (CropSeasons.waits(level, at, s, level.random)) waits[0]++;
				SeasonClock.current = in(6);
				if (CropSeasons.waits(level, at, s, level.random)) waits[1]++;
				if (CropSeasons.waits(level, at, Blocks.OAK_SAPLING.defaultBlockState(), level.random)) waits[2]++;
			}
			check(waits[0] == 0 && Math.abs(waits[1] - 3000) < 150 && waits[2] == 0, "a quarter of the pace out of season, and saplings do not care", waits[0] + " " + waits[1] + " " + waits[2]);
			SeasonConfig.INSTANCE.cropSeasons = false;
			check(!CropSeasons.slow(level, at, Blocks.WHEAT), "switched off: any month", "");
		} finally {
			SeasonClock.current = clock;
			SeasonConfig.INSTANCE.cropSeasons = true;
		}
		done(h);
	}

	@GameTest
	public void theSkyHasItsMonths(GameTestHelper h) {
		RandomSource random = RandomSource.create(5);
		String waves = "", hail = "", lights = "";
		int storms = 0, stones = 0;
		for (int m = 0; m < 12; m++) {
			SeasonClock c = in(m);
			int w = 0, s = 0, a = 0;
			for (int i = 0; i < 3000; i++) {
				var spell = Weather.next(c, i % 2 == 0, false, true, 6000, random);
				if (Weather.heatWave(c, spell, random)) w++;
				int left = Weather.hail(c, spell, random);
				if (spell.thunder() && m == 4) storms++;
				if (left > 0) {
					s++;
					if (m == 4) stones++;
					if (left < Weather.HAIL || left > Weather.HAIL + spell.length() || !spell.thunder()) check(false, "hail falls within its storm", left + " of " + spell.length());
				}
			}
			for (int d = 0; d < 1000; d++) if (Weather.aurora(c, d * 24000L)) a++;
			waves += w > 0 ? "+" : "-";
			hail += s > 0 ? "+" : "-";
			lights += a > 0 ? "+" : "-";
			if (m == 10) check(Math.abs(a - 400) < 60, "northern lights on four nights in ten", a);
		}
		check(waves.equals("----++------"), "heat waves in July and August", waves);
		// August is dry.
		check(hail.equals("-++++-------"), "hail from April to July", hail);
		check(lights.equals("---------+++"), "northern lights in winter", lights);
		check(Math.abs(stones / (double) storms - 0.3) < 0.05, "three storms in ten bring hail", stones + " of " + storms);
		check(Weather.auroraAt(6000) == 0 && Weather.auroraAt(18000) == 1, "only at night", "");
		SeasonClock c = new SeasonClock(1.7, 1e-6, 0.6F, 0.8F, true, false, 0.4F, true, 0.2F, true, false, true);
		check(SeasonPayload.of(c).clock().equals(c), "all of it reaches the players of a server", SeasonPayload.of(c));
		double hot = Thermometer.outside(sky(5, false, true, false), 64, false, 8000, 0), august = Thermometer.outside(in(5), 64, false, 8000, 0), january = Thermometer.outside(in(10), 64, false, 8000, 0);
		check(hot > august && august > 20 && january < 0, "warm in August, hotter in a heat wave, below zero in January", august + " " + hot + " " + january);
		check(Almanac.coming(in(7), 64).startsWith("The frost comes in ") && Almanac.coming(in(10), 64).startsWith("The frost ends in "), "the almanac counts the days to winter and to spring", Almanac.coming(in(7), 64) + " " + Almanac.coming(in(10), 64));
		done(h);
	}

	@GameTest
	public void heatAndHail(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		SeasonClock clock = SeasonClock.current;
		long time = level.getDayTime();
		float rain = level.getRainLevel(1);
		ServerPlayer p = survivor(level);
		BlockPos at = open(h);
		try {
			p.setGameMode(GameType.SURVIVAL);
			p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			level.setDayTime(6000);
			level.setRainLevel(0);
			SeasonClock.current = in(5);
			check(Heat.inSun(level, p), "the August sun reaches somebody in the open", level.getBiome(at).unwrapKey());
			p.tickCount = 10;
			Heat.tick(level, p);
			float bare = 1 - Heat.left(p);
			p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(BuiltInRegistries.ITEM.getValue(dev.livingseasons.LivingSeasons.id("warm_iron_leggings"))));
			Heat.tick(level, p);
			float dressed = 1 - bare - Heat.left(p);
			check(bare > 0 && Math.abs(dressed / bare - 1.75) < 0.05, "iron and wool make it worse", bare + " " + dressed);
			p.setAttached(Heat.LEFT, 0.2F);
			Heat.swallowed(p, new ItemStack(Items.BREAD));
			float bread = Heat.left(p);
			Items.MELON_SLICE.getDefaultInstance().get(DataComponents.CONSUMABLE).onConsume(level, p, new ItemStack(Items.MELON_SLICE));
			float melon = Heat.left(p);
			Heat.swallowed(p, new ItemStack(Items.POTION));
			check(bread == 0.2F && Math.abs(melon - 0.7F) < 0.001 && Heat.left(p) == 1, "bread does not cool, a melon slice does, and a drink does best", bread + " " + melon + " " + Heat.left(p));
			SeasonClock.current = sky(5, false, true, false);
			p.setAttached(Heat.LEFT, 0F);
			p.setHealth(20);
			for (int i = 1; i <= 4000; i++) {
				p.tickCount = i * 10;
				p.invulnerableTime = 0;
				Heat.tick(level, p);
			}
			check(p.getHealth() >= 5 && p.getHealth() <= 6 && p.isAlive(), "a heat wave hurts, but never kills", p.getHealth());
			SeasonClock.current = in(5);
			p.setHealth(20);
			for (int i = 1; i <= 40; i++) {
				p.tickCount = i * 10;
				p.invulnerableTime = 0;
				Heat.tick(level, p);
			}
			check(p.getHealth() < 20 && p.getHealth() >= 15, "worn out in an ordinary August it costs hearts too, half a one at a time", p.getHealth());
			SeasonClock.current = in(2);
			check(!Heat.inSun(level, p), "none of it in May", "");

			for (EquipmentSlot slot : ARMOR) p.setItemSlot(slot, ItemStack.EMPTY);
			float none = Heat.burden(p);
			dress(p, "flintfall:linen_");
			float linen = Heat.burden(p);
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(dev.livingseasons.item.WarmArmor.STRAW_HAT));
			float hat = Heat.burden(p);
			dress(p, "living_seasons:desert_");
			float desert = Heat.burden(p);
			check(none == 1 && Math.abs(linen - 0.2F) < 0.01 && Math.abs(hat - 0.1F) < 0.01 && Math.abs(desert - 0.4F) < 0.01, "linen keeps you fresh five times as long, with a straw hat ten times, and a tank top and shorts help too", linen + " " + hat + " " + desert);
			for (EquipmentSlot slot : ARMOR) p.setItemSlot(slot, ItemStack.EMPTY);

			SeasonClock.current = sky(4, true, false, false);
			level.setRainLevel(1);
			p.setHealth(20);
			p.invulnerableTime = 0;
			Hail.pelt(level, p);
			float hit = p.getHealth();
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			p.invulnerableTime = 0;
			Hail.pelt(level, p);
			check(hit == 19 && p.getHealth() == 19, "hail hurts a bare head, and none with a helmet on", hit + " " + p.getHealth());
			p.setHealth(4);
			p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			p.invulnerableTime = 0;
			Hail.pelt(level, p);
			check(p.getHealth() == 4, "it does not take the last two hearts", p.getHealth());
			level.setBlockAndUpdate(at.below(), Blocks.FARMLAND.defaultBlockState());
			level.setBlockAndUpdate(at, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5));
			Hail.beat(level, at);
			int age = level.getBlockState(at).getValue(CropBlock.AGE);
			level.setBlockAndUpdate(at.above(3), Blocks.GLASS.defaultBlockState());
			Hail.beat(level, at);
			check(age == 4 && level.getBlockState(at).getValue(CropBlock.AGE) == 4, "it beats crops down, but not under glass", level.getBlockState(at));
		} finally {
			level.setBlockAndUpdate(at.above(3), Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
			level.setRainLevel(rain);
			level.setDayTime(time);
			SeasonClock.current = clock;
			level.getServer().getPlayerList().remove(p);
		}
		done(h);
	}

	/** The game works out the light a little later, so this one waits for it. */
	@GameTest(maxTicks = 100)
	public void shade(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos at = open(h);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(at.offset(dx, 3, dz), Blocks.STONE.defaultBlockState());
		h.runAfterDelay(40, () -> {
			SeasonClock clock = SeasonClock.current;
			long time = level.getDayTime();
			ServerPlayer p = survivor(level);
			try {
				level.setDayTime(6000);
				level.setRainLevel(0);
				SeasonClock.current = in(5);
				p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				check(!Heat.inSun(level, p), "shade is shade", "");
				p.setPos(at.getX() + 0.5, at.getY() + 4, at.getZ() + 0.5);
				check(Heat.inSun(level, p), "on the roof it is not", "");
			} finally {
				SeasonClock.current = clock;
				level.setDayTime(time);
				level.getServer().getPlayerList().remove(p);
				for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(at.offset(dx, 3, dz), Blocks.AIR.defaultBlockState());
			}
			done(h);
		});
	}

	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private static void dress(net.minecraft.world.entity.LivingEntity p, String set) {
		String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
		for (int i = 0; i < 4; i++) p.setItemSlot(ARMOR[i], new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(set + pieces[i]))));
	}

	/** Half hearts lost in four minutes of the worst sandstorm. */
	private static float sandstorm(ServerLevel level, net.minecraft.server.level.ServerPlayer p) {
		p.setHealth(20);
		p.removeAllEffects();
		for (int i = 1; i <= 480; i++) {
			p.tickCount = i * 10;
			p.invulnerableTime = 0;
			dev.livingseasons.item.Grit.tick(level, p);
		}
		return 20 - p.getHealth();
	}

	@GameTest(maxTicks = 200)
	public void sandAndGoggles(GameTestHelper h) {
		float most = 0, least = 1;
		boolean smooth = true;
		for (int left = Weather.SAND; left > 0; left--) {
			float now = Weather.dust(left, 90000 - left), next = Weather.dust(left - 1, 90001 - left);
			if (Math.abs(now - next) > 0.02) smooth = false;
			if (left < Weather.SAND - 700 && left > 1000) {
				most = Math.max(most, now);
				least = Math.min(least, now);
			}
		}
		check(smooth && Weather.dust(Weather.SAND, 0) == 0 && Weather.dust(0, 0) == 0 && Weather.dust(Weather.SAND + 5, 0) == 0 && most > 0.85 && least < 0.65 && least >= 0.45, "a sandstorm rises, blows in gusts and settles", least + " to " + most);
		ServerLevel level = h.getLevel();
		BlockPos at = h.absolutePos(new BlockPos(4, 2, 4));
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), "fillbiome %d %d %d %d %d %d desert".formatted(at.getX() - 4, at.getY() - 4, at.getZ() - 4, at.getX() + 4, at.getY() + 12, at.getZ() + 4));
		SeasonClock clock = SeasonClock.current;
		var p = survivor(level);
		try {
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			// The tests run in a box with a lid, so this one is on top of it.
			int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
			BlockPos roof = new BlockPos(at.getX(), top + 3, at.getZ());
			p.setPos(at.getX() + 0.5, top, at.getZ() + 0.5);
			SeasonClock.current = sky(2, false, false, true);
			float naked = sandstorm(level, p);
			boolean slow = p.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
			check(naked >= 10 && p.getHealth() >= 6 && slow, "sand stings bare skin and slows you down, but never kills", naked + " " + slow);
			dress(p, "minecraft:iron_");
			float iron = sandstorm(level, p);
			dress(p, "living_seasons:desert_");
			float desert = sandstorm(level, p);
			check(iron > 0 && desert == 0 && !p.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS), "no sand gets through desert clothes", iron + " " + desert);
			check(dev.livingseasons.item.Grit.goggles(p), "sand goggles are goggles", "");
			for (EquipmentSlot slot : ARMOR) p.setItemSlot(slot, ItemStack.EMPTY);
			level.setBlockAndUpdate(roof, Blocks.GLASS.defaultBlockState());
			check(sandstorm(level, p) == 0, "a glass roof keeps it off", "");
			level.setBlockAndUpdate(roof, Blocks.AIR.defaultBlockState());
			SeasonClock.current = in(2);
			check(sandstorm(level, p) == 0, "none of it on a clear day", "");
			for (String r : List.of("living_seasons:desert_helmet", "living_seasons:desert_chestplate", "living_seasons:desert_leggings", "living_seasons:desert_boots", "living_seasons:straw_hat", "flintfall:linen_helmet", "flintfall:linen_chestplate", "flintfall:linen_leggings", "flintfall:linen_boots"))
				check(level.getServer().getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, net.minecraft.resources.Identifier.parse(r))).isPresent(), "there is a recipe for " + r, "");
		} finally {
			SeasonClock.current = clock;
			level.getServer().getPlayerList().remove(p);
		}
		done(h);
	}

	@GameTest
	public void almanacAndGoals(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		SeasonClock clock = SeasonClock.current;
		ServerPlayer p = survivor(level);
		BlockPos at = open(h);
		int harsh = SeasonConfig.INSTANCE.winterSurvival;
		try {
			p.setGameMode(GameType.SURVIVAL);
			p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			for (int m = 0; m < 12; m++) {
				SeasonClock.current = in(m);
				var pages = Almanac.pages(level, p);
				int longest = pages.stream().mapToInt(c -> c.getString().length()).max().orElse(0);
				if (pages.size() != 6 || longest > 255) check(false, "six short pages in " + SeasonClock.MONTHS[m], pages.size() + " " + longest);
				if (m == 7) System.out.println("[almanac] " + pages.stream().map(Component::getString).toList());
			}
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Almanac.ALMANAC));
			Almanac.ALMANAC.use(level, p, InteractionHand.MAIN_HAND);
			check(p.getMainHandItem().has(DataComponents.WRITTEN_BOOK_CONTENT) && p.getMainHandItem().getHoverName().getString().equals("Almanac"), "it opens as a book and keeps its name", p.getMainHandItem().getHoverName().getString());
			check(Almanac.sign(4, 2, true) == 39 && Almanac.sign(6, 1, false) == 13, "the thermometer's sign holds all of it", Almanac.sign(4, 2, true));
			check(Almanac.gauge(-20) == 0 && Almanac.gauge(24) == 4 && Almanac.gauge(40) == 6, "the thermometer has a picture for every temperature", Almanac.gauge(24));

			var goals = level.getServer().getAdvancements();
			for (String g : List.of("root", "first_snow", "harvest", "lightning_rod", "hot_air", "sandstorm", "category_five", "ice_fishing", "northern_lights", "avalanche", "winter", "hard_winter")) {
				var a = goals.get(dev.livingseasons.LivingSeasons.id(g));
				check(a != null && a.value().display().isPresent() && !a.value().display().get().getTitle().getString().startsWith("living_seasons."), "there is an advancement " + g, a);
			}
			for (String r : List.of("almanac", "thermometer")) check(level.getServer().getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, dev.livingseasons.LivingSeasons.id(r))).isPresent(), "there is a recipe for the " + r, "");

			// Winter: three days of it, on normal, and none on easy.
			SeasonClock.current = in(10);
			SeasonConfig.INSTANCE.winterSurvival = 1;
			for (int i = 0; i < 4000; i++) Goals.look(level, p);
			boolean easy = has(p, "winter");
			SeasonConfig.INSTANCE.winterSurvival = 2;
			for (int i = 0; i < 3590; i++) Goals.look(level, p);
			boolean early = has(p, "winter");
			for (int i = 0; i < 20; i++) Goals.look(level, p);
			check(!easy && !early && has(p, "winter") && !has(p, "hard_winter"), "three days in the cold of a normal winter", easy + " " + early);
		} finally {
			SeasonConfig.INSTANCE.winterSurvival = harsh;
			SeasonClock.current = clock;
			level.getServer().getPlayerList().remove(p);
		}
		done(h);
	}

	/** How wide the game draws each letter, measured in the picture of its own font just as the game does. */
	private static int[] letters() throws Exception {
		int[] wide = new int[256];
		try (var in = net.minecraft.server.MinecraftServer.class.getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
			var font = javax.imageio.ImageIO.read(in);
			for (int i = 0; i < 256; i++) for (int x = 0; x < 8; x++) for (int y = 0; y < 8; y++) if (font.getRGB(i % 16 * 8 + x, i / 16 * 8 + y) >>> 24 != 0) wide[i] = x + 2;
		}
		wide[' '] = 4;
		// The picture is in the order of the old DOS letters.
		wide['°'] = wide[0xF8];
		return wide;
	}

	/** Lines a page of a book takes: 114 pixels wide, broken between words, and bold letters are a pixel wider. Empty lines at its end do not count. */
	private static int lines(Component page, int[] wide) {
		int[] at = {1, 0, 0, 0}; // lines, width of this line, width of the word at its end, last line with something on it
		page.visit((style, text) -> {
			for (char c : text.toCharArray()) {
				if (c >= 256 || wide[c] == 0 && c != '\n') throw new IllegalStateException("how wide is " + c + "?");
				if (c == '\n') {
					at[0]++;
					at[1] = at[2] = 0;
					continue;
				}
				int w = wide[c] + (style.isBold() ? 1 : 0);
				at[1] += w;
				at[2] = c == ' ' ? 0 : at[2] + w;
				if (at[1] > 114) {
					at[0]++;
					at[1] = at[2];
				}
				if (c != ' ') at[3] = at[0];
			}
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return at[3];
	}

	private static java.lang.reflect.Field engine(String name) throws Exception {
		var f = SeasonEngine.class.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	/** A page of a book shows 14 lines and cuts off the rest. */
	@GameTest
	public void almanacFitsItsPages(GameTestHelper h) throws Exception {
		ServerLevel level = h.getLevel();
		SeasonClock clock = SeasonClock.current;
		var data = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData();
		int clear = data.getClearWeatherTime(), rainTime = data.getRainTime(), thunderTime = data.getThunderTime();
		boolean rained = data.isRaining(), thundered = data.isThundering(), crops = SeasonConfig.INSTANCE.cropSeasons;
		List<String> names = List.of("stormTimer", "span", "blizzard", "severe", "tornado", "hail", "thunder", "raining", "asked", "total", "year");
		List<Object> before = new ArrayList<>();
		for (String n : names) before.add(engine(n).get(null));
		var tornado = dev.livingseasons.core.Tornado.current;
		ServerPlayer p = survivor(level);
		BlockPos at = open(h);
		int[] wide = letters();
		int most = 0;
		String longest = "";
		var said = new java.util.TreeSet<String>();
		try {
			p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			check(lines(Component.literal("The signs point to a hot, dry summer."), wide) == 2, "lines are counted as the game breaks them", wide['a']);
			dev.livingseasons.core.Tornado.current = null;
			engine("asked").set(null, false);
			for (int month = 0; month < 12; month++) {
				double year = in(month).year();
				// Years enough to meet every mood of summer and winter.
				for (int years = 0; years < 24; years++) {
					engine("year").set(null, year);
					engine("total").set(null, year + years * 4);
					SeasonClock.current = in(month);
					said.add(SeasonEngine.outlook(level, at).replaceAll("\\d+", "#"));
					for (Component page : Almanac.pages(level, p)) {
						int n = lines(page, wide);
						if (n > most) {
							most = n;
							longest = page.getString();
						}
					}
				}
				// Every kind of weather there is in the sky, whether this month has it or not.
				for (int left : new int[]{1200, 66000, 90000}) for (int kind = 0; kind < 1 << 7; kind++) for (float chill : new float[]{-9, 0, 9}) for (float rain : new float[]{0.3F, 0.6F, 1}) {
					boolean wet = (kind & 1) != 0, a = (kind & 2) != 0, b = (kind & 4) != 0, c = (kind & 8) != 0, d = (kind & 16) != 0, e = (kind & 32) != 0, f = (kind & 64) != 0;
					if (!wet && (rain > 0.3F || c || d || e)) continue;
					data.setRaining(wet);
					data.setThundering(false);
					engine("raining").set(null, wet);
					engine("stormTimer").set(null, left);
					engine("span").set(null, f ? left * 4 : left + 1);
					engine("thunder").set(null, wet && a);
					engine("hail").set(null, wet && b ? Weather.HAIL + 100 : 0);
					engine("severe").set(null, wet && c);
					engine("tornado").set(null, wet && c ? 100 : -1);
					engine("blizzard").set(null, wet && d);
					SeasonClock.current = new SeasonClock(year, 0, 1, 0, wet && d && a, wet && c, 0, wet && e, 0, wet && b && a, !wet && a, false, wet ? rain : 0, wet || b ? 1 : 0, chill);
					said.add(SeasonEngine.forecast(level, at).replaceAll("\\d+", "#"));
					Component page = Almanac.pages(level, p).getFirst();
					int n = lines(page, wide);
					if (n > most) {
						most = n;
						longest = page.getString();
					}
				}
			}
			SeasonConfig.INSTANCE.cropSeasons = false;
			for (int month = 0; month < 12; month++) {
				SeasonClock.current = in(month);
				for (Component page : Almanac.pages(level, p)) most = Math.max(most, lines(page, wide));
			}
			dev.livingseasons.core.Tornado.current = tornado;
			String all = String.join("|", said);
			for (String s : List.of("hot, dry summer", "cool, rainy summer", "harsh winter", "mild winter"))
				for (String way : List.of("The signs point to a ", "It is a ")) check(all.contains(way + s), "the almanac has read: " + way + s, "");
			for (String s : List.of("A blizzard for", "A blizzard is coming", "Snow for", "Hail! Storm", "Thunder and rain", "Light rain", "Pouring rain", "Rain for", "A heat wave, dry", "Cloudy, but dry", "Dry for",
				": snow is coming", ": a storm is coming", "A cold snap", "A warm spell", "It smells of hail", "Watch the horizon", "for the next hour or more")) check(all.contains(s), "the almanac has read: " + s, "");
			check(most <= 14, "every page of the almanac fits in 14 lines", most + ": " + longest);
		} finally {
			dev.livingseasons.core.Tornado.current = tornado;
			SeasonConfig.INSTANCE.cropSeasons = crops;
			for (int i = 0; i < names.size(); i++) engine(names.get(i)).set(null, before.get(i));
			data.setClearWeatherTime(clear);
			data.setRainTime(rainTime);
			data.setThunderTime(thunderTime);
			data.setRaining(rained);
			data.setThundering(thundered);
			SeasonClock.current = clock;
			level.getServer().getPlayerList().remove(p);
		}
		done(h);
	}

	@GameTest
	public void giftsOfTheYear(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
			level.setBlockAndUpdate(at.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState());
			for (int dy = 0; dy < 3; dy++) level.setBlockAndUpdate(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
		}
		check(Gifts.plant(level, at, true) && level.getBlockState(at).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS), "a flower comes up", level.getBlockState(at));
		check(!Gifts.plant(level, at.east(2), true), "but not right beside another", "");
		level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
		check(!Gifts.plant(level, at, true) && !Gifts.plant(level, at, false), "nothing grows on stone", "");
		for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) level.setBlockAndUpdate(at.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
		done(h);
	}

	/** A rod in the open takes the lightning, one under a roof does not, and where it strikes nothing burns. Embers do not catch beside a path. */
	@GameTest(maxTicks = 100)
	public void rodsAndFirebreaks(GameTestHelper h) throws ReflectiveOperationException {
		ServerLevel level = h.getLevel();
		BlockPos at = open(h);
		var near = Rods.class.getDeclaredMethod("near", ServerLevel.class, BlockPos.class);
		near.setAccessible(true);
		var guarded = Wildfire.class.getDeclaredMethod("guarded", ServerLevel.class, BlockPos.class);
		guarded.setAccessible(true);
		check(!Rods.caught(level, at), "no rod, nothing caught", "");
		level.setBlockAndUpdate(at, Blocks.LIGHTNING_ROD.defaultBlockState());
		Object found = near.invoke(null, level, at.offset(20, 0, 5)), far = near.invoke(null, level, at.offset(90, 0, 0));
		check(found.equals(java.util.Optional.of(at.above())), "a rod draws lightning from 20 blocks away", found);
		check(!far.equals(java.util.Optional.of(at.above())), "but not from 90", far);
		check(Rods.caught(level, at.above()), "it takes the bolt down", "");
		level.setBlockAndUpdate(at.above(2), Blocks.STONE.defaultBlockState());
		check(!near.invoke(null, level, at.offset(20, 0, 5)).equals(java.util.Optional.of(at.above())), "a rod under a roof is of no use", "");
		level.setBlockAndUpdate(at.above(2), Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		var was = level.getBlockState(at.below());
		check(!(boolean) guarded.invoke(null, level, at.east()), "open ground lets embers catch", was);
		level.setBlockAndUpdate(at.below(), Blocks.DIRT_PATH.defaultBlockState());
		check((boolean) guarded.invoke(null, level, at.east()), "a path keeps them from catching beside it", "");
		level.setBlockAndUpdate(at.below(), was);
		done(h);
	}

	/** The game's own bolt leaves a flame around a rod, so the README asks for a rod on stone with nothing that burns within three blocks. Then wood further off is safe. */
	@GameTest(maxTicks = 1100)
	public void rodsOnStoneBurnNothing(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos roof = open(h), rod = roof.above();
		// The game lets fire spread only near a player.
		ServerPlayer p = survivor(level);
		p.setGameMode(GameType.CREATIVE);
		p.teleportTo(roof.getX() + 0.5, roof.getY() + 8, roof.getZ() + 0.5);
		List<BlockPos> wood = new ArrayList<>();
		// By now the other test has taken its own rod away.
		h.runAfterDelay(5, () -> {
			for (BlockPos b : BlockPos.betweenClosed(roof.offset(-4, 0, -4), roof.offset(4, 0, 4))) {
				boolean edge = Math.max(Math.abs(b.getX() - roof.getX()), Math.abs(b.getZ() - roof.getZ())) == 4;
				level.setBlockAndUpdate(b, (edge ? Blocks.SPRUCE_PLANKS : Blocks.STONE).defaultBlockState());
				if (edge) wood.add(b.immutable());
			}
			level.setBlockAndUpdate(rod, Blocks.LIGHTNING_ROD.defaultBlockState());
			// One bolt leaves a flame about three times in four, so a dozen make sure.
			for (int i = 0; i < 12; i++) SeasonEngine.strike(level, rod.getX() + 2, rod.getZ() + 2);
		});
		int[] seen = new int[3];
		for (int t = 6; t <= 1000; t++) h.runAfterDelay(t, () -> {
			for (BlockPos b : BlockPos.betweenClosed(rod.offset(-5, -1, -5), rod.offset(5, 5, 5))) {
				if (!level.getBlockState(b).is(net.minecraft.tags.BlockTags.FIRE)) continue;
				if (Math.max(Math.abs(b.getX() - rod.getX()), Math.abs(b.getZ() - rod.getZ())) <= 1) seen[0]++;
				else seen[1]++;
			}
			if (level.getBlockState(rod).getValue(LightningRodBlock.POWERED)) seen[2]++;
		});
		h.runAfterDelay(1001, () -> {
			long left = wood.stream().filter(b -> level.getBlockState(b).is(Blocks.SPRUCE_PLANKS)).count();
			check(seen[0] > 0, "the game's own bolt leaves a flame beside the rod", seen[0]);
			check(seen[1] == 0, "on stone it goes no further", seen[1]);
			check(left == wood.size(), "wood four blocks away does not burn", left + " of " + wood.size());
			check(seen[2] > 0, "the rod gives its signal", seen[2]);
			check(has(p, "lightning_rod"), "and the goal is reached", "");
			for (BlockPos b : BlockPos.betweenClosed(roof.offset(-5, 0, -5), roof.offset(5, 6, 5))) level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
			level.getServer().getPlayerList().remove(p);
			done(h);
		});
	}
}
