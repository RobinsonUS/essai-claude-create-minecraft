# Resume : altitude, vitesse, inclinaison et cap de la base a chaque mesure (avant = nord = -z).
import re, sys, math
N = r'(-?[\d.]+(?:E-?\d+)?)'
log = open(sys.argv[1], encoding='utf-8', errors='replace').read().splitlines()
phase, rows, cur = '?', [], None
for l in log:
    m = re.search(r'===== (\S+) =====', l)
    if m: phase = m.group(1); continue
    m = re.search(r'Found (\d+) sub-levels', l)
    if m: cur = {'phase': phase, 'n': int(m.group(1)), 'subs': []}; rows.append(cur); continue
    if cur is None: continue
    for key, pat in (('pos', r'Position: %s %s %s' % (N, N, N)), ('q', r'Orientation: %s %s %s %s' % (N, N, N, N)),
                     ('mass', r'Mass: ' + N), ('v', r'Linear Velocity: %s %s %s' % (N, N, N))):
        m = re.search(pat, l)
        if m:
            if key == 'pos': cur['subs'].append({})
            if cur['subs']: cur['subs'][-1][key] = tuple(map(float, m.groups())) if key != 'mass' else float(m.group(1))
def rot(q, v):
    x, y, z, w = q; vx, vy, vz = v
    tx = 2 * (y * vz - z * vy); ty = 2 * (z * vx - x * vz); tz = 2 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty), vy + w * ty + (z * tx - x * tz), vz + w * tz + (x * ty - y * tx))
for r in rows:
    for s in sorted(r['subs'], key=lambda s: -s.get('mass', 0))[:2]:
        q = s.get('q', (0, 0, 0, 1)); v = s.get('v', (0, 0, 0))
        up = rot(q, (0, 1, 0)); fw = rot(q, (0, 0, -1))
        tilt = math.degrees(math.acos(max(-1, min(1, up[1]))))
        tang = math.degrees(math.asin(max(-1, min(1, fw[1]))))  # >0 : nez en haut
        cap = math.degrees(math.atan2(fw[0], -fw[2]))
        hv = math.hypot(v[0], v[2])
        print('%-14s n=%d masse %7.1f  y %7.2f  x %7.1f z %7.1f  v_h %5.2f v_y %+5.2f  incl %5.1f tang %+5.1f  cap %+6.1f' % (
            r['phase'], r['n'], s.get('mass', 0), s['pos'][1], s['pos'][0], s['pos'][2], hv, v[1], tilt, tang, cap))
for l in log:
    if re.search(r'Exception|ERROR|overstress', l, re.I) and re.search(r'sable|aeronautics|simulated|create', l, re.I):
        print('ERR', l[:220])
