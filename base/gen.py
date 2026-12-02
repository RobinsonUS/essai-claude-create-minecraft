# Generateur de la base volante (structure NBT 1.21.1).
# Avant = nord (z=0). Poste de pilotage au nord, helices au sud qui poussent vers le nord.
import nbtlib, json, sys
from nbtlib import Compound, String, Int, List, Byte, Float
W = 17  # pont 17x17
blocks = {}
def put(p, name, props=None, nbt=None, replace=False):
    assert replace or p not in blocks, (p, name, blocks[p][0])
    blocks[p] = (name, props or {}, nbt)
FREQ1 = 'minecraft:feather'
def link(p, facing, color, receiver=True):
    put(p, 'create:redstone_link', {'facing': facing, 'powered': 'false', 'receiver': 'true' if receiver else 'false'},
        {'id': 'create:redstone_link', 'FrequencyFirst': {'id': FREQ1, 'count': 1},
         'FrequencyLast': {'id': 'minecraft:%s_wool' % color, 'count': 1}, 'Transmitter': not receiver})

def build(throttle=0, sv_w=0, sv_e=1, burner=150, on=(), test_engine=False, rpm=80, H=10, windmill=True, wdir=0, props=True, ballast=9, queue=False, gimbal=False):
    blocks.clear()
    # pont
    for x in range(W):
        for z in range(W):
            put((x, 0, z), 'minecraft:spruce_planks')
    # lest a l'avant (blocs de fer dans le plancher) : equilibre le poids des helices a l'arriere
    order = sorted(range(W), key=lambda x: abs(x - 8))
    spots = [(x, 0, z) for z in (0, 1, 2) for x in order]
    for p in spots[:ballast]:
        put(p, 'minecraft:iron_block', replace=True)
    # garde-corps (ouverture au sud au milieu pour entrer)
    for x in range(W):
        for z in range(W):
            if x in (0, W - 1) or z in (0, W - 1):
                if z == W - 1 and 7 <= x <= 9: continue
                put((x, 1, z), 'minecraft:spruce_fence')
    # piliers qui portent le ballon (coins + milieux des cotes)
    for x, z in [(1, 1), (15, 1), (1, 15), (15, 15), (1, 8), (15, 8), (8, 15)]:
        for y in range(1, 5):
            put((x, y, z), 'minecraft:spruce_log', {'axis': 'y'})
    # ballon : murs x/z 1..15, y 5..14, toit y=15, fond ouvert
    for y in range(5, 16):
        for x in range(1, 16):
            for z in range(1, 16):
                wall = x in (1, 15) or z in (1, 15)
                if y == 15 or wall:
                    if (x, y, z) == (8, 15, 8):
                        put((x, y, z), 'aeronautics:white_envelope_encased_shaft', {'axis': 'y'})
                    else:
                        put((x, y, z), 'aeronautics:white_envelope')
    # eolienne sur le toit : roulement + moyeu + disque de 168 voiles 13x13 (16 tr/min, 8192 UC)
    put((8, 16, 8), 'create:windmill_bearing', {'facing': 'up'}, {'id': 'create:windmill_bearing', 'QueueAssembly': queue, 'ScrollValue': wdir})
    for x in (range(2, 15) if windmill else []):
        for z in range(2, 15):
            if (x, z) == (8, 8): put((8, 17, 8), 'minecraft:spruce_planks')
            else: put((x, 17, z), 'create:white_sail', {'facing': 'up'})
    # arbre vertical dans le ballon jusqu'au pont
    for y in range(3, 15):
        put((8, y, 8), 'create:shaft', {'axis': 'y'})
    put((8, 2, 8), 'create:gearbox', {'axis': 'x'})
    put((8, 2, 9), 'create:shaft', {'axis': 'z'})
    put((8, 2, 10), 'create:shaft', {'axis': 'z'})
    put((8, 2, 11), 'create:clutch', {'axis': 'z', 'powered': 'false' if test_engine else 'true'})  # moteur (coupe par defaut)
    if not test_engine:  # banc d'essai seulement : moteur embraye d'office
        put((8, 1, 11), 'minecraft:redstone_wall_torch', {'facing': 'west', 'lit': 'true'})
    put((9, 1, 11), 'create:andesite_casing')
    link((10, 1, 11), 'east', 'lime')
    if gimbal:
        # coupe-circuit d'inclinaison : 2 capteurs gyroscopiques (tangage avant / arriere) -> redstone -> embrayage.
        # Au-dela d'environ 9 degres, l'embrayage s'ouvre : les helices ne poussent plus, la base se redresse.
        put((8, 2, 12), 'create:clutch', {'axis': 'z', 'powered': 'false'})
        for z in (11, 13):
            put((6, 2, z), 'simulated:gimbal_sensor', {'axis': 'x'},
                {'id': 'simulated:gimbal_sensor', 'ScrollValue1': 90, 'ScrollValue2': 90, 'ScrollValue': 90})
        put((6, 1, 12), 'minecraft:spruce_planks'); put((7, 1, 12), 'minecraft:spruce_planks')
        put((6, 2, 12), 'minecraft:redstone_wire', {'north': 'side', 'south': 'side', 'east': 'side', 'west': 'none', 'power': '0'})
        put((7, 2, 12), 'minecraft:redstone_wire', {'north': 'none', 'south': 'none', 'east': 'side', 'west': 'side', 'power': '0'})
    else:
        put((8, 2, 12), 'create:shaft', {'axis': 'z'})
    put((8, 2, 13), 'create:rotation_speed_controller', {'axis': 'z'}, {'id': 'create:rotation_speed_controller', 'ScrollValue': rpm})
    put((8, 3, 13), 'create:large_cogwheel', {'axis': 'x'})
    for x in list(range(5, 8)) + list(range(9, 12)):
        if x in (6, 10):  # marche arriere APRES le variateur (le variateur impose son sens de sortie)
            put((x, 3, 13), 'create:gearshift', {'axis': 'x', 'powered': 'false'})
            link((x, 3, 12), 'north', 'red')
        else:
            put((x, 3, 13), 'create:shaft', {'axis': 'x'})
    for x, side, col, sv, fac in ((4, 'west', 'blue', sv_w, 'west'), (12, 'east', 'yellow', sv_e, 'east')):
        # renvoi vers le haut : les helices poussent a mi-hauteur du ballon (pas de cabrage en vol)
        put((x, 3, 13), 'create:gearbox', {'axis': 'z'})
        for y in (range(4, H) if H > 3 else range(H + 1, 3)):
            put((x, y, 13), 'create:shaft', {'axis': 'y'}, None, replace=True)  # peut traverser le plancher
        put((x, H, 13), 'create:gearbox', {'axis': 'x'})
        put((x, H, 14), 'create:shaft', {'axis': 'z'})
        if H >= 5:
            put((x, H, 15), 'aeronautics:white_envelope_encased_shaft', {'axis': 'z'}, None, replace=True)
        else:
            put((x, H, 15), 'create:shaft', {'axis': 'z'})
        put((x, H, 16), 'create:clutch', {'axis': 'z', 'powered': 'false'})        # virage : coupe une helice
        link((x - 1 if side == 'west' else x + 1, H, 16), fac, col)
        put((x, H, 17), 'aeronautics:propeller_bearing', {'facing': 'south'}, {'id': 'aeronautics:propeller_bearing', 'ScrollValue': sv})
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                if not props: continue
                if dx == 0 and dy == 0:
                    put((x, H, 18), 'minecraft:%s_wool' % ('blue' if side == 'west' else 'yellow'))
                else:
                    put((x + dx, H + dy, 18), 'create:white_sail', {'facing': 'south'})
    # bruleurs (4) + recepteurs de la manette des gaz
    for bx, bz in ((5, 6), (11, 6), (5, 10), (11, 10)):
        put((bx, 1, bz), 'aeronautics:adjustable_burner', {'powered': 'false', 'variant': 'fire'},
            {'id': 'aeronautics:adjustable_burner', 'ScrollValue': burner})
        link((bx + 1 if bx < 8 else bx - 1, 1, bz), 'up', 'orange')
    # poste de pilotage (nord) : pupitre, emetteurs, leviers, panneaux
    labels = {6: 'Virage|gauche', 7: 'Marche|arriere', 8: 'Altitude|(gaz)', 9: 'Moteur|on/off', 10: 'Virage|droite'}
    cols = {6: 'blue', 7: 'red', 8: 'orange', 9: 'lime', 10: 'yellow'}
    for x in range(5, 12):
        put((x, 1, 1), 'minecraft:spruce_planks')
        put((x, 1, 2), 'minecraft:spruce_planks')
    for x in range(6, 11):
        link((x, 2, 1), 'up', cols[x], receiver=False)
        if x == 8:
            put((x, 2, 2), 'simulated:throttle_lever', {'face': 'floor', 'facing': 'south', 'inverted': 'false'},
                {'id': 'simulated:throttle_lever', 'State': throttle})
        else:
            put((x, 2, 2), 'minecraft:lever', {'face': 'floor', 'facing': 'south', 'powered': 'true' if x in on else 'false'})
        l1, l2 = labels[x].split('|')
        msgs = [json.dumps({'text': t}) for t in ('', l1, l2, '')]
        put((x, 1, 3), 'minecraft:spruce_wall_sign', {'facing': 'south', 'waterlogged': 'false'},
            {'id': 'minecraft:sign', 'is_waxed': True,
             'front_text': {'messages': msgs, 'color': 'black', 'has_glowing_text': False},
             'back_text': {'messages': [json.dumps('')] * 4, 'color': 'black', 'has_glowing_text': False}})
    # liaisons des barrieres
    fence = {p for p, b in blocks.items() if b[0].endswith('_fence')}
    for (x, y, z) in fence:
        pr = blocks[(x, y, z)][1]
        for d, (dx, dz) in {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}.items():
            n = blocks.get((x + dx, y, z + dz))
            pr[d] = 'true' if n and (n[0].endswith('_fence') or n[0].endswith('_log')) else 'false'
        pr['waterlogged'] = 'false'
    return blocks

def tonbt(v):
    if isinstance(v, bool): return Byte(1 if v else 0)
    if isinstance(v, int): return Int(v)
    if isinstance(v, float): return Float(v)
    if isinstance(v, str): return String(v)
    if isinstance(v, dict): return Compound({k: tonbt(x) for k, x in v.items()})
    if isinstance(v, list): return List[String]([String(x) for x in v]) if v and isinstance(v[0], str) else List([tonbt(x) for x in v])
def save(blocks, out):
    pal, idx, bl = [], {}, []
    for p, (n, pr, nbt) in sorted(blocks.items()):
        key = (n, tuple(sorted(pr.items())))
        if key not in idx:
            c = Compound({'Name': String(n)})
            if pr: c['Properties'] = Compound({a: String(b) for a, b in pr.items()})
            idx[key] = len(pal); pal.append(c)
        c = Compound({'pos': List[Int]([Int(v) for v in p]), 'state': Int(idx[key])})
        if nbt: c['nbt'] = tonbt(nbt)
        bl.append(c)
    mx = [max(p[i] for p in blocks) + 1 for i in range(3)]
    f = nbtlib.File({'size': List[Int]([Int(v) for v in mx]), 'palette': List[Compound](pal), 'blocks': List[Compound](bl),
                     'entities': List[Compound]([]), 'DataVersion': Int(3955)}, gzipped=True)
    f.save(out)
    return mx

if __name__ == '__main__':
    import argparse
    a = argparse.ArgumentParser(); a.add_argument('out'); a.add_argument('--throttle', type=int, default=0)
    a.add_argument('--sv', default='10'); a.add_argument('--rpm', type=int, default=80); a.add_argument('--h', type=int, default=10); a.add_argument('--no-windmill', action='store_true'); a.add_argument('--wdir', type=int, default=0); a.add_argument('--no-props', action='store_true'); a.add_argument('--ballast', type=int, default=9); a.add_argument('--queue', action='store_true'); a.add_argument('--on', default=''); a.add_argument('--test-engine', action='store_true'); a.add_argument('--burner', type=int, default=150)
    o = a.parse_args()
    b = build(o.throttle, int(o.sv[0]), int(o.sv[1]), o.burner, tuple(int(v) for v in o.on.split(',') if v), o.test_engine, o.rpm, o.h, not o.no_windmill, o.wdir, not o.no_props, o.ballast, o.queue)
    print(o.out, save(b, o.out), len(b), 'blocs')
