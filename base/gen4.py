# Base volante "pave" : 25x25, 2 niveaux (atelier + pilotage), ballon large et bas, eolienne sur le toit.
# Avant = nord (z=0). Helices a l'arriere, basses (poussee pres du sol = pas de bascule).
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen
from gen import put, link

W = 25; C = 12
def build(throttle=0, sv='10', burner=500, on=(), test_engine=False, PY=13, ballast=8, queue=False, rpm=80, px_off=8):
    gen.blocks.clear()
    # niveau 0 : dessous en glace compactee (frottement nul), tapis dessus
    for x in range(W):
        for z in range(W):
            put((x, 0, z), 'minecraft:packed_ice')
            put((x, 6, z), 'minecraft:spruce_planks')
    for x in range(W):
        for z in range(W):
            if x in (0, W - 1) or z in (0, W - 1):
                if not (z == W - 1 and C - 1 <= x <= C + 1):
                    put((x, 1, z), 'minecraft:spruce_fence', {})
                put((x, 7, z), 'minecraft:spruce_fence', {})
    piliers = [(1, 1), (W - 2, 1), (1, W - 2), (W - 2, W - 2), (1, C), (W - 2, C), (C, W - 2)]
    for (x, z) in piliers:
        for y in list(range(1, 6)) + list(range(7, 12)):
            put((x, y, z), 'minecraft:spruce_log', {'axis': 'y'})
    for y in range(1, 6):
        put((C, y, 1), 'minecraft:spruce_log', {'axis': 'y'})
    # echelle vers le niveau 1 (trou dans le plancher)
    del gen.blocks[(C, 6, W - 3)]
    for y in range(1, 7):
        put((C, y, W - 3), 'minecraft:ladder', {'facing': 'south', 'waterlogged': 'false'})
    # ballon : murs 1..23, y 12..17, toit y=18, fond ouvert
    for y in range(12, 19):
        for x in range(1, W - 1):
            for z in range(1, W - 1):
                if y == 18 or x in (1, W - 2) or z in (1, W - 2):
                    if (x, y, z) == (C, 18, C):
                        put((x, y, z), 'aeronautics:white_envelope_encased_shaft', {'axis': 'y'})
                    else:
                        put((x, y, z), 'aeronautics:white_envelope')
    # eolienne : 168 voiles 13x13 (16 tr/min, 8192 UC)
    put((C, 19, C), 'create:windmill_bearing', {'facing': 'up'}, {'id': 'create:windmill_bearing', 'QueueAssembly': queue})
    for x in range(C - 6, C + 7):
        for z in range(C - 6, C + 7):
            if (x, z) == (C, C): put((C, 20, C), 'minecraft:spruce_planks')
            else: put((x, 20, z), 'create:white_sail', {'facing': 'up'})
    for y in range(9, 18):
        put((C, y, C), 'create:shaft', {'axis': 'y'})
    # transmission au niveau 1 (y=8)
    put((C, 8, C), 'create:gearbox', {'axis': 'x'})
    put((C, 8, C + 1), 'create:shaft', {'axis': 'z'})
    put((C, 8, C + 2), 'create:shaft', {'axis': 'z'})
    put((C, 8, C + 3), 'create:clutch', {'axis': 'z', 'powered': 'false' if test_engine else 'true'})   # moteur
    if not test_engine:
        put((C, 7, C + 3), 'minecraft:redstone_wall_torch', {'facing': 'west', 'lit': 'true'})
    put((C + 1, 7, C + 3), 'create:andesite_casing')
    link((C + 2, 7, C + 3), 'east', 'lime')
    put((C, 8, C + 4), 'create:shaft', {'axis': 'z'})
    zr = C + 5
    put((C, 8, zr), 'create:rotation_speed_controller', {'axis': 'z'}, {'id': 'create:rotation_speed_controller', 'ScrollValue': rpm})
    put((C, 9, zr), 'create:large_cogwheel', {'axis': 'x'})
    sides = ((C - px_off, 'west', 'blue', int(sv[0]), -1), (C + px_off, 'east', 'yellow', int(sv[1]), 1))
    for px, side, col, svv, sg in sides:
        for x in range(min(C, px) + 1, max(C, px)):
            if x == C + 2 * sg:   # marche arriere APRES le variateur
                put((x, 9, zr), 'create:gearshift', {'axis': 'x', 'powered': 'false'})
                link((x, 9, zr - 1), 'north', 'red')
            else:
                put((x, 9, zr), 'create:shaft', {'axis': 'x'})
        if PY == 9:
            put((px, 9, zr), 'create:gearbox', {'axis': 'y'})
        else:
            put((px, 9, zr), 'create:gearbox', {'axis': 'z'})
            for y in range(10, PY):
                put((px, y, zr), 'create:shaft', {'axis': 'y'})
            put((px, PY, zr), 'create:gearbox', {'axis': 'x'})
        for z in range(zr + 1, W):
            if z == W - 2 and 12 <= PY <= 17:
                put((px, PY, z), 'aeronautics:white_envelope_encased_shaft', {'axis': 'z'}, None, replace=True)
            elif z == W - 1:
                put((px, PY, z), 'create:clutch', {'axis': 'z', 'powered': 'false'})   # virage
                link((px + sg, PY, z), side, col)
            else:
                put((px, PY, z), 'create:shaft', {'axis': 'z'})
        put((px, PY, W), 'aeronautics:propeller_bearing', {'facing': 'south'}, {'id': 'aeronautics:propeller_bearing', 'ScrollValue': svv})
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                if dx == 0 and dy == 0: put((px, PY, W + 1), 'minecraft:%s_wool' % col)
                else: put((px + dx, PY + dy, W + 1), 'create:white_sail', {'facing': 'south'})
    # bruleurs
    for bx, bz in ((C - 5, C - 3), (C + 5, C - 3), (C - 5, C + 3), (C + 5, C + 3)):
        put((bx, 7, bz), 'aeronautics:adjustable_burner', {'powered': 'false', 'variant': 'fire'},
            {'id': 'aeronautics:adjustable_burner', 'ScrollValue': burner})
        link((bx + 1 if bx < C else bx - 1, 7, bz), 'up', 'orange')
    # pupitre (niveau 1, avant)
    labels = {C - 2: 'Virage|gauche', C - 1: 'Marche|arriere', C: 'Altitude|(gaz)', C + 1: 'Moteur|on/off', C + 2: 'Virage|droite'}
    cols = {C - 2: 'blue', C - 1: 'red', C: 'orange', C + 1: 'lime', C + 2: 'yellow'}
    for x in range(C - 3, C + 4):
        put((x, 7, 1), 'minecraft:spruce_planks'); put((x, 7, 2), 'minecraft:spruce_planks')
    for x in range(C - 2, C + 3):
        link((x, 8, 1), 'up', cols[x], receiver=False)
        if x == C:
            put((x, 8, 2), 'simulated:throttle_lever', {'face': 'floor', 'facing': 'south', 'inverted': 'false'},
                {'id': 'simulated:throttle_lever', 'State': throttle})
        else:
            put((x, 8, 2), 'minecraft:lever', {'face': 'floor', 'facing': 'south', 'powered': 'true' if x - C + 8 in on else 'false'})
        l1, l2 = labels[x].split('|')
        put((x, 7, 3), 'minecraft:spruce_wall_sign', {'facing': 'south', 'waterlogged': 'false'},
            {'id': 'minecraft:sign', 'is_waxed': True,
             'front_text': {'messages': [json.dumps({'text': t}) for t in ('', l1, l2, '')], 'color': 'black', 'has_glowing_text': False},
             'back_text': {'messages': [json.dumps('')] * 4, 'color': 'black', 'has_glowing_text': False}})
    # atelier (niveau 0)
    put((C - 2, 1, 3), 'minecraft:blast_furnace', {'facing': 'south', 'lit': 'false'})
    put((C + 2, 1, 3), 'minecraft:blast_furnace', {'facing': 'south', 'lit': 'false'})
    put((C, 1, 3), 'minecraft:crafting_table')
    for x, fac in ((2, 'east'), (W - 3, 'west')):
        for y in (1, 2):
            for z in range(6, 18):
                left = (z % 2 == 0) if fac == 'east' else (z % 2 == 1)
                put((x, y, z), 'minecraft:chest', {'facing': fac, 'type': 'left' if left else 'right', 'waterlogged': 'false'})
    # lest (fer) a l'avant du niveau 0
    order = sorted(range(4, W - 4), key=lambda x: abs(x - C))
    spots = [(x, 1, z) for z in (1, 2) for x in order if (x, 1, z) not in gen.blocks]
    for p in spots[:ballast]:
        put(p, 'minecraft:iron_block')
    for x in range(1, W - 1):
        for z in range(1, W - 1):
            if (x, 1, z) not in gen.blocks:
                put((x, 1, z), 'minecraft:gray_carpet')
    for (x, y, z), (n, pr, nbt) in list(gen.blocks.items()):
        if n.endswith('_fence'):
            for d, (dx, dz) in {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}.items():
                nb = gen.blocks.get((x + dx, y, z + dz))
                pr[d] = 'true' if nb and (nb[0].endswith('_fence') or nb[0].endswith('_log')) else 'false'
            pr['waterlogged'] = 'false'
    return gen.blocks

def mass(n):
    if n.endswith('planks') or n.endswith('_log') or n.endswith('chest'): return 0.5
    if n.endswith('_fence') or ('envelope' in n and 'shaft' not in n) or n.endswith('_wool') or n.endswith('sail') or 'ladder' in n or 'carpet' in n: return 0.25
    if 'redstone_link' in n or 'torch' in n or 'lever' in n or 'sign' in n: return 0.25
    if n.endswith('iron_block'): return 4
    return 1.0

def com(b):
    M = sum(mass(v[0]) for v in b.values())
    return M, [sum(mass(v[0]) * (p[i] + 0.5) for p, v in b.items()) / M for i in range(3)]

if __name__ == '__main__':
    import argparse
    a = argparse.ArgumentParser(); a.add_argument('out', nargs='?'); a.add_argument('--throttle', type=int, default=0)
    a.add_argument('--sv', default='10'); a.add_argument('--burner', type=int, default=500); a.add_argument('--on', default='')
    a.add_argument('--test-engine', action='store_true'); a.add_argument('--py', type=int, default=13)
    a.add_argument('--ballast', type=int, default=8); a.add_argument('--queue', action='store_true'); a.add_argument('--com', action='store_true')
    o = a.parse_args()
    b = build(o.throttle, o.sv, o.burner, tuple(int(v) for v in o.on.split(',') if v), o.test_engine, o.py, o.ballast, o.queue)
    if o.com:
        for k in range(0, 30, 3):
            M, c = com(build(o.throttle, o.sv, o.burner, (), False, o.py, k)); print(k, round(M), [round(v, 2) for v in c])
    else:
        print(o.out, gen.save(b, o.out), len(b), 'blocs')
