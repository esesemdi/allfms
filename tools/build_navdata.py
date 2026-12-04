#!/usr/bin/env python3
"""Builds app/src/main/assets/navdata.tsv, the TRAINING navigation database.

Real, from OurAirports (public domain): airports, runways, VOR/NDB/DME navaids for Canada and the
northern United States.

Invented, for training only: the airways (V9xx) and the five-letter intersections along them.
Real airway and procedure data is not openly licensed, so the app teaches the FMS with made-up
ones. NOT FOR NAVIGATION.

usage: build_navdata.py airports.csv runways.csv navaids.csv out.tsv
"""
import csv
import math
import random
import sys
import unicodedata

R_NM = 3440.065


def dist(a, b):
    la1, lo1, la2, lo2 = map(math.radians, (a[0], a[1], b[0], b[1]))
    h = math.sin((la2 - la1) / 2) ** 2 + math.cos(la1) * math.cos(la2) * math.sin((lo2 - lo1) / 2) ** 2
    return 2 * R_NM * math.asin(min(1, math.sqrt(h)))


def brg(a, b):
    la1, lo1, la2, lo2 = map(math.radians, (a[0], a[1], b[0], b[1]))
    y = math.sin(lo2 - lo1) * math.cos(la2)
    x = math.cos(la1) * math.sin(la2) - math.sin(la1) * math.cos(la2) * math.cos(lo2 - lo1)
    return (math.degrees(math.atan2(y, x)) + 360) % 360


def dest(p, bearing, d):
    la1, lo1, b = math.radians(p[0]), math.radians(p[1]), math.radians(bearing)
    dr = d / R_NM
    la2 = math.asin(math.sin(la1) * math.cos(dr) + math.cos(la1) * math.sin(dr) * math.cos(b))
    lo2 = lo1 + math.atan2(math.sin(b) * math.sin(dr) * math.cos(la1), math.cos(dr) - math.sin(la1) * math.sin(la2))
    return (math.degrees(la2), (math.degrees(lo2) + 540) % 360 - 180)


def clean(s):
    s = unicodedata.normalize('NFKD', s).encode('ascii', 'ignore').decode().upper()
    s = s.split(' / ')[0]
    for a, b in ((' INTERNATIONAL', ' INTL'), (' AIRPORT', ''), (' MUNICIPAL', ' MUNI'), (' REGIONAL', ' RGNL'), ("'", ''), ('.', '')):
        s = s.replace(a, b)
    return ' '.join(''.join(c if c.isalnum() or c in ' -/' else ' ' for c in s).split())[:24]


def num(s, default=None):
    try:
        return float(s)
    except (TypeError, ValueError):
        return default


def in_area(lat, lon, country):
    if country == 'CA':
        return True
    return country == 'US' and 41.0 <= lat <= 50.0 and -125.0 <= lon <= -66.0


def main():
    f_apt, f_rwy, f_nav, f_out = sys.argv[1:5]

    navaids = []
    seen = set()
    for r in csv.DictReader(open(f_nav, encoding='utf-8')):
        lat, lon = num(r['latitude_deg']), num(r['longitude_deg'])
        if lat is None or lon is None or not in_area(lat, lon, r['iso_country']):
            continue
        t = r['type']
        if t not in ('VOR', 'VOR-DME', 'VORTAC', 'DME', 'NDB', 'NDB-DME', 'TACAN'):
            continue
        ident = r['ident'].strip().upper()
        if not ident.isalnum() or not (1 <= len(ident) <= 4):
            continue
        key = (ident, t.startswith('NDB'), round(lat, 1), round(lon, 1))
        if key in seen:
            continue
        seen.add(key)
        navaids.append(dict(id=ident, type=t, name=clean(r['name']), lat=lat, lon=lon,
                            freq=num(r['frequency_khz'], 0), elev=int(num(r['elevation_ft'], 0) or 0),
                            var=num(r['magnetic_variation_deg'])))
    with_var = [n for n in navaids if n['var'] is not None]

    def magvar(lat, lon):
        best = min(with_var, key=lambda n: (n['lat'] - lat) ** 2 + ((n['lon'] - lon) * math.cos(math.radians(lat))) ** 2)
        return best['var']

    for n in navaids:
        if n['var'] is None:
            n['var'] = magvar(n['lat'], n['lon'])

    airports = {}
    for r in csv.DictReader(open(f_apt, encoding='utf-8')):
        if r['type'] not in ('small_airport', 'medium_airport', 'large_airport'):
            continue
        lat, lon = num(r['latitude_deg']), num(r['longitude_deg'])
        if lat is None or not in_area(lat, lon, r['iso_country']):
            continue
        if r['iso_country'] == 'US' and r['type'] == 'small_airport':
            continue
        ident = (r['gps_code'] or r['ident']).strip().upper()
        if len(ident) != 4 or not ident.isalnum() or ident[0] not in 'CK':
            continue
        airports[r['ident']] = dict(id=ident, name=clean(r['name']), lat=lat, lon=lon,
                                    elev=int(num(r['elevation_ft'], 0) or 0), city=clean(r['municipality']),
                                    rwys=[], big=r['type'] != 'small_airport')

    for r in csv.DictReader(open(f_rwy, encoding='utf-8')):
        a = airports.get(r['airport_ident'])
        if a is None or r['closed'] == '1':
            continue
        length = num(r['length_ft'], 0) or 0
        le, he = r['le_ident'].strip().upper(), r['he_ident'].strip().upper()
        if length < 2000 or not le or not he or not le[:2].isdigit() or not he[:2].isdigit():
            continue
        var = magvar(a['lat'], a['lon'])
        hdg = num(r['le_heading_degT'])
        if hdg is None:
            hdg = (int(le[:2]) * 10 + var) % 360
        ctr = (a['lat'], a['lon'])
        p_le = (num(r['le_latitude_deg']), num(r['le_longitude_deg']))
        p_he = (num(r['he_latitude_deg']), num(r['he_longitude_deg']))
        half = length / 6076.12 / 2
        if p_le[0] is None or p_he[0] is None:
            p_le, p_he = dest(ctr, (hdg + 180) % 360, half), dest(ctr, hdg, half)
        else:
            hdg = brg(p_le, p_he)
        e_le = int(num(r['le_elevation_ft'], a['elev']) or a['elev'])
        e_he = int(num(r['he_elevation_ft'], a['elev']) or a['elev'])
        a['rwys'].append((le, p_le, hdg, e_le, int(length)))
        a['rwys'].append((he, p_he, (hdg + 180) % 360, e_he, int(length)))

    apts = sorted((a for a in airports.values() if a['rwys']), key=lambda a: a['id'])
    dedupe = {}
    for a in apts:
        dedupe.setdefault(a['id'], a)
    apts = list(dedupe.values())

    # ---- invented airways between real VORs --------------------------------------------------
    vors = {}
    for n in navaids:
        if n['type'] in ('VOR', 'VOR-DME', 'VORTAC') and len(n['id']) == 3:
            vors.setdefault(n['id'], n)
    vl = sorted(vors.values(), key=lambda n: n['id'])
    pos = {n['id']: (n['lat'], n['lon']) for n in vl}
    edges = set()
    for n in vl:
        near = sorted((dist(pos[n['id']], pos[m['id']]), m['id']) for m in vl if m['id'] != n['id'])
        for d, m in near[:3]:
            if 15 <= d <= 260:
                edges.add(tuple(sorted((n['id'], m))))
    adj = {}
    for a, b in edges:
        adj.setdefault(a, set()).add(b)
        adj.setdefault(b, set()).add(a)
    unused = set(edges)

    def extend(path):
        while True:
            last, prev = path[-1], path[-2]
            heading = brg(pos[prev], pos[last])
            best = None
            for nxt in sorted(adj[last]):
                e = tuple(sorted((last, nxt)))
                if e not in unused or nxt in path:
                    continue
                turn = abs((brg(pos[last], pos[nxt]) - heading + 540) % 360 - 180)
                if turn < 50 and (best is None or turn < best[0]):
                    best = (turn, nxt, e)
            if best is None:
                return
            unused.discard(best[2])
            path.append(best[1])

    airways = []
    for e in sorted(edges):
        if e not in unused:
            continue
        unused.discard(e)
        path = [e[0], e[1]]
        extend(path)
        path.reverse()
        extend(path)
        airways.append(path)
    airways.sort(key=lambda p: -len(p))

    rng = random.Random(8300)
    cons, vow = 'BDGKLMNPRSTVZ', 'AEIOU'
    used_names = set()

    def fix_name():
        while True:
            s = rng.choice(cons) + rng.choice(vow) + rng.choice(cons) + rng.choice(vow) + rng.choice(cons)
            if s not in used_names:
                used_names.add(s)
                return s

    fixes = []
    edge_fix = {}
    out_airways = []
    for i, path in enumerate(airways):
        ids = [path[0]]
        for a, b in zip(path, path[1:]):
            key = tuple(sorted((a, b)))
            if key not in edge_fix:
                d = dist(pos[key[0]], pos[key[1]])
                k = max(0, int(round(d / 42.0)) - 1)
                names = []
                for j in range(1, k + 1):
                    p = dest(pos[key[0]], brg(pos[key[0]], pos[key[1]]), d * j / (k + 1))
                    nm = fix_name()
                    fixes.append((nm, p))
                    names.append(nm)
                edge_fix[key] = names
            mid = edge_fix[key] if key[0] == a else list(reversed(edge_fix[key]))
            ids.extend(mid)
            ids.append(b)
        out_airways.append(('V%d' % (900 + i), ids))

    with open(f_out, 'w', encoding='utf-8', newline='\n') as o:
        o.write('#\tAllFMS TRAINING navigation database. Airways and intersections are invented. NOT FOR NAVIGATION.\n')
        for a in apts:
            o.write('A\t%s\t%s\t%.5f\t%.5f\t%d\t%.1f\t%d\t%s\n' % (
                a['id'], a['name'], a['lat'], a['lon'], a['elev'], magvar(a['lat'], a['lon']), 1 if a['big'] else 0, a['city'][:20]))
            for (rid, p, hdg, elev, length) in sorted(a['rwys']):
                o.write('R\t%s\t%.5f\t%.5f\t%.1f\t%d\t%d\n' % (rid, p[0], p[1], hdg, elev, length))
        for n in sorted(navaids, key=lambda n: n['id']):
            o.write('N\t%s\t%s\t%s\t%.5f\t%.5f\t%d\t%d\t%.1f\n' % (
                n['id'], n['type'], n['name'], n['lat'], n['lon'], int(n['freq']), n['elev'], n['var']))
        for nm, p in fixes:
            o.write('F\t%s\t%.5f\t%.5f\n' % (nm, p[0], p[1]))
        for name, ids in out_airways:
            o.write('W\t%s\t%s\n' % (name, ' '.join(ids)))
    print('airports', len(apts), 'navaids', len(navaids), 'fixes', len(fixes), 'airways', len(out_airways))


if __name__ == '__main__':
    main()
