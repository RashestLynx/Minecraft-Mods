/** The mixes of the arc furnace: what comes out, how many, what goes in, whether it takes the hot fire. The bigger ones come first. */
export const ALLOYS = [
  ["ls:titanium_alloy_ingot", 5, [["ls:titanium_ingot", 3], ["ls:aluminum_ingot", 1], ["ls:vanadium_ingot", 1]], false],
  ["ls:chromoly_steel_ingot", 5, [["ls:steel_ingot", 3], ["ls:chromium_ingot", 1], ["ls:molybdenum_ingot", 1]], true],
  ["ls:stainless_steel_ingot", 4, [["ls:steel_ingot", 2], ["ls:chromium_ingot", 1], ["ls:nickel_ingot", 1]], false],
  ["ls:inconel_ingot", 4, [["ls:nickel_ingot", 2], ["ls:chromium_ingot", 1], ["ls:molybdenum_ingot", 1]], true],
  ["ls:alnico_ingot", 3, [["ls:aluminum_ingot", 1], ["ls:nickel_ingot", 1], ["ls:cobalt_ingot", 1]], false],
  ["ls:duralumin_ingot", 4, [["ls:aluminum_ingot", 3], ["minecraft:copper_ingot", 1]], false],
  ["ls:nichrome_ingot", 4, [["ls:nickel_ingot", 3], ["ls:chromium_ingot", 1]], false],
  ["ls:bronze_ingot", 4, [["minecraft:copper_ingot", 3], ["ls:tin_ingot", 1]], false],
  ["ls:cupronickel_ingot", 4, [["minecraft:copper_ingot", 3], ["ls:nickel_ingot", 1]], false],
  ["ls:sterling_silver_ingot", 4, [["ls:silver_ingot", 3], ["minecraft:copper_ingot", 1]], false],
  ["ls:rose_gold_ingot", 4, [["minecraft:gold_ingot", 3], ["minecraft:copper_ingot", 1]], false],
  ["ls:pewter_ingot", 4, [["ls:tin_ingot", 3], ["ls:antimony_ingot", 1]], false],
  ["ls:hard_lead_ingot", 4, [["ls:lead_ingot", 3], ["ls:antimony_ingot", 1]], false],
  ["ls:tungsten_steel_ingot", 3, [["ls:steel_ingot", 2], ["ls:tungsten_ingot", 1]], true],
  ["ls:neodymium_magnet", 3, [["minecraft:iron_ingot", 2], ["ls:neodymium_ingot", 1]], false],
  ["ls:invar_ingot", 3, [["minecraft:iron_ingot", 2], ["ls:nickel_ingot", 1]], false],
  ["ls:brass_ingot", 3, [["minecraft:copper_ingot", 2], ["ls:zinc_ingot", 1]], false],
  ["ls:steel_ingot", 2, [["minecraft:iron_ingot", 2], ["minecraft:coal", 1]], false],
  ["ls:electrum_ingot", 2, [["minecraft:gold_ingot", 1], ["ls:silver_ingot", 1]], false],
  ["ls:solder_ingot", 2, [["ls:tin_ingot", 1], ["ls:lead_ingot", 1]], false],
  ["ls:tungsten_carbide_ingot", 1, [["ls:tungsten_ingot", 1], ["minecraft:coal", 1]], true],
];

/** What melts out of raw ore, whether that takes the hot fire, and what else may be in it, with how often. */
export const ORES = {
  "ls:raw_aluminum": ["ls:aluminum_ingot", false, [["ls:gallium_ingot", 3], ["ls:scandium_ingot", 1]]],
  "ls:raw_tin": ["ls:tin_ingot", false, [["ls:indium_ingot", 3], ["ls:niobium_ingot", 2], ["ls:tantalum_ingot", 2]]],
  "ls:raw_zinc": ["ls:zinc_ingot", false, [["ls:cadmium_ingot", 4], ["ls:gallium_ingot", 2], ["ls:indium_ingot", 2]]],
  "ls:raw_lead": ["ls:lead_ingot", false, [["ls:silver_ingot", 3], ["ls:bismuth_ingot", 3], ["ls:thallium_ingot", 1]]],
  "ls:raw_silver": ["ls:silver_ingot", false, [["ls:mercury", 4], ["ls:antimony_ingot", 2]]],
  "ls:raw_nickel": ["ls:nickel_ingot", false, [["ls:cobalt_ingot", 4], ["ls:palladium_ingot", 1]]],
  "ls:raw_manganese": ["ls:manganese_ingot", false, [["ls:barium_ingot", 3], ["ls:cobalt_ingot", 2]]],
  "ls:raw_magnesium": ["ls:magnesium_ingot", false, [["ls:calcium_ingot", 5], ["ls:strontium_ingot", 2], ["ls:barium_ingot", 2]]],
  "ls:raw_lithium": ["ls:lithium_ingot", false, [["ls:sodium_ingot", 5], ["ls:potassium_ingot", 5], ["ls:beryllium_ingot", 2], ["ls:rubidium_ingot", 1], ["ls:cesium_ingot", 1]]],
  "ls:raw_chromium": ["ls:chromium_ingot", false, [["ls:vanadium_ingot", 3]]],
  "ls:raw_titanium": ["ls:titanium_ingot", false, [["ls:vanadium_ingot", 3], ["ls:zirconium_ingot", 4], ["ls:hafnium_ingot", 1], ["ls:scandium_ingot", 1]]],
  "ls:raw_molybdenum": ["ls:molybdenum_ingot", true, [["ls:rhenium_ingot", 2]]],
  "ls:raw_tungsten": ["ls:tungsten_ingot", true, [["ls:bismuth_ingot", 2], ["ls:tantalum_ingot", 2]]],
  "ls:raw_platinum": ["ls:platinum_ingot", false, [["ls:palladium_ingot", 4], ["ls:rhodium_ingot", 2], ["ls:ruthenium_ingot", 2], ["ls:iridium_ingot", 2], ["ls:osmium_ingot", 2]]],
  "ls:raw_uranium": ["ls:uranium_ingot", false, [["ls:thorium_ingot", 4], ["ls:radium_ingot", 1]]],
};

/** Rare earth is one of these every time. */
export const RARE = ["ls:lanthanum_ingot", "ls:cerium_ingot", "ls:praseodymium_ingot", "ls:neodymium_ingot", "ls:samarium_ingot", "ls:europium_ingot", "ls:gadolinium_ingot", "ls:terbium_ingot", "ls:dysprosium_ingot", "ls:holmium_ingot", "ls:erbium_ingot", "ls:thulium_ingot", "ls:ytterbium_ingot", "ls:lutetium_ingot", "ls:yttrium_ingot", "ls:thorium_ingot"];

/** Which ores need an iron pickaxe. For the others stone will do. */
export const HARD = new Set(["lead", "silver", "chromium", "titanium", "molybdenum", "tungsten", "platinum", "uranium", "rare_earth"]);

/** The pages of the handbook. */
export const HOW = "Put ore or metals into an Arc Furnace with fuel, then close it. Coal, charcoal and coal blocks do for most things. Tungsten, molybdenum and anything marked HOT need blaze rods or lava buckets.";
export const SIDE = "One raw lump in three has a second metal in it, but only in an Arc Furnace. That is the way to the rarest ones.";
export const ORE_PAGES = [
 [
  "Aluminum",
  "textures/items/metals/raw_aluminum",
  "Between height -16 and 120. Stone pickaxe or better.\n\nMay also hold gallium, scandium."
 ],
 [
  "Tin",
  "textures/items/metals/raw_tin",
  "Between height -24 and 90. Stone pickaxe or better.\n\nMay also hold indium, niobium, tantalum."
 ],
 [
  "Zinc",
  "textures/items/metals/raw_zinc",
  "Between height -16 and 100. Stone pickaxe or better.\n\nMay also hold cadmium, gallium, indium."
 ],
 [
  "Lead",
  "textures/items/metals/raw_lead",
  "Between height -64 and 40. Iron pickaxe or better.\n\nMay also hold silver, bismuth, thallium."
 ],
 [
  "Silver",
  "textures/items/metals/raw_silver",
  "Between height -64 and 32. Iron pickaxe or better.\n\nMay also hold mercury, antimony."
 ],
 [
  "Nickel",
  "textures/items/metals/raw_nickel",
  "Between height -64 and 50. Stone pickaxe or better.\n\nMay also hold cobalt, palladium."
 ],
 [
  "Manganese",
  "textures/items/metals/raw_manganese",
  "Between height -40 and 60. Stone pickaxe or better.\n\nMay also hold barium, cobalt."
 ],
 [
  "Magnesium",
  "textures/items/metals/raw_magnesium",
  "Between height -32 and 100. Stone pickaxe or better.\n\nMay also hold calcium, strontium, barium."
 ],
 [
  "Lithium",
  "textures/items/metals/raw_lithium",
  "Between height -32 and 60. Stone pickaxe or better.\n\nMay also hold sodium, potassium, beryllium, rubidium, cesium."
 ],
 [
  "Chromium",
  "textures/items/metals/raw_chromium",
  "Between height -64 and 30. Iron pickaxe or better.\n\nMay also hold vanadium."
 ],
 [
  "Titanium",
  "textures/items/metals/raw_titanium",
  "Between height -64 and 40. Iron pickaxe or better.\n\nMay also hold vanadium, zirconium, hafnium, scandium."
 ],
 [
  "Molybdenum",
  "textures/items/metals/raw_molybdenum",
  "Between height -64 and 10. Iron pickaxe or better. HOT.\n\nMay also hold rhenium."
 ],
 [
  "Tungsten",
  "textures/items/metals/raw_tungsten",
  "Between height -64 and 8. Iron pickaxe or better. HOT.\n\nMay also hold bismuth, tantalum."
 ],
 [
  "Platinum",
  "textures/items/metals/raw_platinum",
  "Between height -64 and 0. Iron pickaxe or better.\n\nMay also hold palladium, rhodium, ruthenium, iridium, osmium."
 ],
 [
  "Uranium",
  "textures/items/metals/raw_uranium",
  "Between height -64 and 0. Iron pickaxe or better.\n\nMay also hold thorium, radium."
 ],
 [
  "Rare Earth",
  "textures/items/metals/raw_rare_earth",
  "Between height -64 and 20. Iron pickaxe or better.\n\nGives one of: lanthanum, cerium, praseodymium, neodymium, samarium, europium, gadolinium, terbium, dysprosium, holmium, erbium, thulium, ytterbium, lutetium, yttrium, thorium."
 ]
];
export const MIX_PAGES = [
 [
  "Alnico",
  "textures/items/metals/alnico_ingot",
  "1 aluminum, 1 nickel, 1 cobalt",
  3
 ],
 [
  "Brass",
  "textures/items/metals/brass_ingot",
  "2 copper, 1 zinc",
  3
 ],
 [
  "Bronze",
  "textures/items/metals/bronze_ingot",
  "3 copper, 1 tin",
  4
 ],
 [
  "Chromoly Steel",
  "textures/items/metals/chromoly_steel_ingot",
  "3 steel, 1 chromium, 1 molybdenum (HOT)",
  5
 ],
 [
  "Cupronickel",
  "textures/items/metals/cupronickel_ingot",
  "3 copper, 1 nickel",
  4
 ],
 [
  "Duralumin",
  "textures/items/metals/duralumin_ingot",
  "3 aluminum, 1 copper",
  4
 ],
 [
  "Electrum",
  "textures/items/metals/electrum_ingot",
  "1 gold, 1 silver",
  2
 ],
 [
  "Hard Lead",
  "textures/items/metals/hard_lead_ingot",
  "3 lead, 1 antimony",
  4
 ],
 [
  "Inconel",
  "textures/items/metals/inconel_ingot",
  "2 nickel, 1 chromium, 1 molybdenum (HOT)",
  4
 ],
 [
  "Invar",
  "textures/items/metals/invar_ingot",
  "2 iron, 1 nickel",
  3
 ],
 [
  "Neodymium Magnet",
  "textures/items/metals/neodymium_magnet",
  "2 iron, 1 neodymium",
  3
 ],
 [
  "Nichrome",
  "textures/items/metals/nichrome_ingot",
  "3 nickel, 1 chromium",
  4
 ],
 [
  "Pewter",
  "textures/items/metals/pewter_ingot",
  "3 tin, 1 antimony",
  4
 ],
 [
  "Rose Gold",
  "textures/items/metals/rose_gold_ingot",
  "3 gold, 1 copper",
  4
 ],
 [
  "Solder",
  "textures/items/metals/solder_ingot",
  "1 tin, 1 lead",
  2
 ],
 [
  "Stainless Steel",
  "textures/items/metals/stainless_steel_ingot",
  "2 steel, 1 chromium, 1 nickel",
  4
 ],
 [
  "Steel",
  "textures/items/metals/steel_ingot",
  "2 iron, 1 coal",
  2
 ],
 [
  "Sterling Silver",
  "textures/items/metals/sterling_silver_ingot",
  "3 silver, 1 copper",
  4
 ],
 [
  "Titanium Alloy",
  "textures/items/metals/titanium_alloy_ingot",
  "3 titanium, 1 aluminum, 1 vanadium",
  5
 ],
 [
  "Tungsten Carbide",
  "textures/items/metals/tungsten_carbide_ingot",
  "1 tungsten, 1 coal (HOT)",
  1
 ],
 [
  "Tungsten Steel",
  "textures/items/metals/tungsten_steel_ingot",
  "2 steel, 1 tungsten (HOT)",
  3
 ]
];
export const PART_PAGES = [
 [
  "Gun Barrel",
  "textures/items/metals/gun_barrel",
  "S S S\n\nS = steel",
  1
 ],
 [
  "Long Barrel",
  "textures/items/metals/long_barrel",
  "M M M\nS - S\n\nM = chromoly steel, S = steel",
  1
 ],
 [
  "Heavy Barrel",
  "textures/items/metals/heavy_barrel",
  "W W W\nW W W\n\nW = tungsten steel",
  1
 ],
 [
  "Receiver",
  "textures/items/metals/receiver",
  "S S S\nS I -\nS - -\n\nI = iron nugget, S = steel",
  1
 ],
 [
  "Light Receiver",
  "textures/items/metals/light_receiver",
  "D D D\nD I -\nT - -\n\nD = duralumin, I = iron nugget, T = titanium alloy",
  1
 ],
 [
  "Bolt",
  "textures/items/metals/bolt",
  "C C S\n\nC = stainless steel, S = steel",
  1
 ],
 [
  "Trigger Group",
  "textures/items/metals/trigger_group",
  "S I S\n- S -\n\nI = iron nugget, S = steel",
  1
 ],
 [
  "Spring",
  "textures/items/metals/spring",
  "- I -\nI - I\n- I -\n\nI = iron nugget",
  2
 ],
 [
  "Grip",
  "textures/items/metals/grip",
  "P E\nP -\n\nE = leather, P = planks",
  1
 ],
 [
  "Stock",
  "textures/items/metals/stock",
  "P P P\n- - P\n\nP = planks",
  1
 ],
 [
  "Magazine",
  "textures/items/metals/magazine",
  "D D\nI D\nD D\n\nD = duralumin, I = iron nugget",
  1
 ],
 [
  "Scope",
  "textures/items/metals/scope",
  "C C C\nG - G\nC C C\n\nC = stainless steel, G = glass pane",
  1
 ],
 [
  "Casing",
  "textures/items/metals/casing",
  "B - B\nB B B\n\nB = brass",
  16
 ],
 [
  "Bullet Tip",
  "textures/items/metals/bullet_tip",
  "- L -\nL - L\n\nL = hard lead",
  16
 ]
];
export const SPEAR_PAGES = [
 ["Lead", "textures/items/metals/lead_spear", "Lead ingot on two sticks, like any spear.\n\nDamage: 2\nStabs before it breaks: 140\nSeconds between stabs: 1.2\nCharging: 100% of your speed"],
 ["Aluminum", "textures/items/metals/aluminum_spear", "Aluminum ingot on two sticks, like any spear.\n\nDamage: 2\nStabs before it breaks: 220\nSeconds between stabs: 0.75\nCharging: 75% of your speed"],
 ["Bronze", "textures/items/metals/bronze_spear", "Bronze ingot on two sticks, like any spear.\n\nDamage: 3\nStabs before it breaks: 320\nSeconds between stabs: 0.9\nCharging: 90% of your speed"],
 ["Silver", "textures/items/metals/silver_spear", "Silver ingot on two sticks, like any spear.\n\nDamage: 3\nStabs before it breaks: 180\nSeconds between stabs: 0.85\nCharging: 85% of your speed"],
 ["Platinum", "textures/items/metals/platinum_spear", "Platinum ingot on two sticks, like any spear.\n\nDamage: 3\nStabs before it breaks: 450\nSeconds between stabs: 0.95\nCharging: 100% of your speed"],
 ["Steel", "textures/items/metals/steel_spear", "Steel ingot on two sticks, like any spear.\n\nDamage: 4\nStabs before it breaks: 800\nSeconds between stabs: 1.0\nCharging: 100% of your speed"],
 ["Stainless Steel", "textures/items/metals/stainless_steel_spear", "Stainless Steel ingot on two sticks, like any spear.\n\nDamage: 4\nStabs before it breaks: 1100\nSeconds between stabs: 1.0\nCharging: 100% of your speed"],
 ["Titanium", "textures/items/metals/titanium_spear", "Titanium ingot on two sticks, like any spear.\n\nDamage: 4\nStabs before it breaks: 1300\nSeconds between stabs: 0.85\nCharging: 95% of your speed"],
 ["Titanium Alloy", "textures/items/metals/titanium_alloy_spear", "Titanium Alloy ingot on two sticks, like any spear.\n\nDamage: 5\nStabs before it breaks: 1700\nSeconds between stabs: 0.9\nCharging: 105% of your speed"],
 ["Uranium", "textures/items/metals/uranium_spear", "Uranium ingot on two sticks, like any spear.\n\nDamage: 5\nStabs before it breaks: 600\nSeconds between stabs: 1.2\nCharging: 120% of your speed"],
 ["Tungsten", "textures/items/metals/tungsten_spear", "Tungsten ingot on two sticks, like any spear.\n\nDamage: 5\nStabs before it breaks: 1900\nSeconds between stabs: 1.25\nCharging: 125% of your speed"],
 ["Tungsten Carbide", "textures/items/metals/tungsten_carbide_spear", "Tungsten Carbide ingot on two sticks, like any spear.\n\nDamage: 6\nStabs before it breaks: 2500\nSeconds between stabs: 1.2\nCharging: 130% of your speed"]
];
