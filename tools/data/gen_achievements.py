"""Genera los logros del mod (avances de Minecraft) y sus textos en en_us / es_es / es_mx.

Uso: python tools/data/gen_achievements.py   (desde la raíz del proyecto)

Tres pestañas: Supervivencia, Infectados especiales y Exploración. Los logros "de código" usan el
criterio aidirector:achievement con un id que dispara core/achievement/Achievements.java; los de
exploración usan el criterio vanilla minecraft:location con la estructura.
"""
import json
import os
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ADV = os.path.join(ROOT, 'src/main/resources/data/aidirector/advancements')
LANG = os.path.join(ROOT, 'src/main/resources/assets/aidirector/lang')

SAFE_ROOMS = ['bunker', 'hangar', 'camp', 'soviet', 'silo']
LANDMARKS = ['port', 'dome', 'fob']

# (tab, id, parent, icon, frame, xp, criteria, en_title, en_desc, es_title, es_desc)
# criteria: None = aidirector:achievement con el mismo id; 'tick'; ('any'|'all', [estructuras])
A = [
    # ------------------------------------------------------------ Supervivencia
    ('survival', 'root', None, 'almanac', 'task', 0, 'tick',
     'The AI Director', 'Survive together. The Director is watching.',
     'The AI Director', 'Sobrevivid juntos. El Director os observa.'),
    ('survival', 'first_kill', 'root', 'crowbar', 'task', 25, None,
     'First Blood', 'Kill your first infected.',
     'Primera sangre', 'Mata a tu primer infectado.'),
    ('survival', 'kills_1000', 'first_kill', 'baseball_bat', 'goal', 500, None,
     'Deep Clean', 'Kill 1,000 infected.',
     'Limpieza a fondo', 'Mata a 1.000 infectados.'),
    ('survival', 'kills_10000', 'kills_1000', 'netherite_sword', 'challenge', 2000, None,
     'Exterminator', 'Kill 10,000 infected. The dead stay down.',
     'Exterminador', 'Mata a 10.000 infectados. Los muertos no se vuelven a levantar.'),
    ('survival', 'melee_200', 'first_kill', 'machete', 'goal', 300, None,
     'Butcher', 'Kill 200 infected with melee weapons.',
     'Carnicero', 'Mata a 200 infectados con armas cuerpo a cuerpo.'),
    ('survival', 'melee_all', 'melee_200', 'electric_guitar', 'challenge', 600, None,
     'Up Close and Personal', 'Kill an infected with every melee weapon.',
     'De cerca y en persona', 'Mata a un infectado con cada arma cuerpo a cuerpo.'),
    ('survival', 'trigger_happy', 'first_kill', 'gunpowder', 'goal', 300, None,
     'Trigger Happy', 'Kill 25 infected with firearms in under 15 seconds.',
     'Gatillo alegre', 'Mata a 25 infectados con armas de fuego en menos de 15 segundos.'),
    ('survival', 'barbecue', 'first_kill', 'molotov', 'goal', 300, None,
     'Barbecue', 'Kill 10 infected with a single molotov.',
     'Barbacoa', 'Mata a 10 infectados con un solo molotov.'),
    ('survival', 'pyromaniac', 'barbecue', 'blaze_powder', 'goal', 300, None,
     'Pyromaniac', 'Set 50 infected on fire with molotovs.',
     'Pirómano', 'Prende fuego a 50 infectados con molotovs.'),
    ('survival', 'fireworks', 'first_kill', 'pipe_bomb', 'goal', 400, None,
     'Fireworks Show', 'Kill 15 infected with a single pipe bomb.',
     'Fuegos artificiales', 'Mata a 15 infectados con una sola bomba casera.'),
    ('survival', 'shove_100', 'first_kill', 'shield', 'task', 150, None,
     'Back Off!', 'Shove 100 infected.',
     '¡Atrás!', 'Empuja a 100 infectados.'),
    ('survival', 'helping_hand', 'root', 'pain_pills', 'task', 50, None,
     'A Helping Hand', 'Help a downed teammate back to their feet.',
     'Una mano amiga', 'Levanta a un compañero incapacitado.'),
    ('survival', 'adrenaline_10', 'helping_hand', 'adrenaline', 'goal', 400, None,
     'Full Throttle', 'Revive 10 downed survivors under the rush of adrenaline.',
     'A todo gas', 'Reanima a 10 supervivientes incapacitados bajo el efecto de la adrenalina.'),
    ('survival', 'cold_blood', 'helping_hand', 'ice', 'goal', 300, None,
     'Cold Blooded', 'Revive a teammate while a Behemoth is nearby.',
     'Sangre fría', 'Reanima a un compañero con un Coloso cerca.'),
    ('survival', 'defib_10', 'helping_hand', 'defibrillator', 'goal', 500, None,
     'High Voltage', 'Bring back 10 survivors with the defibrillator.',
     'Alto voltaje', 'Reanima a 10 supervivientes con el desfibrilador.'),
    ('survival', 'lazarus', 'helping_hand', 'totem_of_undying', 'challenge', 500, None,
     'Lazarus', 'Come back from apparent death thanks to a defibrillator.',
     'Lázaro', 'Vuelve de la muerte aparente gracias a un desfibrilador.'),
    ('survival', 'close_call', 'root', 'safe_room_door', 'goal', 300, None,
     'Close Call', 'Secure a safe room while in Black and White.',
     'Por los pelos', 'Asegura un refugio estando en Blanco y Negro.'),
    ('survival', 'full_squad', 'close_call', 'safe_room_radio', 'goal', 400, None,
     'Full Squad', 'Secure a safe room with four or more survivors inside.',
     'Escuadrón completo', 'Asegura un refugio con cuatro o más supervivientes dentro.'),
    ('survival', 'no_one_left', 'close_call', 'golden_apple', 'challenge', 500, None,
     'Nobody Left Behind', 'Bring two or more fallen teammates back when securing a safe room.',
     'Nadie se queda atrás', 'Recupera a dos o más compañeros caídos al asegurar un refugio.'),
    ('survival', 'crescendo', 'root', 'crescendo_alarm', 'goal', 300, None,
     'Ring the Alarm', 'Survive a Crescendo event.',
     'Que suene la alarma', 'Sobrevive a un evento Crescendo.'),
    ('survival', 'last_stand', 'crescendo', 'netherite_chestplate', 'challenge', 3000, None,
     'To the Very End', 'Survive the last stand in the sealed vault of Olympia.',
     'Hasta el final', 'Sobrevive a la última resistencia en la cámara sellada de Olympia.'),
    ('survival', 'stash', 'root', 'supply_crate', 'task', 100, None,
     'Stocked Up', 'Open 5 supply crates.',
     'Despensa llena', 'Abre 5 cajas de suministros.'),

    # ------------------------------------------------------------ Infectados especiales
    ('specials', 'root', None, 'zombie_head', 'task', 0, 'tick',
     'Special Infected', 'They hunt in packs. So should you.',
     'Infectados especiales', 'Cazan en grupo. Tú también deberías.'),
    ('specials', 'collection', 'root', 'behemoth_spawn_egg', 'challenge', 800, None,
     'Complete Collection', 'Kill one of each of the eight special infected.',
     'Colección completa', 'Mata a uno de cada uno de los ocho infectados especiales.'),
    ('specials', 'skeet', 'root', 'lurker_spawn_egg', 'goal', 300, None,
     'Clay Pigeon', 'Kill a Lurker in mid-air.',
     'Tiro al vuelo', 'Mata a un Acechador en pleno salto.'),
    ('specials', 'acid_pounce', 'skeet', 'slime_ball', 'task', 200, None,
     'Corrosive Soak', 'Get splashed with Corroder acid while a Lurker has you pinned.',
     'Remojo corrosivo', 'Recibe ácido del Corrosivo mientras un Acechador te tiene inmovilizado.'),
    ('specials', 'clean_cut', 'root', 'katana', 'goal', 300, None,
     'Clean Cut', 'Kill with a melee weapon a Strangler that is holding a teammate.',
     'Corte limpio', 'Mata con un arma cuerpo a cuerpo a un Estrangulador que sujete a un compañero.'),
    ('specials', 'acid_choke', 'clean_cut', 'lead', 'task', 200, None,
     'Adding Insult', 'Get splashed with Corroder acid while a Strangler holds you.',
     'Por si fuera poco', 'Recibe ácido del Corrosivo mientras un Estrangulador te sujeta.'),
    ('specials', 'rodeo', 'root', 'leech_spawn_egg', 'goal', 250, None,
     'Rodeo', 'Stay ridden by a Leech for 12 seconds and live to tell it.',
     'Rodeo', 'Aguanta 12 segundos con un Parásito a cuestas y vive para contarlo.'),
    ('specials', 'acid_ride', 'rodeo', 'saddle', 'goal', 250, None,
     'Acid Trip', 'Get steered into Corroder acid by a Leech.',
     'Paseo por el ácido', 'Deja que un Parásito te lleve hasta el ácido de un Corrosivo.'),
    ('specials', 'matador', 'root', 'rammer_spawn_egg', 'challenge', 500, None,
     'Olé!', 'Kill a charging Rammer with a melee weapon.',
     '¡Olé!', 'Mata a un Embestidor en plena embestida con un arma cuerpo a cuerpo.'),
    ('specials', 'bowling', 'matador', 'bone_block', 'task', 200, None,
     'Strike!', 'Get hit by the same Rammer charge as another survivor.',
     '¡Chuza!', 'Sé arrollado por la misma embestida que otro superviviente.'),
    ('specials', 'express', 'matador', 'minecart', 'goal', 200, None,
     'Express Delivery', 'Get carried 20 blocks by a Rammer.',
     'Envío exprés', 'Deja que un Embestidor te lleve 20 bloques por delante.'),
    ('specials', 'tenderized', 'matador', 'anvil', 'goal', 200, None,
     'Tenderized', 'Get pounded into the ground by a Rammer for 15 seconds.',
     'Hecho puré', 'Aguanta 15 segundos los golpes contra el suelo de un Embestidor.'),
    ('specials', 'liftoff', 'matador', 'feather', 'goal', 250, None,
     'Liftoff', 'Get flung by a Rammer and fall more than 10 blocks.',
     'Despegue', 'Sal volando por una embestida y cae desde más de 10 bloques.'),
    ('specials', 'acid_pound', 'matador', 'fermented_spider_eye', 'goal', 250, None,
     'Kick Them While Down', 'Get splashed with Corroder acid while a Rammer has you.',
     'Leña al caído', 'Recibe ácido del Corrosivo mientras un Embestidor te tiene atrapado.'),
    ('specials', 'bloater_melee', 'root', 'bloater_spawn_egg', 'task', 150, None,
     'Bile Shower', 'Kill a Bloater with a melee weapon.',
     'Ducha de bilis', 'Mata a un Hinchado con un arma cuerpo a cuerpo.'),
    ('specials', 'no_spit', 'root', 'corroder_spawn_egg', 'task', 150, None,
     'Not a Drop', 'Kill a Corroder before it spits.',
     'Ni una gota', 'Mata a un Corrosivo antes de que escupa.'),
    ('specials', 'wailer_melee', 'root', 'wailer_spawn_egg', 'challenge', 600, None,
     'Not a Scratch', 'Kill a Wailer with a melee weapon before she hurts anyone.',
     'Sin un rasguño', 'Mata a un Lamento con un arma cuerpo a cuerpo antes de que hiera a nadie.'),
    ('specials', 'behemoth_down', 'root', 'behemoth_spawn_egg', 'goal', 400, None,
     'Giant Slayer', 'Be there when a Behemoth falls.',
     'Gigante caído', 'Está presente cuando cae un Coloso.'),
    ('specials', 'rock_shot', 'behemoth_down', 'cobblestone', 'goal', 300, None,
     'Rock Breaker', "Shoot down a Behemoth's rock in mid-air.",
     'Rompepiedras', 'Destruye en el aire una roca lanzada por un Coloso.'),
    ('specials', 'bile_behemoth', 'behemoth_down', 'bile_jar', 'task', 200, None,
     'Premium Bait', 'Hit a Behemoth with a bile jar.',
     'Cebo de lujo', 'Lánzale a un Coloso un frasco de bilis.'),
    ('specials', 'behemoth_melee', 'behemoth_down', 'fire_axe', 'challenge', 1000, None,
     'Hand-to-Hand Titan', 'Kill a Behemoth with a melee weapon.',
     'Cuerpo a cuerpo con el coloso', 'Mata a un Coloso con un arma cuerpo a cuerpo.'),

    # ------------------------------------------------------------ Exploración
    ('explore', 'root', None, 'compass', 'task', 0, 'tick',
     'Ruined World', 'Somewhere out there, someone is still broadcasting.',
     'Mundo en ruinas', 'En algún lugar, alguien sigue transmitiendo.'),
    ('explore', 'safe_room', 'root', 'safe_room_door', 'task', 700, ('any', ['safe_room_' + s for s in SAFE_ROOMS]),
     'Shelter in Sight', 'Find a safe room.',
     'Refugio a la vista', 'Encuentra un refugio.'),
    ('explore', 'all_shelters', 'safe_room', 'safe_room_radio', 'challenge', 1500, ('all', ['safe_room_' + s for s in SAFE_ROOMS]),
     'Shelter Connoisseur', 'Visit every kind of safe room: bunker, hangar, camp, vault bunker and silo.',
     'Conocedor de refugios', 'Visita todos los tipos de refugio: búnker, hangar, campamento, búnker de bóveda y silo.'),
    ('explore', 'landmark', 'root', 'spyglass', 'goal', 1500, ('any', ['landmark_' + s for s in LANDMARKS]),
     'Point of Interest', 'Find a landmark: the port, the quarantine dome or the desert base.',
     'Punto de interés', 'Encuentra una zona de interés: el puerto, el domo de cuarentena o la base del desierto.'),
    ('explore', 'all_landmarks', 'landmark', 'filled_map', 'challenge', 3000, ('all', ['landmark_' + s for s in LANDMARKS]),
     'Apocalypse Cartographer', 'Visit the port, the quarantine dome and the desert base.',
     'Cartógrafo del apocalipsis', 'Visita el puerto, el domo de cuarentena y la base del desierto.'),
    ('explore', 'metro', 'root', 'rail', 'challenge', 2500, ('any', ['metro']),
     'Underground', 'Find the metro line.',
     'Bajo tierra', 'Encuentra la línea de metro.'),
    ('explore', 'metro_line', 'metro', 'powered_rail', 'challenge', 2000, None,
     'End of the Line', 'Visit the three metro stations: Highfire, Prometeus and Olympia.',
     'Fin de trayecto', 'Visita las tres estaciones del metro: Highfire, Prometeus y Olympia.'),
    ('explore', 'tuned_in', 'root', 'safe_room_radio', 'task', 100, None,
     'Tuned In', 'Hear a field radio broadcast in a safe room.',
     'Sintonizando', 'Escucha una transmisión de radio de campo en un refugio.'),
    ('explore', 'polyglot', 'tuned_in', 'writable_book', 'goal', 500, None,
     'Polyglot', 'Hear field radio broadcasts in all four languages.',
     'Políglota', 'Escucha transmisiones de radio en los cuatro idiomas.'),
]

MOD_ITEMS = {'almanac', 'crowbar', 'baseball_bat', 'machete', 'electric_guitar', 'molotov', 'pipe_bomb', 'pain_pills',
             'adrenaline', 'defibrillator', 'safe_room_door', 'safe_room_radio', 'crescendo_alarm', 'supply_crate', 'katana',
             'bile_jar', 'fire_axe'}
BACKGROUND = {
    'survival': 'minecraft:textures/block/deepslate_tiles.png',
    'specials': 'minecraft:textures/block/crimson_nylium_side.png',
    'explore': 'minecraft:textures/block/mossy_stone_bricks.png',
}


def icon(name):
    if name in MOD_ITEMS or name.endswith('_spawn_egg'):
        return 'aidirector:' + name
    return 'minecraft:' + name


def location(structure):
    return {'trigger': 'minecraft:location', 'conditions': {'player': [{
        'condition': 'minecraft:entity_properties', 'entity': 'this',
        'predicate': {'location': {'structure': 'aidirector:' + structure}}}]}}


def build():
    if os.path.isdir(ADV):
        shutil.rmtree(ADV)
    lang = {'en_us': {}, 'es_es': {}}
    for tab, aid, parent, ico, frame, xp, crit, en_t, en_d, es_t, es_d in A:
        key = f'advancement.aidirector.{tab}.{aid}'
        display = {'icon': {'item': icon(ico)}, 'title': {'translate': key + '.title'},
                   'description': {'translate': key + '.description'}, 'frame': frame,
                   'show_toast': parent is not None, 'announce_to_chat': parent is not None, 'hidden': False}
        adv = {}
        if parent is None:
            display['background'] = BACKGROUND[tab]
        else:
            adv['parent'] = f'aidirector:{tab}/{parent}'
        adv['display'] = display
        if crit == 'tick':
            adv['criteria'] = {'start': {'trigger': 'minecraft:tick'}}
        elif crit is None:
            adv['criteria'] = {'done': {'trigger': 'aidirector:achievement', 'conditions': {'id': aid}}}
        else:
            mode, structures = crit
            adv['criteria'] = {s: location(s) for s in structures}
            if mode == 'any':
                adv['requirements'] = [structures]
        if xp:
            adv['rewards'] = {'experience': xp}
        path = os.path.join(ADV, tab, aid + '.json')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            json.dump(adv, f, indent=2, ensure_ascii=False)
            f.write('\n')
        lang['en_us'][key + '.title'] = en_t
        lang['en_us'][key + '.description'] = en_d
        lang['es_es'][key + '.title'] = es_t
        lang['es_es'][key + '.description'] = es_d
    lang['es_mx'] = dict(lang['es_es'])
    for code, entries in lang.items():
        path = os.path.join(LANG, code + '.json')
        with open(path, encoding='utf-8') as f:
            data = json.load(f)
        data = {k: v for k, v in data.items() if not k.startswith('advancement.aidirector.')}
        data.update(entries)
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write('\n')
    print(len(A), 'logros')


if __name__ == '__main__':
    build()
