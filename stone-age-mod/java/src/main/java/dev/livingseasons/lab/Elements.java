package dev.livingseasons.lab;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** All 118, and who has found which. */
public class Elements {
	public static final List<String> NAMES = List.of("hydrogen", "helium", "lithium", "beryllium", "boron", "carbon", "nitrogen", "oxygen", "fluorine", "neon", "sodium", "magnesium", "aluminum", "silicon", "phosphorus", "sulfur",
		"chlorine", "argon", "potassium", "calcium", "scandium", "titanium", "vanadium", "chromium", "manganese", "iron", "cobalt", "nickel", "copper", "zinc", "gallium", "germanium",
		"arsenic", "selenium", "bromine", "krypton", "rubidium", "strontium", "yttrium", "zirconium", "niobium", "molybdenum", "technetium", "ruthenium", "rhodium", "palladium", "silver", "cadmium",
		"indium", "tin", "antimony", "tellurium", "iodine", "xenon", "cesium", "barium", "lanthanum", "cerium", "praseodymium", "neodymium", "promethium", "samarium", "europium", "gadolinium",
		"terbium", "dysprosium", "holmium", "erbium", "thulium", "ytterbium", "lutetium", "hafnium", "tantalum", "tungsten", "rhenium", "osmium", "iridium", "platinum", "gold", "mercury",
		"thallium", "lead", "bismuth", "polonium", "astatine", "radon", "francium", "radium", "actinium", "thorium", "protactinium", "uranium", "neptunium", "plutonium", "americium", "curium",
		"berkelium", "californium", "einsteinium", "fermium", "mendelevium", "nobelium", "lawrencium", "rutherfordium", "dubnium", "seaborgium", "bohrium", "hassium", "meitnerium", "darmstadtium", "roentgenium", "copernicium",
		"nihonium", "flerovium", "moscovium", "livermorium", "tennessine", "oganesson");
	public static final String[] SYMBOLS = "H He Li Be B C N O F Ne Na Mg Al Si P S Cl Ar K Ca Sc Ti V Cr Mn Fe Co Ni Cu Zn Ga Ge As Se Br Kr Rb Sr Y Zr Nb Mo Tc Ru Rh Pd Ag Cd In Sn Sb Te I Xe Cs Ba La Ce Pr Nd Pm Sm Eu Gd Tb Dy Ho Er Tm Yb Lu Hf Ta W Re Os Ir Pt Au Hg Tl Pb Bi Po At Rn Fr Ra Ac Th Pa U Np Pu Am Cm Bk Cf Es Fm Md No Lr Rf Db Sg Bh Hs Mt Ds Rg Cn Nh Fl Mc Lv Ts Og".split(" ");
	/** What makes them, in the same order: m = a furnace, l = lab, a = air separator, e = electrolyzer, g = gas well, r = reactor, p = accelerator. */
	public static final String KINDS = "egmmllaaeammmllleammmmmmmmmmmmmllllammmmmmrmmmmmmmmllammmmmmrmmmmmmmmmmmmmmmmmmmmmmllllmlmlmrrrrrrrrpppppppppppppppppp";

	/** Atomic numbers. */
	public static final AttachmentType<List<Integer>> FOUND = AttachmentRegistry.create(LivingSeasons.id("elements"),
		b -> b.persistent(Codec.INT.listOf()).copyOnDeath().syncWith(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).cast(), AttachmentSyncPredicate.targetOnly()));
	private static final Map<Item, Integer> NUMBER = new HashMap<>();

	public static void init() {
		for (int i = 0; i < NAMES.size(); i++) NUMBER.put(item(i + 1), i + 1);
	}

	/** What an element is as a thing: a tank, a jar or an ingot. */
	public static Item item(int number) {
		String n = NAMES.get(number - 1);
		return Stream.of(LivingSeasons.id(n + "_tank"), LivingSeasons.id(n), LivingSeasons.id(n + "_ingot"), Identifier.withDefaultNamespace(n + "_ingot"))
			.flatMap(id -> BuiltInRegistries.ITEM.getOptional(id).stream()).findFirst().orElseThrow(() -> new IllegalStateException(n));
	}

	public static List<Integer> found(Player p) {
		return p.getAttachedOrElse(FOUND, List.of());
	}

	/** Column and row on the wall chart. The two long rows stand below the others. */
	public static int[] place(int z) {
		if (z == 1) return new int[]{0, 0};
		if (z == 2) return new int[]{17, 0};
		if (z <= 18) {
			int i = (z - 3) % 8;
			return new int[]{i < 2 ? i : i + 10, z <= 10 ? 1 : 2};
		}
		if (z <= 54) return new int[]{(z - 19) % 18, z <= 36 ? 3 : 4};
		int i = (z - 55) % 32, row = z <= 86 ? 5 : 6;
		return i < 2 ? new int[]{i, row} : i < 17 ? new int[]{i, row + 3} : new int[]{i - 14, row};
	}

	/** Whatever somebody carries counts as found. */
	public static void look(ServerPlayer p) {
		List<Integer> had = found(p), now = null;
		for (ItemStack s : p.getInventory()) {
			Integer z = NUMBER.get(s.getItem());
			if (z == null || had.contains(z) || now != null && now.contains(z)) continue;
			if (now == null) now = new ArrayList<>(had);
			now.add(z);
		}
		if (now == null) return;
		p.setAttached(FOUND, List.copyOf(now));
		int fresh = now.size() - had.size();
		if (fresh > 3) p.sendSystemMessage(Component.translatable("living_seasons.element.found_many", now.size()).withStyle(ChatFormatting.GOLD));
		else for (int i = had.size(); i < now.size(); i++)
			p.sendSystemMessage(Component.translatable("living_seasons.element.found", Component.translatable("living_seasons.element." + NAMES.get(now.get(i) - 1)), i + 1).withStyle(ChatFormatting.GOLD));
		p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 0.7F);
	}
}
