# Resume du log : nombre de sous-niveaux, position, altitude, inclinaison a chaque instant.
import re, sys, math
log = open(sys.argv[1], encoding='utf-8', errors='replace').read().splitlines()
phase = '?'
rows = []
cur = None
for l in log:
    m = re.search(r'===== (\S+) =====', l)
    if m: phase = m.group(1); continue
    m = re.search(r'Found (\d+) sub-levels', l)
    if m: cur = {'phase': phase, 'n': int(m.group(1)), 'subs': []}; rows.append(cur); continue
    if cur is None: continue
    m = re.search(r'Position: (-?[\d.]+) (-?[\d.]+) (-?[\d.]+)', l)
    if m: cur['subs'].append({'pos': tuple(map(float, m.groups()))}); continue
    m = re.search(r'Orientation: (-?[\d.]+) (-?[\d.]+) (-?[\d.]+) (-?[\d.]+)', l)
    if m and cur['subs']: cur['subs'][-1]['q'] = tuple(map(float, m.groups())); continue
    m = re.search(r'Mass: (-?[\d.]+)', l)
    if m and cur['subs']: cur['subs'][-1]['mass'] = float(m.group(1)); continue
    m = re.search(r'Linear Velocity: (-?[\d.]+) (-?[\d.]+) (-?[\d.]+)', l)
    if m and cur['subs']: cur['subs'][-1]['v'] = tuple(map(float, m.groups()))
def up_angle(q):
    x, y, z, w = q  # angle entre le "haut" de l'avion et la verticale
    uy = 1 - 2 * (x * x + z * z)
    return math.degrees(math.acos(max(-1, min(1, uy))))
for r in rows:
    print('%-9s sous-niveaux=%d' % (r['phase'], r['n']))
    for s in sorted(r['subs'], key=lambda s: -s.get('mass', 0)):
        q = s.get('q'); v = s.get('v', (0, 0, 0))
        print('   masse %7.1f  pos %8.1f %6.1f %8.1f  vitesse %5.1f b/s  inclinaison %5.1f deg' % (
            s.get('mass', 0), *s['pos'], math.sqrt(sum(c * c for c in v)), up_angle(q) if q else -1))
for l in log:
    if re.search(r'Exception|ERROR', l) and re.search(r'sable|aeronautics|simulated', l, re.I):
        print('ERR', l[:200])
for l in log:
    if 'Assembled' in l or "Couldn't" in l or 'Placed' in l or 'place' in l.lower() and 'template' in l.lower():
        print('LOG', l[-160:])
