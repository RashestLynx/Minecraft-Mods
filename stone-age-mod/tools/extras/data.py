"""Names, recipes and shapes of the hand weapons, bombs and bags, for both games."""

NAMES = dict(combat_knife='Combat Knife', machete='Machete', katana='Katana', battle_axe='Battle Axe', war_hammer='War Hammer', spiked_bat='Spiked Bat', throwing_knife='Throwing Knife', compound_bow='Compound Bow',
    rocket_launcher='Rocket Launcher', grenade_launcher='Grenade Launcher', flamethrower='Flamethrower', chainsaw='Chainsaw', launcher_rocket='Launcher Rocket',
    dynamite='Dynamite', hand_grenade='Hand Grenade', smoke_grenade='Smoke Grenade', flashbang='Flashbang', fire_bottle='Fire Bottle', sticky_bomb='Sticky Bomb', detonator='Detonator', nuclear_missile='Nuclear Missile',
    book_bag='Book Bag', big_book_bag='Big Book Bag', hiking_backpack='Hiking Backpack', army_backpack='Army Backpack')
BLOCK_NAMES = dict(land_mine='Land Mine', remote_bomb='Remote Bomb', mini_nuke='Mini Nuke', neutron_bomb='Neutron Bomb', giant_nuke='Giant Nuke')

# What it does, shown when you point at it.
TIPS = dict(combat_knife='Stabs fast', machete='Cuts leaves, vines and webs at once', katana='Reaches further than a sword', battle_axe='Slow, and breaks shields', war_hammer='Knocks back everything around', spiked_bat='Knocks hard',
    throwing_knife='Throw it, then pick it up again', compound_bow='Shoots further and straighter than a bow', rocket_launcher='Needs a Launcher Rocket', grenade_launcher='Shoots Hand Grenades', flamethrower='Hold to spray fire. Burns Blaze Powder',
    chainsaw='Fells a whole tree. Sneak to cut one log', launcher_rocket='For the Rocket Launcher', dynamite='Goes off where it lands', hand_grenade='Goes off after 4 seconds', smoke_grenade='Mobs lose sight of you in the smoke', flashbang='Blinds and slows whoever sees it',
    fire_bottle='Burns where it breaks', sticky_bomb='Sticks to what it hits, goes off after 4 seconds', detonator='Sets off your Remote Bombs', nuclear_missile='Look at a place at least 64 blocks away and use it',
    book_bag='9 slots', big_book_bag='18 slots', hiking_backpack='27 slots', army_backpack='54 slots', land_mine='Goes off when stepped on. Sneak past it', remote_bomb='Place it, then use the Detonator', mini_nuke='Half as wide as a Nuke',
    neutron_bomb='Radiation, but breaks no blocks', giant_nuke='Twice as wide as a Hydrogen Bomb')

S, W, A, T, M, D = ('living_seasons:%s_ingot' % n for n in ('steel', 'tungsten_steel', 'aluminum', 'titanium', 'chromoly_steel', 'duralumin'))
ls = lambda n: 'living_seasons:' + n
mc = lambda n: 'minecraft:' + n
P, G, L, STR = '#minecraft:planks', mc('gunpowder'), mc('leather'), mc('string')
# (pattern, key, how many, where)
SHAPED = dict(
    combat_knife=(['S', 'S', 'L'], dict(S=S, L=L), 1, 'table'),
    machete=([' SS', ' S ', 'P  '], dict(S=S, P=P), 1, 'table'),
    katana=(['  M', ' M ', 'L  '], dict(M=M, L=L), 1, 'table'),
    battle_axe=(['SPS', 'SPS', ' P '], dict(S=S, P=P), 1, 'table'),
    war_hammer=(['WWW', 'WPW', ' P '], dict(W=W, P=P), 1, 'table'),
    spiked_bat=(['NPN', 'NPN', ' P '], dict(N=mc('iron_nugget'), P=P), 1, 'table'),
    throwing_knife=([' S', 'S '], dict(S=S), 4, 'table'),
    compound_bow=([' DT', 'D T', ' DT'], dict(D=D, T=STR), 1, 'table'),
    chainsaw=(['SP ', 'CSS'], dict(S=S, P=mc('piston'), C=mc('coal')), 1, 'table'),
    rocket_launcher=(['hhr', ' tg'], dict(h=ls('heavy_barrel'), r=ls('receiver'), t=ls('trigger_group'), g=ls('grip')), 1, 'gunsmith'),
    grenade_launcher=(['lrk', ' t '], dict(l=ls('long_barrel'), r=ls('receiver'), k=ls('stock'), t=ls('trigger_group')), 1, 'gunsmith'),
    flamethrower=([' tS', 'FSB', ' g '], dict(t=ls('trigger_group'), S=S, F=ls('gas_tank'), B=mc('blaze_rod'), g=ls('grip')), 1, 'gunsmith'),
    launcher_rocket=([' S ', 'SGS', ' G '], dict(S=S, G=G), 4, 'gunsmith'),
    hand_grenade=([' S ', 'SGS', ' S '], dict(S=S, G=G), 2, 'table'),
    smoke_grenade=([' S ', 'CDC', ' S '], dict(S=S, C=mc('coal'), D=mc('gray_dye')), 2, 'table'),
    flashbang=([' A ', 'AMA', ' A '], dict(A=A, M=ls('magnesium_ingot')), 2, 'table'),
    land_mine=([' P ', 'SGS'], dict(P=mc('stone_pressure_plate'), S=S, G=G), 2, 'table'),
    remote_bomb=(['GRG', 'GCG'], dict(G=G, R=mc('redstone'), C=mc('copper_ingot')), 1, 'table'),
    detonator=(['R', 'C'], dict(R=mc('redstone'), C=mc('copper_ingot')), 1, 'table'),
    mini_nuke=(['SDS', 'DUD', 'SDS'], dict(S=S, D=ls('dynamite'), U=ls('uranium_ingot')), 1, 'table'),
    neutron_bomb=([' B ', 'BNB', ' B '], dict(B=ls('beryllium_ingot'), N=ls('nuke')), 1, 'table'),
    nuclear_missile=([' T ', 'TNT', 'BTB'], dict(T=T, N=ls('nuke'), B=mc('blaze_rod')), 1, 'table'),
    giant_nuke=(['WHW', 'H H', 'WHW'], dict(W=ls('tungsten_steel_block'), H=ls('hydrogen_bomb')), 1, 'table'),
    book_bag=(['LTL', 'L L', 'LLL'], dict(L=L, T=STR), 1, 'table'),
    big_book_bag=(['LWL', 'LBL', 'LLL'], dict(L=L, W='#minecraft:wool', B=ls('book_bag')), 1, 'bag'),
    hiking_backpack=([' A ', 'ABA', ' A '], dict(A=A, B=ls('big_book_bag')), 1, 'bag'),
    army_backpack=([' T ', 'TBT', ' T '], dict(T=T, B=ls('hiking_backpack')), 1, 'bag'))
SHAPELESS = dict(
    dynamite=([G, G, mc('paper'), STR], 2),
    fire_bottle=([mc('glass_bottle'), mc('blaze_powder')], 1),
    sticky_bomb=([ls('hand_grenade'), mc('slime_ball')], 1))

# Boxes of the blocks, in sixteenths, the front to the north: from, to, texture
B = lambda x, y, z, X, Y, Z, t: ((x, y, z), (X, Y, Z), t)
SHAPES = dict(
    land_mine=[B(2, 0, 2, 14, 1.6, 14, 'c_green'), B(1, 0, 4, 15, 1.4, 12, 'c_green'), B(4, 0, 1, 12, 1.4, 15, 'c_green'), B(4, 1.6, 4, 12, 2.4, 12, 'c_dark'), B(5.5, 2.4, 5.5, 10.5, 2.8, 10.5, 'c_steel'), B(7.2, 2.8, 7.2, 8.8, 3.2, 8.8, 'c_red')],
    remote_bomb=[B(2, 0, 4, 6, 5, 12, 'x_putty'), B(6, 0, 4, 10, 5, 12, 'x_putty'), B(10, 0, 4, 14, 5, 12, 'x_putty'), B(1.8, 1.6, 3.8, 14.2, 3.2, 12.2, 'c_dark'), B(5, 5, 5.5, 11, 7, 10.5, 'c_steel'), B(6, 7, 6.2, 8.5, 7.3, 7.7, 'c_dark'),
        B(9, 7, 8, 10.2, 7.7, 9.2, 'c_red'), B(3, 5, 7, 5, 5.5, 7.6, 'c_red'), B(3, 5, 8.6, 5, 5.5, 9.2, 'c_blue'), B(11, 5, 7.5, 13, 5.5, 8.1, 'c_yellow'), B(10.2, 7, 5.8, 10.6, 11, 6.2, 'c_steel')],
    mini_nuke=[B(5, 0, 4, 11, 2, 6, 'c_dark'), B(5, 0, 9, 11, 2, 11, 'c_dark'), B(5, 2, 3, 11, 8, 12, 'c_green'), B(6, 3, 1, 10, 7, 3, 'c_green'), B(7, 4, 0, 9, 6, 1, 'c_red'), B(4.8, 1.8, 6, 11.2, 8.2, 7.2, 'c_yellow'), B(6.5, 3.5, 12, 9.5, 6.5, 15, 'c_steel'),
        B(7.6, 1, 13, 8.4, 9, 16, 'c_dark'), B(4, 4.6, 13, 12, 5.4, 16, 'c_dark'), B(6.5, 8, 8.3, 9.5, 8.2, 11.3, 'c_rad')],
    neutron_bomb=[B(3, 0, 2, 13, 2, 5, 'c_dark'), B(3, 0, 11, 13, 2, 14, 'c_dark'), B(3.5, 2, 0, 12.5, 11, 15, 'c_blue'), B(4.5, 3, -3, 11.5, 10, 0, 'c_white'), B(6, 4.5, -4.5, 10, 8.5, -3, 'c_steel'), B(3.3, 1.8, 2, 12.7, 11.2, 3.2, 'c_white'), B(3.3, 1.8, 11.5, 12.7, 11.2, 12.7, 'c_white'),
        B(6, 11, 5.2, 10, 11.3, 9.2, 'c_rad'), B(12.5, 4.5, 5.2, 12.8, 8.5, 9.2, 'c_rad'), B(3.2, 4.5, 5.2, 3.5, 8.5, 9.2, 'c_rad'), B(6, 4.5, 15, 10, 8.5, 18, 'c_steel'), B(7.5, .5, 16, 8.5, 12.5, 20, 'c_white'), B(2, 6, 16, 14, 7, 20, 'c_white')],
    giant_nuke=[B(-3, 0, -2, 19, 3, 2, 'c_dark'), B(-3, 0, 10, 19, 3, 14, 'c_dark'), B(-3, 3, -4, 19, 23, 16, 'c_steel'), B(-1, 5, -6, 17, 21, -4, 'c_steel'), B(2, 8, -7, 14, 18, -6, 'c_red'), B(-3.3, 2.7, -1, 19.3, 23.3, 1.5, 'c_haz'), B(-3.3, 2.7, 10.5, 19.3, 23.3, 13, 'c_haz'),
        B(4, 23, 2, 12, 23.4, 10, 'c_rad'), B(19, 9, 2, 19.4, 17, 10, 'c_rad'), B(-3.4, 9, 2, -3, 17, 10, 'c_rad'), B(3, 8, 16, 13, 18, 19, 'c_dark'), B(7, 1, 17, 9, 25, 22, 'c_red'), B(-4, 12, 17, 20, 14, 22, 'c_red')])
BOMBS_ = {'launcher_rocket', 'detonator', 'hand_grenade', 'smoke_grenade', 'flashbang', 'nuclear_missile'}
