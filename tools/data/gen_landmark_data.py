"""Genera los datos de las grandes zonas de interés (puerto, domo, base avanzada):
estructuras, conjunto de colocación, etiquetas de bioma/estructura y tablas de botín.

Uso (desde la raíz del repositorio):  python tools/data/gen_landmark_data.py
"""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'data')
NS = 'aidirector'


def write(rel, obj):
    path = os.path.join(ROOT, *rel.split('/'))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')


# ---------------------------------------------------------------- estructuras

LANDMARKS = {
    # Solo en costas de mar abierto y frío: un buque de 200 bloques no pega en un río ni en una laguna.
    'port': ('beard_box', ['minecraft:cold_ocean', 'minecraft:deep_cold_ocean', 'minecraft:deep_ocean']),
    'dome': ('beard_thin', ['minecraft:plains', 'minecraft:sunflower_plains', 'minecraft:meadow', 'minecraft:forest',
                            'minecraft:birch_forest', 'minecraft:flower_forest', 'minecraft:savanna', 'minecraft:taiga']),
    'fob': ('beard_thin', ['minecraft:desert', 'minecraft:badlands', 'minecraft:wooded_badlands', 'minecraft:eroded_badlands',
                           'minecraft:savanna', 'minecraft:savanna_plateau']),
}

for name, (adapt, biomes) in LANDMARKS.items():
    write(f'{NS}/worldgen/structure/landmark_{name}.json', {
        'type': f'{NS}:landmark',
        'landmark': name,
        'biomes': f'#{NS}:has_structure/landmark_{name}',
        'step': 'surface_structures',
        'spawn_overrides': {},
        'terrain_adaptation': adapt,
    })
    write(f'{NS}/tags/worldgen/biome/has_structure/landmark_{name}.json', {'replace': False, 'values': biomes})

write(f'{NS}/tags/worldgen/structure/landmarks.json', {
    'replace': False, 'values': [f'{NS}:landmark_{n}' for n in LANDMARKS]})

# Una zona por celda de 80 chunks (1280 bloques), nunca a menos de 896 bloques de otra
# y nunca encima de un refugio.
write(f'{NS}/worldgen/structure_set/landmarks.json', {
    'structures': [{'structure': f'{NS}:landmark_{n}', 'weight': 1} for n in LANDMARKS],
    'placement': {
        'type': 'minecraft:random_spread',
        'spacing': 80,
        'separation': 56,
        'spread_type': 'triangular',
        'salt': 51893517,
        'exclusion_zone': {'other_set': f'{NS}:safe_rooms', 'chunk_count': 10},
    },
})

# ---------------------------------------------------------------- botín

GUNS = {
    'm700': 'SEMI', 'ai_awp': 'SEMI', 'kar98': 'SEMI', 'springfield1873': 'SEMI', 'm107': 'SEMI',
    'sks_tactical': 'SEMI', 'mk14': 'SEMI', 'scar_h': 'SEMI', 'fn_fal': 'SEMI', 'hk_g3': 'SEMI',
    'glock_17': 'SEMI', 'm1911': 'SEMI', 'cz75': 'AUTO', 'p320': 'SEMI', 'deagle': 'SEMI',
    'uzi': 'AUTO', 'hk_mp5a5': 'AUTO', 'ump45': 'AUTO', 'vector45': 'AUTO', 'p90': 'AUTO',
    'ak47': 'AUTO', 'm4a1': 'AUTO', 'hk416d': 'AUTO', 'g36k': 'AUTO', 'qbz_95': 'AUTO',
    'm249': 'AUTO', 'rpk': 'AUTO', 'fn_evolys': 'AUTO', 'aa12': 'SEMI', 'rpg7': 'SEMI', 'm320': 'SEMI',
}


def count(a, b):
    return {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': a, 'max': b}}


def item(name, w, a=1, b=1, *fns):
    e = {'type': 'minecraft:item', 'name': name if ':' in name else 'minecraft:' + name, 'weight': w}
    f = ([count(a, b)] if (a, b) != (1, 1) else []) + list(fns)
    if f:
        e['functions'] = f
    return e


def mod(name, w, a=1, b=1):
    return item(f'{NS}:{name}', w, a, b)


def nbt(tag):
    return {'function': 'minecraft:set_nbt', 'tag': tag}


def named(key):
    return {'function': 'minecraft:set_name', 'name': {'translate': f'loot.{NS}.{key}', 'italic': False}}


def gun(gid, w):
    return item('tacz:modern_kinetic_gun', w, 1, 1,
                nbt('{GunId:"tacz:%s",GunFireMode:"%s",GunCurrentAmmoCount:0,HasBulletInBarrel:0b}' % (gid, GUNS[gid])))


def att(aid, w):
    return item('tacz:attachment', w, 1, 1, nbt('{AttachmentId:"tacz:%s"}' % aid))


def potion(pid, w, name='potion'):
    return item(name, w, 1, 1, {'function': 'minecraft:set_potion', 'id': 'minecraft:' + pid})


def enchanted(name, w, levels):
    return item(name, w, 1, 1, {'function': 'minecraft:enchant_with_levels', 'levels': levels})


def damaged(name, w):
    return item(name, w, 1, 1, {'function': 'minecraft:set_damage', 'damage': {'type': 'minecraft:uniform', 'min': 0.3, 'max': 0.7}})


def dyed(name, w, color, key=None):
    fns = [nbt('{display:{color:%d}}' % color)]
    if key:
        fns.append(named(key))
    return item(name, w, 1, 1, *fns)


def empty(w):
    return {'type': 'minecraft:empty', 'weight': w}


def pool(a, b, *entries):
    flat = []
    for e in entries:
        flat.extend(e if isinstance(e, list) else [e])
    return {'rolls': {'type': 'minecraft:uniform', 'min': a, 'max': b}, 'entries': flat}


def table(name, *pools):
    write(f'{NS}/loot_tables/chests/{name}.json', {'type': 'minecraft:chest', 'pools': list(pools)})


# ---------------------------------------------------------------- etiquetas de ítems (compatibilidad con otros mods)
#
# Cada tabla de botín puede sacar un objeto al azar de una etiqueta "aidirector:loot/<nombre>". Las etiquetas
# traen objetos de vanilla (siempre hay algo) y entradas OPCIONALES de otros mods y etiquetas comunes de Forge: si el
# mod no está instalado, la entrada se ignora sin errores. Los creadores de modpacks pueden ampliarlas con un datapack.

def opt(i):
    return {'id': i, 'required': False}


ITEM_TAGS = {
    'industrial': (
        ['minecraft:iron_ingot', 'minecraft:copper_ingot', 'minecraft:coal', 'minecraft:iron_nugget', 'minecraft:chain', 'minecraft:gunpowder'],
        ['#forge:ingots/tin', '#forge:ingots/lead', '#forge:ingots/zinc', '#forge:ingots/bronze', '#forge:ingots/brass',
         '#forge:ingots/steel', '#forge:ingots/nickel', '#forge:plates', '#forge:gears',
         'create:andesite_alloy', 'create:iron_sheet', 'create:copper_sheet', 'create:brass_ingot', 'create:zinc_ingot',
         'immersiveengineering:ingot_steel', 'immersiveengineering:plate_iron', 'thermal:tin_ingot', 'thermal:lead_ingot',
         'mekanism:ingot_steel', 'mekanism:ingot_bronze', 'mekanism:ingot_tin']),
    'tech': (
        ['minecraft:redstone', 'minecraft:repeater', 'minecraft:comparator', 'minecraft:observer', 'minecraft:daylight_detector',
         'minecraft:glowstone_dust'],
        ['create:electron_tube', 'create:precision_mechanism', 'mekanism:basic_control_circuit', 'mekanism:alloy_infused',
         'immersiveengineering:component_electronic', 'immersiveengineering:component_iron', 'thermal:rf_coil',
         'ae2:certus_quartz_crystal', 'ae2:logic_processor']),
    'medical': (
        ['minecraft:honey_bottle', 'minecraft:glistering_melon_slice', 'minecraft:golden_carrot', 'minecraft:paper'],
        ['firstaid:bandage', 'firstaid:plaster', 'firstaid:morphine', 'toughasnails:purified_water_bottle',
         'farmersdelight:hot_cocoa', 'farmersdelight:honey_cookie']),
    'food': (
        ['minecraft:cooked_beef', 'minecraft:cooked_chicken', 'minecraft:cooked_porkchop', 'minecraft:baked_potato',
         'minecraft:bread', 'minecraft:cookie', 'minecraft:dried_kelp', 'minecraft:apple'],
        ['#forge:cooked_beef', '#forge:cooked_chicken', '#forge:cooked_pork', '#forge:cooked_mutton', '#forge:cooked_fishes',
         '#forge:bread', 'farmersdelight:bacon_and_eggs', 'farmersdelight:beef_stew', 'farmersdelight:chicken_soup',
         'farmersdelight:vegetable_soup', 'farmersdelight:fried_rice', 'farmersdelight:pasta_with_meatballs']),
    'tools': (
        ['minecraft:shears', 'minecraft:flint_and_steel', 'minecraft:fishing_rod', 'minecraft:spyglass', 'minecraft:compass',
         'minecraft:lead', 'minecraft:bucket'],
        ['#forge:tools/wrenches', '#forge:tools/knives', '#forge:tools/hammers', 'create:wrench', 'farmersdelight:iron_knife']),
    'gear': (
        ['minecraft:leather_helmet', 'minecraft:leather_chestplate', 'minecraft:leather_leggings', 'minecraft:leather_boots',
         'minecraft:chainmail_helmet', 'minecraft:chainmail_boots', 'minecraft:shield'],
        ['create:copper_diving_helmet', 'create:copper_backtank', 'sophisticatedbackpacks:backpack']),
    'minerals': (
        ['minecraft:raw_iron', 'minecraft:raw_gold', 'minecraft:raw_copper', 'minecraft:coal', 'minecraft:lapis_lazuli',
         'minecraft:redstone', 'minecraft:quartz', 'minecraft:amethyst_shard'],
        ['#forge:raw_materials/tin', '#forge:raw_materials/lead', '#forge:raw_materials/silver', '#forge:raw_materials/zinc',
         '#forge:raw_materials/nickel', '#forge:raw_materials/osmium', '#forge:raw_materials/uranium', '#forge:gems/ruby',
         '#forge:gems/sapphire', 'create:raw_zinc', 'mekanism:raw_osmium', 'thermal:raw_tin', 'ae2:certus_quartz_crystal']),
    'valuables': (
        ['minecraft:gold_ingot', 'minecraft:emerald', 'minecraft:lapis_lazuli', 'minecraft:amethyst_shard'],
        ['#forge:ingots/silver', '#forge:ingots/platinum', '#forge:gems/ruby', '#forge:gems/sapphire', '#forge:gems/amethyst',
         '#forge:gems/topaz']),
}

for name, (vanilla, modded) in ITEM_TAGS.items():
    write(f'{NS}/tags/items/loot/{name}.json', {'replace': False, 'values': vanilla + [opt(i) for i in modded]})


def mtag(name, w, a=1, b=1):
    """Un objeto al azar de la etiqueta aidirector:loot/<name> (vanilla + otros mods si están instalados)."""
    e = {'type': 'minecraft:tag', 'name': f'{NS}:loot/{name}', 'expand': True, 'weight': w}
    if (a, b) != (1, 1):
        e['functions'] = [count(a, b)]
    return e


def ammo(aid, w, a, b):
    # El calibre (NBT) va ANTES que la cantidad: sin calibre, TaCZ trata la bala con pila máxima 1 y
    # set_count recortaba todo a una sola bala.
    e = item('tacz:ammo', w, 1, 1, nbt('{AmmoId:"tacz:%s"}' % aid))
    e['functions'].append(count(a, b))
    return e


def kit(gun_id, w, mags=(2, 4), attach=0.25):
    """Arma cargada + cargadores de SU calibre + accesorio compatible opcional (entrada aidirector:gun_kit)."""
    return {'type': f'{NS}:gun_kit', 'weight': w, 'gun': f'tacz:{gun_id}', 'min_mags': mags[0], 'max_mags': mags[1],
            'attachment_chance': attach}


def kit_type(gun_type, w, mags=(2, 4), attach=0.25):
    """Arma al azar de un tipo entre TODOS los gunpacks instalados (también los de terceros)."""
    return {'type': f'{NS}:gun_kit', 'weight': w, 'gun_type': gun_type, 'min_mags': mags[0], 'max_mags': mags[1],
            'attachment_chance': attach}


SCOPES = ['scope_acog_ta31', 'scope_elcan_4x', 'scope_lpvo_1_6', 'scope_hamr', 'scope_retro_2x']
HIGH_SCOPES = ['scope_standard_8x', 'scope_mk5hd', 'scope_vudu', 'scope_1873_6x']
SIGHTS = ['sight_t2', 'sight_rmr_dot', 'sight_exp3', 'sight_uh1', 'sight_coyote']
MUZZLES = ['muzzle_silencer_knight_qd', 'muzzle_silencer_phantom_s1', 'muzzle_silencer_ursus', 'muzzle_silencer_mirage',
           'muzzle_brake_pioneer', 'muzzle_compensator_trident']
GRIPS = ['grip_vertical_military', 'grip_magpul_afg_2', 'grip_td', 'grip_cobra', 'laser_peq15']
STOCKS = ['stock_moe', 'stock_tactical_ar', 'oem_stock_tactical', 'stock_hk_slim_line']
MAGS = ['extended_mag_1', 'extended_mag_2', 'light_extended_mag_1', 'sniper_extended_mag_1', 'shotgun_extended_mag_1']


def atts(ids, w):
    return [att(i, w) for i in ids]


def any_attachment(w=1):
    """Accesorios variados: miras, bocachas (silenciadores), empuñaduras, culatas y cargadores ampliados."""
    return atts(SIGHTS + SCOPES, w * 2) + atts(MUZZLES, w * 2) + atts(GRIPS, w) + atts(STOCKS, w) + atts(MAGS, w * 2)


# Puerto ---------------------------------------------------------------
# Muchas cosas útiles en cada cofre; armas sobre todo arriba (grúas, barco) y en los escondites.
table('port_industrial',
      pool(4, 7, item('iron_ingot', 5, 2, 6), item('copper_ingot', 5, 3, 9), item('coal', 5, 4, 12), item('redstone', 3, 3, 8),
           mtag('industrial', 6, 2, 5), mtag('tools', 3), item('chain', 2, 2, 6), item('gunpowder', 3, 2, 6), item('lantern', 2, 1, 3),
           item('gold_ingot', 2, 1, 3), item('coal_block', 1, 1, 2), damaged('iron_pickaxe', 1), damaged('iron_axe', 1)),
      pool(1, 1, mod('pipe_bomb', 2), mod('molotov', 1), ammo('9mm', 2, 15, 30), ammo('12g', 1, 8, 16), item('lava_bucket', 1), empty(3)),
      pool(0, 1, mtag('medical', 2, 1, 2), mod('pain_pills', 2), empty(3)))
table('port_cargo',
      pool(4, 7, mtag('food', 5, 2, 5), mtag('valuables', 4, 1, 3), mtag('gear', 3), mtag('tech', 3, 1, 3), mtag('industrial', 4, 2, 5),
           item('white_wool', 2, 2, 8), item('leather', 3, 2, 6), item('paper', 2, 3, 8), item('book', 1, 1, 3),
           item('glass_bottle', 1, 2, 4), item('emerald', 1, 1, 3), item('string', 2, 3, 8)),
      pool(1, 2, ammo('9mm', 3, 15, 30), ammo('45acp', 3, 15, 30), ammo('556x45', 2, 20, 40), ammo('762x39', 2, 20, 40),
           ammo('12g', 2, 8, 16), mod('pipe_bomb', 1), empty(3)),
      pool(0, 1, kit('glock_17', 3), kit('m1911', 3), kit('uzi', 2), kit('hk_mp5a5', 1), kit('m870', 1), empty(10)),
      pool(0, 1, mod('first_aid_kit', 1), mod('pain_pills', 2), mod('adrenaline', 1), empty(4)))
table('port_medical',
      pool(3, 5, mod('first_aid_kit', 3), mod('pain_pills', 5), mod('adrenaline', 2), potion('healing', 3), potion('regeneration', 2),
           item('milk_bucket', 2), mtag('medical', 4, 2, 4), item('golden_apple', 1)))
table('port_textile',
      pool(3, 6, item('leather', 5, 3, 8), item('white_wool', 4, 3, 10), item('string', 3, 4, 12), item('rabbit_hide', 2, 2, 6),
           mtag('gear', 5), enchanted('leather_chestplate', 2, 15), enchanted('leather_leggings', 2, 15), enchanted('leather_boots', 1, 15)),
      pool(0, 1, item('chainmail_chestplate', 1), item('iron_helmet', 1), empty(4)))
table('port_electronics',
      pool(3, 6, item('redstone', 5, 6, 16), item('copper_ingot', 3, 3, 8), item('glowstone_dust', 2, 3, 8), mtag('tech', 8, 1, 4),
           item('redstone_block', 2, 1, 2), item('compass', 1), item('clock', 1), item('quartz', 2, 2, 8)),
      pool(0, 1, any_attachment(1) + [empty(20)]))
table('port_commercial',
      pool(4, 6, mtag('valuables', 5, 1, 4), item('book', 2, 1, 3), item('paper', 2, 3, 8), mtag('food', 5, 2, 5),
           mod('pain_pills', 2), item('candle', 2, 1, 4), item('spyglass', 1), item('emerald', 2, 1, 4), item('name_tag', 1)),
      pool(0, 1, ammo('9mm', 2, 15, 30), ammo('45acp', 2, 15, 30), empty(3)))
table('port_tactical',  # cabinas y casetas de las grúas: rifles de precisión
      pool(1, 1, kit('m700', 3, (3, 5), 0.4), kit('kar98', 3, (3, 5), 0.4), kit('sks_tactical', 3, (2, 4), 0.4),
           kit('mk14', 2, (2, 4), 0.4), kit('springfield1873', 2, (3, 5), 0.3), kit('ai_awp', 1, (2, 4), 0.5),
           kit_type('sniper', 1, (2, 4), 0.4), empty(4)),
      pool(1, 2, atts(SCOPES, 3) + atts(HIGH_SCOPES, 1) + atts(['muzzle_silencer_vulture', 'muzzle_silencer_ursus',
                                                                 'sniper_extended_mag_1'], 2)),
      pool(1, 3, ammo('30_06', 3, 15, 30), ammo('308', 3, 15, 30), ammo('762x39', 3, 20, 40), ammo('792x57', 2, 15, 30),
           ammo('338', 1, 8, 16), item('spyglass', 2), mtag('food', 3, 2, 4), mod('adrenaline', 1)))
table('port_sniper',  # lo más alto del barco: francotiradores de gama alta con buena mira
      pool(1, 1, kit('ai_awp', 3, (3, 5), 0.7), kit('m107', 2, (3, 4), 0.6), kit('m700', 2, (3, 5), 0.7), kit('mk14', 2, (3, 5), 0.6),
           kit_type('sniper', 2, (3, 5), 0.6)),
      pool(1, 2, atts(HIGH_SCOPES, 3) + atts(['muzzle_silencer_vulture', 'muzzle_silencer_ursus', 'sniper_extended_mag_1',
                                               'sniper_extended_mag_2'], 2)),
      pool(2, 3, ammo('338', 3, 10, 20), ammo('50bmg', 2, 8, 16), ammo('30_06', 3, 15, 30), ammo('308', 3, 15, 30),
           item('spyglass', 2), mod('adrenaline', 2), mod('first_aid_kit', 1), mtag('food', 2, 2, 4)))
table('port_tugboat',
      pool(3, 5, item('turtle_helmet', 1), potion('water_breathing', 3), potion('long_water_breathing', 2), item('firework_rocket', 4, 3, 8),
           item('fishing_rod', 2), item('cod', 3, 3, 8), item('lead', 2, 1, 3), item('compass', 2), mtag('tools', 3),
           mtag('food', 3, 2, 4), damaged('trident', 1), enchanted('fishing_rod', 1, 15)),
      pool(0, 1, kit('m870', 2, (2, 3), 0.2), kit('db_short', 2, (2, 3), 0.1), kit('m1911', 2), empty(4)))
table('port_military',  # puente, camarote del capitán, bodega sellada y proa
      pool(1, 1, kit('m249', 2, (2, 3), 0.3), kit('rpk', 2, (2, 4), 0.3), kit('fn_evolys', 2, (2, 3), 0.3), kit('hk_g3', 2, (2, 4), 0.4),
           kit('scar_h', 2, (2, 4), 0.4), kit('ak47', 2, (3, 5), 0.4), kit('hk416d', 2, (3, 5), 0.4), kit('rpg7', 1, (2, 3), 0),
           kit_type('rifle', 2, (3, 5), 0.4), empty(3)),
      pool(2, 3, ammo('556x45', 3, 30, 60), ammo('762x39', 3, 30, 60), ammo('308', 2, 20, 40), ammo('50bmg', 1, 8, 16),
           ammo('rpg_rocket', 1, 1, 3), mod('pipe_bomb', 2), mod('molotov', 1)),
      pool(1, 2, item('iron_chestplate', 3), item('iron_leggings', 3), item('iron_helmet', 3), item('iron_boots', 2),
           enchanted('iron_chestplate', 1, 20), item('diamond_chestplate', 1), item('diamond_helmet', 1), item('shield', 2)),
      pool(1, 2, any_attachment(1)),
      pool(1, 3, item('map', 3, 1, 1, named('evacuation_map')), item('tripwire_hook', 2, 1, 1, named('master_key')),
           item('compass', 2), mtag('valuables', 3, 2, 4), mtag('tech', 2, 1, 3), mod('first_aid_kit', 2), item('diamond', 1, 1, 2)))
table('port_stash',  # escondites: siempre algo bueno
      pool(1, 1, kit('m1911', 2), kit('glock_17', 2), kit('uzi', 2), kit('hk_mp5a5', 2), kit('ump45', 2), kit('sks_tactical', 2),
           kit('mk14', 1), kit('fn_fal', 1), kit('ak47', 1), kit('m870', 1), kit_type('smg', 1)),
      pool(3, 5, ammo('9mm', 3, 20, 40), ammo('45acp', 3, 20, 40), ammo('762x39', 2, 20, 40), ammo('308', 2, 15, 30),
           mtag('valuables', 3, 2, 4), mtag('industrial', 3, 3, 6), mtag('tech', 3, 1, 3), mod('first_aid_kit', 2),
           mod('adrenaline', 2), mtag('food', 2, 3, 6), mod('pipe_bomb', 2), mod('molotov', 1)),
      pool(1, 1, any_attachment(1) + [enchanted('iron_chestplate', 2, 20), enchanted('iron_helmet', 2, 20),
                                      item('diamond', 2, 1, 2), potion('strength', 1)]))

# Domo -----------------------------------------------------------------
table('dome_mechanic',
      pool(4, 7, item('piston', 3, 1, 4), item('iron_ingot', 4, 2, 6), mtag('industrial', 6, 2, 5), mtag('tools', 3),
           item('chain', 3, 2, 6), item('redstone', 3, 3, 8), item('black_wool', 2, 2, 6), item('iron_helmet', 1),
           enchanted('leather_chestplate', 1, 15), item('minecart', 1), item('gunpowder', 2, 2, 6), mtag('tech', 3, 1, 3)),
      pool(1, 1, kit('m870', 2, (2, 3), 0.2), kit('db_short', 2, (2, 3)), item('lava_bucket', 1), item('tnt', 1, 1, 3),
           mod('molotov', 2), empty(3)),
      pool(0, 1, ammo('12g', 3, 10, 20), ammo('9mm', 2, 15, 30), empty(2)))
table('dome_medical',
      pool(3, 5, mod('first_aid_kit', 4), mod('pain_pills', 5), mod('adrenaline', 2), potion('regeneration', 2), potion('healing', 3),
           mtag('medical', 4, 2, 4), mtag('food', 3, 2, 4), item('torch', 2, 4, 10), item('golden_apple', 1)),
      pool(0, 1, mod('defibrillator', 1), empty(6)),
      pool(0, 1, dyed('leather_chestplate', 1, 16766720, 'hazmat'), dyed('leather_leggings', 1, 16766720, 'hazmat'),
           dyed('leather_helmet', 1, 16766720, 'hazmat'), dyed('leather_boots', 1, 16766720, 'hazmat'), empty(3)))
table('dome_police',
      pool(1, 1, kit('glock_17', 3), kit('p320', 2), kit('m1911', 3), kit('deagle', 1, (3, 5), 0.3), kit('cz75', 2),
           kit('hk_mp5a5', 2, (2, 4), 0.3), kit('m870', 2, (2, 3)), kit('ump45', 1, (2, 4), 0.3), kit_type('pistol', 1), empty(3)),
      pool(2, 4, ammo('9mm', 4, 20, 40), ammo('45acp', 3, 20, 40), ammo('12g', 2, 10, 20), item('shield', 3),
           item('iron_helmet', 2), item('chainmail_chestplate', 2), mtag('food', 2, 2, 4), mod('pain_pills', 2), potion('healing', 1)),
      pool(0, 1, atts(SIGHTS, 2) + atts(['muzzle_silencer_knight_qd', 'light_extended_mag_1', 'laser_compact'], 2) + [empty(6)]))
table('dome_research',
      pool(1, 1, kit('vector45', 3, (3, 5), 0.5), kit('p90', 3, (3, 5), 0.5), kit('fn_evolys', 2, (2, 3), 0.4), kit('aa12', 1, (2, 4), 0.4),
           kit('qbz_95', 2, (3, 5), 0.5), kit('aug', 2, (3, 5), 0.5), kit_type('smg', 1, (3, 5), 0.5), empty(2)),
      pool(1, 2, any_attachment(1)),
      pool(2, 4, potion('strength', 2), potion('swiftness', 2), potion('regeneration', 2), potion('fire_resistance', 1),
           potion('night_vision', 2), mod('adrenaline', 3), mtag('tech', 4, 2, 4), mtag('valuables', 2, 2, 4),
           item('paper', 2, 1, 1, named('access_card')), enchanted('iron_chestplate', 1, 20), item('diamond', 1, 1, 2)),
      pool(1, 2, ammo('45acp', 3, 25, 50), ammo('57x28', 3, 30, 60), ammo('556x45', 2, 25, 50), ammo('58x42', 2, 25, 50)))
table('dome_stash',
      pool(1, 1, kit('vector45', 2, (3, 5), 0.4), kit('p90', 2, (3, 5), 0.4), kit('hk_mp5a5', 2), kit('qbz_95', 1), kit('g36k', 1),
           kit('hk416d', 1, (3, 5), 0.4), kit('m4a1', 1, (3, 5), 0.4), kit('aa12', 1)),
      pool(3, 5, ammo('45acp', 3, 25, 50), ammo('57x28', 3, 30, 60), ammo('556x45', 3, 25, 50), mod('first_aid_kit', 2),
           mod('adrenaline', 2), mtag('tech', 3, 2, 4), mtag('industrial', 2, 3, 6), mtag('valuables', 2, 2, 4),
           potion('night_vision', 1), item('golden_apple', 1), mod('pipe_bomb', 2), mod('molotov', 2)),
      pool(1, 1, any_attachment(1) + [enchanted('iron_chestplate', 2, 20), enchanted('iron_leggings', 2, 20), item('diamond', 2, 1, 2)]))

# Base avanzada ----------------------------------------------------------
table('fob_guard',
      pool(1, 1, kit('glock_17', 3), kit('m1911', 3), kit('uzi', 2, (2, 4)), kit('hk_mp5a5', 2, (2, 4), 0.3), kit('ump45', 2, (2, 4), 0.3),
           kit('m870', 1), kit_type('smg', 1), empty(4)),
      pool(2, 4, ammo('9mm', 4, 20, 40), ammo('45acp', 3, 20, 40), ammo('12g', 1, 10, 20), item('firework_rocket', 3, 3, 6),
           item('spyglass', 2), potion('water', 3), mtag('food', 3, 2, 5), mtag('tools', 2), item('chainmail_helmet', 1)),
      pool(0, 1, atts(SIGHTS, 2) + atts(['laser_peq15', 'light_extended_mag_1', 'grip_vertical_military'], 1) + [empty(5)]))
table('fob_tactical',
      pool(1, 1, kit('ak47', 3, (3, 5), 0.4), kit('m4a1', 3, (3, 5), 0.4), kit('hk416d', 2, (3, 5), 0.4), kit('g36k', 2, (3, 5), 0.4),
           kit('qbz_95', 1, (3, 5), 0.4), kit('scar_l', 1, (3, 5), 0.4), kit('aug', 1, (3, 5), 0.4), kit_type('rifle', 1, (3, 5), 0.4),
           empty(2)),
      pool(2, 3, ammo('762x39', 3, 30, 60), ammo('556x45', 4, 30, 60), ammo('58x42', 1, 30, 60), mod('pipe_bomb', 1)),
      pool(1, 2, any_attachment(1)),
      pool(2, 4, item('chainmail_chestplate', 2), item('iron_chestplate', 3), item('iron_helmet', 2), dyed('leather_chestplate', 2, 12755563),
           mod('first_aid_kit', 3), mod('adrenaline', 2), mod('pain_pills', 2), item('compass', 1), item('map', 1),
           mtag('gear', 2), mtag('medical', 2, 2, 4)))
table('fob_assault',
      pool(1, 1, kit('mk14', 3, (3, 5), 0.6), kit('sks_tactical', 3, (3, 5), 0.6), kit('scar_h', 2, (3, 5), 0.6),
           kit('fn_fal', 2, (3, 5), 0.6), kit('hk_g3', 2, (3, 5), 0.6), kit('m107', 1, (2, 4), 0.6)),
      pool(1, 2, atts(SCOPES, 3) + atts(HIGH_SCOPES, 1) + atts(MUZZLES, 2)),
      pool(2, 3, ammo('308', 4, 25, 50), ammo('762x39', 3, 30, 60), ammo('50bmg', 1, 8, 16)),
      pool(2, 3, mod('pipe_bomb', 3), mod('molotov', 2), item('iron_chestplate', 2), item('iron_helmet', 2), mod('first_aid_kit', 2),
           mod('adrenaline', 1), mtag('tools', 1)))
table('fob_artillery',
      pool(1, 1, kit('rpg7', 3, (2, 4), 0), kit('m320', 3, (3, 5), 0), kit('m249', 2, (2, 3), 0.3), kit('m107', 2, (3, 4), 0.6),
           kit_type('rpg', 1, (2, 4), 0)),
      pool(2, 3, ammo('rpg_rocket', 3, 2, 4), ammo('40mm', 3, 4, 8), ammo('556x45', 2, 30, 60), ammo('50bmg', 2, 8, 16)),
      pool(2, 4, item('tnt', 4, 2, 6), item('redstone_block', 2, 1, 3), mod('pipe_bomb', 3), mtag('industrial', 3, 3, 6),
           mtag('tech', 3, 2, 4), item('diamond', 1, 1, 2), item('iron_chestplate', 2), enchanted('iron_helmet', 1, 20)),
      pool(1, 1, atts(HIGH_SCOPES, 2) + atts(['sniper_extended_mag_1', 'muzzle_brake_trex', 'muzzle_silencer_ursus'], 1)))
table('fob_stash',
      pool(1, 1, kit('ak47', 2, (3, 5), 0.4), kit('m4a1', 2, (3, 5), 0.4), kit('hk416d', 1, (3, 5), 0.4), kit('mk14', 1, (3, 5), 0.5),
           kit('scar_h', 1, (3, 5), 0.5), kit('fn_fal', 1, (3, 5), 0.5), kit('sks_tactical', 2, (3, 5), 0.4), kit('m1911', 1)),
      pool(3, 5, ammo('762x39', 3, 30, 60), ammo('556x45', 3, 30, 60), ammo('308', 2, 20, 40), ammo('45acp', 2, 20, 40),
           mod('first_aid_kit', 2), mod('adrenaline', 2), mtag('valuables', 3, 2, 4), mtag('industrial', 3, 3, 6),
           mtag('tools', 2), mtag('food', 2, 3, 6), mod('pipe_bomb', 2)),
      pool(1, 1, any_attachment(1) + [enchanted('iron_chestplate', 2, 20), item('chainmail_chestplate', 1), item('diamond', 2, 1, 2)]))

# Trampas ----------------------------------------------------------------
table('trap_arrows', pool(1, 1, item('arrow', 1, 8, 16)))

# ---------------------------------------------------------------- metro (Highfire · Prometeus · Olympia)
# Una línea por cada ~4.800 bloques, bajo tierra (pizarra profunda). Cada estación es un segmento: la
# colocación propia aidirector:metro_line elige el ancla (Highfire) y alinea las otras dos cada 256 bloques.
write(f'{NS}/worldgen/structure/metro.json', {
    'type': f'{NS}:metro',
    'biomes': f'#{NS}:has_structure/metro',
    'step': 'underground_decoration',
    # Dentro del metro solo aparecen infectados (nada de creepers que vuelen los andenes); los zombis que
    # salen bajo tierra se equipan como los de su estación (MetroInfested).
    'spawn_overrides': {'monster': {'bounding_box': 'piece', 'spawns': [
        {'type': 'minecraft:zombie', 'weight': 100, 'minCount': 2, 'maxCount': 4},
        {'type': 'minecraft:zombie_villager', 'weight': 10, 'minCount': 1, 'maxCount': 2},
        {'type': 'minecraft:husk', 'weight': 10, 'minCount': 1, 'maxCount': 3},
    ]}},
    'terrain_adaptation': 'none',
})
write(f'{NS}/tags/worldgen/biome/has_structure/metro.json', {'replace': False, 'values': [
    '#minecraft:is_overworld', 'minecraft:deep_dark', 'minecraft:dripstone_caves', 'minecraft:lush_caves']})
write(f'{NS}/tags/worldgen/structure/metro.json', {'replace': False, 'values': [f'{NS}:metro']})
write(f'{NS}/worldgen/structure_set/metro_lines.json', {
    'structures': [{'structure': f'{NS}:metro', 'weight': 1}],
    'placement': {'type': f'{NS}:metro_line'},
})

# Botín muy alto: la línea es rarísima y hay que bajar más de cien escalones a oscuras. Netherita frecuente.
NETH = ['netherite_helmet', 'netherite_chestplate', 'netherite_leggings', 'netherite_boots']
NETH_TOOLS = ['netherite_sword', 'netherite_pickaxe', 'netherite_axe', 'netherite_shovel']
DIA = ['diamond_helmet', 'diamond_chestplate', 'diamond_leggings', 'diamond_boots']


def ench_set(names, w, levels):
    return [enchanted(n, w, levels) for n in names]


table('metro_supply',
      pool(3, 5, mtag('food', 4, 3, 6), mtag('tools', 3), mtag('industrial', 3, 4, 8), mtag('tech', 2, 2, 4), mtag('minerals', 3, 4, 10),
           item('torch', 4, 8, 16), item('iron_ingot', 3, 4, 10), item('gold_ingot', 2, 3, 8), item('diamond', 2, 1, 3),
           item('lantern', 2, 1, 3), ammo('9mm', 2, 20, 40), ammo('556x45', 2, 20, 40), mod('pain_pills', 2), mod('first_aid_kit', 1)),
      pool(1, 1, ench_set(NETH, 1, 30) + ench_set(DIA, 2, 25) + [enchanted('netherite_pickaxe', 1, 30), item('netherite_scrap', 2, 1, 2),
                                                                  empty(4)]))
table('metro_rations',
      pool(3, 6, mtag('food', 6, 4, 8), item('golden_carrot', 4, 4, 10), item('cooked_beef', 4, 4, 10), item('bread', 3, 4, 8),
           item('honey_bottle', 2, 1, 3), item('pumpkin_pie', 2, 2, 4), item('rabbit_stew', 1), item('mushroom_stew', 1),
           item('golden_apple', 2, 1, 2), potion('regeneration', 1), potion('strength', 1), potion('swiftness', 1),
           mtag('medical', 2, 2, 4), mod('pain_pills', 2), mod('adrenaline', 1)),
      pool(0, 1, item('enchanted_golden_apple', 1), item('golden_apple', 3, 1, 3), empty(4)))
table('metro_minerals',
      pool(3, 5, mtag('minerals', 5, 6, 14), item('iron_block', 2, 1, 3), item('gold_block', 2, 1, 2), item('diamond', 4, 2, 5),
           item('emerald', 3, 2, 6), item('lapis_block', 2, 1, 3), item('redstone_block', 2, 1, 3), item('amethyst_shard', 2, 4, 10),
           item('netherite_scrap', 3, 1, 3), item('ancient_debris', 2, 1, 2), mtag('valuables', 3, 2, 5), item('obsidian', 1, 2, 6)),
      pool(1, 1, item('netherite_ingot', 2), enchanted('netherite_pickaxe', 2, 30), enchanted('diamond_pickaxe', 3, 30),
           item('netherite_upgrade_smithing_template', 2), empty(3)))
table('metro_medical',
      pool(3, 5, mod('first_aid_kit', 5), mod('pain_pills', 5, 1, 2), mod('adrenaline', 4), mod('defibrillator', 1),
           potion('healing', 3), potion('healing', 2, 'splash_potion'), potion('strong_healing', 2), potion('regeneration', 3),
           potion('long_regeneration', 1), item('golden_apple', 3, 1, 2), mtag('medical', 4, 2, 5), item('golden_carrot', 2, 3, 6)),
      pool(0, 1, item('totem_of_undying', 2), item('enchanted_golden_apple', 1), empty(5)))
table('metro_armory',
      pool(1, 2, kit('m4a1', 3, (3, 5), 0.5), kit('ak47', 3, (3, 5), 0.5), kit('hk416d', 2, (3, 5), 0.5), kit('scar_h', 2, (3, 5), 0.6),
           kit('mk14', 2, (3, 5), 0.6), kit('hk_mp5a5', 2, (3, 5), 0.5), kit('vector45', 2, (3, 5), 0.5), kit('m870', 2),
           kit('ai_awp', 1, (3, 4), 0.7), kit_type('rifle', 2, (3, 5), 0.5)),
      pool(2, 4, ammo('556x45', 4, 30, 60), ammo('762x39', 4, 30, 60), ammo('308', 3, 25, 50), ammo('9mm', 3, 30, 60),
           ammo('45acp', 2, 30, 60), ammo('12g', 2, 12, 24), mod('pipe_bomb', 3), mod('molotov', 3)),
      pool(1, 2, any_attachment(1)),
      pool(1, 1, ench_set(NETH, 2, 30) + ench_set(DIA, 2, 30) + [enchanted('netherite_sword', 1, 30), empty(2)]))
# Highfire: las reservas que dejó el equipo de combate.
table('metro_military',
      pool(1, 2, kit('m249', 2, (2, 3), 0.4), kit('hk416d', 3, (4, 6), 0.6), kit('m4a1', 3, (4, 6), 0.6), kit('scar_h', 2, (4, 6), 0.6),
           kit('fn_evolys', 1, (2, 3), 0.4), kit('m107', 1, (3, 4), 0.7), kit('rpg7', 1, (2, 4), 0), kit('aa12', 1, (3, 5), 0.4),
           kit_type('rifle', 2, (4, 6), 0.6)),
      pool(3, 5, ammo('556x45', 5, 40, 64), ammo('308', 3, 30, 60), ammo('762x39', 3, 40, 64), ammo('50bmg', 1, 10, 20),
           ammo('12g', 2, 16, 32), ammo('rpg_rocket', 1, 2, 4), ammo('40mm', 1, 4, 8), mod('pipe_bomb', 4, 1, 2),
           mod('molotov', 3, 1, 2), mod('first_aid_kit', 3), mod('adrenaline', 2), item('tnt', 1, 2, 4)),
      pool(1, 2, any_attachment(1) + atts(HIGH_SCOPES, 1)),
      pool(1, 2, ench_set(NETH, 3, 30) + ench_set(DIA, 2, 30) + [enchanted('netherite_sword', 1, 30), enchanted('crossbow', 1, 30),
                                                                  empty(2)]))
# Prometeus: joyería, tiendas y la gente que podía pagarlas.
table('metro_luxury',
      pool(3, 5, item('gold_block', 3, 1, 3), item('diamond', 4, 3, 7), item('emerald_block', 2, 1, 2), item('emerald', 3, 4, 10),
           item('netherite_ingot', 2, 1, 2), item('amethyst_cluster', 1, 1, 3), item('clock', 1), item('golden_apple', 2, 1, 3),
           mtag('valuables', 4, 3, 6), item('music_disc_otherside', 1), item('music_disc_pigstep', 1), item('heart_of_the_sea', 1),
           enchanted('book', 3, 30)),
      pool(1, 2, ench_set(NETH, 3, 35) + ench_set(NETH_TOOLS, 2, 35) + [enchanted('golden_helmet', 1, 30), item('totem_of_undying', 1),
                                                                         item('enchanted_golden_apple', 1)]))
# Olympia: la cámara sellada del final de la línea.
table('metro_vault',
      pool(2, 3, ench_set(NETH, 4, 39) + ench_set(NETH_TOOLS, 2, 39) + [enchanted('bow', 1, 39), enchanted('trident', 1, 39),
                                                                         item('elytra', 1)]),
      pool(1, 1, kit('ai_awp', 2, (3, 5), 0.9), kit('m107', 2, (3, 5), 0.9), kit('hk416d', 2, (4, 6), 0.9), kit('scar_h', 2, (4, 6), 0.9),
           kit('m249', 1, (3, 4), 0.8), kit_type('sniper', 1, (3, 5), 0.9)),
      pool(3, 5, item('netherite_ingot', 3, 1, 3), item('diamond_block', 2, 1, 2), item('emerald_block', 2, 1, 3),
           item('totem_of_undying', 2), item('enchanted_golden_apple', 2, 1, 2), item('golden_apple', 3, 2, 4), enchanted('book', 3, 39),
           item('experience_bottle', 3, 8, 16), mod('first_aid_kit', 2), mod('defibrillator', 1)),
      pool(1, 2, atts(HIGH_SCOPES, 2) + atts(MUZZLES, 2) + atts(MAGS, 1)))


import glob
for path in glob.glob(os.path.join(ROOT, NS, 'loot_tables', '**', '*.json'), recursive=True):
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    changed = False
    for p in data.get('pools', []):
        for e in p.get('entries', []):
            fns = e.get('functions', [])
            names = [fn.get('function') for fn in fns]
            if 'minecraft:set_nbt' in names and 'minecraft:set_count' in names and names.index('minecraft:set_count') < names.index('minecraft:set_nbt'):
                e['functions'] = sorted(fns, key=lambda fn: 0 if fn.get('function') == 'minecraft:set_nbt' else 1)
                changed = True
    if changed:
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write('\n')
        print('orden NBT/cantidad corregido en', os.path.basename(path))

print('datos de las zonas de interés generados')
