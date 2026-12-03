# Base volante a 3 niveaux : 2 niveaux de vie sous le niveau de pilotage, ballon et eolienne au-dessus.
# Le niveau de pilotage reprend la base testee (gen.py), montee de 12 blocs.
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen
UP = 12
PILIERS = [(1, 1), (15, 1), (1, 15), (15, 15), (1, 8), (15, 8), (8, 15)]

def build(throttle=0, sv='10', burner=300, on=(), test_engine=False, H=9, ballast=0, queue=False, chests=True, sensor=0, hole='minecraft:glass', extra_sensor=False, ice=True, gimbal=False, assiette=False):
    haut = gen.build(throttle, int(sv[0]), int(sv[1]), burner, on, test_engine, 80, H, True, 0, True, 0, queue, gimbal)
    b = {(x, y + UP, z): v for (x, y, z), v in haut.items()}
    gen.blocks.clear(); gen.blocks.update(b)
    put = gen.put
    # garde-corps du haut : on ferme l'ouverture d'entree
    for x in (7, 8, 9):
        put((x, UP + 1, 16), 'minecraft:spruce_fence', {})
    # planchers des niveaux 0 et 1, piliers, garde-corps
    for y in (0, 6):
        for x in range(17):
            for z in range(17):
                put((x, y, z), 'minecraft:spruce_planks')
        for x in range(17):
            for z in range(17):
                if x in (0, 16) or z in (0, 16):
                    if y == 0 and z == 16 and 7 <= x <= 9: continue  # entree au sol
                    put((x, y + 1, z), 'minecraft:spruce_fence', {})
    for (x, z) in PILIERS:
        for y in list(range(1, 6)) + list(range(7, 12)):
            put((x, y, z), 'minecraft:spruce_log', {'axis': 'y'})
    # echelle (arriere, au centre) : trous dans les planchers 6 et 12
    for y in range(1, 13):
        if (8, y, 14) in gen.blocks: del gen.blocks[(8, y, 14)]
        put((8, y, 14), 'minecraft:ladder', {'facing': 'north', 'waterlogged': 'false'})
    # lest : blocs de fer dans le plancher du bas, a l'avant
    order = sorted(range(17), key=lambda x: abs(x - 8))
    if ice:
        # dessous en glace compactee (frottement nul) : au sol, les helices la font glisser au lieu de la renverser
        for x in range(17):
            for z in range(17):
                put((x, 0, z), 'minecraft:packed_ice', replace=True)
        spots = [(x, 1, z) for z in (1, 2) for x in order if 4 <= x <= 12 and not (z == 2 and x in (6, 8, 10))]
    else:
        spots = [(x, 0, z) for z in (0, 1, 2) for x in order]
    for p in spots[:ballast]:
        put(p, 'minecraft:iron_block', replace=True)
    # atelier au niveau 0 : 2 hauts fourneaux, table de craft, coffres doubles le long des cotes
    put((6, 1, 2), 'minecraft:blast_furnace', {'facing': 'south', 'lit': 'false'})
    put((10, 1, 2), 'minecraft:blast_furnace', {'facing': 'south', 'lit': 'false'})
    put((8, 1, 2), 'minecraft:crafting_table')
    if chests:
        for x, fac in ((2, 'east'), (14, 'west')):
            for y in (1, 2):
                for z in range(4, 12):
                    left = (z % 2 == 0) if fac == 'east' else (z % 2 == 1)
                    put((x, y, z), 'minecraft:chest', {'facing': fac, 'type': 'left' if left else 'right', 'waterlogged': 'false'})
    # securite sol : capteur optique tourne vers le bas, colle a l'embrayage du moteur.
    # Il voit le sol a travers 3 vitres (les lasers traversent le verre) et coupe le moteur des que
    # la base touche presque le sol : on ne peut pas la pousser (et la renverser) quand elle est posee.
    # (essai abandonne : le capteur optique reste allume en vol sur le banc, on ne s'y fie pas)
    if sensor:
        put((7, UP + 2, 11), 'simulated:optical_sensor', {'facing': 'north', 'target': 'floor', 'powered': 'false'},
            {'id': 'simulated:optical_sensor', 'ScrollValue': sensor})
        for y in (0, 6, UP):
            if hole == 'air':
                del gen.blocks[(7, y, 11)]
            else:
                put((7, y, 11), hole, replace=True)
    if extra_sensor:  # essai : capteur dans le plancher du bas
        put((9, 0, 11), 'simulated:optical_sensor', {'facing': 'north', 'target': 'floor', 'powered': 'false'},
            {'id': 'simulated:optical_sensor'}, replace=True)
    if ice:  # tapis sur la glace du bas pour ne pas glisser en marchant
        for x in range(1, 16):
            for z in range(1, 16):
                if (x, 1, z) not in gen.blocks:
                    put((x, 1, z), 'minecraft:gray_carpet')
    # liaisons des barrieres
    for (x, y, z), (n, pr, nbt) in list(gen.blocks.items()):
        if n.endswith('_fence'):
            for d, (dx, dz) in {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}.items():
                nb = gen.blocks.get((x + dx, y, z + dz))
                pr[d] = 'true' if nb and (nb[0].endswith('_fence') or nb[0].endswith('_log')) else 'false'
            pr['waterlogged'] = 'false'
    if assiette:
        # "assiette" : tout monte d'un bloc, dessous en glace plus petit, bords releves en escaliers a l'envers
        b = {(x, y + 1, z): v for (x, y, z), v in gen.blocks.items()}
        gen.blocks.clear(); gen.blocks.update(b)
        def ring(y, d, half):
            lo, hi = -d, 16 + d
            for x in range(lo, hi + 1):
                for z in range(lo, hi + 1):
                    if x in (lo, hi) or z in (lo, hi):
                        if (x, y, z) in gen.blocks: continue
                        fac = 'east' if x == lo else 'west' if x == hi else 'south' if z == lo else 'north'
                        gen.put((x, y, z), 'minecraft:stone_brick_stairs', {'facing': fac, 'half': half, 'shape': 'straight', 'waterlogged': 'false'})
        for x in range(1, 16):
            for z in range(1, 16):
                gen.put((x, 0, z), 'minecraft:packed_ice')
        ring(0, 0, 'top')       # bord du dessous : 15x15 glace + couronne d'escaliers
        ring(1, 1, 'top')       # au niveau du plancher : couronne exterieure
        ring(2, 1, 'top'); ring(2, 2, 'top')  # encore un cran plus haut et plus large
    return gen.blocks

if __name__ == '__main__':
    import argparse
    a = argparse.ArgumentParser(); a.add_argument('out'); a.add_argument('--throttle', type=int, default=0)
    a.add_argument('--sv', default='10'); a.add_argument('--burner', type=int, default=300); a.add_argument('--on', default='')
    a.add_argument('--test-engine', action='store_true'); a.add_argument('--h', type=int, default=9)
    a.add_argument('--ballast', type=int, default=9); a.add_argument('--sensor', type=int, default=0); a.add_argument('--hole', default='minecraft:glass'); a.add_argument('--extra-sensor', action='store_true'); a.add_argument('--no-ice', action='store_true'); a.add_argument('--gimbal', action='store_true'); a.add_argument('--assiette', action='store_true'); a.add_argument('--queue', action='store_true')
    o = a.parse_args()
    b = build(o.throttle, o.sv, o.burner, tuple(int(v) for v in o.on.split(',') if v), o.test_engine, o.h, o.ballast, o.queue, True, o.sensor, o.hole, o.extra_sensor, not o.no_ice, o.gimbal, o.assiette)
    print(o.out, gen.save(b, o.out), len(b), 'blocs')
