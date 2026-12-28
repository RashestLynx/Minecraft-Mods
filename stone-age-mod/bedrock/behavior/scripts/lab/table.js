/** The machines: how many seconds a job takes, and how much power. */
export const MACHINES = {"ls:chemistry_lab": [5, 0], "ls:air_separator": [5, 1], "ls:electrolyzer": [5, 1], "ls:gas_well": [10, 1], "ls:centrifuge": [15, 1], "ls:nuclear_reactor": [10, 0], "ls:particle_accelerator": [20, 8]};

/** How many jobs one of these gives power for. */
export const CHARGE = {"minecraft:redstone": 4, "minecraft:redstone_block": 36, "ls:battery": 100};

/** Which machine, what comes out (the first is the main thing; a list is one of these, by weight) and what goes in. The first one that fits is made. */
export const RECIPES = [
  ["ls:chemistry_lab", [["ls:fertilizer", 8], ["ls:gas_tank", 1]], [["ls:nitrogen_tank", 1], ["ls:phosphorus", 1], ["ls:potassium_ingot", 1]]],
  ["ls:chemistry_lab", [["ls:medicine", 4], ["ls:gas_tank", 1]], [["ls:oxygen_tank", 1], ["ls:carbon", 1], ["minecraft:sugar", 1]]],
  ["ls:chemistry_lab", [["ls:dry_ice", 4], ["ls:gas_tank", 1]], [["ls:oxygen_tank", 1], ["ls:carbon", 1], ["minecraft:ice", 1]]],
  ["ls:chemistry_lab", [["ls:plastic", 4], ["ls:gas_tank", 1]], [["ls:hydrogen_tank", 1], ["ls:carbon", 2]]],
  ["ls:chemistry_lab", [["ls:glow_stick", 4]], [["ls:plastic", 1], ["ls:phosphorus", 1]]],
  ["ls:chemistry_lab", [["ls:battery", 2]], [["ls:lithium_ingot", 1], ["ls:carbon", 1], ["minecraft:copper_ingot", 1]]],
  ["ls:chemistry_lab", [["ls:bromine", 1], ["ls:gas_tank", 1]], [["ls:chlorine_tank", 1], ["ls:salt", 8], ["minecraft:glass_bottle", 1]]],
  ["ls:chemistry_lab", [["ls:silicon", 2]], [["minecraft:sand", 4], ["minecraft:coal", 1]]],
  ["ls:chemistry_lab", [["ls:salt", 2], ["minecraft:bucket", 1]], [["minecraft:water_bucket", 1]]],
  ["ls:chemistry_lab", [["ls:radon_tank", 1]], [["ls:radium_ingot", 1], ["ls:gas_tank", 1]]],
  ["ls:chemistry_lab", [[[["ls:polonium", 1], ["ls:astatine", 1], ["ls:francium", 1], ["ls:actinium", 1], ["ls:protactinium", 1]], 1]], [["ls:uranium_ingot", 4]]],
  ["ls:chemistry_lab", [[[["ls:polonium", 1], ["ls:astatine", 1], ["ls:francium", 1], ["ls:actinium", 1], ["ls:protactinium", 1]], 1]], [["ls:thorium_ingot", 4]]],
  ["ls:chemistry_lab", [["ls:arsenic", 1]], [["minecraft:raw_copper", 8]]],
  ["ls:chemistry_lab", [["ls:iodine", 1]], [["minecraft:dried_kelp", 8]]],
  ["ls:chemistry_lab", [["ls:boron", 1]], [["minecraft:clay_ball", 8]]],
  ["ls:chemistry_lab", [["ls:phosphorus", 1]], [["minecraft:bone_meal", 4]]],
  ["ls:chemistry_lab", [["ls:germanium", 1]], [["ls:raw_zinc", 4]]],
  ["ls:chemistry_lab", [["ls:selenium", 1]], [["ls:raw_silver", 4]]],
  ["ls:chemistry_lab", [["ls:tellurium", 1]], [["minecraft:raw_gold", 4]]],
  ["ls:chemistry_lab", [["ls:sulfur", 1]], [["minecraft:gunpowder", 2]]],
  ["ls:chemistry_lab", [["ls:carbon", 1]], [["minecraft:coal", 1]]],
  ["ls:chemistry_lab", [["ls:carbon", 1]], [["minecraft:charcoal", 1]]],
  ["ls:air_separator", [[[["ls:nitrogen_tank", 40], ["ls:oxygen_tank", 30], ["ls:argon_tank", 12], ["ls:neon_tank", 8], ["ls:krypton_tank", 6], ["ls:xenon_tank", 4]], 1]], [["ls:gas_tank", 1]]],
  ["ls:electrolyzer", [["ls:hydrogen_tank", 2], ["ls:oxygen_tank", 1], ["minecraft:bucket", 1]], [["minecraft:water_bucket", 1], ["ls:gas_tank", 3]]],
  ["ls:electrolyzer", [["ls:chlorine_tank", 1], ["ls:sodium_ingot", 1]], [["ls:salt", 2], ["ls:gas_tank", 1]]],
  ["ls:electrolyzer", [["ls:fluorine_tank", 1]], [["minecraft:amethyst_shard", 2], ["ls:gas_tank", 1]]],
  ["ls:gas_well", [["ls:helium_tank", 1]], [["ls:gas_tank", 1]]],
  ["ls:centrifuge", [["ls:enriched_uranium", 1]], [["ls:uranium_ingot", 4]]],
  ["ls:nuclear_reactor", [["ls:neptunium", 1], ["ls:gas_tank", 1]], [["ls:uranium_ingot", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:plutonium", 1], ["ls:gas_tank", 1]], [["ls:neptunium", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:americium", 1], ["ls:gas_tank", 1]], [["ls:plutonium", 1], ["ls:oxygen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:curium", 1], ["ls:gas_tank", 1]], [["ls:plutonium", 1], ["ls:helium_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:berkelium", 1], ["ls:gas_tank", 1]], [["ls:americium", 1], ["ls:helium_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:californium", 1], ["ls:gas_tank", 1]], [["ls:curium", 1], ["ls:helium_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:einsteinium", 1], ["ls:gas_tank", 1]], [["ls:californium", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:fermium", 1], ["ls:gas_tank", 1]], [["ls:einsteinium", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:technetium", 1], ["ls:gas_tank", 1]], [["ls:molybdenum_ingot", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:nuclear_reactor", [["ls:promethium", 1], ["ls:gas_tank", 1]], [["ls:neodymium_ingot", 1], ["ls:hydrogen_tank", 1]]],
  ["ls:particle_accelerator", [["ls:mendelevium", 1]], [["ls:einsteinium", 1], ["ls:boron", 1]]],
  ["ls:particle_accelerator", [["ls:nobelium", 1]], [["ls:curium", 1], ["ls:carbon", 1]]],
  ["ls:particle_accelerator", [["ls:lawrencium", 1]], [["ls:californium", 1], ["ls:boron", 1]]],
  ["ls:particle_accelerator", [["ls:rutherfordium", 1]], [["ls:californium", 1], ["ls:carbon", 1]]],
  ["ls:particle_accelerator", [["ls:dubnium", 1]], [["ls:californium", 1], ["ls:phosphorus", 1]]],
  ["ls:particle_accelerator", [["ls:seaborgium", 1]], [["ls:californium", 1], ["ls:sulfur", 1]]],
  ["ls:particle_accelerator", [["ls:bohrium", 1]], [["ls:bismuth_ingot", 1], ["ls:chromium_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:hassium", 1]], [["ls:lead_ingot", 1], ["minecraft:iron_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:meitnerium", 1]], [["ls:bismuth_ingot", 1], ["minecraft:iron_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:darmstadtium", 1]], [["ls:lead_ingot", 1], ["ls:nickel_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:roentgenium", 1]], [["ls:bismuth_ingot", 1], ["ls:nickel_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:copernicium", 1]], [["ls:lead_ingot", 1], ["ls:zinc_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:nihonium", 1]], [["ls:bismuth_ingot", 1], ["ls:zinc_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:flerovium", 1]], [["ls:plutonium", 1], ["ls:calcium_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:moscovium", 1]], [["ls:americium", 1], ["ls:calcium_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:livermorium", 1]], [["ls:curium", 1], ["ls:calcium_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:tennessine", 1]], [["ls:berkelium", 1], ["ls:calcium_ingot", 1]]],
  ["ls:particle_accelerator", [["ls:oganesson", 1]], [["ls:californium", 1], ["ls:calcium_ingot", 1]]],
];

/** Makes whoever carries it ill. */
export const RADIOACTIVE = new Set(["ls:enriched_uranium", "ls:fuel_rod", "ls:radium_ingot", "ls:radon_tank", "ls:polonium", "ls:astatine", "ls:francium", "ls:actinium", "ls:protactinium", "ls:neptunium", "ls:plutonium", "ls:americium", "ls:curium", "ls:berkelium", "ls:californium", "ls:einsteinium", "ls:fermium", "ls:promethium", "ls:technetium", "ls:mendelevium", "ls:nobelium", "ls:lawrencium", "ls:rutherfordium", "ls:dubnium", "ls:seaborgium", "ls:bohrium", "ls:hassium", "ls:meitnerium", "ls:darmstadtium", "ls:roentgenium", "ls:copernicium", "ls:nihonium", "ls:flerovium", "ls:moscovium", "ls:livermorium", "ls:tennessine", "ls:oganesson"]);

/** By atomic number: sign, name, the thing it is, what makes it, and how. */
export const ELEMENTS = [
  ["H", "Hydrogen", "ls:hydrogen_tank", "e", "Electrolyzer: water bucket, 3 gas tank"],
  ["He", "Helium", "ls:helium_tank", "g", "Gas Well: gas tank"],
  ["Li", "Lithium", "ls:lithium_ingot", "m", "Any furnace: raw lithium"],
  ["Be", "Beryllium", "ls:beryllium_ingot", "m", "Arc Furnace: sometimes in raw lithium"],
  ["B", "Boron", "ls:boron", "l", "Chemistry Lab: 8 clay ball"],
  ["C", "Carbon", "ls:carbon", "l", "Chemistry Lab: coal"],
  ["N", "Nitrogen", "ls:nitrogen_tank", "a", "Air Separator: gas tank"],
  ["O", "Oxygen", "ls:oxygen_tank", "a", "Air Separator: gas tank"],
  ["F", "Fluorine", "ls:fluorine_tank", "e", "Electrolyzer: 2 amethyst shard, gas tank"],
  ["Ne", "Neon", "ls:neon_tank", "a", "Air Separator: gas tank"],
  ["Na", "Sodium", "ls:sodium_ingot", "m", "Arc Furnace: sometimes in raw lithium"],
  ["Mg", "Magnesium", "ls:magnesium_ingot", "m", "Any furnace: raw magnesium"],
  ["Al", "Aluminum", "ls:aluminum_ingot", "m", "Any furnace: raw aluminum"],
  ["Si", "Silicon", "ls:silicon", "l", "Chemistry Lab: 4 sand, coal"],
  ["P", "Phosphorus", "ls:phosphorus", "l", "Chemistry Lab: 4 bone meal"],
  ["S", "Sulfur", "ls:sulfur", "l", "Chemistry Lab: 2 gunpowder"],
  ["Cl", "Chlorine", "ls:chlorine_tank", "e", "Electrolyzer: 2 salt, gas tank"],
  ["Ar", "Argon", "ls:argon_tank", "a", "Air Separator: gas tank"],
  ["K", "Potassium", "ls:potassium_ingot", "m", "Arc Furnace: sometimes in raw lithium"],
  ["Ca", "Calcium", "ls:calcium_ingot", "m", "Arc Furnace: sometimes in raw magnesium"],
  ["Sc", "Scandium", "ls:scandium_ingot", "m", "Arc Furnace: sometimes in raw aluminum or titanium"],
  ["Ti", "Titanium", "ls:titanium_ingot", "m", "Any furnace: raw titanium"],
  ["V", "Vanadium", "ls:vanadium_ingot", "m", "Arc Furnace: sometimes in raw chromium or titanium"],
  ["Cr", "Chromium", "ls:chromium_ingot", "m", "Any furnace: raw chromium"],
  ["Mn", "Manganese", "ls:manganese_ingot", "m", "Any furnace: raw manganese"],
  ["Fe", "Iron", "minecraft:iron_ingot", "m", "Furnace: raw iron"],
  ["Co", "Cobalt", "ls:cobalt_ingot", "m", "Arc Furnace: sometimes in raw nickel or manganese"],
  ["Ni", "Nickel", "ls:nickel_ingot", "m", "Any furnace: raw nickel"],
  ["Cu", "Copper", "minecraft:copper_ingot", "m", "Furnace: raw copper"],
  ["Zn", "Zinc", "ls:zinc_ingot", "m", "Any furnace: raw zinc"],
  ["Ga", "Gallium", "ls:gallium_ingot", "m", "Arc Furnace: sometimes in raw aluminum or zinc"],
  ["Ge", "Germanium", "ls:germanium", "l", "Chemistry Lab: 4 raw zinc"],
  ["As", "Arsenic", "ls:arsenic", "l", "Chemistry Lab: 8 raw copper"],
  ["Se", "Selenium", "ls:selenium", "l", "Chemistry Lab: 4 raw silver"],
  ["Br", "Bromine", "ls:bromine", "l", "Chemistry Lab: chlorine tank, 8 salt, glass bottle"],
  ["Kr", "Krypton", "ls:krypton_tank", "a", "Air Separator: gas tank"],
  ["Rb", "Rubidium", "ls:rubidium_ingot", "m", "Arc Furnace: sometimes in raw lithium"],
  ["Sr", "Strontium", "ls:strontium_ingot", "m", "Arc Furnace: sometimes in raw magnesium"],
  ["Y", "Yttrium", "ls:yttrium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Zr", "Zirconium", "ls:zirconium_ingot", "m", "Arc Furnace: sometimes in raw titanium"],
  ["Nb", "Niobium", "ls:niobium_ingot", "m", "Arc Furnace: sometimes in raw tin"],
  ["Mo", "Molybdenum", "ls:molybdenum_ingot", "m", "Arc Furnace: raw molybdenum"],
  ["Tc", "Technetium", "ls:technetium", "r", "Nuclear Reactor: molybdenum, hydrogen tank"],
  ["Ru", "Ruthenium", "ls:ruthenium_ingot", "m", "Arc Furnace: sometimes in raw platinum"],
  ["Rh", "Rhodium", "ls:rhodium_ingot", "m", "Arc Furnace: sometimes in raw platinum"],
  ["Pd", "Palladium", "ls:palladium_ingot", "m", "Arc Furnace: sometimes in raw nickel or platinum"],
  ["Ag", "Silver", "ls:silver_ingot", "m", "Any furnace: raw silver"],
  ["Cd", "Cadmium", "ls:cadmium_ingot", "m", "Arc Furnace: sometimes in raw zinc"],
  ["In", "Indium", "ls:indium_ingot", "m", "Arc Furnace: sometimes in raw tin or zinc"],
  ["Sn", "Tin", "ls:tin_ingot", "m", "Any furnace: raw tin"],
  ["Sb", "Antimony", "ls:antimony_ingot", "m", "Arc Furnace: sometimes in raw silver"],
  ["Te", "Tellurium", "ls:tellurium", "l", "Chemistry Lab: 4 raw gold"],
  ["I", "Iodine", "ls:iodine", "l", "Chemistry Lab: 8 dried kelp"],
  ["Xe", "Xenon", "ls:xenon_tank", "a", "Air Separator: gas tank"],
  ["Cs", "Cesium", "ls:cesium_ingot", "m", "Arc Furnace: sometimes in raw lithium"],
  ["Ba", "Barium", "ls:barium_ingot", "m", "Arc Furnace: sometimes in raw manganese or magnesium"],
  ["La", "Lanthanum", "ls:lanthanum_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Ce", "Cerium", "ls:cerium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Pr", "Praseodymium", "ls:praseodymium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Nd", "Neodymium", "ls:neodymium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Pm", "Promethium", "ls:promethium", "r", "Nuclear Reactor: neodymium, hydrogen tank"],
  ["Sm", "Samarium", "ls:samarium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Eu", "Europium", "ls:europium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Gd", "Gadolinium", "ls:gadolinium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Tb", "Terbium", "ls:terbium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Dy", "Dysprosium", "ls:dysprosium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Ho", "Holmium", "ls:holmium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Er", "Erbium", "ls:erbium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Tm", "Thulium", "ls:thulium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Yb", "Ytterbium", "ls:ytterbium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Lu", "Lutetium", "ls:lutetium_ingot", "m", "Arc Furnace: sometimes in raw rare earth"],
  ["Hf", "Hafnium", "ls:hafnium_ingot", "m", "Arc Furnace: sometimes in raw titanium"],
  ["Ta", "Tantalum", "ls:tantalum_ingot", "m", "Arc Furnace: sometimes in raw tin or tungsten"],
  ["W", "Tungsten", "ls:tungsten_ingot", "m", "Arc Furnace: raw tungsten"],
  ["Re", "Rhenium", "ls:rhenium_ingot", "m", "Arc Furnace: sometimes in raw molybdenum"],
  ["Os", "Osmium", "ls:osmium_ingot", "m", "Arc Furnace: sometimes in raw platinum"],
  ["Ir", "Iridium", "ls:iridium_ingot", "m", "Arc Furnace: sometimes in raw platinum"],
  ["Pt", "Platinum", "ls:platinum_ingot", "m", "Any furnace: raw platinum"],
  ["Au", "Gold", "minecraft:gold_ingot", "m", "Furnace: raw gold"],
  ["Hg", "Mercury", "ls:mercury", "m", "Arc Furnace: sometimes in raw silver"],
  ["Tl", "Thallium", "ls:thallium_ingot", "m", "Arc Furnace: sometimes in raw lead"],
  ["Pb", "Lead", "ls:lead_ingot", "m", "Any furnace: raw lead"],
  ["Bi", "Bismuth", "ls:bismuth_ingot", "m", "Arc Furnace: sometimes in raw lead or tungsten"],
  ["Po", "Polonium", "ls:polonium", "l", "Chemistry Lab: 4 uranium"],
  ["At", "Astatine", "ls:astatine", "l", "Chemistry Lab: 4 uranium"],
  ["Rn", "Radon", "ls:radon_tank", "l", "Chemistry Lab: radium, gas tank"],
  ["Fr", "Francium", "ls:francium", "l", "Chemistry Lab: 4 uranium"],
  ["Ra", "Radium", "ls:radium_ingot", "m", "Arc Furnace: sometimes in raw uranium"],
  ["Ac", "Actinium", "ls:actinium", "l", "Chemistry Lab: 4 uranium"],
  ["Th", "Thorium", "ls:thorium_ingot", "m", "Arc Furnace: sometimes in raw uranium or rare earth"],
  ["Pa", "Protactinium", "ls:protactinium", "l", "Chemistry Lab: 4 uranium"],
  ["U", "Uranium", "ls:uranium_ingot", "m", "Any furnace: raw uranium"],
  ["Np", "Neptunium", "ls:neptunium", "r", "Nuclear Reactor: uranium, hydrogen tank"],
  ["Pu", "Plutonium", "ls:plutonium", "r", "Nuclear Reactor: neptunium, hydrogen tank"],
  ["Am", "Americium", "ls:americium", "r", "Nuclear Reactor: plutonium, oxygen tank"],
  ["Cm", "Curium", "ls:curium", "r", "Nuclear Reactor: plutonium, helium tank"],
  ["Bk", "Berkelium", "ls:berkelium", "r", "Nuclear Reactor: americium, helium tank"],
  ["Cf", "Californium", "ls:californium", "r", "Nuclear Reactor: curium, helium tank"],
  ["Es", "Einsteinium", "ls:einsteinium", "r", "Nuclear Reactor: californium, hydrogen tank"],
  ["Fm", "Fermium", "ls:fermium", "r", "Nuclear Reactor: einsteinium, hydrogen tank"],
  ["Md", "Mendelevium", "ls:mendelevium", "p", "Particle Accelerator: einsteinium, boron"],
  ["No", "Nobelium", "ls:nobelium", "p", "Particle Accelerator: curium, carbon"],
  ["Lr", "Lawrencium", "ls:lawrencium", "p", "Particle Accelerator: californium, boron"],
  ["Rf", "Rutherfordium", "ls:rutherfordium", "p", "Particle Accelerator: californium, carbon"],
  ["Db", "Dubnium", "ls:dubnium", "p", "Particle Accelerator: californium, phosphorus"],
  ["Sg", "Seaborgium", "ls:seaborgium", "p", "Particle Accelerator: californium, sulfur"],
  ["Bh", "Bohrium", "ls:bohrium", "p", "Particle Accelerator: bismuth, chromium"],
  ["Hs", "Hassium", "ls:hassium", "p", "Particle Accelerator: lead, iron ingot"],
  ["Mt", "Meitnerium", "ls:meitnerium", "p", "Particle Accelerator: bismuth, iron ingot"],
  ["Ds", "Darmstadtium", "ls:darmstadtium", "p", "Particle Accelerator: lead, nickel"],
  ["Rg", "Roentgenium", "ls:roentgenium", "p", "Particle Accelerator: bismuth, nickel"],
  ["Cn", "Copernicium", "ls:copernicium", "p", "Particle Accelerator: lead, zinc"],
  ["Nh", "Nihonium", "ls:nihonium", "p", "Particle Accelerator: bismuth, zinc"],
  ["Fl", "Flerovium", "ls:flerovium", "p", "Particle Accelerator: plutonium, calcium"],
  ["Mc", "Moscovium", "ls:moscovium", "p", "Particle Accelerator: americium, calcium"],
  ["Lv", "Livermorium", "ls:livermorium", "p", "Particle Accelerator: curium, calcium"],
  ["Ts", "Tennessine", "ls:tennessine", "p", "Particle Accelerator: berkelium, calcium"],
  ["Og", "Oganesson", "ls:oganesson", "p", "Particle Accelerator: californium, calcium"],
];

/** Who makes them. */
export const MAKERS = [["Furnaces", "textures/items/metals/steel_ingot", "m"], ["Chemistry Lab", "textures/items/lab/carbon", "l"], ["Air Separator", "textures/items/lab/argon_tank", "a"], ["Electrolyzer", "textures/items/lab/hydrogen_tank", "e"], ["Gas Well", "textures/items/lab/helium_tank", "g"], ["Nuclear Reactor", "textures/items/lab/fuel_rod", "r"], ["Particle Accelerator", "textures/items/lab/oganesson", "p"]];

/** The pages of the handbook. */
export const HOW = "Chemistry Handbook\n\nThere are 118 elements. Metals come from ores (see the Metal Handbook). The rest is made in the machines in this book.\n\nHang up a Periodic Table to see what you have found.";
export const CHAPTERS = [
 [
  "How it works",
  "textures/items/lab/battery",
  [
   [
    "Power",
    "textures/items/lab/battery",
    "The Chemistry Lab needs none. The other machines take redstone (4 jobs), redstone blocks (36) or batteries (100), put inside.\n\nWithin 16 blocks of a running Nuclear Reactor they need nothing.\n\nThe Particle Accelerator takes as much as 8 jobs.\n"
   ],
   [
    "Radiation",
    "textures/items/lab/gas_mask",
    "The jars with a yellow lid, enriched uranium, fuel rods and running reactors make you ill. So does the ground where a nuke went off, for about 3 days.\n\nWear a Gas Mask, Hazmat Suit, Pants and Boots. Medicine helps. A Geiger Counter shows how bad it is.\n"
   ],
   [
    "Useful things",
    "textures/items/lab/fertilizer",
    "Fertilizer: grows 9 crops at once.\nMedicine: cures poison and radiation.\nDry Ice: puts out fires, freezes water.\nGlow Stick: a small light.\nBattery: power for machines.\n"
   ],
   [
    "Nukes",
    "textures/items/lab/plutonium",
    "Use one to set its timer: 30, 60 or 120 seconds. Use it again to stop it.\n\nThen run. A Nuke reaches 48 blocks, a Hydrogen Bomb 80.\n\nIn /seasons, Settings, you can keep nukes from breaking land.\n"
   ]
  ]
 ],
 [
  "Machines",
  "textures/items/lab/hydrogen_tank",
  [
   [
    "Chemistry Lab",
    "textures/items/lab/carbon",
    "Needs no power. Splits things into elements and mixes elements into useful things.\n\nnitrogen tank, phosphorus, potassium\n= 8 fertilizer\n\noxygen tank, carbon, sugar\n= 4 medicine\n\noxygen tank, carbon, ice\n= 4 dry ice\n\nhydrogen tank, 2 carbon\n= 4 plastic\n\nplastic, phosphorus\n= 4 glow stick\n\nlithium, carbon, copper ingot\n= 2 battery\n\nchlorine tank, 8 salt, glass bottle\n= bromine\n\n4 sand, coal\n= 2 silicon\n\nwater bucket\n= 2 salt\n\nradium, gas tank\n= radon tank\n\n4 uranium\n= one of: polonium, astatine, francium, actinium, protactinium\n\n4 thorium\n= one of: polonium, astatine, francium, actinium, protactinium\n\n8 raw copper\n= arsenic\n\n8 dried kelp\n= iodine\n\n8 clay ball\n= boron\n\n4 bone meal\n= phosphorus\n\n4 raw zinc\n= germanium\n\n4 raw silver\n= selenium\n\n4 raw gold\n= tellurium\n\n2 gunpowder\n= sulfur\n\ncoal\n= carbon\n\ncharcoal\n= carbon\n"
   ],
   [
    "Air Separator",
    "textures/items/lab/argon_tank",
    "Turns empty Gas Tanks into nitrogen, oxygen, argon, neon, krypton or xenon.\n\ngas tank\n= one of: nitrogen tank, oxygen tank, argon tank, neon tank, krypton tank, xenon tank\n"
   ],
   [
    "Electrolyzer",
    "textures/items/lab/hydrogen_tank",
    "Splits water, salt and amethyst with electricity.\n\nwater bucket, 3 gas tank\n= 2 hydrogen tank, oxygen tank\n\n2 salt, gas tank\n= chlorine tank, sodium\n\n2 amethyst shard, gas tank\n= fluorine tank\n"
   ],
   [
    "Gas Well",
    "textures/items/lab/helium_tank",
    "Fills Gas Tanks with helium. Only works below height 0.\n\ngas tank\n= helium tank\n"
   ],
   [
    "Centrifuge",
    "textures/items/lab/enriched_uranium",
    "Spins uranium until only the strong part is left.\n\n4 uranium\n= enriched uranium\n"
   ],
   [
    "Nuclear Reactor",
    "textures/items/lab/fuel_rod",
    "Burns Fuel Rods, one a day. While it runs, every machine within 16 blocks has free power. Stand back or wear a suit.\n\nuranium, hydrogen tank\n= neptunium\n\nneptunium, hydrogen tank\n= plutonium\n\nplutonium, oxygen tank\n= americium\n\nplutonium, helium tank\n= curium\n\namericium, helium tank\n= berkelium\n\ncurium, helium tank\n= californium\n\ncalifornium, hydrogen tank\n= einsteinium\n\neinsteinium, hydrogen tank\n= fermium\n\nmolybdenum, hydrogen tank\n= technetium\n\nneodymium, hydrogen tank\n= promethium\n"
   ],
   [
    "Particle Accelerator",
    "textures/items/lab/oganesson",
    "Shoots elements at each other until they stick. Takes a lot of power.\n\neinsteinium, boron\n= mendelevium\n\ncurium, carbon\n= nobelium\n\ncalifornium, boron\n= lawrencium\n\ncalifornium, carbon\n= rutherfordium\n\ncalifornium, phosphorus\n= dubnium\n\ncalifornium, sulfur\n= seaborgium\n\nbismuth, chromium\n= bohrium\n\nlead, iron ingot\n= hassium\n\nbismuth, iron ingot\n= meitnerium\n\nlead, nickel\n= darmstadtium\n\nbismuth, nickel\n= roentgenium\n\nlead, zinc\n= copernicium\n\nbismuth, zinc\n= nihonium\n\nplutonium, calcium\n= flerovium\n\namericium, calcium\n= moscovium\n\ncurium, calcium\n= livermorium\n\nberkelium, calcium\n= tennessine\n\ncalifornium, calcium\n= oganesson\n"
   ]
  ]
 ],
 [
  "Things to craft",
  "textures/items/lab/gas_tank",
  [
   [
    "Gas Tank",
    "textures/items/lab/gas_tank",
    "At a crafting table:\n\n- C -\nS - S\nS S S\n\nC = copper ingot\nS = steel\n\nMakes 4.\n"
   ],
   [
    "Chemistry Lab",
    "textures/items/lab/carbon",
    "At a crafting table:\n\nB C B\nI I I\nP - P\n\nB = glass bottle\nC = cauldron\nI = iron ingot\nP = planks\n\nMakes 1.\n"
   ],
   [
    "Air Separator",
    "textures/items/lab/argon_tank",
    "At a crafting table:\n\nT T T\nS P S\nS R S\n\nP = piston\nR = redstone\nS = steel\nT = gas tank\n\nMakes 1.\n"
   ],
   [
    "Electrolyzer",
    "textures/items/lab/hydrogen_tank",
    "At a crafting table:\n\nC R C\nG - G\nS S S\n\nC = copper ingot\nG = glass\nR = redstone\nS = steel\n\nMakes 1.\n"
   ],
   [
    "Gas Well",
    "textures/items/lab/helium_tank",
    "At a crafting table:\n\nS I S\nS D S\nS T S\n\nD = diamond\nI = iron block\nS = steel\nT = gas tank\n\nMakes 1.\n"
   ],
   [
    "Centrifuge",
    "textures/items/lab/enriched_uranium",
    "At a crafting table:\n\n- C -\nS R S\nS M S\n\nC = copper ingot\nM = neodymium magnet\nR = redstone block\nS = steel\n\nMakes 1.\n"
   ],
   [
    "Nuclear Reactor",
    "textures/items/lab/fuel_rod",
    "At a crafting table:\n\nL Z L\nB G B\nL C L\n\nB = boron\nC = cauldron\nG = glass\nL = lead block\nZ = zirconium\n\nMakes 1.\n"
   ],
   [
    "Particle Accelerator",
    "textures/items/lab/oganesson",
    "At a crafting table:\n\nM S M\nN R N\nM S M\n\nM = neodymium magnet\nN = niobium\nR = redstone block\nS = stainless steel\n\nMakes 1.\n"
   ],
   [
    "Fuel Rod",
    "textures/items/lab/fuel_rod",
    "At a crafting table:\n\nZ\nE\nZ\n\nE = enriched uranium\nZ = zirconium\n\nMakes 1.\n"
   ],
   [
    "Nuke",
    "textures/blocks/lab/c_rad",
    "At a crafting table:\n\nS R S\nE P E\nS T S\n\nE = enriched uranium\nP = plutonium\nR = redstone\nS = steel block\nT = tnt\n\nMakes 1.\n"
   ],
   [
    "Hydrogen Bomb",
    "textures/blocks/lab/c_haz",
    "At a crafting table:\n\nH H H\nH N H\nH H H\n\nH = hydrogen tank\nN = nuke\n\nMakes 1.\n"
   ],
   [
    "Periodic Table",
    "textures/blocks/lab/c_chart",
    "At a crafting table:\n\nP P P\nP C P\nP P P\n\nC = carbon\nP = paper\n\nMakes 1.\n"
   ],
   [
    "Geiger Counter",
    "textures/items/lab/geiger_counter",
    "At a crafting table:\n\nS G S\nS A S\nS R S\n\nA = argon tank\nG = glass pane\nR = redstone\nS = steel\n\nMakes 1.\n"
   ],
   [
    "Gas Mask",
    "textures/items/lab/gas_mask",
    "At a crafting table:\n\nP G P\nP C P\n\nC = carbon\nG = glass pane\nP = plastic\n\nMakes 1.\n"
   ],
   [
    "Hazmat Suit",
    "textures/items/lab/hazmat_suit",
    "At a crafting table:\n\nP - P\nP L P\nP P P\n\nL = lead\nP = plastic\n\nMakes 1.\n"
   ],
   [
    "Hazmat Pants",
    "textures/items/lab/hazmat_pants",
    "At a crafting table:\n\nP P P\nP - P\nP - P\n\nP = plastic\n\nMakes 1.\n"
   ],
   [
    "Hazmat Boots",
    "textures/items/lab/hazmat_boots",
    "At a crafting table:\n\nP - P\nP - P\n\nP = plastic\n\nMakes 1.\n"
   ]
  ]
 ]
];
